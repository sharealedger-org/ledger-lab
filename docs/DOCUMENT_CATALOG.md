# Non-archived document catalog

## December 7 repository review

The [file-by-file value register](DOCUMENT_VALUE_REVIEW.tsv) covers the
566 Git-tracked Markdown, text, HTML, PDF, and workbook documents and the
license in the checkout at `a802b80`. It includes archived documents and
plain-text evidence attachments. Each row records the file's role, proposed
disposition, rationale, review depth, size and SHA-256. The scan used the
current working copies of tracked files. It includes no untracked runtime
files, source code, CSV or TSV datasets, logs, or archive payloads.

The review combines a full-file text scan with editorial review of the
main entry points, experiment contracts, and likely superseded plans.
It extracted both ACFR PDFs and inspected worksheet XML for all three
workbooks. The role assignments for evidence and archived series use their
contents and bundle context. The review does not recalculate workbook
models, independently validate experimental claims, or provide a manual
line-by-line critique of every evidence attachment.

| Disposition | Documents |
|---|---:|
| Keep as evidence | 359 |
| Keep available | 151 |
| Keep in the archive | 30 |
| Review for supersession | 15 |
| Trim navigation | 5 |
| Reconcile links or authority | 5 |
| Candidate to archive after reconciliation | 1 |

The [next-session plan](NEXT_SESSION_PLAN.md) is the live queue and records
the remaining supersession and deduplication work. The [original December 3
plan](archive/NEXT_SESSION_PLAN_2026-12-03.md) is preserved verbatim. Five of
its proposed files are now written by `ReportingPass`. The separately
invoked `NigpLabelExtract` writes the NIGP labels. The open check is whether
the admitted report set has the files needed for the next AIM exercise.

The checksum scan found 21 byte-identical groups across 51 files, including
frozen architecture rules, repeated-run receipts and fixture inputs.
The ARM Q2 development directory now links to the duplicate README
preserved with the [evidence bundle](../data/test_evidence/q2_arm_development_20261117_v1/README.md).
The table above and TSV retain the review snapshot before these edits.

### Supersession decisions

All 15 candidates have a scope note. Their paths remain stable for historical references.

| Document | Disposition |
|---|---|
| [COST_GRAPH_DESIGN.md](../docs/COST_GRAPH_DESIGN.md) | Retain as dated cost-model design. Use the December CCP evidence for measured workload comparisons. |
| [IDENTITY_RECOVERY_V1_DESIGN.md](../docs/IDENTITY_RECOVERY_V1_DESIGN.md) | Retain the recovery design as legacy evidence. Use the opaque-IPID gates and current Track D status for new runs. |
| [MILM_DESIGN.md](../docs/MILM_DESIGN.md) | Retain as an AIM design and mechanism record. Use the next-session plan for the current exercise and evidence boundaries. |
| [PAPER_2_TRACK_C_INSERTION_DRAFT.md](../docs/PAPER_2_TRACK_C_INSERTION_DRAFT.md) | Retain as a parked manuscript draft. Track C status records the owner’s decision. |
| [PHASE_TWO_GENERATION_CKB_PROPOSAL.md](../docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md) | Retain as design history. Use QUICKSTART and the current synthetic launcher for repeatable execution. |
| [REPORTING_PASS_DESIGN.md](../docs/REPORTING_PASS_DESIGN.md) | Retain for the November expanded profile and fixture contract. The opaque-IPID topology and reporting lane gate govern the newer path. |
| [STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md](../docs/STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md) | Retain as a design backlog. Use the next-session plan for Phase 2 work. |
| [TEST_DESIGN.md](../docs/TEST_DESIGN.md) | Retain the original experiment definitions. Use the approved CCP pilot plan and current track status for the December workload and evidence. |
| [TEST_DESIGN_TRACK_C_BERKA.md](../docs/TEST_DESIGN_TRACK_C_BERKA.md) | Retain the frozen Track C protocol and results. Track C is parked. |
| [THREE_MODEL_EXPERIMENT_PLAN.md](../docs/THREE_MODEL_EXPERIMENT_PLAN.md) | Retain the November decisions. Use the live plan to freeze revised Q2 before the matched evaluation. |
| [ZENODO_ARCHIVE_PLAN.md](../docs/ZENODO_ARCHIVE_PLAN.md) | Retain as the November publication and metadata receipt. Use QUICKSTART for source acquisition. |
| [CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md](../docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md) | Retain the staged design and decisions. S3 and later run evidence in the AIM and CCP status pages govern implementation claims. |
| [CODEX_PHASE2_WORKING_LIST.md](../tracks/D-experiment/CODEX_PHASE2_WORKING_LIST.md) | Retain the owner-requested proposal journal in place. Use the next-session plan for current work. |
| [MEMBER_REPO_EDITING_PLAN_2026-11-14.md](../tracks/D-experiment/MEMBER_REPO_EDITING_PLAN_2026-11-14.md) | Retain as the manuscript handoff record. The current engineering queue is in the next-session plan. |
| [PHASE2_PLAN.md](../tracks/D-experiment/ccp/PHASE2_PLAN.md) | Retain the December 3 owner decisions and design context. Use CCP status for completed work and the next-session plan for the remaining sequence. |

### Duplicate dispositions

The ARM Q2 README was consolidated. The remaining 20 groups in the snapshot
are fixture-local inputs, configuration values, or evidence and launch snapshots.
Their copies stay with their consuming fixtures or independently retained receipts.

### Earlier catalog

[MILM design](MILM_DESIGN.md) defines the proposed typed metric and linked drill-down experiment.
Added2026-11-17: [Stream evolution and allocation feedback](STREAM_LAYER_EVOLUTION_AND_ALLOCATION_FEEDBACK_PLAN.md)
— design_only roadmap for layers03–05/99, reusable allocation iterations,
denominator drift, final verification and prospective AIM experiments.

Updated 2026-11-15 after `3085967`. Start at [the document map](README.md) for a
short reading path. This catalog covers tracked/non-ignored repository prose:
Markdown, HTML explainers and README/method text. It excludes raw `.txt` data,
logs/hashes/configuration, code, binary workbooks, ignored runtime trees, external
sources and archives. The [retired-plans index](archive/retired_plans_2026-11-15/README.md)
locates superseded plans and records the removed pointer paths.

**129 current prose documents inventoried.** Review depth carries forward the
previous review: **content** = read/revised for navigation and authority;
**sections** = opening, structure and selected passages; **inventory** = location/type
only. Newly added receipts are inventory-only here. No level implies independent
verification of all claims, external citations or commands. Long evidence bundles,
journals and protocol bodies were not all read end to end. The
[review receipt](COLLABORATOR_REVIEW_2026-11-15.md) records scope and limitations.
Preserving a document does not make its task list current.

## Current plans, contracts and method

| Document | Review depth |
|---|---|
| [docs/AGENTIC_ARCHITECTURE_GATES.md](AGENTIC_ARCHITECTURE_GATES.md) | content |
| [docs/BOB_METHOD_NOTE_CKB_EFFICIENCY.md](BOB_METHOD_NOTE_CKB_EFFICIENCY.md) | sections |
| [docs/CKB_LAYER_EXECUTION_MODEL.md](CKB_LAYER_EXECUTION_MODEL.md) | sections |
| [docs/COLLABORATOR_REVIEW_2026-11-15.md](COLLABORATOR_REVIEW_2026-11-15.md) | content |
| [docs/COMPONENT_PILOT_0304_CONTRACT.md](COMPONENT_PILOT_0304_CONTRACT.md) | content |
| [docs/CORPUS_ACCESS.md](CORPUS_ACCESS.md) | sections |
| [docs/CORPUS_RECORD_IDENTITY.md](CORPUS_RECORD_IDENTITY.md) | sections |
| [docs/CORPUS_SCHEMAS.md](CORPUS_SCHEMAS.md) | sections |
| [docs/COST_GRAPH_DESIGN.md](COST_GRAPH_DESIGN.md) | sections |
| [docs/DOCUMENT_CATALOG.md](DOCUMENT_CATALOG.md) | content |
| [docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md](GENEVAERS_CAPABILITY_GAP_REGISTER.md) | sections |
| [docs/IDENTITY_AUDIT_CONTRACT.md](IDENTITY_AUDIT_CONTRACT.md) | sections |
| [docs/IDENTITY_RECOVERY_V1_DESIGN.md](IDENTITY_RECOVERY_V1_DESIGN.md) | sections |
| [docs/MEASUREMENT_AND_LOGGING.md](MEASUREMENT_AND_LOGGING.md) | sections |
| [docs/PHASE_TWO_GENERATION_CKB_PROPOSAL.md](PHASE_TWO_GENERATION_CKB_PROPOSAL.md) | sections |
| [docs/README.md](README.md) | content |
| [docs/REFERENCE_ARCHITECTURE_MAP.md](REFERENCE_ARCHITECTURE_MAP.md) | sections |
| [docs/REPORTING_PASS_DESIGN.md](REPORTING_PASS_DESIGN.md) | content |
| [docs/RUNTIME_DATA_LAYOUT.md](RUNTIME_DATA_LAYOUT.md) | sections |
| [docs/SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md](SYNTHETIC_CONNECTED_PROCESS_STRATEGY.md) | sections |
| [docs/TEST_DESIGN.md](TEST_DESIGN.md) | sections |
| [docs/THREE_MODEL_EXPERIMENT_PLAN.md](THREE_MODEL_EXPERIMENT_PLAN.md) | sections |
| [docs/TRAINING_LANGUAGE_PILOT.md](TRAINING_LANGUAGE_PILOT.md) | sections |
| [docs/VA_ACCOUNTING_CLASSIFICATION.md](VA_ACCOUNTING_CLASSIFICATION.md) | sections |
| [docs/VA_DATA_MODEL_CONTRACT.md](VA_DATA_MODEL_CONTRACT.md) | sections |
| [docs/VERIFICATION_SESSION_PROTOCOL.md](VERIFICATION_SESSION_PROTOCOL.md) | sections |

## Dated evidence and fixture records

| Document | Review depth |
|---|---|
| [data/VAPOData_fixture/README.md](../data/VAPOData_fixture/README.md) | sections |
| [data/acfr_anchors/ACFR_FIXTURE_MANIFEST.md](../data/acfr_anchors/ACFR_FIXTURE_MANIFEST.md) | sections |
| [data/reference_history_research_20261115/research_method.txt](../data/reference_history_research_20261115/research_method.txt) | inventory |
| [data/synthetic/README.md](../data/synthetic/README.md) | sections |
| [data/synthetic/component_anchor_2012_v1/README.md](../data/synthetic/component_anchor_2012_v1/README.md) | inventory |
| [data/synthetic/component_pilot_0304_v1/README.md](../data/synthetic/component_pilot_0304_v1/README.md) | sections |
| [data/synthetic/connected_reporting_v1/README.txt](../data/synthetic/connected_reporting_v1/README.txt) | inventory |
| [data/synthetic/identity_recovery_v1/README.md](../data/synthetic/identity_recovery_v1/README.md) | sections |
| [data/synthetic/reclass_history_v1/README.txt](../data/synthetic/reclass_history_v1/README.txt) | inventory |
| [data/test_evidence/component_pilot_0304_20261115/README.md](../data/test_evidence/component_pilot_0304_20261115/README.md) | sections |
| [data/test_evidence/component_pilot_0304_20261115/anchor_preparation_2012/README.md](../data/test_evidence/component_pilot_0304_20261115/anchor_preparation_2012/README.md) | inventory |
| [data/test_evidence/component_pilot_0304_20261115/zero_key_projection/README.md](../data/test_evidence/component_pilot_0304_20261115/zero_key_projection/README.md) | inventory |
| [data/test_evidence/connected_views_checkpoint_20261115/README.md](../data/test_evidence/connected_views_checkpoint_20261115/README.md) | sections |
| [data/test_evidence/corpus_cleanup_20261115/README.txt](../data/test_evidence/corpus_cleanup_20261115/README.txt) | inventory |
| [data/test_evidence/corpus_runs/run_20261110_123303/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261110_123303/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261110_210721/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261110_210721/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261111_014229/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261111_014229/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261111_014229/gold/README.md](../data/test_evidence/corpus_runs/run_20261111_014229/gold/README.md) | sections |
| [data/test_evidence/corpus_runs/run_20261111_064052/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261111_064052/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_141215/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_141215/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_141607/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_141607/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_141827/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_141827/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_154718/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_154718/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_155156/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_155156/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_182856/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_182856/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261113_210544/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261113_210544/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261114_194233/ATTEMPT_STATUS.md](../data/test_evidence/corpus_runs/run_20261114_194233/ATTEMPT_STATUS.md) | sections |
| [data/test_evidence/corpus_runs/run_20261114_194233/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261114_194233/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261114_204428/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261114_204428/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261115_004220/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261115_004220/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261115_021550/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261115_021550/RUN_SUMMARY.md) | sections |
| [data/test_evidence/corpus_runs/run_20261115_031604/RUN_SUMMARY.md](../data/test_evidence/corpus_runs/run_20261115_031604/RUN_SUMMARY.md) | inventory |
| [data/test_evidence/gold_copy_20261114/README.md](../data/test_evidence/gold_copy_20261114/README.md) | sections |
| [data/test_evidence/identity_audit_20261114/README.md](../data/test_evidence/identity_audit_20261114/README.md) | sections |
| [data/test_evidence/identity_recovery_20261114/README.md](../data/test_evidence/identity_recovery_20261114/README.md) | sections |
| [data/test_evidence/intel_preflight_20261113/README.md](../data/test_evidence/intel_preflight_20261113/README.md) | sections |
| [data/test_evidence/reclass_history_v1_20261115/README.txt](../data/test_evidence/reclass_history_v1_20261115/README.txt) | inventory |
| [data/test_evidence/reporting_20261113/README.md](../data/test_evidence/reporting_20261113/README.md) | sections |
| [data/test_evidence/reporting_corpus_20261114/README.md](../data/test_evidence/reporting_corpus_20261114/README.md) | sections |
| [data/test_evidence/run2_orchestration_test_20261111/RUN_SUMMARY.md](../data/test_evidence/run2_orchestration_test_20261111/RUN_SUMMARY.md) | sections |
| [docs/tds-evidence/paper-1-rev2-ledger-lab/01-measured-results-summary.md](tds-evidence/paper-1-rev2-ledger-lab/01-measured-results-summary.md) | sections |
| [docs/tds-evidence/paper-1-rev2-ledger-lab/02-mix-cost-curve-model.md](tds-evidence/paper-1-rev2-ledger-lab/02-mix-cost-curve-model.md) | sections |
| [docs/tds-evidence/paper-1-rev2-ledger-lab/04-one-page-explainer.html](tds-evidence/paper-1-rev2-ledger-lab/04-one-page-explainer.html) | inventory |
| [docs/tds-evidence/paper-1-rev2-ledger-lab/05-limits-and-phase2-roadmap.md](tds-evidence/paper-1-rev2-ledger-lab/05-limits-and-phase2-roadmap.md) | sections |
| [docs/tds-evidence/paper-1-rev2-ledger-lab/RATE_SOURCES.md](tds-evidence/paper-1-rev2-ledger-lab/RATE_SOURCES.md) | sections |
| [docs/tds-evidence/paper-1-rev2-ledger-lab/README.md](tds-evidence/paper-1-rev2-ledger-lab/README.md) | sections |
| [docs/tds-evidence/paper-2-rev1-ledger-lab/01-three-model-experiment-design.md](tds-evidence/paper-2-rev1-ledger-lab/01-three-model-experiment-design.md) | sections |
| [docs/tds-evidence/paper-2-rev1-ledger-lab/02-aim-test-suite-results.md](tds-evidence/paper-2-rev1-ledger-lab/02-aim-test-suite-results.md) | sections |
| [docs/tds-evidence/paper-2-rev1-ledger-lab/03-gold-data-ground-truth-validation.md](tds-evidence/paper-2-rev1-ledger-lab/03-gold-data-ground-truth-validation.md) | sections |
| [docs/tds-evidence/paper-2-rev1-ledger-lab/04-limits-and-phase2-roadmap.md](tds-evidence/paper-2-rev1-ledger-lab/04-limits-and-phase2-roadmap.md) | sections |
| [docs/tds-evidence/paper-2-rev1-ledger-lab/README.md](tds-evidence/paper-2-rev1-ledger-lab/README.md) | sections |

## Entry points and session discipline

| Document | Review depth |
|---|---|
| [AGENTS.md](../AGENTS.md) | content |
| [CONTRIBUTOR_ONBOARDING.md](../CONTRIBUTOR_ONBOARDING.md) | content |
| [LEDGER_LAB_OVERVIEW.md](../LEDGER_LAB_OVERVIEW.md) | content |
| [PUBLICATION_AUDIT_SCOPE.md](../PUBLICATION_AUDIT_SCOPE.md) | content |
| [QUICKSTART.md](../QUICKSTART.md) | content |
| [README.md](../README.md) | content |
| [SESSION_HANDOFF.md](../SESSION_HANDOFF.md) | content |
| [STATUS.md](../STATUS.md) | content |
| [TODO.md](../TODO.md) | content |

## Evidence ledgers and dated syntheses

| Document | Review depth |
|---|---|
| [docs/COMPANION_BASELINE_RECORD_2026-11-12.md](COMPANION_BASELINE_RECORD_2026-11-12.md) | sections |
| [docs/CORPUS_FINDINGS.md](CORPUS_FINDINGS.md) | sections |
| [docs/CURRENT_RESULTS.md](CURRENT_RESULTS.md) | sections |
| [docs/EXPERIMENT_STATE_2026-11-11.md](EXPERIMENT_STATE_2026-11-11.md) | content |
| [docs/IDENTITY_AUDIT_FINDINGS_2026-11-14.md](IDENTITY_AUDIT_FINDINGS_2026-11-14.md) | sections |
| [docs/SUPPLIER_DIRECTORY_SNAPSHOT.md](SUPPLIER_DIRECTORY_SNAPSHOT.md) | sections |
| [docs/VA_AUDITED_AND_PUBLIC_DATA_SURVEY_2026-11-12.md](VA_AUDITED_AND_PUBLIC_DATA_SURVEY_2026-11-12.md) | sections |
| [docs/VENDOR_IDENTITY_INVESTIGATION.md](VENDOR_IDENTITY_INVESTIGATION.md) | sections |
| [docs/VERIFICATION_AUDIT_REGISTER.md](VERIFICATION_AUDIT_REGISTER.md) | sections |

## Footnote candidate

| Document | Review depth |
|---|---|
| [docs/PAPER_2_TRACK_C_INSERTION_DRAFT.md](PAPER_2_TRACK_C_INSERTION_DRAFT.md) | sections |
| [docs/TEST_DESIGN_TRACK_C_BERKA.md](TEST_DESIGN_TRACK_C_BERKA.md) | sections |
| [tracks/C-berka/STATUS.md](../tracks/C-berka/STATUS.md) | content |

## Historical design and run experience

| Document | Review depth |
|---|---|
| [docs/FULL_CORPUS_RUN_CHECKLIST.md](FULL_CORPUS_RUN_CHECKLIST.md) | sections |
| [docs/LEDGER_LAB_ONE_PAGE_EXPLAINER.html](LEDGER_LAB_ONE_PAGE_EXPLAINER.html) | inventory |
| [docs/RESEARCH_OBJECTIVES.md](RESEARCH_OBJECTIVES.md) | sections |
| [docs/TDS_vs_IL_architecture.md](TDS_vs_IL_architecture.md) | content |
| [docs/VA_Data_Layouts_and_Specs.md](VA_Data_Layouts_and_Specs.md) | sections |
| [docs/ZENODO_ARCHIVE_PLAN.md](ZENODO_ARCHIVE_PLAN.md) | sections |

## Layer ownership and scaffolds

| Document | Review depth |
|---|---|
| [01-transformation/README.md](../01-transformation/README.md) | content |
| [01-transformation/are/README.md](../01-transformation/are/README.md) | content |
| [02-foundation/README.md](../02-foundation/README.md) | content |
| [03-instrument-ledger/README.md](../03-instrument-ledger/README.md) | content |
| [04-engines/calculation_engines/README.md](../04-engines/calculation_engines/README.md) | content |
| [05-perspectives/README.md](../05-perspectives/README.md) | sections |
| [05-perspectives/engine/README.md](../05-perspectives/engine/README.md) | content |
| [05-perspectives/fixtures/README.md](../05-perspectives/fixtures/README.md) | content |
| [05-perspectives/rules/README.md](../05-perspectives/rules/README.md) | content |
| [05-perspectives/schemas/README.md](../05-perspectives/schemas/README.md) | content |
| [05-perspectives/specs/README.md](../05-perspectives/specs/README.md) | content |
| [05-perspectives/tests/README.md](../05-perspectives/tests/README.md) | content |
| [05-perspectives/view_engine/README.md](../05-perspectives/view_engine/README.md) | content |
| [99-interpretation/CKB_VIEW_QUERY_PROTOTYPE.md](../99-interpretation/CKB_VIEW_QUERY_PROTOTYPE.md) | sections |
| [99-interpretation/README.md](../99-interpretation/README.md) | sections |

## Primary experiment and workstreams

| Document | Review depth |
|---|---|
| [tracks/D-experiment/COMPARISON_PLAN.md](../tracks/D-experiment/COMPARISON_PLAN.md) | content |
| [tracks/D-experiment/MEMBER_REPO_EDITING_PLAN_2026-11-14.md](../tracks/D-experiment/MEMBER_REPO_EDITING_PLAN_2026-11-14.md) | sections |
| [tracks/D-experiment/STATUS.md](../tracks/D-experiment/STATUS.md) | content |
| [tracks/D-experiment/aim/STATUS.md](../tracks/D-experiment/aim/STATUS.md) | content |
| [tracks/D-experiment/ccp/STATUS.md](../tracks/D-experiment/ccp/STATUS.md) | content |

## Research reasoning and assessments

| Document | Review depth |
|---|---|
| [tracks/D-experiment/CKB_REVIEW_2026-11-12.md](../tracks/D-experiment/CKB_REVIEW_2026-11-12.md) | sections |
| [tracks/D-experiment/CODEX_PHASE2_WORKING_LIST.md](../tracks/D-experiment/CODEX_PHASE2_WORKING_LIST.md) | sections |
| [tracks/D-experiment/CODEX_REFLECTIONS.md](../tracks/D-experiment/CODEX_REFLECTIONS.md) | sections |
| [tracks/D-experiment/MONOGRAPH_READING_2026-11-13.md](../tracks/D-experiment/MONOGRAPH_READING_2026-11-13.md) | sections |
| [tracks/D-experiment/PAPER2_ASSESSMENT_2026-11-12.md](../tracks/D-experiment/PAPER2_ASSESSMENT_2026-11-12.md) | sections |
