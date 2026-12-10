# Retained receipts from synthetic and bounded run directories (2026-12-10)

**Written:** 2026-12-10 03:54 AZT (UTC−07:00). **Author:** Bob (agent session), at owner direction.
Small control files copied from `session-run.tmp/<run>/` before the owner clears disk. `session-run.tmp` is git-ignored
(`.gitignore:21`), so these copies are the only tracked record of what those runs wrote. Each file keeps its original path
below this directory. These are copies; this README does not re-verify any run.

## What was kept

Files under 300 KB with these names, up to four directories deep: `RUN_SUMMARY.md`, `corpus_totals.csv`,
`corpus_wallclock.csv`, `*.sha256`, `MANIFEST*.csv`, `STATUS`, `RUN_STATUS`, `config.csv`, `generation-config.csv`,
`annual-calibration.csv`, `launch-config.txt`, `launched-commit.txt`, `launch-commit.txt`, `AIM*.log`, `run2_views.log`,
`storage-*.txt`, `cost_surface*.csv`, `process_metrics*.csv`. 72 files, 576 KB.

## Source directories and their size at copy time (`du -sk`, KiB)

| Source directory | Size (KiB) | What it was |
|---|---|---|
| `paper1-monthly-40000-20261205` | 161,923,036 | 40,000-component monthly rehearsal (audit register 2026-12-06) |
| `full-synthetic-expanded-20261205` | 36,689,880 | 10,000-component v2 synthetic run, AIM1/3/4 logs |
| `ccp-aim-bounded-inputs-20261206` | 36,780,108 | bounded CCP/AIM inputs, held-back, month-end and supplemental snapshots |
| `phase2_measured_v2_20261130` | 18,157,080 | Phase 2 measured run v2 |
| `qilm_monthly_engineering_20261130` | 8,892,896 | QILM monthly engineering run |
| `phase2_measured_20261130` | 4,163,212 | Phase 2 measured run |

## What was NOT kept

Corpus data (generated sources, merged SJEs, ledgers, views, reporting output), per-year logs, rejects, sort spill and the
built classes. Anything that needs the data itself must be regenerated or taken from the Gold archive
(`~/Library/CloudStorage/OneDrive-Personal/LedgerLabOutputs-Gold`, 5.2 GB). Views for the 10,000-component v2 run
(`corpus/VIEWS/*`, 32 MB survival view) were **not** copied. If the v2 AIM3 churn finding needs re-checking, regenerate or keep that
directory.

## Not covered by this copy

`~/workspace/va_fresh_root/output_full` (136 GB) and `~/workspace/va_control_root` (26 GB) were not copied. Their contents
were not inspected for this README.
