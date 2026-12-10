# AIM v3 fixture evidence (2026-12-10)

## v2 regression baseline (gate §7.1)

`v2_baseline_manifest.csv` is the `manifest.csv` of the named v2 fixture, taken before any v3 edit
(git HEAD `8b8a6db`, clean tree apart from this directory).

- **Fixture:** `data/synthetic/phase2_generation_v1/fixture.csv` plus the line
  `variability,component-variability-v2` (the same construction as `CombinedCorpusSpec`
  "bounded variable recipes"). 4 components, FY2031–FY2032, chunk 16, no calibration, no reassigned input.
- **Command:** `PhaseTwoCorpus --config <cfg> --base data/synthetic/connected_reporting_v1
  --histories data/synthetic/reclass_history_v1 --out <dir> --chunk 16`
- **Excluded rows** (not generator output, so not part of the byte-for-byte claim):
  - `generation/sort_metrics.csv` holds elapsed times and differs between two identical runs (measured: two runs differ only in this file).
  - `preparation/*` are copies of Scala sources and docs; they change whenever a source file is edited.
  - `config.csv` is the input copy.
- **Determinism (gate §7.2) on v2:** two runs gave identical hashes for every remaining row.
- Baseline test run before editing: `sbt test` = 389 succeeded, 0 failed, 10 canceled
  (live-data and Windows gates that skip on this machine).

`V2RegressionSpec` compares a fresh v2 generation with this file.
