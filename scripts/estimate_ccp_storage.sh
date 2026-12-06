#!/usr/bin/env bash
# Estimate the retained footprint from a completed expanded-domain fixture.
# Usage: estimate_ccp_storage.sh FIXTURE_RUN FIXTURE_COMPONENTS PILOT_COMPONENTS PILOT_SCHEDULE REPEATS VOLUME_PATH
set -euo pipefail
fixture=${1:?completed fixture run}
fixture_components=${2:?fixture component count}
pilot_components=${3:?pilot component count}
schedule=${4:?pilot cutoff schedule}
repeats=${5:?number of pilot replicates}
volume=${6:?path on output volume}
for n in "$fixture_components" "$pilot_components" "$repeats"; do [[ "$n" =~ ^[1-9][0-9]*$ ]]; done
[[ "$(cat "$fixture/STATUS")" == builds_and_requests_complete && -d "$fixture/replicate-1" ]]
fixture_work=$(du -sk "$fixture/replicate-1" | awk '{print $1}')
fixture_shared=$(du -sk "$fixture/prepared" | awk '{print $1}')
fixture_months=$(awk -F, 'NR>1{m+=$1} END{print m+0}' "$fixture/cutoffs.csv")
fixture_last=$(awk -F, 'END{print $1+0}' "$fixture/cutoffs.csv")
pilot_months=$(awk -F, 'NR>1{m+=$1} END{print m+0}' "$schedule")
pilot_last=$(awk -F, 'END{print $1+0}' "$schedule")
available=$(df -Pk "$volume" | awk 'NR==2{print $4}')
awk -v work="$fixture_work" -v shared="$fixture_shared" -v f="$fixture_components" -v p="$pilot_components" \
  -v fixture_months="$fixture_months" -v fixture_last="$fixture_last" -v pilot_months="$pilot_months" \
  -v pilot_last="$pilot_last" -v repeats="$repeats" -v available="$available" '
BEGIN {
  if (fixture_months<=0 || fixture_last<=0 || pilot_months<=0 || pilot_last<=0 || available<=0) exit 1
  estimated = int((shared * pilot_last/fixture_last + work * pilot_months/fixture_months * repeats) * p/f + 1)
  budget = estimated * 2
  reserve = 41943040
  print "metric,kib"
  printf "fixture_shared,%.0f\nfixture_replicate,%.0f\n",shared,work
  printf "projected_retained,%.0f\nprojected_with_2x_margin,%.0f\n",estimated,budget
  printf "disk_free,%.0f\ndisk_reserve,%.0f\ndisk_above_reserve,%.0f\n",available,reserve,available-reserve
  if (available < budget + reserve) exit 2
}'
