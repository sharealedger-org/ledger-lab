# Encoding test: protocol DRAFT (not frozen)

> **2026-12-30 proposed extension (not frozen or approved to run):** see [expanded Encoding / See Spot Run factorial design and time budget](../../../docs/MILM_ENCODING_PLAN.md). Initialization and encoding are separate factors. Use Q3 for the text/context-only versus textual and native economic quantities contrast across pretrained and random-initialized backbones; the labels-only input is shared within each initialization. Existing Stage 2 remains first priority. Preserve prior results as exploratory; the See Spot architectures/learning recipes are unmatched and its test scores have been seen. A prospective validation gate, matched recipe and new untouched holdout are needed for confirmatory claims. No change to the current pilot protocol by this note.

**2026-12-17 AZT (updated 2026-12-23 AZT) — Bob, mode 2 (Learn). Status: DRAFT. Nothing here is frozen, and no score may be read against it.** The open decisions are marked **[OWNER]**. This file fixes nothing until the owner replaces this line with a freeze statement, a timestamp and the hash of the data manifest. Sources: committed view CSVs, `docs/AIM_VIEW_CONTRACT.md` and the code in this directory only. No generator, truth or restricted file was read for it.

> **2026-12-23 Pivot Note (owner decision, Mac-only run):** Because no cloud GPU environment is available yet and the primary "See Spot Run" question is whether internet pretraining on text/labels contaminates business predictions, the 2.5-day unattended Mac run was pivoted from `P/T/N` on `q1`/`q2` (`stage2_cpu.sh`) to **Pretrained (`Qwen3-0.6B-Base`) vs. Blank-slate (`--noPretrain --scratchLayers 4 --scratchHidden 512`)** on `q1` and `q3` (`view_agency_class_year_mix.csv`, which carries real English `agency` names), scoring both `Q_num` (number shuffle) and `Q_text` (`agency` name shuffle) in `see_spot_run_cpu.sh`.

## 1. Claim under test

One substrate (the IL's reporting views), one learner, three encodings of the same numbers. The test asks whether the encoding changes how well the learner uses the numbers, with rows, split, task and learner held fixed. It is not a test of which substrate is better and it makes no claim about real vendors or agencies beyond the data used.

## 2. Questions and labels (both from view columns only)

| | Question | Source view | Label |
|---|---|---|---|
| q1 | Did the agency's total this fiscal year exceed the prior year's? | `view_agency_year_events.csv` | `total > prior_year_total` in cents |
| q2 | Does the vendor have rows in the next fiscal year? | `view_vendor_year_survival.csv` | vendor present in fiscal year + 1 in the same view |

**Label note for q2 (observed, awk over the committed view, 2026-12-17).** The view's `present_next_year` is **not** "present next fiscal year". On FY2006 to FY2015 rows (682,206) it agrees with "has any later fiscal year" on 100.0% and with "present in the next fiscal year" on 87.8%. Of the 83,405 rows where it says 1 but the vendor has no next-year rows, all have a later year (a gap year). The flag is constant within a vendor-fiscal-year and holds 0 or 1 only. So **the flag means "the vendor appears in any later fiscal year"**, a retention flag, and the draft's q2 label is the stricter next-year one. The two give different questions.

**[OWNER] Which q2 label?**
1. *Next fiscal year* (current code): a harder, sharper question; late-return vendors count as negatives.
2. *Any later fiscal year*: matches the view's own column and the earlier survival work, and can be built without the vendor-year derivation.
Either needs the view contract's wording ("Only `present_next_year` uses the Virginia fiscal year") updated by a mode 1 session, because the column name does not say what it holds. A mode 1 trace of the code is still wanted to confirm the meaning.

## 3. Rows, split and exclusions

- With the next-year label, q2 uses FY2006 to FY2015 except FY2008 (the corpus has no FY2009 rows) and FY2016 (nothing follows it). q1 uses FY2007 to FY2016 except FY2010 (no FY2009 rows, so there is no prior year). Eligibility is derived from the data by `build_dataset.py`; its manifest counts every drop.
- Split by fiscal year, never by row: **train ≤ FY2012, validation FY2013, test ≥ FY2014** (current default). **[OWNER]** confirm or change.
- Observed sizes (the 2026-12-16 enriched run, proposed split): q1 train 821 / val 201 / test 616; q2 train 77,529 / val 22,801 / test 52,851 with the next-year label.
- Excluded: one agency string containing `$` and `;`; agencies with `prior_year_total <= 0`; exact ties (q1).
- Cluster for resampling: agency (q1) and vendor (q2). Rows of one agency across years are not independent.

## 4. Arms (same learner path)

P prose, T labelled tuples with decimal text, N the T layout with every number replaced by a `<num>` token whose value goes through a small trained encoder. All arms use `inputs_embeds` through the same sequence classifier. **Q** is a test-time ablation, not an arm: each numeric column is permuted across test rows before rendering, applied to the same trained model.

Controls already in code: round trip for P and T to the cent; two must-fail conversions; N number count equals placeholder count.

## 5. Models and training

- Models: `Qwen/Qwen3-0.6B-Base` and `Qwen/Qwen3-8B-Base` (both verified public and ungated on 2026-12-17; one shared tokenizer). **[OWNER]** confirm family and sizes.
- LoRA rank 16 on all projections; QLoRA only if 8B does not fit in bf16. Batch, learning rate and steps are **placeholders until Stage 1 measures** and then fixed here before Stage 2. Do not tune on the test split.
- Seeds 1, 2, 3 per cell. Validation and test rows are the same for every run (`--evalSeed 0`).

## 6. Stage 1 gate (before any Stage 2 run)

Per run, from validation only: (a) the mean loss over the last 20 steps is lower than over the first 20; (b) validation log-loss beats the train-rate baseline; (c) for q1, validation AUC falls when numbers are shuffled. Placeholder thresholds are 5% and 1% relative (`analyze.py gate`). **[OWNER]** set the real thresholds and what happens when an arm fails: the arm is reported as **not learnable, inconclusive**, never as a null result. The test split is not scored in Stage 1 (`--skipTest`).

## 7. Stage 2 analysis (written before scores exist)

For each model size and question, `analyze.py contrast` reports with a 95% cluster bootstrap interval, 2,000 resamples, seed 20261217: each arm's log-loss, AUC and accuracy; the drop in each metric when numbers are shuffled; and the paired contrasts N−T, T−P, N−P. Seeds are averaged inside a cell. It makes **no accept or reject call**.

**[OWNER] Primary metric and decision rule.** Suggested: log-loss as primary, AUC secondary. Suggested statement of a finding: an arm contrast whose interval excludes zero **and** a Q-shuffle drop whose interval excludes zero for the better arm. A contrast with an arm that failed Stage 1 is reported but not interpreted.

**Predictions to write before the first test score is read [OWNER, with timestamp].** The expected ordering of the three arms and the expected Q drop for each. I have no basis to state them and have not tried to.

## 8. Known limits (state them in the paper)

- q1 is small (616 test rows, about 200 agencies). Intervals will be wide and a null at this size is inconclusive.
- The CCP and enriched-corpus provenance rule: generated rows in the enriched Virginia corpus are flagged at row level. These views do not carry the flag, so a result may depend on generated rows. A real-only rerun needs the engine rerun with generated rows filtered, a mode 1 task. **[OWNER]** decide whether the paper states this as a limit or requires the real-only rerun.
- Fixed learner design for N (a small encoder on a log and tanh transform of each value) is one way to carry numbers natively; another design could differ. The result applies to this one.
- Two model sizes from one family. Ordering across sizes is reported; it is not a claim about other families.
- Stage 1 uses short runs on a capped step count and says nothing about converged accuracy.

## 9. Not decided here

Prediction values, thresholds, decision rule, split years, family and sizes, q2 label, real-only rerun. Stage 2 resources and step counts come only from Stage 1 measurements.
