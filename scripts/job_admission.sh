#!/usr/bin/env bash
# Source this file, then call initialize_job_admission NEW_DIR.
# Existing VA_ADMISSION_DIR/SLOTS join their original recorded budget. A fresh
# budget uses a free-memory snapshot; it is an allowance, not an RSS limit.
# Admitted Java commands must not override -XX:ActiveProcessorCount themselves.

_admission_get() {
  awk -F= -v key="$1" '$1 == key {n++; value=$2} END {if(n != 1) exit 1; print value}' "$2"
}

initialize_job_admission() {
  local new_dir="${1:-}" resources mode value key recorded opt options have_java_cpu=0
  local cpu total available source usable usable_source host job_mib reserve_mib reserve_cpus job_cpus detected
  local quota period qcpus cpath dir limit used headroom pagesize pages
  local -a words
  [[ $# == 1 && -n "$new_dir" ]] || { echo "initialize_job_admission requires NEW_DIR" >&2; return 2; }

  if [[ -n "${VA_ADMISSION_DIR+x}" || -n "${VA_ADMISSION_SLOTS+x}" ]]; then
    mode=inherited
    if [[ -z "${VA_ADMISSION_DIR:-}" || ! "${VA_ADMISSION_SLOTS:-}" =~ ^[1-9][0-9]{0,3}$ ]] ||
       [[ ! -d "$VA_ADMISSION_DIR/events" || ! -f "$VA_ADMISSION_DIR/slots" || ! -f "$VA_ADMISSION_DIR/resources" ]] ||
       [[ "$(cat "$VA_ADMISSION_DIR/slots")" != "$VA_ADMISSION_SLOTS" ]]; then
      echo "invalid inherited admission budget" >&2; return 2
    fi
    resources="$VA_ADMISSION_DIR/resources"
    cpu="$(_admission_get cpu_count "$resources")" || return 2
    total="$(_admission_get total_kib "$resources")" || return 2
    available="$(_admission_get available_kib "$resources")" || return 2
    source="$(_admission_get available_source "$resources")" || return 2
    usable="$(_admission_get usable_kib "$resources")" || return 2
    usable_source="$(_admission_get usable_source "$resources")" || return 2
    host="$(_admission_get host "$resources")" || return 2
    [[ "$host" == "$(uname -n)" ]] || { echo "admission budget belongs to a different host" >&2; return 2; }
    detected="$(_admission_get detected_slots "$resources")" || return 2
    job_mib="$(_admission_get job_mib "$resources")" || return 2
    reserve_mib="$(_admission_get reserve_mib "$resources")" || return 2
    reserve_cpus="$(_admission_get reserve_cpus "$resources")" || return 2
    job_cpus="$(_admission_get job_cpus "$resources")" || return 2
    for key in JOB_MIB RESERVE_MIB RESERVE_CPUS JOB_CPUS; do
      case "$key" in
        JOB_MIB) recorded="$job_mib"; value="${VA_ADMISSION_JOB_MIB-$recorded}" ;;
        RESERVE_MIB) recorded="$reserve_mib"; value="${VA_ADMISSION_RESERVE_MIB-$recorded}" ;;
        RESERVE_CPUS) recorded="$reserve_cpus"; value="${VA_ADMISSION_RESERVE_CPUS-$recorded}" ;;
        JOB_CPUS) recorded="$job_cpus"; value="${VA_ADMISSION_JOB_CPUS-$recorded}" ;;
      esac
      [[ "$value" == "$recorded" ]] || { echo "inherited admission $key disagrees with recorded budget" >&2; return 2; }
    done
  else
    mode=fresh
    job_mib="${VA_ADMISSION_JOB_MIB-2048}"
    reserve_mib="${VA_ADMISSION_RESERVE_MIB-4096}"
    reserve_cpus="${VA_ADMISSION_RESERVE_CPUS-1}"
    job_cpus="${VA_ADMISSION_JOB_CPUS-1}"
  fi
  for value in "$job_mib" "$reserve_mib" "$reserve_cpus" "$job_cpus"; do
    [[ "$value" =~ ^(0|[1-9][0-9]{0,6})$ ]] || { echo "invalid admission resource assumption: $value" >&2; return 2; }
  done
  (( job_mib > 0 && job_cpus > 0 )) || { echo "admission job memory and CPUs must be positive" >&2; return 2; }

  # Reject conflicting explicit JVM settings rather than silently overriding them.
  for key in JAVA_TOOL_OPTIONS JDK_JAVA_OPTIONS _JAVA_OPTIONS JAVA_OPTS SBT_OPTS; do
    options="${!key-}"
    options="${options//$'\n'/ }"
    read -r -a words <<< "$options"
    for opt in ${words[@]+"${words[@]}"}; do
      opt="${opt#\"}"; opt="${opt%\"}"; opt="${opt#\'}"; opt="${opt%\'}"
      if [[ "$opt" == -XX:ActiveProcessorCount=* ]]; then
        [[ "${opt#*=}" == "$job_cpus" ]] || { echo "$key conflicts with admission job CPU allowance" >&2; return 2; }
        [[ "$key" != JAVA_TOOL_OPTIONS ]] || have_java_cpu=1
      fi
    done
  done

  if [[ "$mode" == fresh ]]; then
    cpu="$(nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || getconf _NPROCESSORS_ONLN 2>/dev/null || true)"
    total="$(awk '/^MemTotal:/ {print $2; exit}' /proc/meminfo 2>/dev/null || true)"
    available="$(awk '/^MemAvailable:/ {print $2; found=1; exit} /^MemFree:/ {free=$2} END {if(!found) print free}' /proc/meminfo 2>/dev/null || true)"
    source=proc_available
    if [[ -r /proc/meminfo ]] && ! grep -q '^MemAvailable:' /proc/meminfo; then source=proc_free; fi
    if [[ -z "$total" ]]; then
      total="$(sysctl -n hw.memsize 2>/dev/null | awk '{printf "%.0f", $1/1024}')"
      pagesize="$(sysctl -n hw.pagesize 2>/dev/null || true)"
      # macOS keeps most RAM as inactive (reclaimable file cache) or purgeable.
      # Counting only free+speculative (~360 MiB on a typical 16 GB Mac) gives a
      # wildly pessimistic "available" figure and causes admission to refuse to
      # start even a single 2 GiB job.  Linux's MemAvailable already adds
      # reclaimable cache; we apply the same logic here by including inactive and
      # purgeable pages.  The source label records the method so run evidence is
      # unambiguous.  See: docs/VERIFICATION_AUDIT_REGISTER.md "macOS admission
      # available-memory model".
      pages="$(vm_stat 2>/dev/null | awk '/^Pages (free|speculative|inactive|purgeable):/ {gsub(/\./,"",$NF); n+=$NF} END {printf "%.0f",n}')"
      available=""
      if [[ "$pagesize" =~ ^[1-9][0-9]*$ && "$pages" =~ ^[1-9][0-9]*$ ]]; then available=$((pages * pagesize / 1024)); fi
      source=vm_stat_free_inactive_purgeable
    fi
    if [[ ! "$cpu" =~ ^[1-9][0-9]{0,5}$ || ! "$total" =~ ^[1-9][0-9]{0,12}$ || ! "$available" =~ ^[1-9][0-9]{0,12}$ ]]; then
      echo "cannot detect CPU and available memory for admission" >&2; return 2
    fi
    usable="$available"; usable_source=host_available; host="$(uname -n)"
    # Walk cgroup-v2 ancestors so both quota and memory headroom are capped.
    cpath="$(awk -F: '$1=="0" && $2=="" {print $3; exit}' /proc/self/cgroup 2>/dev/null || true)"
    if [[ "$cpath" == /* && "$cpath" != *".."* && -d "/sys/fs/cgroup$cpath" ]]; then
      dir="/sys/fs/cgroup$cpath"
      while :; do
        if [[ -r "$dir/cpu.max" ]]; then
          quota=""; period=""; read -r quota period < "$dir/cpu.max" || true
          if [[ "$quota" =~ ^[1-9][0-9]{0,12}$ && "$period" =~ ^[1-9][0-9]{0,12}$ ]]; then
            qcpus=$((quota / period))
            (( qcpus >= cpu )) || cpu=$qcpus
          fi
        fi
        if [[ -r "$dir/memory.max" ]]; then
          limit="$(cat "$dir/memory.max")"
          if [[ "$limit" =~ ^[1-9][0-9]{0,15}$ ]]; then
            used="$(cat "$dir/memory.current" 2>/dev/null || true)"
            [[ "$used" =~ ^(0|[1-9][0-9]{0,15})$ ]] || { echo "cannot read cgroup memory usage" >&2; return 2; }
            headroom=$(( (limit - used) / 1024 ))
            (( headroom >= 0 )) || headroom=0
            if (( headroom < usable )); then usable=$headroom; usable_source="cgroup:$dir"; fi
          fi
        fi
        [[ "$dir" != /sys/fs/cgroup ]] || break
        dir="${dir%/*}"
      done
    fi
    # cgroup v1 common mount layout, including the process's ancestors.
    if [[ -r /sys/fs/cgroup/memory/memory.limit_in_bytes ]]; then
      cpath="$(awk -F: '$2 ~ /(^|,)memory(,|$)/ {print $3; exit}' /proc/self/cgroup 2>/dev/null || true)"
      dir=/sys/fs/cgroup/memory
      if [[ "$cpath" == /* && "$cpath" != *".."* && -d "$dir$cpath" ]]; then dir="$dir$cpath"; fi
      while :; do
        if [[ -r "$dir/memory.limit_in_bytes" ]]; then
          limit="$(cat "$dir/memory.limit_in_bytes")"
          if [[ "$limit" =~ ^[1-9][0-9]{0,15}$ ]]; then
            used="$(cat "$dir/memory.usage_in_bytes" 2>/dev/null || true)"
            [[ "$used" =~ ^(0|[1-9][0-9]{0,15})$ ]] || { echo "cannot read cgroup memory usage" >&2; return 2; }
            headroom=$(( (limit - used) / 1024 )); (( headroom >= 0 )) || headroom=0
            if (( headroom < usable )); then usable=$headroom; usable_source="cgroup:$dir"; fi
          fi
        fi
        [[ "$dir" != /sys/fs/cgroup/memory ]] || break
        dir="${dir%/*}"
      done
    fi
    if [[ -r /sys/fs/cgroup/cpu/cpu.cfs_quota_us && -r /sys/fs/cgroup/cpu/cpu.cfs_period_us ]]; then
      cpath="$(awk -F: '$2 ~ /(^|,)cpu(,|$)/ {print $3; exit}' /proc/self/cgroup 2>/dev/null || true)"
      dir=/sys/fs/cgroup/cpu
      if [[ "$cpath" == /* && "$cpath" != *".."* && -d "$dir$cpath" ]]; then dir="$dir$cpath"; fi
      while :; do
        if [[ -r "$dir/cpu.cfs_quota_us" && -r "$dir/cpu.cfs_period_us" ]]; then
          quota="$(cat "$dir/cpu.cfs_quota_us")"; period="$(cat "$dir/cpu.cfs_period_us")"
          if [[ "$quota" =~ ^[1-9][0-9]{0,12}$ && "$period" =~ ^[1-9][0-9]{0,12}$ ]]; then
            qcpus=$((quota / period))
            (( qcpus >= cpu )) || cpu=$qcpus
          fi
        fi
        [[ "$dir" != /sys/fs/cgroup/cpu ]] || break
        dir="${dir%/*}"
      done
    fi
    detected=$(( (cpu - reserve_cpus) / job_cpus ))
    value=$(( (usable / 1024 - reserve_mib) / job_mib ))
    (( value >= detected )) || detected=$value
    (( detected <= 9999 )) || detected=9999
    (( detected >= 1 )) || { echo "available resources do not cover one admitted job plus reserve" >&2; return 2; }
    VA_ADMISSION_SLOTS="$detected"
  else
    for value in "$cpu" "$total" "$available" "$usable" "$detected"; do
      [[ "$value" =~ ^[1-9][0-9]{0,12}$ ]] || { echo "invalid inherited admission resource record" >&2; return 2; }
    done
    if (( available > total || usable > available || detected > (cpu - reserve_cpus) / job_cpus || detected > (usable / 1024 - reserve_mib) / job_mib || VA_ADMISSION_SLOTS > detected )); then
      echo "inherited slots exceed recorded budget" >&2; return 2
    fi
  fi
  if [[ "$mode" == fresh ]]; then
    if ! mkdir "$new_dir"; then echo "cannot create fresh admission directory: $new_dir" >&2; return 2; fi
    if ! mkdir "$new_dir/events" || ! printf '%s\n' "$VA_ADMISSION_SLOTS" > "$new_dir/slots"; then
      echo "cannot initialize admission directory" >&2; return 2
    fi
    resources="$new_dir/resources"
    if ! printf 'host=%s\ncpu_count=%s\ntotal_kib=%s\navailable_kib=%s\navailable_source=%s\nusable_kib=%s\nusable_source=%s\njob_mib=%s\nreserve_mib=%s\njob_cpus=%s\nreserve_cpus=%s\ndetected_slots=%s\n' \
      "$host" "$cpu" "$total" "$available" "$source" "$usable" "$usable_source" "$job_mib" "$reserve_mib" "$job_cpus" "$reserve_cpus" "$detected" > "$resources"; then
      echo "cannot write admission resource record" >&2; return 2
    fi
    VA_ADMISSION_DIR="$new_dir"
  fi
  VA_ADMISSION_DIR="$(cd "$VA_ADMISSION_DIR" && pwd -P)" || return 2
  VA_ADMISSION_JOB_MIB="$job_mib"; VA_ADMISSION_RESERVE_MIB="$reserve_mib"
  VA_ADMISSION_JOB_CPUS="$job_cpus"; VA_ADMISSION_RESERVE_CPUS="$reserve_cpus"
  VA_ADMISSION_CPU_COUNT="$cpu"; VA_ADMISSION_TOTAL_KIB="$total"; VA_ADMISSION_AVAILABLE_KIB="$available"
  VA_ADMISSION_AVAILABLE_SOURCE="$source"; VA_ADMISSION_USABLE_KIB="$usable"; VA_ADMISSION_USABLE_SOURCE="$usable_source"; VA_ADMISSION_DETECTED_SLOTS="$detected"
  if (( ! have_java_cpu )); then JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-XX:ActiveProcessorCount=$job_cpus"; fi
  export VA_ADMISSION_DIR VA_ADMISSION_SLOTS VA_ADMISSION_JOB_MIB VA_ADMISSION_RESERVE_MIB VA_ADMISSION_JOB_CPUS VA_ADMISSION_RESERVE_CPUS
  export VA_ADMISSION_CPU_COUNT VA_ADMISSION_TOTAL_KIB VA_ADMISSION_AVAILABLE_KIB VA_ADMISSION_AVAILABLE_SOURCE VA_ADMISSION_USABLE_KIB VA_ADMISSION_USABLE_SOURCE VA_ADMISSION_DETECTED_SLOTS JAVA_TOOL_OPTIONS
}
