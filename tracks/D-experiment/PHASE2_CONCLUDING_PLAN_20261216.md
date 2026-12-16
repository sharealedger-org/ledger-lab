# Phase 2: concluding plan (mode 3 Scope)

**2026-12-16 11:36 AZT (clock read 11:35:58) — Bob, mode 3 (Scope), recording an owner discussion.** Written for [MODE3_SCOPE.md](MODE3_SCOPE.md) open question 1 and [DAY_ONE_DAY_TWO.md](DAY_ONE_DAY_TWO.md). Mechanism-free: nothing here uses generator, enrichment or truth detail, and no file listed as closed in AGENTS.md was opened. Every statement is `observed` (seen in a file or on disk), `owner` (the owner's stated position) or `inferred` (my conclusion, not yet checked). **No run, build or engine edit was done. Nothing was deleted or moved.** The detailed work is deferred.

## 1. The story in one paragraph

`owner`: Phase 2 chose the instrument ledger (IL) as its substrate. That is an analytical choice, not an experimental output. The ordering SJE, then IL, then GL follows from how posting works, and the IL is chosen for efficiency in a constrained environment. The full-corpus failure is evidence for that choice, because a flow that re-reads SJEs and persists unused monthly state cannot be iterated on this machine. A build-once flow, with all reporting read from the IL in extract, is what makes Phase 3 possible here.

## 2. Claims and what each rests on

| # | Claim | Basis | State |
|---|---|---|---|
| 1 | The IL is the substrate. SJE is the ceiling, then IL, then GL. | `owner`: derivability, and the IL as an efficiency choice. `observed`: posting is non-injective by construction (`docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md` §3). | Decided. Recorded as a choice, not a measured MILM winner. |
| 2 | The IL answers CAR-pivot questions that the GL and subledgers cannot, at lower cost (the pivot theorem). | A new simple test, no MILM. | **To do.** `observed`: the record holds only a counting table in a retired document (`docs/archive/retired_plans_2026-11-15/DATA_ENHANCEMENT_PLAN.md` §3.2) and no same-data comparison. |
| 3 | The IL is cheaper from day two. | Sample CCP results. | `owner`: accepted. `inferred`: it covers a bounded fixture only, and the corpus cannot be run day over day on this machine, so the limit follows from the machine. |
| 4 | A flow that re-reads SJEs cannot be iterated on this machine. | The stopped full-corpus run (section 4). | Negative half in hand. |
| 5 | Build once from SJEs; extract reads the IL and reference data only. This makes Phase 3 possible. | A redesigned full-corpus flow, to be built and measured. | **To do.** The positive half. |
| 6 | The Encoding test, on the IL as the fixed substrate. | MILM Encoding, after 2 and 5. | Later. |

## 3. Decisions made in this session (`owner`)

1. **The IL is the Encoding substrate, as a choice.** No measured MILM win is claimed for it.
2. **Event sequences come out.** Day one of events is the ceiling and proves nothing about the IL. **View E, its event-record output and "IL plus event sequence" are to be retired.** The effect on `docs/MILM_ENCODING_PLAN.md`, `docs/MILM_ENCODING_DATA_DESIGN.md`, `docs/AIM_VIEW_CONTRACT.md` and `docs/VIEW_E_LAUNCH_PLAN.md` is not yet written. See section 6.
3. **Pivot proof first, simple.** A clean pivot-theorem test, with no MILM, comes before Encoding.
4. **Sample CCP is accepted** for what it covers.
5. **The full-corpus script matters for Phase 3.** The target flow is SJE into posting once, then all reporting from the IL in extract.
6. **The failed full-corpus run counts as evidence** and goes into the Phase 2 results.
7. **Posting may write several IL structures.** The posting pass holds the SJEs, so it can write one IL for each family of reports, each with its own key and measures. This is a named design option.
8. **Today's run is scrapped.** The 242 GiB of `post/` cannot be kept. At most a document records what the pieces are.
9. **The SJE-analysis views are to be eliminated** from the proposed MILM work. The idea of them is valid and is to be noted, not built.
10. **The stale CCP scripts are to be fixed for new users.** They are not to be deleted.
11. **The SJE copy to `/Volumes/LedgerRun` is left to run.** It costs nothing.

## 4. The failed run as evidence

`observed` unless marked. Run `va_fresh_root/enriched_full_20261216_r2`, commit `35a3006`, stopped at the owner's request.

- Extract reads SJE and `LDGR` files from every posted month and requires both (`ReportingPass.scala:119-121`). The views A to G are computed from those SJE rows (`PartitionViews.scala` header).
- `monthly_close.csv` was 27.7 of 40.1 GiB for range 0, and extract's code does not read it.
- `post/` reached 242 GiB, with about 61 GiB free internally at the stop. Ranges 0 to 3 committed. Ranges 4 to 7 reached 115, 110, 98 and 63 of 171 months and did not commit.
- The first run failed in prep on a back-dated PO row. The second ran out of room in posting.
- `inferred`: the failure shows that an SJE-re-reading flow with persisted monthly state cannot be iterated here. Part of the failure is the IL-shaped storage the flow persisted. It supports "the shape must change" more than "the IL wins", so the positive half (claim 5) must be measured before the pair counts as proof.
- **Evidence captured 2026-12-16 11:40 AZT** in [FAILED_RUN_EVIDENCE_20261216.md](FAILED_RUN_EVIDENCE_20261216.md): run identity and launch receipt, per-range sizes and month counts, the stale status files, and the pass-plan search. For the four committed ranges `monthly_close.csv` is 129.0 of 184 GiB (70%) and the `LDGR` files 5.2 GiB (3%). I did not find a pass-plan entry that counts posting's SJE read and extract's SJE read as two reads, or that names the monthly closes (a search of two documents, so not proof of absence).

## 5. Ordered work, not started

**Reordered by the owner, 2026-12-16 11:50 AZT:** steps 3 and 4 (the redesigned full-corpus run and its measurement) come first, then step 5 (Encoding). **Step 2, the pivot proof, is deferred.** The list below keeps its original numbering. Claim 2 stays unproven until the pivot test is run. `post/` of the stopped run was removed at 11:51 AZT (see [FAILED_RUN_EVIDENCE_20261216.md](FAILED_RUN_EVIDENCE_20261216.md) §6).

1. **Record the separation** of claims 1 to 6, and the retirement of View E, in the Phase 2 documents. Needs the owner's yes per document.

   **Step 3 spec written 2026-12-16 12:05 AZT:** [DAY_ONE_FLOW_SPEC_20261216.md](DAY_ONE_FLOW_SPEC_20261216.md). Views A, B, C, D, F and G and the AIM tables can come from the IL. Posting writes no monthly closes and carries the SJE-to-IL tie. Extract reads `LDGR` only. `movement_source_detail.csv` and `analysis_packets.csv` are dropped from the full run. Open for mode 1: negative-line cells, back-dated month shifts, and whether monthly posting can run without the closing-state observer.
2. **Pivot proof on a bounded fixture, in Scala, with no MILM.**
   - One SJE build emits two arms from the same data: the IL with CAR joins, and a conventional GL plus subledgers.
   - Add CAR attributes in rounds. For each arm record whether it can answer, whether it needs a rebuild or a wider key, and rows, bytes and seconds.
   - Verify that the IL key refines the GL key, which `docs/MILM_STRUCTURAL_LOSS_DESIGN.md` §2 marks unverified. Restate the narrow-key premise now that commitment and event type are in the key.
   - Totals must tie, with a deliberately broken case that must fail.
3. **Redesign the full-corpus flow** against the original flow, not the previous consumer. Before any relaunch, list what each view reads and what the IL can serve. A view that needs SJE detail either gets a build-time measure, a second IL structure from the posting pass, or is dropped. Write the pass plan with producer, key order and commit point for each structure, and exercise it on a bounded fixture first, including a case that must fail.
4. **Measure the new flow:** build time, extract time (target: minutes), disk and memory.
5. **Encoding on the IL.** First check that the IL carries the accepted measure set (`tracks/D-experiment/ccp/PHASE2_PLAN.md` §6). Do a learnability check, keep the learner and encoding confound visible, and decide on the wording trap.

## 6. Open items

- **Records that mention View E or the event sequence** need a decision from the owner: `MILM_ENCODING_PLAN.md`, `MILM_ENCODING_DATA_DESIGN.md`, `AIM_VIEW_CONTRACT.md` and `VIEW_E_LAUNCH_PLAN.md`.
- **Bounded fixture for the pivot test:** the CCP 2,000-component fixture or another.
- **Whether the posted IL carries the accepted measure set**, and whether the date sources are right.
- **The stale scripts.** `observed`: the handoff says four, but its earlier entries list six names. Not yet found which four were meant. The six: `run_four_configurations.sh`, `run_phase2_measured.sh`, `run_phase2_measured_v2.sh`, `run_phase2_validation.sh`, `run_aim_measured_v1.sh`, `finalize_three_way_reporting_evidence.sh`. Fixing them needs a pass over their options.
- **SJE copy verification.** `observed` at 11:28 AZT: copy done (`copy_exit=0`, 2,702 files, 114.75 GB, 107 GB on the external drive). The checksum verify was still running and `DONE` did not exist. The source is not to be deleted until `verify.log` shows `verify_exit=0` and `differing_entries=0`.
- **Disposition of `post/`:** decided as "cannot keep". The evidence capture in section 4 comes first.
- **Unmeasured:** extract-from-IL time at corpus scale, and day-two cost at corpus scale (not measurable on this machine).

## 7. What this does not claim

- No MILM benefit from the IL is shown.
- CCP shows cost and capability on a bounded fixture. It does not show the corpus-scale day-two cost.
- The positive half of the evidence for claim 4 does not exist yet.
