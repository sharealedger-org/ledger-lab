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

**Owner approval required before writing Python:** The agent must describe the proposed Python
work and explicitly receive owner approval before writing any new Python script or adding Python
logic to an existing script. Do not write Python code speculatively and ask for review afterward.

## Synthetic Workloads Across All Phases

Use the declared synthetic corpus for every new experiment run in every phase.
Before launch, verify the synthetic generation and assignment manifests and
confirm that the invoked financial or reporting process consumes the matching
prepared inputs or their verified committed outputs. Record those identities in
the launch receipt. If the synthetic inputs are unavailable, resolve the input
gap before launch. Raw Virginia runs are retained as historical evidence.

## Elapsed Time Is Always a Priority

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
5. The change preserves comparable engine measurements across cost-curve runs.
6. Generated output is consumed by the declared downstream process; same-process execution alone is not evidence of CKB placement.
7. The unchanged baseline fixture and a named new workload both pass the required architecture gates.
8. The elapsed-time review identifies the critical path and justifies material
   serialization or barriers.
