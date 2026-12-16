# Day one and day two: what is the instrument ledger for?

**2026-12-16 10:06 AZT — Bob (mode 1 session, writing for mode 3).** Track D mode 3 scope work ([MODE3_SCOPE.md](MODE3_SCOPE.md)), open question 1. Written from an owner
discussion during the first enriched full-corpus run. Statements are labelled `observed`, `owner` or `inferred`.
Nothing here uses generator, truth or mechanism detail.

## 1. The crux

The full-corpus run was meant to get the flow right. It did not. Each consumer added to the data stream has produced
another pass over the data, and the project's purpose is to avoid that. The owner's reading of why:

- **owner:** Transactions are the highest-information substrate. Balances can be produced from the transactions if the
  process is designed correctly. So the substrate question is already answered by derivability.
- **owner:** The instrument ledger (IL) is an **efficiency** choice, and only that. The question is whether the jump from
  a fragmented balance environment (GL and source-system permutations) to the IL (with CAR permutations) is larger than
  the cost of the IL, given that the IL lets learning continue day over day without repeating day-one transaction loads.
- **owner:** CCP shows that day one is cheaper when every output is produced straight off the transactions. The IL
  becomes cost effective on day two.
- **owner:** The Virginia run is effectively a day-one stream. Extract, which is part of reporting, is in effect
  simulating day-two processing. SJE streams are needed by the views, and putting them into posting was done for
  performance. If the views take SJEs directly, posting is not needed at all on day one.
- **owner:** The substrate test is confounded by its shape. That a small AIM improvement appeared when both transactions
  and balances were used is surprising, and is an architectural flaw: the balances should have been derived from the
  same transactions.

**inferred:** The run labelled day one but built in day-two shape. Posting produces monthly closing state that only
a later day reads, and extract then re-reads the SJEs it was meant to be fed from the flow. Each addition was
reasonable against the structure before it, so no step counted the total passes against the original flow.

## 2. What was observed in the run (run `va_fresh_root/enriched_full_20261216_r2`, commit `35a3006`)

All `observed` unless marked.

| Fact | Where |
|---|---|
| Extract reads both the SJE files and the `LDGR<yyyy>.csv` balances from every posted month. It requires both. | `ReportingPass.scala` lines 119 and 120 |
| The views A to G are computed from the SJE movement rows that extract reads. Header: "Physical pass: none added", counted against extract's own read. | `PartitionViews.scala` header |
| Posted month folders hold hard links to the prep SJE files (`links=2`, same inode). Deleting only one copy frees no space. | `post/monthly/0/2003-02/SortedJEFY03merged.csv` |
| Per range (range 0, 168 months): `monthly_close.csv` 27.7 GiB, merged SJE 11.0 GiB, `LDGR` 1.2 GiB, of 40.1 GiB. Nothing in extract's code references `monthly_close.csv`. It is read by posting for the prior close, and by `MonthEndReconstruction`. | `MonthlySegmentPosting.scala:78`, grep of the Scala tree |
| The design says the final CKB stage receives generated SJEs and updated balances as ordered streams, and each view selects what it needs. | `docs/CKB_LAYER_EXECUTION_MODEL.md` lines 136 to 149 |
| Disk: prep 140 GiB at the end of prep, posting about 185 GiB for ranges 0 to 3 plus about 60 GiB for ranges 4 to 7 at the pause, against a 400 GiB start gate. The first stage to run out of disk was posting. | `du` on the run root |
| Six call sites read SJE files through `SortedJEInputs.oneRead`: `ReportingPass`, `CKBViews`, `post`, `PermutationGenerator`, `FusedPosting`, `GLPost`. Which of them are live in this run was not checked. | grep |
| The CCP register records that monthly IL overtook the left wall "during the second request epoch". What "request epoch" means in that result was not read beyond one paragraph. | `docs/VERIFICATION_AUDIT_REGISTER.md` line 1054 |

**Not checked, and needed before any conclusion**

- Whether the declared pass plan listed extract's SJE re-read. If it did, this was a decision whose cost was not visible.
  If it did not, the launch gate in AGENTS.md was not applied.
- Whether the CCP "day one is cheaper, day two the IL wins" result is what the register says it is.
- Whether a posting step is needed on day one for controls (balanced journals, control totals), separately from
  persisting balances for views.

## 3. Consequences to settle

1. **What a day-one run produces.** Views and controls straight off the SJE stream, with no persisted posted balance?
   Or a posted balance as a control only?
2. **What the IL is for.** The state a day-two run starts from. Does a day-one run write it as a by-product at the end,
   once, rather than month by month?
3. **Monthly posting grain.** If nothing posts on day one, the month is a view bucket, not a posting period. The first
   run failure (a PO dated before its fiscal year, "Posting period outside FY") would not have arisen. `inferred`.
4. **Back-dating (Phase 3 design, `docs/PHASE_3_BACKDATING_DESIGN.md`).** It generates carry movements for earlier
   periods and holds future-dated rows. That is a day-two behaviour: it needs a prior close. Whether a day-one stream
   needs it, or only the day-two flow does, is open. `inferred`.
5. **The substrate test.** The owner's position is that the "both transactions and balances" arm answers a question that
   derivability already settles. What the project then claims, and what it measures, is a scope decision. Mode 3 does
   not design or change the tests. It may change what the project says they are for.
6. **The cost experiment.** If the claim is that the IL pays off from day two, the evidence has to include a day-two
   measurement. A day-one-only run cannot show it, and a run that builds day-two state on day one measures neither.

## 4. A reasoning plan for the next session

Do these in order. Stop after each and agree before moving on. Do not start a run or edit the engine.

1. **Read first, in this order:** this file, `RESEARCH_ORIENTATION.md`, `docs/PHASE_2_RESEARCH_QUESTION.md`,
   `docs/CKB_LAYER_EXECUTION_MODEL.md` (the sections on the first sort, groups, the cross-period views and the views
   across IPID partitions), and the CCP cost-curve plan. Do not open the closed documents listed in AGENTS.md.
2. **Restate the claim in one paragraph and have the owner correct it.** The test is whether the owner would sign it.
   Separate the three claims: substrate (derivability), efficiency (the IL from day two), and what the run measures.
3. **Check the CCP evidence against the claim.** Does it show day one cheaper without an IL and day two cheaper with
   one? Say what it shows, what it does not show, and the scale and the number of epochs.
4. **Settle the pass plan against the original flow, not the previous consumer.** Draw the intended day-one flow
   (ARE, sort, CKB with views fed in-flow, the one terminal write) and count its physical passes. Then draw the flow
   this run built, and mark each added pass: posting by month, the close files, and extract's re-read. Check which
   existing documents already declared each one.
5. **Decide what a day-one and a day-two run each produce,** and what is kept on disk between them. This decides
   consequences 1 to 4 above.
6. **Only then decide scope.** What changes in the research claim, which earlier results are reframed, and what the
   enriched Virginia run should be. Hand each result to mode 1 as a specification, and to mode 2 as a frozen change to
   what a result means, with no mechanism detail.

## 5. Questions for the owner that this file cannot answer

- Is a posted balance needed on day one as a control (journals balance, totals tie), apart from supplying views?
- Is the day-two measurement part of this project, or a later phase?
- Which earlier results, if any, should be described differently once the day-one and day-two split is stated?

## 6. State of the run when this was written

`observed` 2026-12-16 10:10 AZT. The run was **stopped** at the owner's request, and no run process remains. Enrichment and SJE
generation (prep) are complete for FY2003 to FY2016 and kept (`enriched/` 32 GiB, `prep/` 136 GiB). Posting ranges 0 to 3 are
committed (168 months each). Ranges 4 to 7 are uncommitted `.attempt` directories (115, 110, 98 and 63 of 171 months). `RUN_STATUS`
still reads "post running" because the driver was killed, so use `RUN_STOPPED` and `logs/stop_snapshot_20261216.txt` in
`va_fresh_root/enriched_full_20261216_r2`. Posting cannot resume in place: `run_monthly_segment_posting.sh` begins with
`mkdir "$out"`. The owner expects to pick up at redoing posting once the reasoning here is complete. The failed first run
directory `enriched_full_20261216` is kept. Free internal space was about 61 GiB, with an empty 2 TB drive at `/Volumes/LedgerRun`.
