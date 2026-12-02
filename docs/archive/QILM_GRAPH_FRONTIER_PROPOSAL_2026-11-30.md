# November 30 QILM graph-frontier follow-up proposal


### What to do next session

1. Read `tracks/D-experiment/aim/Q2_PROCESS.md` and `Q2_DEVELOPMENT_2026-11-29.md`.
2. Declare the QILM workload contract (AGENTIC_ARCHITECTURE_GATES.md) before Python:
   - Input: Phase 2 `aggregate_nodes.csv` / `aggregate_links.csv` per vendor-year
   - Train/test split: by vendor — hold out named set before any training
   - Consider `wholly_generated` vs `reassigned_activity` as a natural split axis
   - Task: partial graph context → predict next frontier node
   - Controls: quantity disablement, shuffled payload, abstention
   - Frozen BERT-tiny revision pinned in manifest
3. Scala fixture step first (Python reads only Scala-verified bounded summaries).
4. Python: train/score, three encoding variants, record evidence.
