# Ledger Lab

Ledger Lab is an open research project on the cost and reliability of financial
inquiry. It tests whether a financial system can preserve enough business detail
to answer questions people did not anticipate when they designed the ledger,
and do so at a practical cost.

The AI research extends that question. Can an AI propose a relationship worth
investigating, test a change to an accounting rule, and use the reconciled result
to decide what to examine next? Can it distinguish what happened, what follows
under a proposed rule, and what the evidence leaves uncertain?

Ledger Lab is the Apache-2.0 research successor to the Universal Ledger proof
of concept. It uses Virginia public financial records and small fixtures, with
controlled synthetic cases under development. The prototype has reproduced
selected financial and reporting outputs at scale. The minimum-cost hypothesis
and the broader AI inquiry hypothesis remain open. Full historical inputs are
supplied separately from Git.

## Start here

- [Plain-English overview](LEDGER_LAB_OVERVIEW.md) introduces the research through an allocation example.
- [Current status](STATUS.md) defines the core terms and links to the [primary Track D experiment](tracks/D-experiment/STATUS.md) and its [cost](tracks/D-experiment/ccp/STATUS.md) and [AI](tracks/D-experiment/aim/STATUS.md) workstreams.
- The [contributor guide](CONTRIBUTOR_ONBOARDING.md), [quickstart](QUICKSTART.md), and [document map](docs/README.md) cover contributions, fixture runs, and technical references.

The [archived project brief](docs/archive/PROJECT_BRIEF_PRE_READABILITY_2026-11-15.md)
and older experiment plans preserve the history of the research, including
earlier protocols and failed approaches. Use the current status pages to find
the latest evidence and its limitations.

## Clean repo / canonical archive start state

New users should start from a clean repository checkout and a clean external data root. Do not mix
an old generated `data/` tree, a previous download directory, or a partially populated raw-data
workspace with a fresh clone. The historical source archive is deliberately external to Git; the
repository is a reproducible measurement environment, not a place where downloaded raw files are
stored as project content.

In dataset names, FY means fiscal year. The corpus is archived on Zenodo in five records: the parent
[10.5281/zenodo.23846362](https://doi.org/10.5281/zenodo.23846362) (eVA purchase orders (PO), budget, metadata; 47
files) and four Virginia Auditor of Public Accounts (APA) records (expenditure and revenue,
FY2003–FY2009 and FY2010–FY2016; 84 files
each). The parent alone lacks the monthly APA files. To restore a clean external data root with
SHA-256 verification, run `bash scripts/download_corpus_zenodo.sh --data-root <dir outside the
repo>`; record IDs and test status are in
[`docs/RUNTIME_DATA_LAYOUT.md`](docs/RUNTIME_DATA_LAYOUT.md).

### Synthetic source preparation and corpus execution

Reuse an existing verified download when it is already available. Synthetic
source generation is preparation outside the measured corpus run. It produces
fictional source records, reference and assignment tables, and input manifests.
The generator configuration defines the generated fiscal years and population.

```bash
bash scripts/run_phase2_corpus.sh --generate-only \
  --config /absolute/path/to/generation-config.csv \
  --out /absolute/path/to/new-synthetic-run
```

This mode stops after source checks and writes `STATUS=generated`. The next
corpus run starts from the committed `inputs/` after checking the generation
and assignment manifests. The measured financial path includes the Scala
transformation of those inputs into SJEs wherever that process requires
them. The selected materialization profile determines whether SJEs are
persisted or passed directly to the next process. AIM consumes the committed
corpus outputs after financial and reporting controls pass.

For the opaque-identity synthetic corpus path, pass the committed `inputs/`
as `run_full_corpus.sh --root`, supply its sibling
`generated_input_sha256.txt` with `--generatedInputReceipt`, and pass the frozen
literal-to-opaque registry with `--identityMap`. Use `--ttlType B` and the
configured synthetic fiscal years. The launcher verifies the generated
financial inputs before admission and reconciles the resulting journal pairs
to source lineage before reporting completion.

For AIM reporting on committed monthly `--ilLayout expanded` outputs, pass
the fiscal-year directories to `scripts/run_reporting.sh`. Use
`--inputOrder expanded-il` with the generated vendor, contract, and remitter
dimensions. The report verifies the posted ledger checksums as it reads the
balances and publishes its output only after extract and reduce complete.
The generated contract dimension begins with `ipid,contract_id` and
arrives in that order for the same k-way merge.

```bash
bash scripts/run_reporting.sh --inputOrder expanded-il \
  --inPaths "$corpus_output/FY31,$corpus_output/FY32" \
  --outPath "$new_aim_report" \
  --refPath "$generated_inputs" \
  --vendorMaster "$generated_inputs/VendorMaster.csv" \
  --contractDimensions "$generated_inputs/ContractDimension.csv" \
  --remitterDimensions "$generated_inputs/RemitterDimension.csv"
```

## Research Questions

- How do compute, retained data, and reconciliation obligations change as capabilities and
  materialization are added?
- Can an instrument-anchored ledger joined to effective-dated attributes answer specified reporting
  questions without maintaining a separate balance store for each reporting cut?

These are hypotheses to evaluate with comparable workloads, explicit controls, and reproducible
measurements. See [99-interpretation](99-interpretation/README.md) for how results should be
interpreted and what the evidence must contain.

The current Virginia (VA) source-model contract is documented in
[docs/VA_DATA_MODEL_CONTRACT.md](docs/VA_DATA_MODEL_CONTRACT.md). It is derived from the VA
source workbook preserved in the Sharealedger conceptual-model repository. For current research sequencing use [Track D](tracks/D-experiment/STATUS.md);
[the Phase 1 objectives](docs/RESEARCH_OBJECTIVES.md) preserve test IDs, thresholds
and design history rather than the current run queue.

## Strategic Boundary

Ledger Lab is the minimum-cost-curve research and measurement repository. It is not the
generalized GenevaERS execution engine and must not grow into a replacement for that project.
The Scala VA implementation is a domain prototype and historical baseline used to test financial
contracts, materialization choices, controls, and cost hypotheses.

The GenevaERS organization owns the generalized execution substrate: Workbench metadata authoring,
Run-Control Apps, the Java/Performance Engine, Common Key Buffer (CKB) read/lookup/write
extensions, DevOps, demos, and
documentation. Future Ledger Lab workloads may be translated into GenevaERS metadata and run
through those repositories, but engine implementation belongs there.

Sharealedger is the intended future home for open ERP financial metadata and configuration: event
definitions, Accounting Rules Engine (ARE) rules, instrument/Contract Attributes Record
(CAR) structures, effective-dated references, calculation-engine
definitions, perspectives, and workload manifests. Ledger Lab supplies measured research fixtures
and evidence for those configurations; it does not become the ERP runtime.

The cost-curve experiment does not use Spark, Vagrant, Play, or Derby. Spark does not provide the
required CKB contract for multiple structured files co-located by common key, nor does it inherit
pre-sorted-file order without repartitioning and resorting. Vagrant, Play, and Derby are historical
prototype infrastructure, not experiment substrates. PostgreSQL may serve as an optional landing
and access layer for retained event copies or view outputs, but it is not an integral part of the
measured CKB cost path.

---

## Architecture and Status

The 01–05 directories describe logical ownership, not a promise of five processes or five passes.
The current VA implementation predates this organization and combines responsibilities. A legacy
process that resembles a target layer does not mean that layer's generalized implementation exists.

| Area | Intended responsibility | Current status |
|---|---|---|
| [01 Transformation](01-transformation/README.md) | Normalize source records and emit traceable Standard Journal Entry (SJE) partitions, whose journal groups balance. | Contract documented; the VA transform is combined with sorting in the existing Scala path. |
| [02 Foundation](02-foundation/README.md) | Sort contracts, CKB mechanics, state application, and controls. | Current physical VA engine and orchestration live under `02-foundation/va_pipeline/` and `scripts/`. |
| [03 Instrument Ledger](03-instrument-ledger/README.md) | Preserve canonical journal history and instrument-level state. | Represented by the current VA journal and LDGR files; not a separate processing application. |
| [04 Engines](04-engines/calculation_engines/README.md) | Read SJE structures and emit balanced, traceable SJE structures. | Target boundary is documented; generalized engine implementation is not complete. |
| [05 Perspectives](05-perspectives/README.md) | Aggregate selected ledger and engine outputs into domain views. | Legacy VA aggregation exists; the generalized perspective engine is a design scaffold. |
| [99 Interpretation](99-interpretation/README.md) | Interpret completed or partial run evidence for researchers. | First canonical evidence producers and automatic report hook exist for fixture workloads; generalized reporting remains planned. |

For execution topology, sort boundaries, and process memory contracts, see
[CKB_LAYER_EXECUTION_MODEL.md](docs/CKB_LAYER_EXECUTION_MODEL.md). The planned evidence records are
defined in [MEASUREMENT_AND_LOGGING.md](docs/MEASUREMENT_AND_LOGGING.md); they are not all emitted
by the current runners.

## Where Things Live

- `02-foundation/va_pipeline/`: current Scala implementation of the Virginia research baseline.
- `02-foundation/sort_specs/`: external-sort contracts used by the Scala pipeline.
- `data/`: small sanitized fixtures and rule/view configuration; full historical inputs are external.
- `scripts/`: Bash orchestration plus Python data preparation and post-run utilities.
- `docs/`: architecture decisions, data contracts, measurement design, and historical specifications.
- `99-interpretation/`: first terminal post-run interpretation and automatic report hook for emitted evidence bundles.

---

## Technology Stack

| Layer | Technology | Why |
|---|---|---|
| Financial processing | **Scala 2.12.18** | Mainline accounting, state, engines, and perspective calculations stay in the measured Scala path. |
| Orchestration | **Bash** | Orders bounded processes, moves declared partitions, and handles exits. |
| Post-run inspection | **Python 3** | May inspect and summarize evidence; must not replace financial processing. |
| Database infrastructure | **PostgreSQL** | JDBC driver is in the build; the planned Step 5 database execution is not implemented. |
| Build | **sbt 1.10.11** | Version pinned in the VA subproject. |

Spark-dependent sources remain excluded from the default build. A logical layer is not a language,
process, or pass; see [AGENTS.md](AGENTS.md) for the technology boundaries.

---

## Quick Start

### Prerequisites

- JDK 21 is the locally validated toolchain; the Windows Git Bash fixture passed on 2026-11-28,
  while full-corpus Windows validation remains pending.
- sbt 1.10.11 is pinned in `02-foundation/va_pipeline/project/build.properties`.
- No PostgreSQL server is needed to compile the current VA application. The PostgreSQL-backed
  Step 5 design is not yet implemented.

### Compile

```bash
cd 02-foundation/va_pipeline
sbt -batch compile
cd ../..
```

To inspect the legacy VA runner options without starting a data run:

```bash
bash scripts/run_pipeline.sh --help
```

### Data and Runtime

The checked-in `data/` directory contains sanitized examples such as
`FY03q1exp_small.txt`, `VendorMaster.csv`, and the small rule/view fixtures. Full historical VA
files are not in Git. Their external directory contract is documented in
[RUNTIME_DATA_LAYOUT.md](docs/RUNTIME_DATA_LAYOUT.md).

Run `bash scripts/run_repo_fixture_smoke_test.sh` for a repository-only Steps 2 and 3 runtime
check. It stages the small fixture under the filenames expected by the legacy runner, writes to a
temporary directory, and verifies a balanced ledger. The build and fixture checks are functional
smoke tests, not scale or architecture validation.

For the intended architecture and its current implementation status, start with
[Architecture and Status](#architecture-and-status). For evidence requirements, see
[99-interpretation](99-interpretation/README.md).

---

## Current VA Workload Profiles

These descriptive profiles explain what the existing VA implementation can run. The versioned
research taxonomy and interpretation contract live in
[99-interpretation](99-interpretation/README.md).

| Workload profile | Current VA workload | Evidence question |
|---|---|---|
| Instrument-state baseline | Convert source expenditure to balanced journal events, order them for posting, and produce instrument-level balances. | Are source-to-ledger records balanced and reconstructible, and what baseline resources do they require? |
| Attribute-derived reporting | Aggregate ledger balances with configured VendorMaster/CAR attributes. | Which configured reporting cuts are supported, what controls reconcile them, and what additional storage is materialized? |
| Temporal treatments | Produce budget/variance outputs and apply effective-dated instrument reclassification through balanced generated events. | Does the run preserve history and lineage while applying dated changes, and what work do these treatments add? |
| Integrated financial close | Exercise allocation, consolidation/elimination, and final contra reconciliation around the same ledger. | Which controls and capabilities work together, and which stages had meaningful input rather than a no-op? |

These profiles describe legacy VA job compositions, not the target process topology. Running the
existing view or reclassification code does not establish that the generalized 04 Engine or 05
Perspective implementations are complete. Checked-in fixtures support functional and control-flow
tests; cost conclusions require comparable runtime-data runs with the required evidence.

---

## Output Files

The legacy VA runner may write compatibility outputs such as:

| File | Contents |
|---|---|
| `data/output/LDGR{year}.csv` | Instrument Ledger — one balance row per vendor per period |
| `data/pivot_results.csv` | Legacy pivot experiment calculations |
| `data/pipeline_log.csv` | Compatibility per-step log |

These compatibility files do not replace the canonical evidence described in
[MEASUREMENT_AND_LOGGING.md](docs/MEASUREMENT_AND_LOGGING.md). Derived ratios quantify the declared
model; they are not, by themselves, measured rebuilds or proof of universal reporting coverage.

---

## Contributing

Contributions welcome. Start with the [01–05 layer READMEs](#architecture-and-status),
[CKB execution model](docs/CKB_LAYER_EXECUTION_MODEL.md), and [agent rules](AGENTS.md). Older
Universal Ledger design documents describe historical implementation proposals and should not be
treated as current implementation status.

New contributors should start with [CONTRIBUTOR_ONBOARDING.md](CONTRIBUTOR_ONBOARDING.md), which
explains what exists, what does not, and what the first work items are.

Key invariants:
1. All mainline Steps 2–9 must remain Scala
2. All sort operations must use `SortEngine` with a `.sortspec` file — no hardcoded sort keys
3. All streaming operations must be O(1) memory — no loading of full files into memory

Sign-off required per the DCO:

```
git commit -s
```

---

## License

Apache 2.0 — see [LICENSE](LICENSE).
