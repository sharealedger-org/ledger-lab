# QILM synthetic exploration mechanism pilot

## 2026-11-29 03:58:41 AZT (UTC-07:00) - Completed and independently checked

**Author:** Copilot. Owner authorized the test and explicitly approved local
Python ML training/scoring. Financial fixture preparation and controls remain
Scala; no event data are uploaded or processed financially by Python.

The [predeclared protocol](../../../tracks/D-experiment/aim/Q2_PROCESS.md#2026-11-29-034920-azt-utc-0700---authorized-synthetic-exploration-pilot)
tests choosing period, vendor, agency or no supported difference. Two measure
questions share each population's evidence. Root amount/count stay equal while
subordinate composition can change independently.

## Result

128 training, 32 validation and 64 test populations; two questions per population.
Test set: 128 questions, including 28 no-difference answers. Training seeds:
17, 29, 43. Same frozen BERT-tiny encoder (4,385,920 parameters) and matched
6,529-parameter scoring networks in all conditions.

| Condition | Mean first-choice accuracy |
|---|---:|
| Prose with text numbers | 83.33% |
| Financial tuples with text numbers | 77.60% |
| Native tuples with linked quantity path | 99.22% |
| Native model, quantities disabled at evaluation | 22.66% |
| Native model, payloads misaligned at evaluation | 14.84% |
| Same capacity, trained with misaligned payloads | 34.11% |
| Training-majority branch (`none`) | 21.88% |

All four predeclared mechanism thresholds passed. Native advantage over the
better text baseline: 15.89 percentage points. Native per-seed scores:
128/128, 125/128, 128/128. The three seed-29 errors are no-difference amount
cases; count-choice accuracy is 100% in every native seed.

## What ran and what did not

The numerical network uses shared learned child processing over linked
reference/current summaries, then combines it with question/candidate language
features to score branches. No handcrafted concentration score or branch
answer is provided as a model feature. Root-based scale normalization and
availability masks are explicit ML preprocessing. Exact integer-cent
accumulations, event counts and reference answers are Scala-owned.

This is a small frozen-language-encoder/learned-selector prototype, **not a
conversational QILM, full LLM fine-tuning or a general financial discovery test**.
Text quantity-network weights receive zero numerical values; equal total
parameter counts do not imply equal effective numerical capacity. The trained
misalignment control provides an additional capacity check. Evaluation-time
ablations deliberately change the input distribution.

Held-out populations use the same synthetic pattern family, measure wording
and four-branch task as training. This does not establish unfamiliar financial
concept learning, unseen pattern-family generalization, optimal exploration,
statistical significance, real-world utility, market reporting, runtime scale
or novelty. The repeated run is an exact reproducibility check, not an
independent population replication. Test cases are now exposed development
evidence and must not become a future paper's untouched evaluation.

Original events are transient fixture data. The retained files contain bounded
summaries/references; no database, resident GenevaERS service or event-scan
fallback was implemented. Expansion counts are simulated from ranked choices,
not measured query/scan costs. There is no generated-language correctness score.

## Verification and retained evidence

- Bash end-to-end launch exited 0. Four Scala tests, including the unchanged
  financial-tuple explorer test, and four Python contract/scoring tests passed.
- All 224 Scala population controls passed; every branch reconciles to its root.
  Positive, negative and observed-zero amounts are present.
- A separate PowerShell check recomputed all 2,304 stored predictions across
  18 evaluations, including ablations, against Scala references. First-choice,
  simulated completion and expansion scores matched.
- Every recorded output/fixture hash and the Python source hash passed.
  The rerun reproduced all 1,536 ordinary test score vectors exactly.
- Initial sampling/divisibility defects were caught by fixture tests and fixed
  before training. No test-outcome tuning occurred. The post-result code changes
  fixed the already-used model revision and saved ablation scores; the unchanged
  experiment was rerun with identical ordinary scores.

Compact records: [summary](summary.json), [per-seed evaluations](evaluations.csv),
[run manifest](manifest.json), [verification receipt](verification.json),
[dependency freeze](dependency-freeze.txt), [full output hashes](output_hashes.json).

Full local run root: `G:\ledger-lab-runtime-data\qilm-synthetic-20261129-v3`.
It retains summaries, Scala references/controls, encoded evidence, normalization
states, 12 learned checkpoints, predictions and epoch losses. Model cache:
`G:\ledger-lab-tools\qilm-model-cache`. No model weights are committed.

## Reproduce

Use the existing Java/sbt environment and Python 3.12 in an isolated environment:

```bash
python -m pip install torch==2.9.1 --index-url https://download.pytorch.org/whl/cpu
python -m pip install -r scripts/requirements-qilm.txt
QILM_PYTHON=/path/to/environment/python bash scripts/run_qilm_exploration_pilot.sh \
  /absolute/new/run/root /absolute/model/cache
```

The [launcher](../../../scripts/run_qilm_exploration_pilot.sh) refuses an existing
run root, runs focused tests, generates the Scala fixture, freezes dependencies
and runs the local model consumer. The model revision is fixed to
`6f75de8b60a9f8a2fdf7b69cbd86d9e64bcb3837`. Downloads are public weights only;
local-only model loading, no remote code and no implicit Hugging Face token.
No Paper 1 financial runtime or cost point changed.
