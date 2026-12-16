# Ledger Lab Agent Rules

These rules apply to every AI agent and contributor working in this repository.

## Language Boundaries

### Scala: Mainline Engine

Scala is the code base for all mainline financial processing. Use Scala for:

- source-to-SJE transformation and the ARE;
- Universal Journal and Instrument Ledger processing;
- CKB sorting/application contracts;
- generated SJE engines;
- step-ups, allocations, FTP, reserves, revaluation, consolidation, and eliminations;
- perspective aggregation and view generation when it is part of the measured engine;
- control totals that are produced as part of financial processing.

Do not replace Scala engine work with Python, Bash, PowerShell, JavaScript, notebooks, or another runtime. Code-generation speed is never an engine-design criterion. Correct architecture, reproducibility, scale behavior, and measured runtime are the criteria.

### Bash: Stable Orchestration

Bash is the stable scripting language for pipeline orchestration. Use Bash for:

- ordered job control;
- process configuration;
- file and partition movement;
- exit-code handling;
- workload sequencing and admission control;
- invoking compiled Scala process components through established build/entry-point contracts;
- connecting bounded Scala processes with ordered streams, named pipes, or declared partition files;
- stable laptop and batch execution interfaces.

Do not put financial logic, accounting rules, CKB behavior, view calculations, or engine algorithms in Bash. Do not introduce PowerShell or another platform-specific runtime for pipeline orchestration.

Bash orchestration may invoke compiled Scala engine processes, but must not embed Scala logic,
generate ad hoc Scala programs, or become a second implementation of the engine. The mainline
engine is a Scala process topology, not necessarily one monolithic Scala application.

### Python: Editing and Ad Hoc Operations Only

Python is not acceptable for mainline financial flow. It may be used only for:

- editing or generating configuration and fixture files;
- data inspection and one-off research analysis;
- repository audits and migration utilities;
- append-only ad hoc metrics/logging where the result is not part of the measured financial engine;
- test-data preparation and sanitization.

Python must not read source transactions and perform accounting, posting, CKB, step-up, calculation-engine, or perspective-processing work in place of Scala. A Python implementation of an engine invalidates the cost experiment because it measures a different substrate.

**GenevaERS simulation rule:** This codebase simulates a GenevaERS production deployment where
Scala = GenevaERS (the high-efficiency mainline engine). Before writing any Python, the agent
must ask: "could this work be done in Scala (i.e. GenevaERS) instead?" The goal is to push as
much computation as possible into the Scala/GenevaERS layer before falling back to Python. Python
is the last resort for work that is genuinely post-engine (statistical fitting on bounded summary
tables), not the first choice for any analytical task.

**Owner approval required before writing Python, except for document editing:** The agent must
describe the proposed Python work and explicitly receive owner approval before writing any new
Python script or adding Python logic to an existing script. Do not write Python code
speculatively and ask for review afterward. **Exception (owner decision 2026-12-15, broadened the
same day):** Python (including one-off commands) is acceptable without approval for editing
documents, text files and source code (markdown, handoffs, plans, receipts, configuration text,
and Scala, Bash and other code). This exception covers editing files only. It does not cover
reading or transforming transactions, ledgers, views or any financial data; any use of Python on
data still needs owner approval first.

## Test Corpus: Virginia Supplemented by Synthetic Data

Every new experiment run in every phase uses the declared test corpus: the real
Virginia corpus (FY2003–FY2016) **supplemented by** declared synthetic
populations. Virginia supplies realism and prevalence. The synthetic
supplement supplies cases with known ground truth that a real corpus cannot.
Keep the two populations separate in provenance, and never report a synthetic
result as a finding about real vendors, agencies or institutions.
Before launch, verify the Virginia input manifests and the synthetic
generation and assignment manifests. Confirm that the invoked financial or
reporting process consumes the matching prepared inputs or their verified
committed outputs. Record those identities in the launch receipt. If either
input set is unavailable, resolve the gap before launch. Earlier raw Virginia
runs and earlier synthetic-only runs are retained as historical evidence; they
are not the baseline for new AIM work.

### Full-Corpus (MILM) Enrichment Model — owner decision 2026-12-15

This section governs full-corpus MILM runs. It does not change the CCP
cost-curve runs, which remain the final period-over-period evidence for CCP;
do not alter them to match this model. The full-corpus configuration takes the
CCP-era changes and makes them permanent for larger, more varied environments.

For full-corpus MILM runs the corpus is **enriched Virginia**:

1. Virginia is the source and the spine. No generator step edits the amount or
   any observed field of an original transaction. Original rows that have a
   real party (for example vendor payments and POs) enter the engine unchanged.
   Original rows with **no real party** (payroll, tax and deed revenue that
   collapse to the placeholder instrument `0000000000`) do not enter the engine.
   They are carried in a **replacement audit file** and replaced by generated
   rows with stable generated identities (item 7). This keeps the placeholder
   instrument from becoming a single-IPID skew point.
2. Variability is derived from Virginia: fit to the real data, then generate.
3. Totals tie to the declared roll-up and control sources already chosen in
   the repository. Do not change those tie-out decisions without owner approval.
4. Enrichment may **add synthetic transaction rows**, including positive and
   negative amounts, so that the data ties to higher-level totals and gains the
   richness the analysis needs. Added rows are balanced SJE.
5. Enrichment may add fields (attributes) to original or added rows. Each such
   field is marked observed, derived, imputed or invented.
6. There is no cap on the number of synthetic rows. Volume is set by what the
   environment needs, not by the Virginia row count. A total near 130 million
   transactions against about 100 million Virginia transactions is acceptable.
   Do not shrink a synthetic population to a fixed small size (for example
   40,000 components) without a stated reason.
7. **Traceability is a hard requirement.** Every generated row and every
   non-observed field carries a flag, and every added row carries its
   generating rule and seed. The replacement audit file holds one row per
   replaced original row: source file and row identity, a hash (or copy) of the
   full original row, the original amount, the replacement ids and amounts, and
   the generating rule and seed. Each generated SJE carries its audit-row key.
   Two controls are required for each enrichment build, run in Scala:
   (a) the replacements for each original row sum to its amount, so totals by
   agency, object, source and month tie to the posted control totals, with a
   deliberately broken fixture that must fail; and (b) the audit file plus the
   unchanged real-party rows reproduce the original Virginia transactions and
   control totals exactly. Where rows are only added (not replacing an
   original), filtering out generated rows must also leave the originals.

The provenance separation in the preceding section now operates at the **row
and field level** inside one corpus, not as two separate invocations. A result
that depends on a generated row or non-observed field is not a finding about
real vendors, agencies or institutions. Where a plan needs a real-only result,
run the same engine with generated rows filtered out. The AIM Blindness Rule
applies unchanged to the enrichment generator, its rules and its truth
sidecars.

### AIM Blindness Rule (two modes of work)

The only thing protected is that processes which build MILM learners do not
learn where planted or generated structure came from. Every session works in
exactly one of two modes. Record the mode in the handoff entry.

**Mode 1: Build.** Corpus generation (including CCP), the engine, posting,
reporting, generator and enrichment work, **implementation of views**, and the
evaluation step that reads truth after predictions are frozen. Mode 1 is open
to everything: generator source and configs, truth sidecars, restricted
documents, run plans.

**Mode 2: Learn.** Anything that picks up reporting outputs and uses them:
feature builders, labels, test cases, selection or split rules, scoring
scripts, models, thresholds, learner inputs, and the **design** of views that
learners consume. Mode 2 is closed to the generator and its internals. It must
not open:

- generator and enrichment source and configuration (for example
  `PhaseTwoCorpus`, `PhaseTwoCalibration`, `PhaseTwoLifecycle`, `AimStructure*`,
  `Synthetic*Prep`, `ReassignedRouting`, generation configs,
  `structure_manifest.csv`);
- truth sidecars under `private/` (for example `aim_truth_v3/`,
  `event_truth.csv`, `employee_truth.csv`, `remitter_truth.csv`);
- documents that state planted mechanisms, effect sizes, pair rules, wording
  groups, exit classes or archetypes, including `docs/restricted/`,
  `docs/AIM_GENERATOR_V3_GATE.md`, `docs/AIM_RUN_PLAN.md`,
  `docs/PHASE_TWO_AIM_CORPUS_REQUIREMENTS.md`,
  `docs/SOURCE_DATA_GAPS_AND_CONTEXT_20261201.md`,
  `docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md`,
  `docs/tds-evidence/phase2-generation-paper3/README.md`,
  `tracks/D-experiment/aim/` gate documents (`EVA_SOURCE_PREP_GATE.md`,
  `SYNTHETIC_SOURCE_POPULATIONS_GATE.md`, `AIM_V1_ADMISSION_GATE.md`,
  `AIM_REPORTING_LANE_GATE.md`), the mixed documents
  `tracks/D-experiment/Q2_DEVELOPMENT_2026-11-29.md` and
  `CODEX_REFLECTIONS.md`, and the truth-aware
  `AimRetentionCheck.scala`. These are examples of mechanism content, not the
  rule; apply the rule to any file that states it.

Mode 2 works from committed outputs (views, ledgers, reports), the declared view
and column contracts (`docs/AIM_VIEW_CONTRACT.md`), and a frozen test protocol
that states arms, splits and thresholds but not mechanisms. `STATUS.md`,
`RESEARCH_ORIENTATION.md` and `SESSION_HANDOFF.md` are required reading and
carry pointers only. `TODO.md`, `data/external/README.md` and
`tracks/D-experiment/aim/STATUS.md` hold historical entries marked MIXED; treat
them as history and stop at mechanism detail. A mode 2 session that finds
mechanism detail in a document it was allowed to read stops and reports the
leak.

**Views.** A new view is designed in mode 2 and implemented in mode 1. The
design is a written column and control specification with no mechanism detail.
The mode 1 implementer builds the specification as written and does not add,
drop, rename or tune columns on its own. Any change returns to mode 2 as a
revised specification.

**One mode per session.** A session that has done mode 1 work (including reading
generator internals) must not then do mode 2 work: it must not build labels,
cases, scorers or learners. Truth is read only by an evaluation step (mode 1)
after predictions are frozen and written to a hash-checked file. Where a plan
needs truth to choose evaluation membership, a separate evaluation step does so
and hands over only the resulting identifiers.


## Elapsed Time Is Always a Priority

### Preserve Parallelism Through the Flow

Maintain the maximum useful parallelism through the end of each flow.
Carry independently runnable partitions through each stage under the shared
CPU, memory, and storage budget. Any design or configuration that collapses
available partition parallelism, including a single-worker fan-in or a global
barrier that delays independent work, requires explicit owner approval before
implementation or launch. Record the affected stage, the dependency or
resource constraint, and the approved worker count and scope in the pass plan.
Apply this rule to extract, sort, reduce, and downstream consumers.

For views spanning IPID partitions, follow the [view delivery
contract](docs/CKB_LAYER_EXECUTION_MODEL.md#views-across-ipid-partitions).

Minimize end-to-end wall-clock time for the workload while preserving financial
correctness, lineage, bounded resources, and measurement comparability. Before
designing, changing, or launching a multi-stage or multi-partition workload, the
agent must answer two questions. **What is on the critical path? What can start
before the whole upstream stage finishes?** The agent owns this review.

- Trace producers, consumers, partition commit points, and global barriers.
  Start each independent job when its required inputs commit. Keep a global
  barrier only where the downstream job requires the full input set.
- Look first for pass fusion, streaming handoffs, and reuse of verified immutable
  inputs. Then schedule independent jobs concurrently under shared CPU, memory,
  and disk/spill admission. Preserve work that the experiment explicitly prices.
- For each material serial stage, state the actual dependency or resource
  constraint that justifies serialization. Check partition skew and shared
  storage before choosing worker counts.
- Verify the outcome with comparable wall-clock measurements and unchanged
  financial controls. Record stage overlap and the resources used. Label
  unmeasured speedups as hypotheses.

For example, each year's reporting sort can start after that year's posting
commit. Cross-year vendor range selection waits for all the sorted partitions.

## Measurement Integrity

### Corpus Launch Gate: Account for Physical Passes

Before launching a changed corpus or cost-curve configuration, compare its
actual invocation with the accepted pass plan. Trace the selected Bash
branches through the pinned Scala entry points, including admission, controls,
reporting, and any selected post-processes. For every transaction- or
ledger-detail pass, record the producer, consumer, input and key order, full
reads, sorts and spill files, output or receipt, and the commit it waits for.
Record separately any additional full-file verification reads and barriers.

Every new physical pass requires explicit owner approval before it is added or
run. This applies to all workflow stages, controls, and launch variants.
Record the specific pass and the owner's approval in the pass plan. Show why
an existing ordered pass, committed receipt, or bounded summary cannot satisfy
the requirement and identify the expected cost. A final merge delivered as a
stream still counts as an external sort if the process creates sorted runs.
An added detail reread, external sort, materialization, or global barrier
blocks launch until it is accounted for and any new physical pass has explicit
owner approval.

Before the full launch, exercise the same orchestration branches on a named
bounded fixture. Compare observed reads, spills, and stage receipts with the
pass plan and verify the financial controls, including a case that must fail.
An unexplained extra pass or missing evidence blocks launch even when the
financial outputs match. Record the pass-plan comparison and verification
evidence with the launch receipt.

- Do not include code-generation speed in engine design or cost-curve reasoning.
- The measured financial path must remain Scala.
- Keep orchestration overhead, engine compute, storage, sorting, and reconciliation metrics separately identifiable.
- Record process boundaries, pipe/partition boundaries, and per-process memory high-water marks.
- Prefer bounded Scala process piping or declared partition materialization over loading unbounded history into one JVM.
- Do not compare runs that use different mainline implementation languages as though they measured the same engine.
- Preserve the distinction between logical layers and physical passes. A layer does not imply a scan; an external sort or required materialization may create a pass boundary.
- The minimum-cost experiment excludes Spark, Vagrant, Play, and Derby. PostgreSQL may be used only as an optional landing/access layer outside the measured CKB path; it is not a financial-engine substrate for the cost curves.

## Architecture Layers

The numbered directories describe ownership and execution responsibility, not automatic scan boundaries:

```text
01-transformation   TTL + ARE: source/product records -> balanced SJE partitions
02-foundation       sort contracts, CKB mechanics, controls, replacement processing
03-instrument-ledger canonical Universal Journal and Instrument Ledger state
04-engines           SJE structures in -> balanced SJE structures out
05-perspectives      aggregation-only domain outputs
```

Engines read and generate SJE partitions. Perspectives aggregate only; they do not generate or apply accounting transactions. CKB may pipe work between these logical layers in one ordered process. A new physical pass is required only when a new sort order or an unbounded materialization requirement makes it necessary.

## Before Editing

- Read [`RESEARCH_ORIENTATION.md`](RESEARCH_ORIENTATION.md) **first**. It explains what this project is trying to prove and why. Without it, sessions repeatedly optimize the wrong thing — building synthetic fixtures and predefined-answer systems instead of advancing the core experiment (the three-model comparison on the full Virginia corpus).
- Read [`STATUS.md`](STATUS.md) next, then the `STATUS.md` of the track you are working on (`tracks/<id>/STATUS.md`), before opening the handoff, the audit register or other long files. Update that track page before ending the session.
- **Dashboard:** when asked to show or build a corpus run dashboard, use and improve the two permanent files described in [`docs/CORPUS_DASHBOARD.md`](docs/CORPUS_DASHBOARD.md). Do not generate a new dashboard script or a one-off HTML artifact. The HTML file is `scripts/corpus_dashboard_html.sh` → `corpus_dashboard.html`; the terminal fallback (headless/SSH) is `scripts/dashboard_full_corpus.sh`. Both are launched automatically via `scripts/open_run_windows.sh`, which detects GUI vs headless and routes accordingly.
- Read the relevant layer README and nearby implementation before changing code.
- Read [AGENTIC_ARCHITECTURE_GATES.md](docs/AGENTIC_ARCHITECTURE_GATES.md) and declare the workload, record contracts, CKB placement, materialization profile, controls, and evidence before implementing a new engine or perspective.
- For verification work, follow [VERIFICATION_SESSION_PROTOCOL.md](docs/VERIFICATION_SESSION_PROTOCOL.md): reconstruct actual producers and consumers, state one falsifiable claim, and run the cheapest falsifier before editing.
- Maintain [VERIFICATION_AUDIT_REGISTER.md](docs/VERIFICATION_AUDIT_REGISTER.md) as the running evidence ledger; do not promote `unknown`, `legacy`, or `partially_verified` behavior to implemented by narrative alone.
- Record missing GenevaERS runtime capabilities in [GENEVAERS_CAPABILITY_GAP_REGISTER.md](docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md); do not bypass a target-engine gap with a Scala helper and call the workload measured.
- Preserve the Scala/Bash/Python boundary above.
- Prefer existing sort, CKB, SJE, CAR, and control-total contracts over new abstractions.
- Keep public paths and agent interfaces stable unless the task explicitly changes them.
- Add or update focused control-total tests for changes to financial behavior.

## Reflection Timestamps

- Before writing a reflection, read the current clock in `America/Phoenix` and put the full timestamp in its heading: `YYYY-MM-DD HH:MM:SS AZT (UTC−07:00) — Title`.
- Timestamp every entry separately, including multiple entries in one session. A date-only heading is insufficient. Identify the author and distinguish direct observations from inherited records.
- Do not invent missing historical writing times. If a time is added later, label it as the annotation time and state that the original writing time was not recorded. Preserve earlier entries and add corrections separately.
- Read the journal's authorship and information-boundary conventions before appending. A reflection records interpretation; it does not upgrade audit evidence or close a research phase.

## Review Gate

Before accepting a change, verify:

1. No Python or Bash mainline substitute was introduced.
2. No financial logic moved into orchestration scripts.
3. SJE lineage, balancing, rule identity, and effective dates remain explicit.
4. Sort boundaries and memory/materialization assumptions are documented.
5. The change preserves comparable engine measurements across cost-curve runs. No mode 2 (Learn) work was done in a session that read generator internals or truth sidecars (AIM Blindness Rule).
6. Generated output is consumed by the declared downstream process; same-process execution alone is not evidence of CKB placement.
7. The unchanged baseline fixture and a named new workload both pass the required architecture gates.
8. The elapsed-time review identifies the critical path and justifies material
   serialization or barriers.
