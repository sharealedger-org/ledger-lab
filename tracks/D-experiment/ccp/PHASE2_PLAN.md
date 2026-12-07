# Phase 2 Plan: Instrument Ledger Model, Reconciliation, AIM Iteration, then New Cost Curves

**December 7 review.** Retain the December 3 owner decisions and design context. Use CCP status for completed work and the next-session plan for the remaining sequence.

**Gate declaration for steps 4, 5a and 5b:** [IL_MODEL_AND_KEY_GATE.md](IL_MODEL_AND_KEY_GATE.md)
(written 2026-12-03 09:38 AZT). It holds the key comparison rule, the IL model, hash on write and the
work plan D1 to D8. The owner said to do the design decisions now and not to order them, so steps 4, 5a
and 5b were declared together in one gate. This plan keeps the principles and the order of the whole
phase.

Author: Bob (agent), with owner decisions made in the 2026-12-03 design discussion.
Written 2026-12-03 08:42:29 AZT (UTC−07:00); revised 2026-12-03 08:52:17 AZT to record the
owner's decisions on commitment, event type, synthetic contracts and the posting pass; revised
again 2026-12-03 09:17:57 AZT to add principles 10 to 14 (hash on write, one key comparison rule,
reporting reads posting output, lineage not a reporting input, RBA indexes as outputs) and steps 5a
and 5b. Status:
**plan and principles only. No code,
script or schema changed.** Live run `20261203_035700` was in the cross-year views stage
(`views_start` 08:40:43), so `scripts/` and `02-foundation/va_pipeline/target` stay frozen
until `corpus_end` appears in `~/workspace/va_fresh_logs/corpus_wallclock_20261203_035700.csv`.

Each statement below is marked **[owner]** (decided by the owner), **[measured]** (read from retained
data or logs, with its limits stated) or **[proposed]** (agent proposal, not yet accepted).

## 1. Direction

**[owner]** Fix the IL model and the reconciliation now, even if synthetic generation must be rerun.
All new cost curves are rerun. Comparability with earlier runs is not a goal; the new curves
define a new baseline. AIM iteration comes first because the current corpus run feeds it, and
it may change the IL model again. Cost curves therefore run near last in Phase 2, and the Phase 2
control work waits for the Phase 2 results.

## 2. Principles recorded

1. **[owner] The IL key is a declared design choice, not a natural one.** It is defined by the set
   of reports the CCP attempts to produce, as a chart of accounts is. The tension that a later report
   may need a dimension the key lacks is real and is stated, not hidden.
2. **[owner] The anchor is a tuple: IPID, Contract, Commitment, Event Type**, each with its own
   dated records. **Commitment and Event Type are in the IL key (decided 2026-12-03).** VA data has
   no contract (`contract` is `0` in every sampled row), so Contract stays in the model and is
   unused in the real corpus. The aim is that Phase 3 reclassification needs no change to the IL model.
   The owner suggests considering generating contracts in the synthetic corpus, since every PO must
   have a contract (section 4, S1).
3. **[owner] Every dimension is exactly one of: key, determined by the key (dated reference), or absent.**
   An attribute is never copied from a representative row onto an aggregate. Copying causes
   silent wrongness when a key mixes values, and a reclassification rewrite when the value changes
   (Balancing Act ch. 60, "every attribute on the front of the amount").
4. **[owner] Measures are general patterns of what can be measured from the data, not just the current
   reports.** They are exact (`BigDecimal`, integer counts) and mergeable, so monthly rolls up to annual
   and partitions combine. Direction (D/O) and sign are bucketed separately.
5. **[owner] Monthly IL reporting needs no SJE read.** That is the stronger CCP result. Annual reporting
   keeps reading SJEs because the grain is monthly. Views that inherently need SJEs (vendor
   selection, analysis packets) live in the posting pass, where the SJEs are already held.
6. **[owner] Posting, the IL producer, owns the reconciliation**, inside its existing match-merge, as
   decided in [IL_RECONCILIATION_GATE.md](IL_RECONCILIATION_GATE.md).
7. **[owner] Reclass is expensive and is Phase 3.** Reference-attribute changes add dated records (the
   Recast and Switch views). Only the Reclass view writes reversal and repost entries.
8. **[proposed] A constant is not evidence of reference placement.** Contract is "determined by the
   vendor" in every year only because it is always `0`. State that, rather than counting it as a finding.
9. **[proposed] Sample results are not full-year results.** The file-head samples below (600k, 400k and
   200k rows) justify a measurement, not a design claim.
10. **[owner] Hash on write; confirm on read.** The process that writes a file computes its content hash
    on the write path, and a consumer confirms by hashing what it reads on the read path. Neither is a
    separate pass over the data. Reconciliation by hash is something GenevaERS does not do today; the
    hash cost is reported under reconciliation, and a target-runtime gap is recorded in
    [GENEVAERS_CAPABILITY_GAP_REGISTER.md](../../../docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md) if the
    GenevaERS write stage cannot produce one.
11. **[owner] One key comparison rule, correct by construction.** Keys are compared field by field in
    tuple order, never as concatenated strings. The current posting sort and posting match-merge glue
    the 15 fields with no separator (`SortedJE.sortspec` through `SortEngine.extractKey`;
    `testJrnlFullKey` and `testLdgrFullKey` in `post.scala:140,221`). The owner describes this as an
    uninformed early coding choice, so the fix is the correct rule and not a compatibility shim.
    **[measured]** The glue breaks tuple order: in the retained FY09 merged file the order breaks at row
    46,092 (a row with nominal account `EXP304` precedes one with `EXP3` and the same earlier fields, and
    the reporting key orders `EXP3` first; the first 1M rows are in order under the glued key). It can also make
    two different tuples compare equal; none occurred in the FY09 ledger (706,372 distinct tuples and
    706,372 distinct concatenations), so that is a risk on other data and not a finding here.
12. **[owner] Reporting reads the posting output; there is no separate reporting sort.** Once posting
    writes in the key order of principle 11, the reporting-order re-sort is not needed. **[measured]**
    The reporting sort totalled 16,485 slot-seconds (about 275 minutes) across FY03–FY16 in run
    `20261203_035700`, rewriting about 93 GB. The sort changes the bytes of every movement and ledger file
    (source and sorted hashes differ in every `sort_manifest.csv` row examined, FY03, FY09 and FY16),
    so reading posting output directly is a real contract change, not a rename.
13. **[owner] Lineage back to originating records is not a reporting input.** Repeat scans find
    originating records cheaply and are adequate for audit. The per-row origin sidecar (`.origin`) and
    its verification are therefore not required of the reporting path. `ReportingRanges` currently
    requires an origin entry for every input (`require(origin.nonEmpty, ...)`), so this removes a
    check that code enforces today.
14. **[owner] Key-range byte-offset indexes are outputs, not inputs.** A key range to byte offset (RBA)
    index is written by the process that writes the file in key order (posting, or the reporting process
    that writes its outputs). It is not required for the next process to start. It is the start of a
    simple database access layer for AIM, which needs to find where source data lives. The existing
    `.rowindex` (`ReportingRowIndex`) samples one vendor and offset every 1,000 rows and is only an
    accelerator for vendor-range cuts. It is too coarse to find one IL key, and a finer design is a
    decision for the AIM work.

15. **[owner, 2026-12-03 late session] Annual posting overrides the period; SJEs are not regenerated.**
    Annual posting is fed the year, instead of using the SJE date, so the annual run reads the same
    monthly SJEs as the monthly run. Today `--periodGranularity annual` is passed to `ttl,2p,2m`, and
    `standardizeAndSort` builds `transFiscalPeriod` as `"YYYY"` or `"YYYY/MM"`, so annual regenerates
    every SJE (`standardizeAndSort.scala:439-441, 1235-1237`). The handoff of 2026-12-03 06:48 proposed
    the same saving as `--postGranularity annual`. **[not yet read closely]** `post.apply`'s handling of
    the period, opening balances and `swapBal` under the override is untested; that is the first
    falsifier. Truncating a period string keeps tuple order, so no re-sort should be needed, but this
    was reasoned and not measured, and it holds only under the field-wise comparison of principle 11.
16. **[owner] Four corpus runs for the CCP test: monthly IL, annual IL, left wall, right wall.** The
    definitions are in `Q2_DEVELOPMENT_2026-11-29.md` (table at line 42): left wall = source replay,
    nothing derived; right wall = GL (step 20) plus anticipatory stores (step 21), which fails on
    capability; the required-report catalog is a finite interior point and is **not** one of the four
    (the owner listed four; this reading is the agent's and must be confirmed). `run_full_corpus.sh`
    runs only monthly and annual today. No corpus-scale script exists for the left wall. The earlier
    horizon measurements used a 224-source fixture and their driver was not found in `scripts/`.
17. **[owner] Measure set agreed (decision D3).** The set in section 6 is accepted.
18. **[owner] Dated records go into synthetic generation now.** Existing records should carry dates;
    more may be generated for Phase 3. **[measured, limited]** The synthetic histories already carry
    `effective_start`, `version_id` and `change_id` (`SyntheticReferenceHistory.scala:16`), and
    `data/synthetic/reclass_history_v1/car_history.csv` has 34 rows over two distinct dates
    (2003-01-01, 2014-07-01) with synthetic contract IDs (`SIM_C000001`). The real
    `VendorMaster_full.csv` has `instEffectDate` and `instEffectEndDate`, but its first 100,000 rows hold
    one distinct value each (`2003-01-01`, `9999-99-99`). So the mechanism exists and is barely
    exercised. What is missing for commitment and event type was not inspected in the generator code.
19. **[owner] IL size comes from the next full run.** No separate sizing run beforehand.

## 3. What was measured this session, with limits

| Finding | Evidence | Limit |
|---|---|---|
| Event type, contract and D/O flag were constant per IL key in every sample. No key mixed values. | 600k rows of `SortedJEFY06q1PO.csv`; 200k and 400k rows of `SortedJEFY06merged.csv`. | File-head and mid-file samples of one year; the merged samples are mostly one vendor and one event type. |
| `ldgrCommitmentID` is copied from the first SJE row of each key (`post.scala:378`) and varies within a key. | 21,795 of 82,465 keys (26%) held more than one commitment in the 400k-row PO sample. | Sample, one year. Nothing reads the column. |
| Keying commitment would roughly double the IL on the PO file. | 82,465 keys became 166,155 key+commitment pairs. | Sample of one year's PO file. Full-year size must come from posting. |
| Event type does not appear to add keys. | Key+event pairs equalled keys in all three samples. | Same limits as the first row. |
| Step 21 (`PermutationGenerator`) reports `BusinessEventCode<-IPID` in FY09 and FY11, but not FY03 or FY06. | `run2_chain_fy03/06/09/11.log`. | Observation of the data, not a definition. |
| SJE-to-IL row ratio for FY09 is about 23.6 to 1. | 16,669,674 SJE rows and 706,372 ledger rows (from the 2026-12-03 07:39 handoff). | The ratio changes with the key choice. |
| Posting for FY03–FY16 finished by 08:28:49 MST; report sort finished 08:40:42. | `corpus_wallclock_20261203_035700.csv`. | The views stage and `corpus_end` are not yet recorded. |

## 4. Decisions

**Decided (owner, 2026-12-03):**

| # | Decision | Consequence to carry |
|---|---|---|
| D1 | **Commitment is in the IL key.** | The IL grows. The 400k-row PO sample went from 82,465 keys to 166,155 key+commitment pairs (about 2×); the full-year figure is unmeasured. The new cost curves report this growth as the price of the key. |
| D2 | **Event type is in the key.** | In every sample event type added no rows. The size effect is projected from the synthetic corpus as it is analysed, not assumed. |
| D6 (part) | **The posting pass includes vendor selection and a reconciliation view.** | Posting already holds the SJEs and the IL in key order, so views that need SJEs live there. What AIM needs from the posting pass is still open (section 4, open items). |

**Open:**

| # | Decision | Information needed | Default if undecided |
|---|---|---|---|
| D3 | **Decided:** the section 6 measure set is accepted (principle 17). | none | — |
| D4 | The report-view declaration: for each report, Recast, Switch or Reclass. | The report list from the gate. | Recast or Switch for all CCP reports; Reclass not in Phase 2. |
| D5 | Which dated reference records exist for Commitment and Event Type. | Vendor has `instEffectDate`/`instEffectEndDate` and contract has `effective_from`/`effective_to`; the other two would be new. | Name them in the gate; build them in Phase 3. |
| D6 (rest) | The rest of the posting-pass view set and its selection rules, including what AIM needs. | Which rules can run in one streaming pass. A rule that needs the whole population cannot. | Vendor lists known in advance. |
| S1 | **Generate contracts in the synthetic corpus?** Every PO must have a contract. What would be generated is not decided. | A design for the synthetic generator: how contracts relate to POs, to vendors, and to the fields the sources already carry (`transContractID`). | Not generated until designed. Contract stays `0` in the real corpus. |

**Consequences of S1 to work through before deciding (proposed):**

- Contract would stop being a constant. Principle 8 applies: the current "contract is CAR" reading
  came from a field that is always `0`, and would have to be re-derived from the new data.
- If each PO belongs to exactly one contract and a contract covers many POs, then contract is
  determined by commitment and adds no IL rows once commitment is keyed. That relationship must be a
  generator rule, and the full-year count verifies it.
- Contract would carry dated records (`effective_from`, `effective_to` already exist in the
  contract dimension), which exercises the reference path that is currently unused.
- This is a synthetic-generator change, so it falls under step 7 and the AGENTS.md rule that
  synthetic generation and assignment manifests are verified before launch.

## 5. Plan

Order is by dependency. **Critical path (AGENTS.md):** the schema decisions (D1–D3) gate the posting
change, the posting change gates synthetic regeneration and the monthly-reporting change, and those gate
the cost curves. Everything that is independent of the schema runs in parallel with the decisions.

| # | Step | Depends on | Notes |
|---|---|---|---|
| 0 | **Wait for `corpus_end`.** No edits to `scripts/` or the jar. Documents and a separate build tree are allowed. | the live run | — |
| 1 | **Record the principles.** This document, a pointer from the reconciliation gate §7.3, a track-status entry and a handoff entry. | none | Done by this document. |
| 2 | **AIM iteration on the current corpus.** Use `aim_summary`, `aim_by_agency`, `aim_by_vendor`, `aim_tuples` and `aim_residuals` from this run. List the changes AIM wants from the IL. | the views stage | Independent of the IL change, so it starts as soon as the outputs exist. It may add to D3 and D4. **[proposed]** |
| 3 | **Full-year key-count tool.** A read-only Scala process over one retained year, counting per key the distinct event types, commitments and contracts, and the IL size under the decided key (IPID, contract, commitment, event type, plus the 15-field key). | posting committed (done); low CPU priority, or after `corpus_end` | D1 and D2 are decided, so this now sizes the cost rather than deciding. It reports IL rows and bytes against today's LDGR, and also gives the projection for the synthetic corpus. Needs an architecture-gate declaration first. Not Python. |
| 4 | **IL model gate.** Declare the report set, the anchor tuple, the key (commitment and event type included), the measure set (section 6), the dated reference records and the view per report. Include D3–D6 and S1 outcomes. | steps 2 and 3 | Resolves §7.3 of the reconciliation gate. |
| 5 | **Reconciliation gate steps 1–2** (shared `KeyReconciliation` class, called from reporting with byte-identical output). | none | These do not depend on the IL schema, so they may start in a separate build tree before step 4 lands. |
| 5a | **Key comparison gate (principle 11).** Declare one comparison rule and where it lives. List every user of the glued key: `SortedJE.sortspec` and `LDGR.sortspec` through `SortEngine.extractKey` (also called from `CKBViews.scala:291`, `PhaseTwoBaselineNormalize` and `PhaseOneIdentityUpgrade`), the posting match-merge, `ReportingSupport.reportingKey`, and the annual opening-balance read. State the new key includes commitment and event type (D1, D2). | none | **Falsifier before any edit:** on a retained year, sort under the proposed rule and show the posting match-merge and the control totals are unchanged, with the order differences limited to the prefix cases (row 46,092 style). Blast radius is wider than posting. |
| 5b | **Reporting reads posting output (principles 10, 12, 13).** Remove the reporting sort and the origin requirement; hashes are written by posting and confirmed by readers. Decide whether `ranges` survives as a seek-only step (cut points from a sampled index) or is replaced. | step 5a | Elapsed-time rule: extract for a year can start when that year's posting commits, and only the cross-year vendor-range cut needs all years. The 275 slot-minute sort and the 97 GB `ranges` read are the candidates for removal; both are hypotheses until a same-configuration run measures them. |
| 6 | **Posting change.** Replace the single balance with the measure set, keyed per step 4. Reconciliation (gate steps 3–4) is built against the new record, not the old one. | steps 4 and 5 | The reconciliation gate's step 3 must be redone for the new schema; its tests (corrupt an amount, drop an SJE, journal-only key through `swapBal`, annual and monthly) carry over. |
| 7 | **Synthetic regeneration.** Regenerate whatever depends on the changed key. Inspect first which synthetic generators and manifests depend on LDGR columns or SJE fields; this plan has not verified that. If S1 is accepted, design and add contract generation here (a gate for the generator change first). | step 6, and S1 | Verify generation and assignment manifests before launch (AGENTS.md). Record their identities in the launch receipt. |
| 8 | **Monthly reporting from IL and CAR only; annual reporting unchanged.** Posting-pass views carry vendor selection and packets. | step 6 | Falsifier: monthly output byte-identical to the current SJE-based output on one retained year. |
| 9 | **Records.** Audit register, capability gap register, track status, handoff. | each step | The audit register status stays `partially_verified` until measured. |
| 10 | **New cost curves, near last.** Rerun all points on the new baseline. Separate orchestration, engine compute, storage, sorting and reconciliation. | steps 6–8 and further AIM iteration | No comparison with earlier curves. The cost of the key choice (IL rows and bytes against today's LDGR) is itself reported. |
| 11 | **Phase 2 results review, then the Phase 2 control work.** | step 10 | The control receives only approved questions and criteria, per the Phase 2 design in the track status. |

**The reporting lull (observed 2026-12-03, live run `20261203_035700`):** between the last posting
(`chain_end_fy16` 08:28:49) and the extract wave there is a serial chain `report_sort` → `manifest` →
`ranges`. `report_sort_end_fy16` was 08:40:42, then `ranges` ran single-threaded over 28 files and
97.1 GB (about 18 minutes in the previous run, 1,090 s in `REPORT_20261202_082648`). The dashboard
cell for it shows time since the log last changed, so it does not show elapsed time or progress, and
there are no `ranges_start` or `ranges_end` stamps. Principles 10 to 13 and step 5b are the
proposed remedy. No change to the live run's scripts is made; the dashboard defect is a separate small
item to fix after `corpus_end`.

**What is deliberately not in this plan:** reclass engine work and triggers and backdating (Phase 3),
pass fusion of steps 3/20/21, host memory pressure, the `--postGranularity annual` and GERS-005 items.
Each needs its own gate. Phase 3 triggers and backdating are out of scope for the CCP corpus; this
document states that explicitly so silence is not read as a claim.

## 6. Accepted measure set (D3)

Per IL key, bucketed by sign and direction. All measures mergeable and exact.
Owner confirmed 2026-12-05 that posting embeds these measures in the
instrument ledger before the next full corpus run. Synthetic contracts
are part of source preparation independently of reporting or AIM needs.

| Group | Measures | Note |
|---|---|---|
| Counts | `n`, `n_pos`, `n_neg`, `n_zero` | The positive-including-zero filter in `ReportingPass.scala:42` is `n_pos + n_zero`. |
| Sums | `sum`, `sum_pos`, `sum_neg` | Net, gross debit and credit; absolute amount is `sum_pos − sum_neg`. |
| Extremes | `min`, `max` | Mergeable. |
| Spread | `sum_sq` | Gives variance from `n`, `sum`, `sum_sq`. |
| Timing | `first_date`, `last_date` | Needs the source field for the date; the date sources have not been checked. |

Not proposed: distinct counts (not mergeable; by construction 1 per key), median and percentiles (need a
sketch; a separate decision). The movement/balance split is kept: movement is the period's measures and
balance is the opening plus movement, so the annual opening does not leak into the measures.

## 7. Risks

- **Row count.** Keying commitment may roughly double the IL. If so, the cost curves price it.
- **Reconciliation redone.** The existing gate's accumulator design (step 3) targets the single amount.
  Building it first and then widening it wastes work; hence step 6 builds it once.
- **Existing readers.** Anything that reads the LDGR by column position breaks when the record widens. The readers have not been inventoried.
- **Synthetic dependencies.** Not yet inspected (step 7).
- **AIM can reopen the model.** Step 2 may add measures or keys; the plan treats step 4 as the commit point.
- **Self-check limit.** A reconciliation inside posting proves the match-merge arithmetic, not independence from the posting loop. An SJE read-back stays in annual and targeted runs.
