#!/usr/bin/env bash
# Project a committed IPID reporting plan onto a contiguous fiscal-year prefix.
# Reads plan metadata only. The resulting TSV is an input to run_reporting.sh.
set -euo pipefail
plan=${1:?reporting_plan.tsv}
first=${2:?first four-digit fiscal year}
last=${3:?last four-digit fiscal year}
[[ "$first" =~ ^20[0-9]{2}$ && "$last" =~ ^20[0-9]{2}$ && "$first" -le "$last" ]]
awk -F '\t' -v first="$first" -v last="$last" '
  BEGIN {OFS=FS}
  NF!=6 || $1!=NR-1 || $1!~/^[0-9]+$/ {bad=1; exit 1}
  {
    n=split($2, paths, ",")
    for (i=1; i<=n; i++) {
      if (paths[i] !~ /\/FY[0-9][0-9]$/) {bad=1; exit 1}
      year=2000+substr(paths[i], length(paths[i])-1)
      if (i>1 && year<=previous) {bad=1; exit 1}
      previous=year
      if (year<first || year>last) continue
      if (year!=first+selected) {bad=1; exit 1}
      prefix=prefix (selected ? "," : "") paths[i]
      selected++
    }
    if (selected!=last-first+1) {bad=1; exit 1}
    rows[NR]=$1 OFS prefix OFS $3 OFS $4 OFS $5 OFS $6
    selected=0; prefix=""
  }
  END {
    if (bad || !NR) exit 1
    for (i=1; i<=NR; i++) print rows[i]
  }
' "$plan"
