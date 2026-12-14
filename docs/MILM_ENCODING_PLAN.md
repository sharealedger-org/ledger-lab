# MILM Encoding test: plan for the next session

**2026-12-14 10:52:00 AZT (clock read) · Bob (agent session) · Plan only. No run, code change, Python or new pass is authorized by this page.**

## Owner direction, 2026-12-14 11:06 AZT (in session; supersedes the matching items below)

- **Queries:** Encoding tests straight questions, not broad sets. A fixed yes or no question is acceptable. Vendor survival is a measurement instrument for whether the information survived encoding, not a model of management queries.
- **Python:** OK for Encoding model training and evaluation (post-engine, not timed). The [2026-11-11 three-model scope](THREE_MODEL_EXPERIMENT_PLAN.md) applies and was confirmed by the owner. Row selection and tokenizing are post-engine preparation. Nothing financial moves into Python.
- **Q shuffle:** added. Numbers are permuted within the test set to show whether a model reads them.
- **New outputs:** the test uses newly generated outputs built from what we now know about the best data environment. It does not rely on the December 9 or Gold outputs. The owner authorized a full corpus run with synthetics "if we wanted to". This is **permission to plan one, not a launch**. A launch needs the AGENTS.md gate: manifest verification, a pass plan, and approval for any new physical pass.
- **Goal:** keep the substrate difficulties out of this experiment.
- **Data design session (owner, 11:10 AZT):** approved, with broader reading allowed. The result is [`MILM_ENCODING_DATA_DESIGN.md`](MILM_ENCODING_DATA_DESIGN.md). The owner will run the MILM design session separately, after it is informed of the data. Disk was cleared to 448 GiB free at the owner's instruction.

**Blindness (AGENTS.md).** This session read `AIM_RUN_PLAN.md` lines 215–260 and saw grep lines from `AIM_GENERATOR_V3_GATE.md` and `docs/restricted/`. It is an **investigation and planning session**. It must not build the Encoding labels, planted cases, learners or scoring. That work goes to a separate development session that has not read those files.


Phase 2 Substrate exploration is closed on existing evidence ([close-out](MILM_SUBSTRATE_CLOSEOUT.md)). The Encoding test is the next stage. Its definition is in [§8.1 of the design record](MILM_STRUCTURAL_LOSS_DESIGN.md) and the [two-test record](AIM_TWO_TESTS_AND_CCP_SEPARATION.md#2-two-tests-not-one). This page does not change either.

## What is decided

| Item | Decision | Source |
|---|---|---|
| Substrate | Instrument ledger plus event sequence, chosen for information content. It is not a measured winner. | Owner, 2026-12-14, in session |
| Arms | **P** prose, **T** labelled tuples with numbers as text, **N** native typed quantities, **Q** number shuffle at test time | §8.1 and the [two-test record §2](AIM_TWO_TESTS_AND_CCP_SEPARATION.md#2-two-tests-not-one). An earlier draft cited `AIM_RUN_PLAN.md` §7 for the arm definitions. That file is closed to development sessions, so the citation is removed. |
| Held fixed | Evidence, economic facts, task, rows, split | §8.1 |
| Direction | Encoding consumes the frozen substrate. It must not be used to reselect it. | §8.1 |
| Learner change | If the learner changes with the encoding, the result applies to the combination and is recorded that way | Codex note, §8.9.2 |

## What is not decided, and needs you first

1. **What "event sequence" is as a dataset.** The December 9 survival features were commitment count, active months, first and last month, largest commitment and Q4 share, computed from instrument-ledger rows by `three_model_features.py`, plus four view features. They did not come from the merged SJE. Options:
   - **A. Reuse those features** (no new pass). Cheapest. It tests encoding of the same bounded table that produced the +0.0131.
   - **B. Build event-level records from the merged SJE.** Truer to "event sequence", but it adds a physical pass over transaction detail. AGENTS.md requires your explicit approval and a pass-plan entry first.

   I recommend **A** for the first run. It matches the only evidence we have, and it adds no pass.
2. **Python.** Model training, fine-tuning and scoring would be Python (post-engine). The three-model approval of 2026-11-11 covered "model training and evaluation, post-engine, not timed". The December 9 AIM approval does not carry over. **I need you to confirm the 2026-11-11 scope still stands for Encoding**, or to say otherwise. Feature building from committed outputs follows the same rule. Before any Python I must also state why Scala can't do it: row selection and tokenizing are post-engine preparation, and model fitting has no Scala equivalent in this repository.
3. **The wording trap.** The Encoding test is meant to show whether a model follows wording instead of economics. That needs a signal in the wording that is false (it has no link to the outcome), next to a true signal in the numbers. Virginia data has no planted wording. The AIM design planted it in the synthetic supplement, which you declined as too complex. Without it, we can still compare how accurate P, T and N are, and we can run the quantity-shuffle ablation (Q) at test time. We cannot show reliance on wording. **Decide whether to run the narrower comparison on Virginia alone**, and have the paper say so. If you want the trap, it needs a separate generation session, and whoever scores must not read where the wording groups are (AIM Blindness Rule).
4. **Task.** I recommend vendor survival (a classification) because the December 9 evidence exists for it, and §8.9 shows we can't judge flagged cells. Past pilots on a regression task did not learn (sMAPE 0.94 and 1.45). The forecast task showed no substrate gap, so it has little to encode.

## Proposed stages (§8.1 order, each with its exit criterion written first)

| Stage | Work | Exit criterion | New physical pass? |
|---|---|---|---|
| 1. Construct | Small fixture with the same economic facts in P, T and N. Check that facts and precision survive each conversion (numbers round-trip, no value dropped). | Control totals tie; a deliberately corrupted conversion fails | No |
| 2. Freeze | Task, rows, split (train FY2010–13, test FY2014–15, as December 9), arms, learner list, metrics, thresholds. Written with a timestamp before any score is seen. | Frozen text exists | No |
| 3. Profile, counts only | Row counts, positive rate, token counts per arm, from committed outputs | Counts match the December 9 tables (151,872 panel; 71,220 train; 52,448 test) | No |
| 4. Learnability check | Training-window-only check that each arm beats the majority-class baseline. A model that does not is declared **not learnable and the result inconclusive**, not null. | Pass or declared inconclusive | No |
| 5. Run | P, T and N on matched rows, 3 seeds, paired bootstrap clustered by vendor. Q ablation at test time. | Gap reported against the frozen criterion, including negative and inconclusive | No (option A) |
| 6. Gate | You decide how to record the result. Nothing from this test may change the substrate. | Recorded | No |

**Critical path.** Stages 1 to 3 don't wait for each other. Stage 4 waits on your answers to items 1 to 3. Stage 5 is the longest step: on the December 9 measurements this machine ran about 16 seconds per step on short tuple records and about 49 seconds per step on prose-length records, with no usable GPU. Total time is a hypothesis until measured. The small learnable models are an open design choice, not decided here.

## Risks and what the result can and cannot say

- **Not learnable.** The December 9 LoRA pilots did not learn. Another unlearnable run would be reported as inconclusive. It would not count as evidence against either encoding.
- **Learner confounded with encoding.** N would probably be a structured learner (gradient boosting, as on December 9) and P and T a language model. Then a gap is a gap between two configurations. The paper would say it combines learner and encoding.
- **Substrate-limited result.** It applies to the chosen input only, and cannot say which substrate is best.
- **The 0.0131 is small.** There is little room for any encoding difference to show, and a null may reflect that.
- **Report the failure.** If P, T and N perform alike, we write that. The Encoding architecture argument has to allow either result.

## Predictions to write before the first run

I'll write these at stage 2, before any score is read. I'm not writing numbers now because they depend on the decisions above.

## Controls and approvals checklist for the next session

- [ ] Owner answers items 1 to 4 above.
- [ ] Python scope confirmed in writing.
- [ ] If option B: pass plan entry and explicit owner approval before any run.
- [ ] Read `RESEARCH_ORIENTATION.md`, `STATUS.md` and `tracks/D-experiment/STATUS.md` first.
- [ ] Verify the Virginia input manifests before launch. The synthetic manifests are unverified, and no synthetic result may be reported until they are.
- [ ] Read the clock in `America/Phoenix` before every timestamped entry.
