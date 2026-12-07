# Contributing to the Ledger Lab research experiment

Start with the [core terms](STATUS.md#terms-used-on-this-path) and
[current checkpoint](STATUS.md#current-checkpoint), read the
[plain-English overview](LEDGER_LAB_OVERVIEW.md) once, then open
[Track D](tracks/D-experiment/STATUS.md) and only its relevant
[CCP](tracks/D-experiment/ccp/STATUS.md) or
[AIM](tracks/D-experiment/aim/STATUS.md) workstream. [QUICKSTART.md](QUICKSTART.md)
supplies technical setup; it is not the research queue. The obsolete
[project brief](docs/archive/PROJECT_BRIEF_PRE_READABILITY_2026-11-15.md) is
retained directly in the archive.

## First visit from a fresh checkout

1. Read [AGENTS.md](AGENTS.md) and [RESEARCH_ORIENTATION.md](RESEARCH_ORIENTATION.md),
   then the [current checkpoint](STATUS.md#current-checkpoint) and
   [core terms](STATUS.md#terms-used-on-this-path). Use the checkpoint and
   your assigned task to choose work from the
   [next-session plan](docs/NEXT_SESSION_PLAN.md).
2. Read the overview once, then Track D and only the CCP or AIM status relevant to your task.
3. Use the task table below to find the next contract or evidence receipt. Do not read the full
   handoff, audit register, or archive by default.
4. For a local technical check, follow [QUICKSTART.md](QUICKSTART.md). Its default fixture uses
   files already in the repository. You do not need to download the historical corpus just to
   orient yourself or run that fixture; full-corpus tasks use the separate
   [external data-root instructions](docs/RUNTIME_DATA_LAYOUT.md). Treat full-corpus setup as a
   long-pole activity: the current archive is 385 files (about 27.84 GB), and transfer time varies;
   allow time for SHA-256 verification and use an external data root with sufficient free space.
   Preview the selection with the script's `--dry-run` option before starting the transfer.

### Phase 2 evidence and runtime files

- The [CCP evidence](docs/VERIFICATION_AUDIT_REGISTER.md#bounded-ccp-results-and-interpretation-december-2026)
  is the compact record of what ran and what the timings support. Start there
  for the results and use its run references when you need exact receipts.
- `session-run.tmp/` is local runtime storage. A fresh clone gets the
  tracked contracts, fixtures and evidence summaries. Use the recorded
  snapshot and build receipts to locate or reproduce the larger outputs.
- Keep the admitted synthetic inputs, shared IPID journals, close and request
  receipts, and outputs still needed by AIM. Check downstream references
  before moving any successful run. The December 7 diagnostic-log archive
  has a SHA-256 manifest under
  `session-run.tmp/archive/2026-12-07-retired-diagnostic-logs/`.

## Why this architecture is being studied

Ledger Lab tests a particular financial-processing proposition: retain auditable
business events, carry forward instrument-level state, resolve dated attributes,
and execute compatible financial processes together in a declared sorted flow.
A common key can be any declared attribute set; vendor order is one workload,
not the definition of Common Key Buffer (CKB) processing. In this model, sorted
streams meet on a shared key so the current key's records and state can be processed
together. Different business processes may require different
CKB flows and explicit sorts between them.

A Standard Journal Entry (SJE) record carries an accounting line in a common
format; the lines in each journal group must balance. The proposed economy comes
from reusing records, state and generated SJE records while they are available to
compatible consumers. Each logical layer need not scan history again. New key orders,
unavailable state or unbounded groups
can require sorts, spills or separate processes; those costs must be measured.
The numbered 01–05 directories express ownership, not five mandatory passes.

These choices differ from the usual database/query or distributed-data defaults.
A contributor need not agree with the hypotheses, but must preserve the declared
substrate and contracts while testing them. A replacement implemented in Python,
Spark or a database would answer a different cost question. Scala simulates the GenevaERS
financial-processing engine; Bash starts and connects its declared processes. Python
requires owner approval for its
permitted preparation/post-engine scope. See [AGENTS.md](AGENTS.md).

For the detailed reasoning, use the [execution model](docs/CKB_LAYER_EXECUTION_MODEL.md)
and [reference architecture map](docs/REFERENCE_ARCHITECTURE_MAP.md).
The [method note](docs/BOB_METHOD_NOTE_CKB_EFFICIENCY.md) records the agentic
computational discipline; interpret its older examples through current agent rules.
The [transaction-data-store/instrument-ledger discussion](docs/TDS_vs_IL_architecture.md) preserves the rationale for
retaining both transaction history and accumulated state; it is a discussion
record, not evidence of zero-cost pivots or a current Python execution contract.

## Choose the reading needed for your task

| Task | Read after Track D and the workstream status |
|---|---|
| Understand findings | Named result receipt and relevant audit entry; check population, dates, timing boundary and limitations |
| Change financial processing | Relevant layer README and nearby Scala implementation, execution model, architecture gates and verification protocol |
| Change orchestration | Actual Bash producer/consumer chain, workload contract and measurement boundary |
| Prepare synthetic inputs | Current strategy, generation proposal and the selected versioned workload contract |
| Work on AI | AIM status, input producer/feature contract and relevant validity assessment; separate exact accounting from estimated answers |
| Revise papers | Member editing handoff; evidence actually cited; private sources remain in their own repository |
| Understand a disputed choice | Linked design/reflection entry, then its archive if necessary; preserve attribution and corrections |

Do not read the whole handoff, audit register or archive by default. The
[document map](docs/README.md) routes tasks; the [catalog](docs/DOCUMENT_CATALOG.md)
is for finding a particular record, not a required reading list.

## Authority, evidence and disagreement

[AGENTS.md](AGENTS.md) sets repository rules. Current status selects the task and
current plans; contracts define intended behavior. The audit register and named
receipts establish what was actually checked. A plan, a confident explanation or
a passing fixture cannot upgrade implementation maturity.

Record a falsifiable claim and run the cheapest falsifier before changing a
financial contract. Reconstruct actual producers and consumers. An emitted file
must reach its declared downstream process; two sections in one Java Virtual
Machine (JVM) process alone do not establish CKB placement. Declare key order, effective
dates, bounds, controls,
materialization and per-process metrics. Follow the
[architecture gates](docs/AGENTIC_ARCHITECTURE_GATES.md) and
[verification protocol](docs/VERIFICATION_SESSION_PROTOCOL.md).
Missing target-runtime capabilities belong in the
[GenevaERS gap register](docs/GENEVAERS_CAPABILITY_GAP_REGISTER.md).

If a claim fails, retain the failed approach and explain what changed. Distinguish
a contradiction of the hypothesis from a parser, population or protocol defect.
Do not change locked thresholds after observing results. A model comparison that
changes both features and model family does not isolate either causal effect.

## Working locations and session records

The Scala prototype lives mainly in `02-foundation/va_pipeline/`; logical owners
are 01 transformation/Accounting Rules Engine (ARE), 02 sort/CKB/controls,
03 canonical state, 04 SJE engines,
and 05 aggregation-only perspectives. `99-interpretation` explains run evidence.
Full raw corpus data and large generated outputs are external to Git.

The Control is a separately implemented comparison system in another repository. This
CKB-informed workspace must not be
used as its uninformed builder. Read Control material only when needed, using
Track D's digest/exposure procedure. Do not transfer reflections, provisional
questions or revised papers without the established owner-directed process.

At session end, update the relevant status, place open actions in TODO, and leave
a short handoff with evidence, limitations and next step. Keep detailed receipts
with their evidence, and attributed reasoning in its journal. Before appending a
reflection, read the current Phoenix clock and include its full date, time and
zone in the heading, even for another entry in the same session; see
[the reflection timestamp rule](AGENTS.md#reflection-timestamps). Never infer a
missing historical writing time. Retain superseded
plans and failed approaches in clearly labeled archives; link them when their
reasoning matters. Archive retention supports scrutiny without making old
instructions part of the default reading path.

The [earlier contributor guide](docs/archive/collaborator_review_2026-11-15/CONTRIBUTOR_ONBOARDING.md)
is preserved unchanged. Its predicted outcomes, first-corpus-run queue and older
technology statements are historical, not current instructions.
