# View E (`view_vendor_year_events.csv`): development record and launch plan

**2026-12-15 00:36 AZT (clock read) · Bob (agent session) · Session type: DEVELOPMENT.**
**Nothing in this page authorizes a run, a launch, a rerun of `5v` over committed output, or a new physical pass.**

**Blindness (AIM Blindness Rule).** I read `RESEARCH_ORIENTATION.md`, `STATUS.md`, the top of `SESSION_HANDOFF.md`, `docs/MILM_ENCODING_DATA_DESIGN.md`, `docs/MILM_ENCODING_PLAN.md`, `docs/AIM_VIEW_CONTRACT.md`, `CKBViews.scala`, `CKBViewsSpec.scala` and the launch scripts. I opened no closed file, no generator source or config, no truth sidecar and no fixture data. One `grep` for "View E" printed a single line from `docs/restricted/GENERATOR_V3_ENCODING_20261214.md` (line 77, "Event-level files (View E) are not produced…"). It carried no mechanism, effect size, pair rule, wording group or exit class, but I record it here. All test rows are my own hand-built fixtures. This session may continue as a development session.

## 1. What was built

View E is written by the existing posting-side `5v` pass (`CKBViews.apply`, legacy-profile body). It is accumulated in the same ordered k-way merge loop as View B, from the same `COMMITMENT` debit rows. It adds no sort, no spill file, no second read and no new process.

| Item | Value |
|---|---|
| File | `view_vendor_year_events.csv`, written to the `5v` output directory (`$OUT_ROOT/VIEWS` in a corpus run) |
| Row | one (vendor, **Virginia fiscal year**) pair. Not the raw column-22 value, so a monthly run does not make it month-grain. |
| Columns | 37: 13 compact, then `m01_count`…`m12_count`, then `m01_amount`…`m12_amount` (July = `m01`). The compact set is exactly the contract §6.1 list. |
| Compact definitions | `mean_line_amount`, `stddev_line_amount` (population) and `largest_line_share` are rounded to 4 decimals (half up). `largest_line_share` is empty when the total is zero. `first_`/`last_active_month` are fiscal months (July = 1). |
| `prior_year_*` | The previous Virginia fiscal year's row. **Empty** for the vendor's first year in the files read. **`0`** when the vendor has an earlier year but no events in the immediately preceding one. |
| Fiscal month | From the transaction date (`deriveFiscalMonth`, the View A rule). An unreadable date falls back to the month of a `YYYY/MM` column 22, else January, and is counted in `events_month_fallback`. |
| Excluded events | A `COMMITMENT` debit row whose column 22 maps to no Virginia fiscal year is left out of E and counted in `events_excluded_unknown_fy`. Control 1 includes it, so nothing is lost silently. |
| State held | one vendor key group, as View B. No new global state. |
| Not added | no truth field, no population label, no arrival-delay column, no task-specific column. Views A to D are unchanged (a test pins View B's header and grain). |
| Not built | Views F and G (draft menu, not approved). |

**In-process controls (the step throws and stops on failure).** The checks are in `CKBViews.checkEventsViewControls`.

| Contract control | Enforced how |
|---|---|
| 1. Total equals View B's total | E total + excluded total must equal the sum of `total_amount` written to View B, exactly (BigDecimal). Must-fail test: one cent off fails with "control 1". |
| 2. Month columns sum to the compact totals | By construction: both come from one accumulator. Pinned by a test over a July/January/June row. |
| 3. Row count equals distinct (vendor, Virginia FY) pairs | E rows must equal the pair count taken from the per-vendor fiscal-year map. Must-fail test: a row-count mismatch fails with "control 3". |
| 4. Agency view row counts | Not applicable. Agency views are not built. |
| 5. No truth-manifest column names | Evaluation step only. A development session may not read that manifest. |

**Limit of control 3, stated plainly.** The "expected" count comes from the same map that decides which years E writes. It catches a writer that drops or duplicates a year. It does not independently re-derive the pair count from the input. A stronger check would count distinct (vendor, Virginia FY) pairs from View B's rows after the run (a bounded view, not a detail pass). That check is not built. It is Scala work if the owner wants it, and it should not be done in Bash or Python.

**RESULT line.** `RESULT step=5v …` now ends its view fields with `view_events=N events_excluded_unknown_fy=N events_month_fallback=N events_total=X`. Existing keys are unchanged. Receipts in `run_pipeline.sh` and `write_canonical_evidence.sh` now count the fifth file. These edits only count and list files, so no financial logic moved into Bash.

**Verification run.** `sbt test` in `02-foundation/va_pipeline`: 436 succeeded, 0 failed, 10 cancelled (live-corpus gates that skip themselves without the corpus). `CKBViewsSpec`: 29 of 29, of which 8 are new View E tests: schema and Virginia-FY keying, July-to-June month order, prior-year empty/zero/prior-row across files, annual `YYYY` input with both date forms, controls and RESULT keys, unknown-fiscal-year exclusion, the two must-fail cases, and the four-existing-views-unchanged check. No Scala suite ran against a real corpus.

## 2. Pass plan for the launch gate (AGENTS.md, "Corpus Launch Gate")

View E rides an existing pass. The accounting below is traced from `scripts/run_full_corpus.sh` `views_pass`, `scripts/run_pipeline.sh` `--steps 5v`, `LedgerApp` step `5v` and `CKBViews.apply`. I did not run it.

| Field | Entry |
|---|---|
| Branch | `views_pass` → `with_job_slot.sh views` → `run_pipeline.sh --steps 5v --viewInPaths <every FY dir>` → `LedgerApp` `case "5v"` (no `reportProfile`, so the legacy-profile body of `CKBViews.apply`). The per-year `il_controls` worker uses a different branch (`--reportProfile expanded-il-controls`) and is untouched. |
| Producer | each year's prep (`ttl,2p,2m`), committed by `prep_<yy>.ok` |
| Consumer | `CKBViews`, one JVM |
| Input and key order | each year's `SortedJE…merged.csv` (`SortedJEInputs.oneRead`), in `SortedJE.sortspec` order (vendor first). An order guard stops the step on a regression and on a vendor key group that reappears. |
| Full reads | one read of each year's merged file. **E adds none.** |
| Sorts and spill files | none for A, B, C and E. View D's existing spill (buffer 150,000 keys) is unchanged. |
| Output and receipt | `$OUT_ROOT/VIEWS/` five view files, the RESULT/RESOURCE lines, `VIEWS/cost_surface.csv`, partition-catalog rows (E now included) |
| Commit it waits for | every `prep_<yy>.ok`. It overlaps posting. It does not need posting output. |
| New physical pass | **None.** |
| Added cost | one hash lookup, a few BigDecimal operations and one output row per (vendor, fiscal year) per committed debit row. **Unmeasured.** Treat any speed claim as a hypothesis until a comparable run is timed. |

**Critical path and parallelism.** The `5v` pass is already a single-worker, cross-year fan-in with a barrier on all prep commits. The reason is real: the key is vendor-first across all years, so one vendor's history must be seen in one ordered stream (that is also what makes `prior_year_*` exact). View E does not widen the barrier or add a worker, so it needs no new approval under the parallelism rule. It also does not remove the barrier. The pass waits for the slowest year's prep. E adds output volume and CPU to the pass that is already the tail of the corpus run, so measure that stage.

**There is no switch.** Any `run_full_corpus.sh` launch now writes E, for Virginia and for a synthetic corpus alike. The owner decision recorded in the data design (§8, open item) on whether Virginia writes event files is therefore settled by running Virginia through this script at all. Say so before launch.

## 3. Launch gates and their state

| Gate | State |
|---|---|
| Virginia input manifests verified, identities in the launch receipt | **Not done.** |
| Synthetic generation and assignment manifests verified (`PhaseTwoCheck --mode verify-inputs` runs inside `run_full_corpus.sh` when an identity map is given) | **Not done for a full corpus.** The bounded v3 fixture passed it on 2026-12-14. |
| Pass-plan comparison against the actual invocation | Written above from the scripts. Not yet compared with an observed run. |
| Bounded fixture run through the same branches, with a must-fail case | **Not done.** Proposal below. |
| Owner approval for any new physical pass | Not needed for E as built. Needed for the fixture re-run below, and for any event-level record option. |
| Scale and signal strengths for a synthetic supplement | Generator-side proposals only, not owner decisions. |

**Proposed bounded exercise (needs owner approval before it runs).** Re-run only the `views_pass` branch over the committed v3 fixture's `SortedJE*merged.csv` files (the 10-year, 2,000-component fixture from 2026-12-14). Checked this session by file listing only: the merged files are still on disk under `session-run.tmp/gen_v3/exp/output/FY<yy>.generations/run_*/`, and the 2026-12-14 four-view hashes are in `data/test_evidence/generator_v3_fixture_20261214/engine_products.sha256`. I listed names and opened no data file. Under view contract §3 this is a rerun physical pass over committed inputs. Its cost is one read of a fixture that already ran end to end (182,428 source pairs). It would show:
1. the five files appear, E has rows, and the RESULT line carries the new keys;
2. `view_events` equals the distinct (vendor, Virginia FY) pairs counted independently from `view_vendor_year_survival.csv`;
3. the other four view files are byte-identical to the 2026-12-14 run's four files (their hashes are in `data/test_evidence/generator_v3_fixture_20261214/engine_products.sha256`, which is the check that E did not disturb them);
4. observed reads equal the pass plan: one read per input file, no spill.

**What a fixture cannot show for the must-fail.** The in-process controls can be made to fail only in unit tests (done). An orchestration-level must-fail is available for the existing order guard, by feeding an out-of-order merged file to the same branch, but that exercises the guard and not E's controls. If the owner wants an orchestration-level failure of control 1 or 3, it needs a test hook, which I did not add.

## 4. Open points for the MILM design session and the owner

1. **Left-censoring.** "First year" means the first year in the files read. For the Virginia corpus, FY2003 is the first year, so a vendor active before FY2003 has empty `prior_year_*` there, the same as a truly new vendor. For a vendor first seen later, the fiscal year of the first row is not proof of a first-ever order. A learner or text record must not read empty as "new vendor" for the first corpus year.
2. **Stub years.** FY2004, FY2005 and FY2009 PO files are stubs or empty (data design §2). Under the rule above, a vendor with a real gap and a vendor affected by missing source data both show `prior_year_* = 0`. The view cannot tell them apart. Whether to cap the task to observable years, as the data design says, is a design-session decision.
3. **Compact set versus event sequence.** E is a summary of the sequence (counts, dispersion, month profile), not the sequence. Event-level records remain a new physical pass needing approval (data design §5, open point 1).
4. **Independent control 3.** Build the View B-derived pair count in Scala (§1) or accept the in-process check.
5. **Stub data and the unknown fiscal year.** Launch should read `events_excluded_unknown_fy` and `events_month_fallback`. Both should be 0 on a clean input. A non-zero value is a finding for the data owner, not something the view hides.
6. **Views F and G.** Not built. They need the design session to ask for them.
7. **Stage 1 of the Encoding plan** (a small fixture with the same facts in P, T and N) can now read E from any fixture run once the owner approves the exercise above.

## 5. What I did not do

I did not run `5v` over any committed fixture or corpus output, run `run_full_corpus.sh`, touch a closed file, write Python, change a sort order, or build any label, case, scorer or learner. The launcher was not run end to end after the receipt edits, only `bash -n` on the two edited scripts.

## 6. Owner authorization, 2026-12-15 00:39 AZT (recorded by Bob)

**Owner statement, in session:** "I don't have opinions on the open items. I authorize a full pass of the corpus for the updated MILM work."

**How Bob reads it.** This is authorization to plan and run a full corpus pass that includes View E. It is not a launch receipt. The open items in §4 are left to the launching session's judgment and are recorded as follows:

| Open item | Disposition |
|---|---|
| Whether the bounded fixture re-run (§3) is approved | **Not separately approved.** The owner has no opinion. AGENTS.md requires a bounded fixture run of the same orchestration branches, with a must-fail case, before a full launch. The launching session must run it (a rerun of `views_pass` only, over the committed v3 fixture) and record observed reads against the pass plan. This is the one added physical pass and it is covered by the owner's authorization of the full pass; the session records it in the pass plan before it runs. |
| Whether Virginia writes event files | Yes, by running Virginia through `run_full_corpus.sh`. |
| Independent control 3 | Not required for launch. The in-process control stands. |
| Left-censoring and stub-year caveats | Carried to the MILM design session unchanged. |

**Still required before the full launch (none are waived by this authorization):**
1. Verify the Virginia input manifests and, if the synthetic supplement is included, the synthetic generation and assignment manifests. Record the identities in the launch receipt.
2. Bounded fixture run through the real orchestration branches, with a case that must fail. Compare reads, spills and stage receipts with §2.
3. Confirm which populations the pass covers. The owner's words say "the corpus". The data design (§8) decided on Virginia plus a synthetic supplement, kept separate in provenance. The synthetic scale is undecided and the earlier scale figures are stale. The launching session must ask the owner for the population and the synthetic scale in one question, because they change the invocation (`--ilLayout expanded` with identity map and receipt for synthetic, legacy for Virginia).
4. Any further new physical pass, such as event-level records, needs its own approval.
5. Disk and admission check. 447 GiB was free at 2026-12-15 00:34 AZT.

**Session type for the launch.** A launch is an investigation session (running a declared run, verifying controls). It may open closed files only if a task names them. It must not build labels, cases, scorers or learners. Record the session type in the handoff.
