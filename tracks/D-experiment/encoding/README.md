# Encoding test: code and Stage 1 runbook

**Status (2026-12-23):** Stage 1 CPU (`0.6B`) passed all 6 runs (`T`, `N`, `P` on `q1`, `q2`). Pivoted the unattended Mac run to the **Pretrained vs. Blank-slate ("See Spot Run")** test on `q1` and `q3` (`see_spot_run_cpu.sh`, running unattended). Mode 2 work: reads only committed view CSVs, never generator or truth files. Python is approved for this (owner, 2026-12-17; post-engine, no financial logic).

## What is here

| File | Role |
|---|---|
| `build_dataset.py` | Committed views to `q1.csv`, `q2.csv`, `manifest.json` (input sha256, every drop counted). |
| `encodings_lab.py` | Renders arms P, T and N, the Q number shuffle, and the round-trip control. |
| `train.py` | One run: arm × question × seed × model. LoRA, or QLoRA with `--load4bit`. Logs versions, peak GPU memory, seconds per step, metrics. |
| `test_encoding.py` | Correctness tests, including must-fail conversions. Not a result. |
| `setup_instance.sh`, `requirements.txt` | One-time instance setup and receipts. |
| `stage1.sh` | Smoke test, then one short run per arm, question and model size (300 steps; test split not scored). |
| `analyze.py`, `test_analyze.py` | `gate` (Stage 1 learnability from validation) and `contrast` (Stage 2 cluster-bootstrap contrasts and Q-shuffle drop). No accept/reject call. |
| `grid.sh` | Stage 2 runner for the 36-run grid (cloud GPU). Dry run lists the jobs. **Not approved to run**; needs Stage 1 measurements and a frozen protocol. |
| `stage1_cpu.sh`, `stage2_cpu.sh` | CPU-only `0.6B` runners for Stage 1 and Stage 2 (`P/T/N`). Stage 1 passed all 6 runs on 2026-12-23; Stage 2 was superseded by `see_spot_run_cpu.sh`. |
| `see_spot_run_cpu.sh` | CPU-only 24-run **Pretrained vs. Blank-slate (`--noPretrain`)** runner on `q1` and `q3` (`T` and `P`, 3 seeds, `EVAL_ROWS=4000`). |
| `PROTOCOL_DRAFT.md` | Draft protocol with the owner decisions marked. Not frozen. |

## Questions (proposed, to be frozen in the written protocol)

- **q1:** did the agency's total this fiscal year exceed the prior year's? Answer comes from `view_agency_year_events.csv` (includes real `agency` names).
- **q2:** does the vendor have rows in the next fiscal year? Derived from the vendor rows in `view_vendor_year_survival.csv`. The view's own `present_next_year` column is not used as the label: on the current run it behaves as "any later fiscal year", not "next fiscal year" (see `PROTOCOL_DRAFT.md` §2).
- **q3:** does the agency still buy this commodity class (`nigp_class_3digit`) in the next fiscal year? Derived from `view_agency_class_year_mix.csv` (includes real `agency` names; train `96,637` / val `21,407` / test `43,522`).

## Arms

P prose, T labelled tuples with numbers as text, N the T layout with each number replaced by a `<num>` token whose value goes through a small trained encoder. **All arms use the same model and the same `inputs_embeds` path**, so a gap is an encoding gap. Q permutes each numeric column across test rows before rendering; it is applied to the trained model at test time and reported as `test_q_shuffle`.

## Dataset facts on `enriched_full_20261216_r2` (observed, `/tmp` build, proposed split)

- Fiscal-year eligibility is derived from the data, not hard-coded. Q1 requires rows in the prior fiscal year; Q2 requires rows in the next one. FY2010 therefore drops out of q1 (no FY2009 rows), FY2008 and FY2016 out of q2, and FY2006 and earlier are excluded as partial.
- q1: train 821 / val 201 / test 616 rows. q2: train 77,529 / val 22,801 / test 52,851. Splits are train ≤ FY2012, val FY2013, test ≥ FY2014: **proposed, not frozen**.
- The agency view's `prior_year_total` for FY2010 equals neither FY2009 nor FY2008 totals, which is why the FY2010 rows are dropped. FY2011 and FY2008 priors match the preceding year (199 of 203 and 182 of 182).
- One junk agency string is dropped (`$2 535.00; 3/28/07 ...`).
- q1 is small. Its test cluster count and bootstrap width must be reported, and the larger models may overfit it.

## Verified on the laptop (correctness only)

- `python3 -m unittest discover -s tracks/D-experiment/encoding -p "test_*.py"`: 21 tests pass (9 renderer and builder, 12 analysis), including a corrupted conversion and a dropped field that must fail.
- `train.py` ran end to end on a 2-layer random Qwen2 model on CPU (torch 2.2.2, transformers 4.49.0, peft 0.13.2, Python 3.10) for P, T, N, q1 and q2. This proves the code path only. **Nothing about learning, memory or speed is known.** Not exercised: CUDA, bf16, `--load4bit`, `--gradCheckpoint`, real tokenizers, the real model ids.

## Stage 1 on the instance

```bash
git clone git@github.com:sharealedger-org/ledger-lab.git && cd ledger-lab/tracks/D-experiment/encoding
bash setup_instance.sh                 # receipts in ~/enc-receipts: nvidia-smi, torch CUDA, pip freeze
source ~/enc-venv/bin/activate
# copy the two committed view CSVs to the instance (about 62 MB), then:
python build_dataset.py --viewDir <views> --out ~/enc-data --run "enriched_full_20261216_r2 commit 16383e1"
python -m unittest discover -s . -p "test_*.py"
STEPS=300 bash stage1.sh ~/enc-data ~/enc-stage1
python analyze.py gate --runs ~/enc-stage1 --out ~/enc-stage1/gate
```

Check before handing back: `nvidia-smi` and `cuda-check.txt` show the L40S; the smoke runs return rc 0; each `result.json` has `peak_gpu_gib`, `step_seconds_median`, `train_seconds`, `versions` and the exact `model` id; `stage1_status.txt` has no non-zero rc.

**Stage 1 answers** (each is a measurement to record, not a result): does each model fit (bf16 LoRA, then QLoRA if out of memory); peak GPU GiB; median seconds per step and per run for each arm (the full grid needs the per-arm time, since P is longer than T and N); does `loss_last20_mean` fall below `loss_first20_mean`; does validation log-loss beat the train-rate baseline (`beats_train_rate_logloss_on_val`). An arm that fails the last check at Stage 1 is reported as **not learnable, inconclusive**, not as a null result.

## Open items before Stage 2

- Frozen written protocol (questions, split, seeds, thresholds, predictions) with a timestamp before any score is read.
- Exact model ids: the defaults `Qwen/Qwen3-0.6B-Base` and `Qwen/Qwen3-8B-Base` are my assumption and have not been checked against Hugging Face from here. Record the ids that actually load.
- Step count, learning rate, batch and LoRA rank in `stage1.sh` and `train.py` are placeholders for measurement, not tuned values.
- Stage 1 trains on the real training rows with a step cap; it does not run to convergence. Stage 2 step counts come from the learnability check.
- Q2 label: the view's `present_next_year` behaves as "present in any later fiscal year" (see `PROTOCOL_DRAFT.md` §2); the owner picks the label and a mode 1 session confirms the meaning in code.
- Whether the 8B run needs `--load4bit` on the 48 GB L40S is unmeasured.
