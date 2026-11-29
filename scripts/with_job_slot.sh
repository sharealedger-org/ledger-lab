#!/usr/bin/env bash
# Shared, cooperative job admission. The owner creates DIR/{slots,events}.
set -u

if [[ $# -lt 2 || -z "$1" ]]; then
  echo "usage: with_job_slot.sh LABEL COMMAND [ARG...]" >&2
  exit 2
fi
label="$1"; shift
if [[ -z "${VA_ADMISSION_DIR+x}" && -z "${VA_ADMISSION_SLOTS+x}" ]]; then
  exec "$@"
fi
if [[ -z "${VA_ADMISSION_DIR:-}" || ! "${VA_ADMISSION_SLOTS:-}" =~ ^[1-9][0-9]{0,3}$ ]]; then
  echo "admission requires VA_ADMISSION_DIR and a positive VA_ADMISSION_SLOTS (1..9999)" >&2
  exit 2
fi
dir="$VA_ADMISSION_DIR"
if [[ ! -d "$dir/events" || ! -f "$dir/slots" ]] ||
   [[ "$(cat "$dir/slots")" != "$VA_ADMISSION_SLOTS" ]]; then
  echo "admission directory is not initialized with the requested slot count" >&2
  exit 2
fi
if [[ -n "${VA_ADMISSION_FAILURE_DIR:-}" && ! -d "$VA_ADMISSION_FAILURE_DIR" ]]; then
  echo "admission failure directory does not exist" >&2
  exit 2
fi
failed() {
  [[ -n "${VA_ADMISSION_FAILURE_DIR:-}" ]] && compgen -G "$VA_ADMISSION_FAILURE_DIR/*.fail" >/dev/null
}
slot=""
cleanup() {
  if [[ -n "$slot" ]]; then
    rm -f "$slot/owner"
    rmdir "$slot" || { echo "ERROR: could not release admission lease $slot" >&2; exit 2; }
    slot=""
  fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP
while [[ -z "$slot" ]]; do
  if failed; then echo "admission cancelled after failure: $label" >&2; exit 125; fi
  for ((i=1; i<=VA_ADMISSION_SLOTS; i++)); do
    candidate="$dir/slot_$i"
    if mkdir "$candidate" 2>/dev/null; then
      slot="$candidate"; break
    elif [[ ! -d "$dir" || ! -w "$dir" ]]; then
      echo "cannot create admission lease in $dir" >&2; exit 2
    fi
  done
  if [[ -z "$slot" ]]; then
    for ((i=1; i<=VA_ADMISSION_SLOTS; i++)); do
      candidate="$dir/slot_$i"
      owner=""
      [[ ! -r "$candidate/owner" ]] || IFS= read -r owner < "$candidate/owner" || true
      pid="${owner#pid=}"
      if [[ "$owner" == pid=* && "$pid" =~ ^[1-9][0-9]*$ ]] && ! kill -0 "$pid" 2>/dev/null; then
        current=""
        [[ ! -r "$candidate/owner" ]] || IFS= read -r current < "$candidate/owner" || true
        if [[ "$current" == "$owner" ]]; then
          echo "stale admission lease $candidate; refusing automatic recovery" >&2; exit 2
        fi
      fi
    done
  fi
  [[ -n "$slot" ]] || sleep 0.2
done
if failed; then echo "admission cancelled after failure: $label" >&2; exit 125; fi
printf 'pid=%s\nlabel=%s\nstarted_epoch=%s\n' "$$" "$label" "$(date +%s)" > "$slot/owner" || exit 2
receipt="$dir/events/job_$$"
printf 'pid=%s\nlabel=%s\nslot=%s\nstarted_epoch=%s\n' "$$" "$label" "$i" "$(date +%s)" > "$receipt.start" || exit 2

# On a signal, wait for the already admitted command to finish before releasing
# its lease. This avoids orphaning its descendants or admitting replacement work.
signal_rc=0
trap 'signal_rc=130' INT
trap 'signal_rc=143' TERM
trap 'signal_rc=129' HUP
"$@" &
child=$!
rc=0
wait "$child" || rc=$?
if (( signal_rc != 0 )); then
  wait "$child" 2>/dev/null || true
  rc=$signal_rc
fi
if ! printf 'pid=%s\nlabel=%s\nslot=%s\nended_epoch=%s\nrc=%s\n' "$$" "$label" "$i" "$(date +%s)" "$rc" > "$receipt.end"; then
  echo "cannot write admission receipt: $receipt.end" >&2
  (( rc != 0 )) || rc=2
fi
if (( rc != 0 )) && [[ -n "${VA_ADMISSION_FAILURE_DIR:-}" ]]; then
  : > "$VA_ADMISSION_FAILURE_DIR/admission_$$.fail" || rc=2
fi
exit "$rc"
