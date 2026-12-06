#!/usr/bin/env bash
# Select concrete request operands after the candidate code and source freeze.
# Usage: select_ccp_held_back_requests.sh INPUTS NEW_OUTPUT_DIR [SEED]
set -euo pipefail
inputs=${1:?admitted source root}
out=${2:?new output directory}
seed=${3:-$(od -An -N4 -tu4 /dev/urandom | tr -d '[:space:]')}
[[ "$seed" =~ ^[0-9]{1,10}$ && -s "$inputs/EmployeePaymentParty.csv" && -s "$inputs/RemitterDimension.csv" ]]
mkdir "$out"
printf '%s\n' "$seed" > "$out/seed.txt"
shasum -a 256 "$inputs/manifest.csv" > "$out/snapshot.sha256"
git rev-parse HEAD > "$out/checkout.txt"
pick_party() {
  awk -F, -v seed="$seed" -v relation="$1" '
    NR>1 && (relation=="employee" || $4=="shared_fictional_supplier") { parties[++n]=$1 }
    END {if(!n) exit 1; print parties[seed % n + 1]}
  ' "$2"
}
employee=$(pick_party employee "$inputs/EmployeePaymentParty.csv")
corporate=$(pick_party corporate "$inputs/RemitterDimension.csv")
mkdir "$out/payroll_party" "$out/corporate_remitter" "$out/po_units"
case $((seed % 2)) in
  0) payroll=PAYROLL_PAYMENT; tax=TAX_ASSESSMENT ;;
  1) payroll=PAYROLL_ACCRUAL; tax=TAX_SETTLEMENT ;;
esac
printf 'signed_amount\n' > "$out/payroll_party/measure.txt"
printf 'column,value\nipid,%s\nevent,%s\ndirection,D\nsource_currency,USD\n' "$employee" "$payroll" > "$out/payroll_party/filters.csv"
printf 'signed_amount\n' > "$out/corporate_remitter/measure.txt"
printf 'column,value\nipid,%s\nevent,%s\ndirection,D\nsource_currency,USD\n' "$corporate" "$tax" > "$out/corporate_remitter/filters.csv"
printf 'quantity\n' > "$out/po_units/measure.txt"
printf 'column,value\nipid,%s\nevent,COMMITMENT\ndirection,D\nunit_of_measure,EA\n' "$corporate" > "$out/po_units/filters.csv"
