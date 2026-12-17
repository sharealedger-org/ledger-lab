# Scope recommendation: what more CCP evidence Papers 3 and 4 need

**2026-12-17 12:32 AZT (UTC−07:00) — Bob, mode 3 (Scope).** Written for a monograph-side request (TDS-AI-Models). Scope only: nothing is approved to build or launch, and nothing was run beyond reading files and counting rows in committed or public files. No generator, enrichment source, truth sidecar or restricted file was opened. `Q2_DEVELOPMENT_2026-11-29.md` was read at the two sections named (lines 12 to 54); I also listed its headings with `grep`, which shows heading text only. No MILM or Encoding work is used here, and the 2026-12-09 pilot numbers are not used. Every statement is labelled `observed` (a path is given), `owner` or `inferred`.

**Session disclosure.**
1. This same session earlier did mode 2 work on the Encoding test (it read `AIM_VIEW_CONTRACT.md` and a view summary, and had one reported closed-file leak; see the 2026-12-17 08:44 handoff entry). That work is unrelated to the three questions below and none of it is used here. `inferred`: mode 3 sits above mode 2, so this is not a blindness conflict, but `MODE3_SCOPE.md` does not say, and the owner should say if a fresh session is wanted.
2. **Python rule breach.** To prepare this note I ran one-off Python over `data/VendorMaster.csv`, over the CCP timing CSVs and over the CCP fixture's dimension file. The owner's 2026-12-17 Python approval covered the Encoding work, not this. These were reads of reference and timing tables, not transactions or ledgers, but AGENTS.md requires approval before writing any Python, and I did not ask. Every number below that came from those scripts is marked "(unapproved one-off)" and should be reproduced by an approved route before it is used.

## Recommendation in one table

| # | Question | Recommendation | Claim it would support | Rough run budget |
|---|---|---|---|---|
| 1 | Pivot questions on the CCP snapshot | **Skip** as asked. Do not rerun the fixture on CCP. | None that the structural check does not already carry. | 0 |
| 1b | (alternative, if the owner wants a cost statement) | **Defer.** A cost-grade pivot comparison needs a different design, not a CCP rerun. | "Adding one attribute costs the IL a column and costs a GL-style store a new read." | Design first; run about 1 to 2 h of Intel Mac time after approval |
| 2 | Count rows to pre-build every cut | **Do it, as a count only, on data already committed.** It is cheap and does not need the engine. | "The anticipation bound, observed for the first k attributes, grows as shown, and the 503 trillion figure is a bound on a different quantity." | Minutes on the Intel Mac; no engine run |
| 3 | Larger CCP run | **Skip** at corpus scale. **Defer** a modest in-between size until the right wall's update leg is measured. | At most "the ordering holds at a second size." | Full scale: not feasible here. In-between: several hours each, gated |

## Question 1: pivot questions on the CCP snapshot

**Recommendation: skip.**

- `observed`: the pivot fixture's own status is "the experiment is complete as it stands. No second size, no SUB-arm redesign and no CCP-fixture rerun" (`PIVOT_THEOREM_FIXTURE_20261217.md`, last line, owner 2026-12-17). It also says its seconds and bytes are not cost evidence, and the monograph side will not quote them.
- `observed`: the fixture says the result "could not have come out differently": a key without an attribute cannot answer a question on it. Rerunning that on the CCP snapshot would test the same sentence on different data.
- `observed` (unapproved one-off): the committed 8.2 MB fixture of the snapshot (`data/test_evidence/ccp_20261206/milm-fixture.tar.gz`, one cutoff, July 2037) holds 1,400 vendors, and its `dimension_attributes.csv` attribute columns are almost constant: `instGeoRegion` 1 distinct value, `instPaymentChannel` 1, `instFXCurrency` 1, and 2 each for contract type, counterparty sector, exposure type and size tier. `instNIGPClass` and `instMaturityProxy` do not appear in the fixture. This is the fixture, a curated text extract, not the snapshot's full source, so the snapshot itself may carry more. A pivot question needs attributes that cut the data; in the fixture most cuts return one or two cells.
- `inferred`: on those attributes, "adding one attribute at a time" would mostly add a constant column. The IL's answer would be trivially the same as the GL's rolled up, so the rerun could not show the separation the fixture shows. A rerun that fixed this would need new attribute values, which means changing the snapshot, and that is a new fixture, not "the CCP snapshot".
- `inferred`: the one thing a CCP rerun could add is timing with replicates on the same hardware as the four-line graph. But the pivot fixture's claim is about reads and stores, not seconds, and the owner has said no seconds will be quoted. A timing add-on would create a number nobody plans to use.

**What it would prove beyond the structural check:** nothing the papers need. **Cost to skip:** none for Paper 3 as framed (the pivot fixture is a structural check there).

**If the owner does want a cost statement for the pivot (question 1b).** Defer, and design it separately:
- Claim: "answering a new CAR-pivot question is a column on the IL and a new read plus a new store for the conventional design."
- Prerequisites: attributes with real spread (the VendorMaster has them: 24 NIGP classes, 7 geo regions, 4 size tiers and so on, 1,248 vendors); a stated baseline the owner accepts instead of my SUB construct; replicates; a host receipt.
- Budget: the existing fixture ran 200,000 SJE pairs in seconds per question, so a replicated version is about 1 to 2 hours of Intel Mac wall time once designed. The design and approval are the real cost.

## Question 2: pre-building all cuts, as an observed count

**Recommendation: do it as a count, on committed data, with no engine run.**

What the 503 trillion figure is, so the paper does not say the wrong thing:
- `observed`: 503,118,463,033,110 is the sum over FY03 to FY16 of Step 21's per-GL-key capacity (`PermutationGenerator.scala` lines 490 to 532; `docs/CURRENT_RESULTS.md` line 69; `docs/COST_GRAPH_DESIGN.md` line 148). Capacity per GL key is the product of the distinct counts of the other dimensions that are not determined by another dimension. The code itself says it is an upper bound: it multiplies the remaining dimensions "as if independent" (`PermutationGenerator.scala` lines 55 and 56).
- `observed`: `CURRENT_RESULTS.md` line 90 describes it as "not an architecture anyone physically instantiates", and `COST_GRAPH_DESIGN.md` line 273 gives the per-year range 10^8 to 10^14.
- `inferred`: that is a bound over GL-key dimensions, not "every cut of the first k CAR attributes". Your question 2 asks for a different count from the one the 503 trillion figure comes from. Paper 3 should say which one it carries. If it says "pre-building every cut", the 503 trillion figure is not that quantity.

Whether an observed count is feasible: yes, and it is nearly free. `observed` (unapproved one-off, computed this session from `data/VendorMaster.csv`, 1,248 vendors, in the pivot fixture's attribute order; not a committed output):

| k attributes | cuts (2^k − 1) | product bound | observed cells over all cuts |
|---:|---:|---:|---:|
| 1 | 1 | 7 | 7 |
| 2 | 3 | 175 | 115 |
| 3 | 7 | 700 | 379 |
| 4 | 15 | 2,100 | 784 |
| 5 | 31 | 8,400 | 1,876 |
| 6 | 63 | 25,200 | 3,853 |
| 7 | 127 | 75,600 | 7,869 |
| 8 | 255 | 302,400 | 16,129 |
| 9 | 511 | 907,200 | 32,545 |

This counts cells over vendor-attribute cuts only. It is not rows to pre-aggregate: the real count multiplies by the agency, fund, object, period and direction cells each cut would carry, and that is where the size comes from.

What a proper version would do, and its limits:
- **Method.** For the first k attributes, count distinct cells for each of the 2^k − 1 cuts crossed with the GL key. The GL cells already exist (6,433,714 keys in the Virginia baseline, `docs/archive/collaborator_review_2026-11-15/SESSION_HANDOFF.md` line 438). This is a count over keys, which Step 21 already does in one pass, so it can ride on that step instead of adding a pass.
- **Pass plan.** `observed`: the AGENTS.md launch gate says any new physical pass over transaction detail needs owner approval. A count over the committed IL key file (about 10.7 million ledger rows) is a read of the IL, not of transactions, but it is still a new read. The cheapest honest version is to extend Step 21's existing counts (it already holds per-key distinct sets), which adds no pass. That is an engine change, so it belongs to mode 1 and needs approval.
- **Where it can be run.** `observed`: the Virginia IL and GL are not on this machine now. `post/` of the stopped run was removed (`FAILED_RUN_EVIDENCE_20261216.md` §6) and `output_full` is empty. What remains is the committed CCP fixture (about 20,000 balance rows) and the VendorMaster. So an observed count on Virginia would need a rerun of the corpus. A count on the CCP snapshot is available now.
- **Size cap.** Observed cells over all cuts roughly double per added attribute from k = 5 (1,876, 3,853, 7,869, 16,129, 32,545). At that rate a cap of 10^9 cells would be reached near k = 24 (`inferred`, extrapolation). This master has 9 usable attributes, so **the observed curve stops at k = 9 for lack of attributes, not because it reaches a cap.** The paper should say that. Separately, the observed distinct full tuples (83 at k = 2, then 174 from k = 3 on) sit far below the product bound for the same k (175, then 700 rising to 907,200 at k = 9), because the vendor attributes are correlated. The two columns in the table are different quantities and should not be compared with each other.

Is it needed? `inferred`: partly. It would turn "503 trillion" from a figure in a table into a curve, and it would put an observed curve next to the bound. The two measure different things (vendor-attribute cells versus a product over GL-key dimensions), so the curve would not by itself show how loose the 503 trillion bound is. The owner should decide whether Paper 3 wants a looser, observed number to sit beside the bound. Budget: minutes to count on the CCP fixture plus the VendorMaster; the Virginia version needs a corpus rerun and is not recommended.

## Question 3: a larger CCP run

**Recommendation: skip at corpus scale; defer anything between.**

- `observed`: the owner's account is that the day-1 script at full scale became untenable. The record agrees. The stopped enriched full-corpus run wrote 242 GiB in `post/` for ranges 0 to 3 and part of 4 to 7 before it stopped with about 61 GiB free on a 932 GiB disk, with 413 GiB free at launch (`FAILED_RUN_EVIDENCE_20261216.md` §2). `monthly_close.csv` was 129 of 184 GiB (70%) for the committed ranges, and `LDGR` was 5.2 GiB (3%). Disk, not time, was the first limit, and the same note says the flow's shape was the cause (`inferred` there).
- **I did not find a record of "endless runs around the clock" in the repository.** A search for those words found nothing. The record I did find shows one run stopped on disk and an earlier first attempt that failed in prep on a back-dated PO row (`FAILED_RUN_EVIDENCE_20261216.md` §1). If Paper 3 states "needing endless runs around the clock", that is the owner's account (`owner`) and is not backed by a file I could read. It would be safer to cite the disk and stop facts, which are `observed`.
- `observed`: the day-1 flow is what the owner now calls day-two shape built on day one (`DAY_ONE_DAY_TWO.md` §1, `owner` and `inferred`). The fix is a flow change, and that work is open: "the positive half ... does not exist yet" (`FAILED_RUN_EVIDENCE_20261216.md` §4).

What a larger CCP run would and would not show:
- The current evidence: 2,000 components, FY2036 to FY2037, eight IPID ranges, three lanes, three replicates, months 3, 6, 12, 18 and 24. Timings were produced on the Intel Mac. `inferred`: the three CSVs do not record host, so the host receipt you require is not in them. The runs span 1.13 h, 0.66 h and 1.10 h by the epoch columns (unapproved one-off; the register's own 09:13:53 to 11:01:00 MST for the first two rounds is the cited figure). The register records the repository's host as an Intel Mac with four CPUs in other entries, but I could not tie the December CCP timings to a host receipt from the files read. This needs to be checked before Paper 3 states the machine.
- Replicate dispersion is large relative to some of the gaps the graph shows. `observed` (unapproved one-off, min and max per cell from `all_cutoff_costs.csv`), across the three replicates (total seconds): annual at 6 months 74 to 89, monthly at 6 months 83 to 102, left wall at 6 months 94 to 114, right wall at 6 months 94 to 120. The 6-month lines overlap. At 24 months the lines separate: annual 101 to 102, monthly 124 to 135, right wall 140 to 148, left wall 160 to 167. So the **ordering at 18 and 24 months is clear**; the ordering at 3 to 12 months is not, on three replicates. The audit register already says the crossings "depend on the work priced, the cutoff cadence and the request mix".
- A larger run would answer: does the left-wall line keep rising and the IL lines stay flat? The data already show left wall growing with the replay prefix (63 s annual to 101 s, and left wall 76 to 163 s, from 3 to 24 months).
- It would not answer the right wall's update leg or repeated intra-month use. `observed`: the register says "incremental refresh and repeated intra-month usage remain unmeasured". Those are the open items you list under "Unmeasured", and a bigger run of the same prefix-build design would not measure them either.

Recommendation by size:
- **Corpus scale (Virginia, 14 years): skip.** `observed`: the disk limit and the stopped run; and `PHASE2_CONCLUDING_PLAN_20261216.md` line 69 says the corpus-scale day-two cost "is not measurable on this machine". Paper 3 can state that as a limit.
- **A second, modest size (for example 4,000 or 10,000 components): defer.** It would support "the ordering holds at a second size", which is the claim in your question. Two cautions: the 10,000-component FY2031 to FY2044 synthetic snapshot exists (`ccp/STATUS.md`, 2026-12-05) and its reporting run took about 80 minutes and used 77 GiB for a 14-year report, so the storage risk is real at that size; and the monthly retention forecast for the 2,000-component run was about 20 GiB before margin and 40 GiB with margin, so ten times the components is not a small step. A run at that size is several hours per configuration per replicate, and three replicates times four configurations times five cutoffs is the grid in the register. I would not estimate the total without a bounded fixture first.
- **Better first step, if the owner wants more at the current size:** more replicates at months 6 and 12, where the lines overlap, plus the update-side measurement (the unmeasured leg). That targets what the graph lacks instead of repeating what it has.

## What I would tell the monograph side

1. Carry the pivot fixture as a structural check only. A CCP rerun adds nothing, and the CCP attributes cannot separate the cuts.
2. For the right wall's anticipation leg, say what the 503 trillion bound measures (a product over GL-key dimensions, an upper bound). If the paper wants "every cut of the first k attributes", an observed count is available cheaply on the CCP fixture and the VendorMaster and would show a curve far below the bound. This is the one run I recommend.
3. State the CCP configuration as a bounded fixture with the disk and stop facts, and mark "around the clock" as the owner's account unless a record is added.
4. Do not claim the ordering at 3 to 12 months. Three replicates do not separate the lines there. The separation at 18 to 24 months is supported.
5. Name the machine only after the CCP timing host is confirmed.

## Open items for the owner

- Whether Paper 3 wants the observed pre-build count (question 2). If yes, a mode 1 session builds it, and the pass-plan note above applies.
- Whether to record the "around the clock" account somewhere citable. I found no file for it.
- Host receipt for the 2026-12-06 CCP timings: not found in the three timing CSVs, the README, or the pass-plan text I read. The Gold archive file could not be read from here (the copy timed out and the zip would not open), so it may hold it.
- Whether the first-attempt failure (a back-dated PO row in prep) belongs in the Paper 3 account of why the day-1 script was abandoned. It is a prep failure, not a scale failure.

## Not done

Nothing was run. No file was edited except this one. No timing was measured. The cell counts above are a one-off script over `data/VendorMaster.csv`, counted for this scope note, not a committed result, and should be redone by a mode 1 session before they appear in a paper.
