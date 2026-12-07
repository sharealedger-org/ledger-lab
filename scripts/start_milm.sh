#!/usr/bin/env bash
set -euo pipefail

repo=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
archive="$repo/data/test_evidence/ccp_20261206"
port=${1:-8765}
export LC_ALL=C
if [[ ! "$port" =~ ^[0-9]{1,5}$ ]] || (( 10#$port > 65535 )); then
  printf 'Usage: %s [port]\n' "$0" >&2
  exit 2
fi

work=$(mktemp -d "${TMPDIR:-/tmp}/ledger-lab-milm.XXXXXX")
trap 'rm -rf -- "$work"' EXIT
(cd "$archive" && shasum -a 256 -c milm-fixture.tar.gz.sha256)
tar -xzf "$archive/milm-fixture.tar.gz" -C "$work"
(cd "$work/milm-fixture" && shasum -a 256 -c SHA256SUMS > /dev/null)

cd "$repo/02-foundation/va_pipeline"
if ! sbt -batch compile "export Runtime / fullClasspath" > "$work/build.log" 2>&1; then
  cat "$work/build.log" >&2
  exit 1
fi
classpath=$(tail -n 1 "$work/build.log")
java -Xmx512m -cp "$classpath" org.universalledger.foundation.va.corpus.MilmLocal \
  "$work/milm-fixture" "$repo/99-interpretation/milm" "$port"
