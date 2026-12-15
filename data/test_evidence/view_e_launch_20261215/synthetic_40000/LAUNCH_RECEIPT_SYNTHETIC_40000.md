# Launch receipt: synthetic supplement, 40,000 components (v3 generator profile), with View E

2026-12-15 03:21:16 AZT (clock read). Author: Bob. Session type: GENERATION + INVESTIGATION (generator page docs/restricted/GENERATOR_V3_ENCODING_20261214.md was read; one truth-adjacent file, inputs/generation/context_controls.csv, was opened by accident for its header and 2 rows). This session must not build labels, cases, scorers or learners.
Authorization, stated plainly: on 2026-12-15 the owner asked to see the launch receipt before the full run, then chose option B (generation session) and, before going to bed, said "Run as much as you can". Bob read that as lifting the show-first gate for this run. **The owner had not seen this synthetic receipt before launch.** The owner did say 40,000 components looked right ("we have disk for that"), but 40,000 is Bob's proposal, and no bounded step-up at 40,000 was run first. The launch started at 2026-12-15 03:21:54 AZT. The owner can stop it by killing the process group of run_full_corpus.sh and deleting session-run.tmp/viewE_synth40k_out.

| Item | Value |
|---|---|
| Build | commit 9fc13869202819902897dcb5766c06b14b163499, frozen at builds/9fc1386, jar sha256 218badce6e6ef13dc3bc86a9bdfb9aea182c467188f2188ef4b5472b83f59dd2 |
| Config | data/synthetic/phase2_generation_v1/encoding_v3_40000.csv (commit ce9207d), a CLOSED generation config. Development sessions must not open it. Differs from the 2,000-component fixture config only in seed and component count |
| Generation | scripts/run_phase2_corpus.sh --generate-only, exit 0, about 3 min. RESULT: components=40000 years=10 financial_sources=3,696,406 |
| manifest.csv / synthetic_assignments.csv | de9f0a01e7a03535a04017cfc0e95e5fe6e9579c7bc5c409090cebcf04f22f07  manifest.csv b69d6588f68c32a604df16a824af4add8cf6519ce2f21435bd5dd97d1fed4b53  synthetic_assignments.csv  |
| Source checks | early 59/59 PASS, later 59/59 PASS; PhaseTwoCheck verify-inputs PASS files=635 |
| Identity map | data/test_evidence/phase1_identity_upgrade_20261116/identity_map.csv, f0d41968364e9009..., byte-identical to the map used for the fixture |
| Inputs root | /Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/encoding_v3_40000_20261215/inputs (12 GB) |
| Scale vs fixture | 20x the 2,000-component fixture (364,856 SJE rows) so about 7.3M SJE rows. This is far below the Virginia journal count |
| Disk | 433 GiB free before launch. Fixture output 435 MB so expected about 9 GB. Not measured at this scale |
| Pass plan | unchanged from VIEW_E_LAUNCH_PLAN.md section 2. View E rides the existing 5v pass. Bounded fixture run on this build: LAUNCH_RECEIPT_DRAFT.md section 3 |
| Not covered | 40,000-component scale has not run through the engine before this launch. 2,000 was the bounded fixture. |

Command (frozen scripts):
  bash scripts/run_full_corpus.sh --root /Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/encoding_v3_40000_20261215/inputs --logs /Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/viewE_synth40k_logs --outRoot /Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/viewE_synth40k_out --years 31,32,33,34,35,36,37,38,39,40 --lanes 4 --ttlType B --ilLayout expanded --identityMap <map> --generatedInputReceipt /Users/ktwitchell001/workspace/sharealedger/ledger-lab/session-run.tmp/encoding_v3_40000_20261215/generated_input_sha256.txt --evidenceOut /Users/ktwitchell001/workspace/sharealedger/ledger-lab/data/test_evidence/view_e_launch_20261215/synthetic_40000/run --noDashboard

## Observed result (monitoring session, clock read 2026-12-15 03:42 AZT, Bob; direct observation)

**Session type: monitoring only.** This session did not open `docs/restricted/`, the closed config, `structure_manifest.csv` or any truth sidecar. It read the run's logs, controls and cost-surface files only.

| Item | Observed |
|---|---|
| Driver exit | `synth_rc=0`; `corpus_end` 03:41:16; no `*.fail` marker; `corpus_end_FAILED` absent |
| Wall clock | 03:21:50 to 03:41:16 = 19 min 26 s for 10 years, 4 lanes. One replicate on a 4-CPU laptop that also ran other work |
| Prep | all years done 03:37:04 (15 min 14 s); per-year prep compute 143 to 200 s |
| Chain (posting) | per-year compute 48 to 141 s |
| `5v` (Views A to E) | 03:37:11 to 03:39:37 (146 s wall, `elapsed_s=135`, CCP3 compute 138 s); overlapped posting of FY38 to FY40. RESOURCE: peak RSS 241 MB, CPU 84.0 s, JVM heap 260 MB |
| `5v` RESULT | `records_read=7,392,812`, `files_read=10`, `rows_skipped_short=0`, `view_events=111,377`, `events_excluded_unknown_fy=0`, `events_month_fallback=0`, `events_total=1,200,000,000.00`, `buffer_overflow=false`, `partial_aggregate_rows=0` |
| Controls | 30 of 30 `reconciliation_results` rows PASS (`sje_balance` 20 rows: prep and chain run for each of 10 years; `ledger_balance` 10 rows). `PhaseTwoCheck --mode inline-financial`: `source_pairs_balanced_lineage_date_rule` 3,696,406 = 3,696,406 PASS; `sje_rows` 7,392,812 = 7,392,812 PASS. No FAIL string in any of the three financial_checks CSVs. Quarantine rows 0 for FY31 to FY40 |
| Pass plan versus observed | `records_read` equals the `sje_rows` control, so `5v` read each SJE row once. `files_read=10` is one merged file per year with the `.sha256` defect fixed. No extra sort, spill file or detail reread was observed in the logs read. Not checked: a byte-level read count from the OS |
| View E size | `view_file_bytes` 70,382,398 for all views together (`views_cost_surface.csv`) |
| Disk | output root 8.6 GB (`du`). The receipt's "about 9 GB" holds. Inputs are a separate 12 GB. 425 GiB free after the run |
| Evidence | `run/` beside this file (untracked; `archive_corpus_run_evidence.sh` has no `git` call) |

This does not upgrade synthetic results to findings about real vendors, agencies or institutions. The scale (about 7.4 M SJE rows) is about 3.7% of the 200+ million Virginia journals cited in the launch draft (approximate).
