# MILM Encoding test: plan for the next session

## 2026-12-30 05:07:13 AZT (UTC−07:00) — Expanded Encoding / See Spot Run plan (Codex, Mode 2 Learn; owner requested plan and elapsed-time estimate)

**Decision pending:** this is planning only, not authorization to start new runs, write new Python analysis/learner logic, change the paused process, provision cloud resources, or make a new financial pass. The historical plan below is retained; use this addendum and the current [handoff](../SESSION_HANDOFF.md) for sequencing. The existing Stage 2 experiment remains the priority. Do not change the substrate or the corpus.

### Research question: separate prior knowledge from encoding

The `P/T/N` arms name **input encodings**, not initialization conditions. `T` uses pretrained textual representations of numbers; `N` replaces numeric values with outputs of a newly initialized NumEnc, but its Stage 2 Qwen backbone is the same pretrained language model as T. With that backbone and identical labels-only inputs, there is no independent N-specific no-quantity arm. A blank-slate backbone, however, is a separate condition (its shared pretrained tokenizer is a residual design prior). Equal inputs do not imply equal behavior between pretrained and random-initialized backbones. The numerical encoder itself has no learned numeric representation at the outset in either N condition.

**What is already known (descriptive, not confirmatory):** the [December 30 See Spot Run](../tracks/D-experiment/encoding/results/see_spot_run_20261230/RESULTS.md) completed 24/24 runs: Q1 pretrained T/P AUC 1.000, blank-slate T/P 0.496/0.467; Q3 pretrained T/P 0.848/0.845, blank-slate T/P 0.824/0.826; number shuffle reduces Q3 AUC around 0.32–0.34. Q3 cross-kind paired contrast and text-shuffle analysis not yet done. The blank-slate 4L/512d model differs from 0.6B pretrained in architecture, learning rate and training recipe (full training vs LoRA), so the difference is not a causal estimate of pretraining. Q1 is a reading check, not evidence of prediction contamination. Stage 1 N Q1 AUC 0.574 versus 1.000 for T/P, Q2 N 0.791 versus T 0.786/P 0.798 (one validation run each); a cold-start hypothesis, not a demonstrated cause or final encoding result.

### A. Finish existing native-number test; preserve the five days already spent

- Do not repeat the See Spot Run. Stage 2 on the Mac has 4/18 runs finished (three Q1 P and Q1 T seed 1), all pass its provisional gate; Q1 T seed 2 paused at ~80 of 300 steps. No Stage 2 N cell completed. Finish the Q1 and Q2 P/T/N matrix (3 seeds; batch 8, 300/500 steps, eval cap 5,000) using the existing resumable run and unchanged rows/recipe. Report Q1 and Q2 separately.
- Before resuming, verify the running job and receipts; if still alive resume the paused process as Bob documented; otherwise restart only the unfinished job. Audit possible reuse of See Spot Q1 P/T outputs: identical model, arm, code/renderer, data hashes, seeds, optimizer/steps, eval row IDs and prediction files are required. The 4,000 versus 5,000 eval cap is immaterial for Q1 only if both truly scored all 201 validation/616 test rows. Do not substitute results or alter the queue unless these match and the owner approves. Preserve all original receipts and report reuse explicitly.
- Record gate failures as inconclusive. For N, first report Q1 learnability and Q2 predictive performance, not a forced superiority finding. If N fails Q1, diagnose convergence/initialization and numeric mapping on validation; do not retrofit thresholds from test results.

### B. First reuse predictions; no added training

With owner approval for a new post-engine Python analysis (Scala engine has no equivalent model-prediction/cluster-bootstrap routine), analyze retained `predictions.csv`, `predictions_q.csv`, `predictions_text_q.csv` by kind, arm and seed. Verify the receipts, data hashes and exact row IDs, cluster IDs and labels across every compared file; preserve matched seeds and treat agencies as clusters for Q1/Q3, vendors for Q2. Compare paired pretrained-minus-blank-slate predictions and the separate within-kind drop due to agency-name shuffle (numbers fixed), as well as the difference of these drops between kinds. Report log-loss primary (lower is better), AUC secondary, per-seed results and paired 95% cluster bootstrap intervals (2,000 draws, shared resamples). The old independent number shuffle also permutes fiscal year and Q3 commodity class; do not describe its whole drop as economic magnitudes alone. Label permutation tests reliance of the fitted predictor on that field, not what knowledge came from internet pretraining. It is not equivalent to training without numbers. Existing test scores have been seen, so all retrospective analysis remains exploratory.

### C. Minimal expanded factorial pilot — Q3 only

Q3 asks whether an agency × commodity class present in fiscal year Y has rows in Y+1; its row includes agency name, class and fiscal year, current and prior amounts/event counts/active-vendor counts. This is a predictive task with meaningful text, unlike Q2's current rendering (no vendor name). Use verified frozen outputs, the same FY split and row IDs across conditions. No new ledger or view pass. Retain Q1 as a numerical reading diagnostic, not the business endpoint.

| Initialization | L: labels/context only (no economic quantities) | T: labels + quantities as decimal text | N: labels + quantities via newly initialized encoder |
|---|---|---|---|
| Pretrained backbone | L-pre | T-pre | N-pre |
| Random-initialized backbone | L-scratch | T-scratch | N-scratch |

- L is shared between T and N within each initialization. Keep field names, agency, commodity class and fiscal-year context identical; replace economic amounts/counts with a constant unavailable marker independent of value and missingness. Maintain the same categorical representations (including class codes/year) across encodings; do not treat code magnitude as an economic quantity. If missingness/history presence is to be tested separately, freeze it as a distinct control, not implicit leakage. Verify render equivalence for common fields, exact matched rows/labels, and absence of quantity-dependent tokens or embeddings in L; a deliberately leaking renderer must fail. Quantities remain unchanged for T/N; their representation alone differs. Optionally add a numbers-only or fixed opaque-label arm later if useful; do not let it expand the first pilot.
- Pilot: seed 1, Q3, initial budget 500 steps × batch 8, same 4,000-row evaluation sample as See Spot (validation and test, matched), no test-driven tuning. In an exploratory CPU extension, T-pre and T-scratch may be reused from the See Spot Run only after exact receipt and renderer checks; if categorical treatment requires changing T then do not reuse it. The four novel cells (L-pre, N-pre, L-scratch, N-scratch) isolate what we currently lack. As a minimum-cost variant, run validation only first (skip test) and pair any evaluation with predictions on the same rows. Decide on expansion from validation learnability and timing, not from a favorable test score.
- Within each initialization, the gain from quantities in T is T−L, in N is N−L (report AUC gains or log-loss reductions with consistent sign). N−T measures encoding at fixed backbone and information. L-pre−L-scratch tests configuration differences without amounts; the difference of quantity gains between initializations tests interaction. Compare changes when shuffling only economic magnitudes, and separately agency names, with context and labels fixed; consider a fixed anonymized identity control if the question is name semantics versus learned identity. A shuffle can be out-of-distribution; it is supporting evidence, not a causal proof.
- For a **causal pretraining comparison**, do not infer from 0.6B LoRA vs much smaller full-training scratch. Use matched architecture/parameter counts, tokenizer and head/NumEnc initialization protocol; same trainable-parameter policy capable of learning in both initializations, optimizer schedule, row order, steps, batch and validation-only tuning budget. Prefer both full-weight training if it fits; freezing a random backbone while adapting only LoRA is a different limitation. Record parameter counts, training tokens, compute and failed learnability. Full-size matched scratch/full-training memory and runtime are not measured on the existing 16 GB Mac. Treat matched comparison as a separate GPU/benchmark-dependent extension, with no calendar promise. A shared tokenizer is not an absence of every pretraining artifact; reserve a corpus-derived tokenizer/opaque identity analysis as a later stricter sensitivity test if needed.
- Expansion: only if the owner accepts the pilot and its runtime, repeat with seeds 2 and 3 (six cells × three seeds; if prior T results genuinely match, only twelve new runs in total). Q1 native/scratch reading check is optional diagnostic, not a new full grid. P remains an existing prose sensitivity comparison; no need to multiply every new cell by P, Q1/Q2 and 8B. Freeze the new protocol, manifest hash, primary contrasts, practical effect thresholds, seed/row policy and stopping rules before new scored test work. Existing Q3 test exposure means findings on that split are exploratory; a later genuinely untouched time/group holdout would be required for confirmatory inference. Do not claim a result about real institutions without the provenance limitation and real-only verification required by AGENTS.md.

### Elapsed-time budget from the current pause (Intel Mac, one all-core process)

| Work | Observed basis | Estimated additional elapsed time |
|---|---|---|
| Existing-prediction analysis (B) | Bounded prediction CSVs, no neural-network fitting; new paired/text analysis not yet implemented | 0.5–1 h including implementation/checks (estimate; benchmark bootstrap if slower) |
| Remaining Stage 2 Q1 | 2 T incl. paused seed, 3 N; Q1 T measured ~11.5–12.2 s/step, Stage 1 N ~6.7 s/step; See Spot T full run ~1.4–1.5 h | ~5–6 h, less if exact Q1 T output reuse approved |
| Remaining Stage 2 Q2 | 9 runs, 500 steps each; Stage 1 P/T/N ~16.57/12.08/9.95 s/step; 5,000 validation + 5,000 test rows, ordinary plus numeric-shuffle scoring (unmeasured full Q2 eval time) | ~43–59 h |
| Remaining Stage 2 total | 14 outstanding, preserving existing work; training alone ~20 h, evaluation dominates | **~48–65 h (2–3 days)**, uninterrupted, not measured end-to-end |
| Q3 pilot C, existing T controls reusable | 4 novel cells, 1 seed; Q3 pretrained T observed ~5.7 h/run including scoring; pretrained P ~6.5–6.8 h; smaller scratch T ~20.5 min; N and L should be shorter, but unmeasured | **~8–12 h**; validation-only/smaller matched eval pilot may be faster |
| Exploratory C, three seeds | 12 novel cells total (4 × 3), assuming exact T reuse; pilot included | **~25–36 h total**, not in addition to pilot |
| No T reuse | Need 3 additional pretrained and 3 scratch T runs at observed Q3 rates | ~18–20 h more for the 3-seed grid |
| Causal, architecture-matched extension | New matched training recipe, no GPU/full-training timing receipt | Do not schedule yet; benchmark 50–100 training steps plus representative eval throughput and peak memory, then estimate jobs and available workers |

Estimates are planning ranges, not measured new runs or cost quotes. See [Stage 2 partial gate](../tracks/D-experiment/encoding/results/stage2_partial_20261230/gate.csv), [Stage 2 runner](../tracks/D-experiment/encoding/stage2_cpu.sh), [See Spot run receipts](../tracks/D-experiment/encoding/results/see_spot_run_20261230/status.txt) and [See Spot gate](../tracks/D-experiment/encoding/results/see_spot_run_20261230/gate_pretrained.csv). See Spot Q3 spent roughly 4–5 h beyond training on scoring at 4,000 rows per split × three scoring variants; Q2 instead uses 5,000 per split × two variants but has longer rows. Reforecast after the first Q2 arm and first L/N Q3 pilot finish. Exclude reboot/sleep/interruptions from continuous-compute estimates; wall time may be much longer. Do not shrink evaluation for only one arm, silently pool differing recipes, or change a started run's settings to hit the estimate.

**Recommended spending decision:** existing prediction analysis and Stage 2 only now, then review; one Q3 pilot after explicit approval, no automatic three-seed expansion or matched GPU launch. If both pilot and Stage 2 run in this Mac sequentially, total budget from pause is approximately 56–78 h plus any owner decision delay. Analysis can run on a separate host with the saved prediction files, or avoid competing with the all-core training; it need not wait for Stage 2. Independent seeds/conditions can run concurrently only on separately available resources with fit/throughput verified. The serial Mac schedule reflects the existing worker using all cores and memory, not a new global dependency. GPU speedup and parallelism are unmeasured. The owner has already spent five days; use partial/negative findings rather than escalating compute without a specific question.

**Gates before new work:** approval of the proposed post-engine Python analysis and any new renderer/training logic (AGENTS.md), approval of budget and actual run, manifest/provenance verification, validation-only learnability check, matching file/seed/row receipts, and a frozen prospective protocol for any new confirmatory evaluation. No generator, truth sidecar, restricted material, financial engine edits or detail passes are needed for this planning session.


---

## Historical December 14 plan (superseded where the addendum above differs)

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
