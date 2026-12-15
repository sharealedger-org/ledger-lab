# Event-record output in the posting-side `5v` pass: scope for a blind development session

**2026-12-15 03:58 AZT (clock read) · Bob, monitoring session · SCOPE ONLY. No Scala was written for this page.**
**Blindness (AGENTS.md).** The author edited a receipt inside `data/test_evidence/view_e_launch_20261215/synthetic_40000/`, which the handoff of 2026-12-15 03:40 says makes a session a generation session. This page therefore stays at the level of the open design pages (`MILM_ENCODING_DATA_DESIGN.md`, `AIM_VIEW_CONTRACT.md`, `VIEW_E_LAUNCH_PLAN.md`) and holds no generator or planted-mechanism detail. **The builder must be a session that has not opened `docs/restricted/`, any `synthetic_40000/` file, the closed configs or any truth sidecar.**

## 1. Why

`MILM_ENCODING_DATA_DESIGN.md` §5 open point 1 and `MILM_ENCODING_PLAN.md` item 1 option B: View E is a per-vendor-year summary, not the event sequence. Event-level records need the SJE detail stream. The owner (2026-12-14 §8 item 2) decided in principle that event files come out of the posting CKB, not a later pass. Owner, 2026-12-15 about 03:55 AZT: do not restart the live Virginia run, but if it finishes while the owner is away, run the next run with the event output "so all of MILM steps can be completed". Python on committed outputs is approved for Encoding (handoff 2026-12-15 03:53).

## 2. What to build (proposal, for the builder to confirm against the view contract)

- **Producer:** the existing posting-side `5v` pass (`CKBViews`, `views_pass` in `run_full_corpus.sh`). It already reads every merged SJE row once and sees each `COMMITMENT` debit event with its vendor, commitment id, agency, NIGP class, raw fiscal year, date and amount.
- **New pass:** none. Same read, same order guard, same input file list.
- **Rows:** one per `COMMITMENT` debit event, the View B/E event definition. Rows whose raw fiscal year maps to no Virginia fiscal year are excluded and counted, as View E does.
- **Columns (task-agnostic, existing SJE fields only, raw amounts):** `vendor_id`, `vendor_surrogate_key`, Virginia `fiscal_year`, fiscal month 1 to 12 (July = 1, with the existing fallback count), transaction date, `commitment_id`, `agency`, `nigp_class_3digit`, `amount`. No truth field, no population label, no bucketing, no ranking, no arrival delay (view contract §2 and §5).
- **Order and commit:** written in engine-key order as the vendor key group closes, so the file is vendor-ordered and, within a vendor, in engine-key order. Written next to the views and committed with them. The pass-plan entry must say this before launch.
- **Controls (declared before coding):** (1) sum of `amount` equals View B `total_amount` sum plus the excluded total; (2) row count equals View E `event_count` sum plus the excluded count; (3) per (vendor, fiscal year) group, count and amount equal the matching View E row; (4) a must-fail test where one cent is altered.
- **Unchanged:** the five existing views stay byte-identical on the 2,000-component fixture and on the live-run outputs of build `9fc1386` (compare to `fixture_view_e.sha256`).

## 3. Size, measured and extrapolated

| Item | Value | Basis |
|---|---|---|
| Synthetic 40,000-component run | 884,159 events, 7,392,812 SJE rows (12.0%) | `VIEWS/view_vendor_year_events.csv` `event_count` sum, and `5v` RESULT line, build 9fc1386 |
| Virginia, about 224M SJE records | roughly 27M event rows (**hypothesis**: same ratio) | extrapolation only; replace with the live run's `5v` RESULT `records_read` and View E `event_count` sum when it finishes |
| Bytes per row | not measured; estimate 80 to 120 B | |

AIM view contract §5 calls a view "approaching tens of millions of rows" out of scope for a learner view. The event file is a separate output for text-record rendering; the Python learner samples from it. **This needs the contract amended in the builder's change, and the owner has approved event files in principle (data design §8.2) but not this row count.** Record that gap, do not hide it.

## 4. Sequence

1. Virginia run (build 9fc1386) finishes. Post-run: controls, pass-plan comparison, receipt, commit.
2. Builder session (blind) implements, adds tests and a must-fail case, runs the bounded 2,000-component fixture through the real `views_pass` branch, commits and freezes a new build.
3. Launch session (not the builder) verifies manifests, records the pass-plan entry and launches synthetic then Virginia with the new build. Virginia and synthetic run as separate invocations; they compete for 4 CPUs and the disk, so run them one after the other.
4. Outputs and receipts committed. Encoding design session (blind) follows.

## 5. Not decided here

Whether to rerun Virginia fully or only the cross-year `5v` pass over committed `SortedJE*` (which is a physical pass and needs approval, view contract §3 rerun policy). Retention of `FY*.generations` from the 9fc1386 run decides whether the second is possible. Check before deleting anything.

---

## 6. Development report

**2026-12-15 05:01:05 AZT (UTC−07:00) · Bob (blind development session)**

- **Session type:** DEVELOPMENT (blind).
- **Files read:**
  - `docs/EVENT_RECORD_OUTPUT_SCOPE_20261215.md`
  - `docs/AIM_VIEW_CONTRACT.md`
  - `docs/VIEW_E_LAUNCH_PLAN.md`
  - `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/CKBViews.scala`
  - `02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/ledger/CKBViewsSpec.scala`
  - `scripts/run_full_corpus.sh` (read-only inspect)
  - `scripts/run_pipeline.sh` (read-only inspect)
  - `scripts/write_canonical_evidence.sh` (read-only inspect)
- **Files changed:**
  - `02-foundation/va_pipeline/src/main/scala/org/universalledger/foundation/va/ledger/CKBViews.scala`
  - `02-foundation/va_pipeline/src/test/scala/org/universalledger/foundation/va/ledger/CKBViewsSpec.scala`
  - `docs/AIM_VIEW_CONTRACT.md`
  - `docs/EVENT_RECORD_OUTPUT_SCOPE_20261215.md` (this report)
- **What was NOT verified:** No compilation or testing was run (per hard rule protecting the live 4-CPU Virginia corpus run; neither `sbt`, `java`, `scala`, nor test scripts were executed).
- **Leaks or risks found:**
  - **No leaks found:** None of the closed files, generator files, truth sidecars, or restricted docs were opened.
  - **Memory buffering bound:** Event records are buffered in memory per open vendor key group (`groupEventRecords`) and flushed when the vendor group closes. For a vendor with 50,000 events across 10 years, heap usage is ~4 MB for that single vendor group and is freed immediately upon `closeGroup()`. Across the 224M SJE Virginia corpus, this remains strictly bounded by O(max events per single vendor).
  - **Downstream scripts observation:** `scripts/run_pipeline.sh` and `scripts/write_canonical_evidence.sh` compute legacy `records_written` / `output_rows` sums over the five view files (A–E). The new metric `view_event_records=<n>` was appended at the end of the `5v` RESULT line so existing key-value and regex parsers remain intact.

## Parallelism warning (Bob, 2026-12-15 08:08 AZT)

The event-record output rides the cross-year `5v` pass, which in build 9fc1386 is a **single JVM** (partitioned reporting, S7/S8, is not built; `--reportWorkers` was deleted 2026-12-04). The live Virginia `5v` had run about 109 minutes at 08:08 with 3 of 4 cores idle. An event-record writer adds to that critical path. **Do not launch the next run until the owner approves one more single-worker run (AGENTS.md "Preserve Parallelism") or the per-partition extract exists.** The size caveat in §3 is unchanged.
