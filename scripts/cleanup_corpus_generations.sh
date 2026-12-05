#!/usr/bin/env bash
# Post-AIM cleanup of superseded financial and view generations.
set -euo pipefail

root=""; aim_complete=""; archive=""; apply=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --corpus-root) root="${2:?Missing corpus root}"; shift 2 ;;
    --aim-complete) aim_complete="${2:?Missing AIM completion receipt}"; shift 2 ;;
    --evidence-out) archive="${2:?Missing evidence output directory}"; shift 2 ;;
    --apply) apply=1; shift ;;
    *) echo "Usage: $0 --corpus-root DIR --aim-complete FILE [--apply --evidence-out NEW_DIR]" >&2; exit 2 ;;
  esac
done
[[ -n "$root" && -d "$root" && -f "$aim_complete" && -s "$aim_complete" ]] ||
  { echo "A corpus output root and a completed AIM receipt are required." >&2; exit 2; }
root="$(cd "$root" && pwd -P)"
[[ "$root" != / ]]
if (( apply )); then
  [[ -n "$archive" && ! -e "$archive" && ! -L "$archive" ]] ||
    { echo "A new evidence output directory is required for cleanup." >&2; exit 2; }
fi

candidates=()
for tree in "$root"/FY[0-9][0-9].generations "$root"/VIEWS.generations; do
  [[ -d "$tree" && ! -L "$tree" ]] || continue
  published="${tree%.generations}"
  [[ -L "$published" && -d "$published" ]] || continue
  current="$(cd "$published" && pwd -P)"
  [[ "$current" == "$tree/"* ]] || { echo "Published output points outside its generation directory: $published" >&2; exit 1; }
  newest=0
  while IFS= read -r candidate; do
    [[ "$candidate" =~ /run_[0-9]{8}_[0-9]{6}_[0-9]+$ && -s "$candidate/metrics/run_manifest.csv" ]] || continue
    newest=$((newest + 1))
    if (( newest > 2 )) && [[ "$candidate" != "$current" ]]; then
      candidates+=("$candidate")
    fi
  done < <(find "$tree" -mindepth 1 -maxdepth 1 -type d -name 'run_*' | LC_ALL=C sort -r)
done

for candidate in "${candidates[@]+"${candidates[@]}"}"; do
  printf 'superseded_generation\t%s\n' "$candidate"
done
(( apply )) || exit 0

mkdir -p "$archive"
archive="$(cd "$archive" && pwd -P)"
trap 'rc=$?; if (( rc != 0 )); then printf "FAILED rc=%s\n" "$rc" > "$archive/FAILED"; fi' EXIT
cp "$aim_complete" "$archive/aim_completion_receipt"
printf 'corpus_root\t%s\naim_receipt\t%s\n' "$root" "$aim_complete" > "$archive/cleanup_inputs.tsv"
for candidate in "${candidates[@]+"${candidates[@]}"}"; do
  published="${candidate%/*}"
  published="${published%.generations}"
  current="$(cd "$published" && pwd -P)"
  [[ "$candidate" != "$current" && $(cd "$candidate" && pwd -P) == "$candidate" ]]
  [[ "$archive" != "$candidate" && "$archive" != "$candidate/"* ]]
  saved="$archive/${candidate#"$root/"}"
  mkdir -p "$saved"
  for item in metrics interpretation pipeline_results.log cost_surface.csv; do
    [[ ! -e "$candidate/$item" ]] || cp -R "$candidate/$item" "$saved/"
  done
  cmp "$candidate/metrics/run_manifest.csv" "$saved/metrics/run_manifest.csv"
  printf 'archived\t%s\t%s\n' "$candidate" "$saved" >> "$archive/cleanup_actions.tsv"
done
for candidate in "${candidates[@]+"${candidates[@]}"}"; do
  published="${candidate%/*}"
  current="$(cd "${published%.generations}" && pwd -P)"
  [[ "$candidate" != "$current" && $(cd "$candidate" && pwd -P) == "$candidate" ]]
  rm -rf -- "$candidate"
  printf 'removed\t%s\n' "$candidate" >> "$archive/cleanup_actions.tsv"
done
printf 'post_aim_cleanup_complete\n' > "$archive/CLEANUP_COMPLETE"
