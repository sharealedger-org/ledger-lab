# QILM Phase 2 Exploration — Evidence Record

**Date:** 2026-11-30  
**Author:** Bob (agent session). Approved post-engine research; no financial engine work.  
**Protocol:** `frozen-language-encoder/learned-linked-quantity-branch-scorer-v1`

## What ran

The same `qilm_exploration_pilot.py` mechanism from the 2026-11-29 synthetic pilot ran
against Phase 2 real financial populations (5000 vendors, FY2031–FY2035 window).

**Fixture:** `session-run.tmp/phase2_qilm_fixture_v1/`  
Fixture controls: 5000 populations; train=3493, validation=485, test=1022.  
Launcher: `scripts/run_qilm_phase2_pilot.sh` (fixture already generated; Python pilot
invoked directly with `qilm_exploration_pilot.py`).

**Model output:** `session-run.tmp/qilm_phase2_pilot_v1/model-run/`  
**Completion marker:** `RUN_COMPLETE` present, exit code 0.

## Results

| Variant | Seed 17 | Seed 29 | Seed 43 | Mean |
|---|---|---|---|---|
| typed_tuple (native) | 65.7% | 65.4% | 60.3% | **63.78%** |
| prose | 54.5% | 54.2% | 55.1% | 54.62% |
| text_tuple | 49.9% | 48.1% | 49.6% | 49.17% |
| shuffled_training | 58.5% | 61.6% | 54.7% | 58.28% |

Majority baseline (vendor branch): **49.66%**

Native quantity with disabled quantities: **43.30%** (−20.48pp)  
Native quantity with shuffled quantities: **33.24%** (−30.54pp)  
Native advantage over best text (prose): **+9.17pp**

## Mechanism threshold outcomes

| Check | Required | Result | Pass? |
|---|---|---|---|
| native ≥ 75% | ≥ 0.75 | 0.638 | **FAIL** |
| advantage ≥ 10pp over best text | ≥ 0.10 | 0.0917 | **FAIL** (marginal: 0.9pp short) |
| disabled drop ≥ 10pp | ≥ 0.10 | 0.205 | PASS |
| shuffled drop ≥ 10pp | ≥ 0.10 | 0.305 | PASS |

**`mechanism_thresholds_passed`: false** — two of four checks pass.

## Comparison with synthetic pilot (2026-11-29)

| Variant | Synthetic pilot | Phase 2 pilot | Delta |
|---|---|---|---|
| typed_tuple (native) | 99.22% | 63.78% | −35.4pp |
| prose | 83.33% | 54.62% | −28.7pp |
| text_tuple | 77.60% | 49.17% | −28.4pp |

Phase 2 populations are substantially harder. The synthetic pilot used a fixed
answer structure; Phase 2 uses real VA-derived financial variation (genuine
stochastic year-over-year change in COMMITMENT vs EXPENSE_PAYMENT amounts).
Quantity signal is preserved (disabled/shuffled ablations both drop ≥10pp) but
the absolute accuracy and text-relative advantage do not reach the declared thresholds.

## Evidence files

| File | Description |
|---|---|
| `README.md` | This file |
| `summary.json` | Threshold check outcomes and mean accuracies |
| `manifest.json` | Model, seeds, fixture hashes, encoding/training seconds, library versions |
| `output_hashes.json` | SHA-256 of every model-run output file |
| `dependency-freeze.txt` | Exact Python dependency versions |

## Limitations

- Small frozen language encoder (bert-tiny, 4.4M parameters), not full LLM training.
- One session run on this machine (Intel Mac, CPU-only). Single replicate.
- Phase 2 fixture answers: vendor 48.5%, agency 41.9%, none 7.6%, period 2.0%.
  The imbalance means majority-class accuracy is ~49.7%; native at 63.8% is a
  real gain but falls short of the predeclared 75% threshold.
- Two mechanism checks fail. The result is exploratory evidence, not a confirmed
  mechanism claim for Phase 2 populations under this exact design.
- No conversational QILM, event scan, scale or novelty claim.

## Next steps (owner decision)

The two ablation checks pass: quantity signal is present and load-bearing.
The accuracy and advantage thresholds do not pass. Options:
1. Investigate the Phase 2 fixture answer-distribution skew and whether a
   re-balanced fixture changes the threshold outcome.
2. Investigate whether the annual-change-step design (4 steps, FY2031–FY2035)
   is sufficiently discriminative across the four branch types.
3. Accept the Phase 2 pilot as partial evidence (quantity signal present,
   thresholds not met) and move to aggregate-DAG exploration with this observation.
