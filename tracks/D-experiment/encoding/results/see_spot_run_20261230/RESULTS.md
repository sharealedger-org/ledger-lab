# See Spot Run (Pretrained vs. Blank-slate), CPU: results as of 2026-12-30

**Mode 2 (Learn).** Descriptive only. The protocol is not frozen, the thresholds are placeholders, and `analyze.py` makes no accept/reject call. Nothing here is a finding about encodings or about real agencies.

## What ran

24 runs from `see_spot_run_cpu.sh` (`status.txt`: all `rc=0`, `SEE_SPOT_RUN_DONE rc=0 2026-12-30T04:29:38Z`).

- **Pretrained:** `Qwen/Qwen3-0.6B-Base`, full text prior, `lr 2e-4`, LoRA path of `train.py`.
- **Blank-slate:** same tokenizer, `--noPretrain`, 4 layers, 512 hidden, random weights, `lr 5e-4`.
- `q1` (300 steps, test `616` rows, `229` clusters) and `q3` (500 steps, `EVAL_ROWS=4000`, `196` clusters), arms `T` and `P`, seeds 1 to 3, batch 8.
- Analysis: `analyze.py gate` and `analyze.py contrast --pairs T-P`, run separately per kind (both kinds record the same model name, so they cannot be pooled in one directory). Files: `gate_*.csv`, `contrasts_*.csv`. Seeds are averaged per cell; CIs are cluster bootstrap (2000 draws).

## Results (test split, seed-averaged)

| Question | Kind | AUC `T` | AUC `P` | Log-loss `T` | Log-loss `P` | Gate `beats_base` |
|---|---|---|---|---|---|---|
| `q1` | Pretrained | 1.000 | 1.000 | 0.0028 | 0.0020 | 6 of 6 |
| `q1` | Blank-slate | 0.496 | 0.467 | 0.693 | 0.697 | 1 of 6 (`P` seed 2 only) |
| `q3` | Pretrained | 0.848 | 0.845 | 0.343 | 0.342 | 6 of 6 |
| `q3` | Blank-slate | 0.824 | 0.826 | 0.369 | 0.376 | 6 of 6 |

Selected 95% intervals (AUC): `q3` Pretrained `T` [0.826, 0.865], `P` [0.825, 0.864]; `q3` Blank-slate `T` [0.803, 0.844], `P` [0.804, 0.846]. `q1` Blank-slate `T` [0.452, 0.538], `P` [0.423, 0.509].

- **`T` vs `P` (the within-kind contrast):** differences are small and mostly inside the intervals. `q3` Pretrained AUC `T-P = +0.002` [-0.0004, +0.005]; `q3` Blank-slate `-0.002` [-0.011, +0.007]. `q1` Pretrained is `0.0` because both arms are perfect.
- **Number shuffle (`q_drop`):** `q3` AUC falls by `0.34` (Pretrained) and `0.32` to `0.33` (Blank-slate) when the numbers are shuffled, so the numbers carry the signal in both kinds. In `q1` Pretrained the AUC falls by `0.50` to `0.52` (to chance).

## Reading the results

- **`q1` is a reading check.** Its label is whether this year's total exceeds the prior year's, and both totals are in the row. A perfect Pretrained AUC means the model reads the two numbers and compares them; it is not a leak finding. The Blank-slate model did not learn the comparison in 300 steps (AUC at chance). That is the one clear Pretrained vs. Blank-slate difference in this set.
- **`q3` is a real prediction task.** Pretrained is ahead on point estimates (AUC about `+0.02`, log-loss about `-0.03`), but the per-kind intervals overlap. No paired Pretrained-vs-Blank-slate contrast was computed (see below).
- **Blank-slate was given a different learning rate and far fewer parameters** (4L/512d versus 0.6B). A gap could be capacity, learning rate or step count, not only the language prior. These runs cannot separate those.

## Not done

- No paired Pretrained-minus-Blank-slate contrast with a confidence interval. `analyze.py` cannot do it (cells are keyed on the model name). Computing it needs a new Python script, which needs owner approval under `AGENTS.md`.
- The text-shuffle predictions (`predictions_text_q.csv`, agency name permuted with numbers fixed) are not analyzed; they are the direct test of whether the text prior matters.
- Not a frozen protocol. 300 and 500 steps at batch 8 are small, and `q1` has `229` test clusters.
