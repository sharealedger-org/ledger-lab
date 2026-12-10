# Q2 development: Paper 1 progression and Phase 2 readiness

> **MIXED, partly CLOSED to AIM development sessions (2026-12-10).** Parts of this document state generator or planted-mechanism detail. Read only the sections a task names and stop at such detail. See the AIM Blindness Rule in AGENTS.md.

## 2026-11-29 11:41:53 AZT (UTC-07:00) - Three-axis channel framing and five-configuration design approved

**Author:** Copilot, recording direct owner discussion and decisions on 2026-11-29.
The owner approved this design and the read-only horizon measurement. These are
development decisions at the current fixture scale, not publication parameters,
Q2-final or a full-corpus release.

### The missing axis: service horizon

The owner identified that the engine comparison needs a third axis: **time**
(service horizon). Cost is not a scalar per architecture point; it is a
trajectory. Each configuration has a build-cost intercept at day 0, a slope from
request cadence, and a slope from update cadence. Because cost only accumulates
along time, the surface over (architecture, horizon) is a **rising channel**,
not a bowl:

- **Left bank:** request cadence. Each request-day adds a full replay to
  configurations left of the IL; the bank grows with cumulative requests.
- **Right bank:** update cadence plus storage. Each data-day forces
  configurations right of the IL to refresh retained answers.
- **Floor:** the locus of cheapest architecture at each horizon. At day 0 the
  floor sits at the left edge (keep-nothing has no build cost) and migrates
  toward the IL as requests accumulate. Its settled position is set by the
  request:update cadence ratio; different businesses have different floors on
  the same surface.

Paper 1's U is a vertical slice of this channel at one unstated horizon.
Two new measurable claims replace assumptions: the **floor's position** for a
declared cadence ratio, and the **floor's flatness** (sharp optimum versus a
broad near-equivalent range). Architects stand at the channel mouth where the
left bank has not yet risen; that is the visibility failure the monograph argues.

### Five configurations, not four

The owner identified that the retained-report catalog is not the right wall.
Keeping exactly the required answers is **demand-driven materialization**, a
finite interior point. The true right wall is **anticipatory precomputation**
for unknown questions, which is what conventional GL-plus-marts architecture does.

| # | Configuration | Retained state | Point proven |
|---|---|---|---|
| 1 | Left wall: source replay | Nothing derived | Query-side wall is real and time-dependent; measured, with the 21x independent-arrival multiplier |
| 2 | Annual IL | Annual SJE/GL/ledger | Fallback tax: retention below question grain pays measured replay for equivalent answers |
| 3 | Monthly IL | Monthly SJE/GL/ledger | Floor candidate: state at question grain, flattest combined slopes |
| 4 | Required-report catalog | The 21 reports only | Demand-driven materialization is an interior point, not a wall; cheap read-only, acquires the update slope when data moves |
| 5 | Right wall: GL + anticipatory stores | GL balances (step 20) and permutation structures (step 21) only | Cost of anticipating unknown questions, plus **capability failure**: GL-grain state destroys vendor/date detail, so the required catalog cannot be served from it and must pay replay anyway |

Configuration 5 indicts the conventional pattern twice: it pays for anticipation
and still fails the actual questions. Step 21 capacity remains a sizing bound,
not measured materialized storage.

### Request arithmetic and measurement sequence

- In this engine one reporting pass emits all 21 views from one traversal, and a
  single-question request costs the same traversal. The independent-arrival
  point is therefore the measured per-request replay cost multiplied by 21,
  labeled as arithmetic on a measured unit, not 21 physical runs.
- **Read-only round (now):** frozen two-year data; build at day 0; full-catalog
  requests at simulated epochs 0/30/60. Separates the left bank and the annual
  fallback from the IL. Points 4-5 look artificially cheap here by design.
- **Append-only update round (next):** forward-arriving new periods raise the
  right-side slopes without invalidating prior answers.
- **Back-dated corrections are Phase 3.** Owner decision: drift between
  retained stores comes from back-dated transactions and correction propagation,
  which belong with Phase 3 generated-event work. The inter-store
  reconciliation tax (the M(M-1)/2 term) also needs multiple real stores or the
  Control's conventional implementation; one CKB engine shows write
  amplification and storage, not inter-store drift.
- Day-one left wall and IL costs are expected to be close, because reporting
  consumes SJEs and posted ledgers, so even the left wall transiently generates
  and posts before answering. Separation comes from recurrence; a one-day
  measurement would honestly show almost no curve.

At the current 224-source fixture, slopes are real but small and fixed JVM
overhead is a visible fraction; results prove the surface exists and are labeled
development evidence. Scale-up and Intel Mac publication replication are later
gates. Model-side (QILM/aggregate-DAG) work is paused per owner instruction
until this cost round is recorded.

## 2026-11-29 10:52:01 AZT (UTC-07:00) - Initial four configurations and graph interaction pass

**Author:** Copilot; direct Windows execution and independent receipt inspection.
The owner-approved bounded four-state rehearsal passes: source replay, annual,
monthly and precomputed reports all deliver the same 21 exact reference views
and 224-source/448-SJE financial controls. Physical reusable caches contain
0/8/8/21 files respectively; actual query input paths and cache hashes verify.
Build diagnostics are not reusable cache, but their work and storage are not
automatically free. See the [audit outcome](../../docs/VERIFICATION_AUDIT_REGISTER.md)
for bytes, runtime identities, failures, controls and measurement limitations.

The Scala linked-aggregate prototype now produces and consumes 47 nodes, 78
links and 188 exact quantity records in all three encodings under 32 KiB each.
Its actual interaction follows shared period/agency intersections and distinguishes
signed values, observed empty scopes and unavailable detail. The hardened reader
rejects excessive decimal expansion and incremental encoding overflow before
unbounded materialization; ten focused/regression tests and the unchanged
baseline pass. [Usage and limits](aim/Q2_PROCESS.md).

This closes the **first functional rehearsal**, not the cost or model experiment.
Next cost gate: declare service horizon, query/update cadence and warm-cache
policy, fill identity/measurement gaps, then replicate before selecting a curve.
Next model gate: inspect/revise useful development investigations, select the
model/tokenizer and numeric context/weight-memory budgets, then define fresh
grouped cases and graph/quantity falsifiers. Existing cases are development-exposed.
The current reader holds one bounded complete graph; general cross-grain/source
dependencies and external load/release frontiers remain future work.
No learned DAG-aware model or native neural path has been trained. The Intel Mac
remains the publication measurement host, and full-corpus execution stays paused.

## 2026-11-29 10:03:50 AZT (UTC-07:00) - Starting contracts approved; bounded graph workload

**Author:** Copilot; direct owner response. The owner approved both proposed
starting contracts below: the four retention configurations/finite 21-report
catalog and the 64-node/128-link/32-KiB graph budget with a separate 512-MiB
reader allowance. These are development settings, not publication parameters
or a full-corpus release.

Graph workload: extend the existing Scala `QilmFixture` test-data producer to
emit one explicitly synthetic linked-aggregate fixture. A new post-report
`AggregateEvidenceGraph` consumer reads bounded headered node/quantity and link
CSVs, validates identities, source/grain/scope refinement, acyclicity and
availability, renders identical evidence three ways, and supports exact
multi-step navigation. It neither posts nor aggregates production transactions.
All reference arithmetic stays in the existing Scala synthetic fixture producer.

Node schema: `node_id,source_id,grain,scope,measure,unit,period,availability,value`;
scope is a nested CSV sequence of categorical dimension/value pairs. Multiple
quantity records belong to one node. Link schema:
`parent_id,child_id,relation`, initially `refines_scope`. Shared children encode
intersections without authorizing sums across overlapping parents.
Observed zero and unavailable values remain different typed states.

Input CSV bytes combined and each complete encoded evidence packet must fit
32 KiB; at most 64 nodes/128 links. Reject oversized/malformed evidence explicitly,
without truncation or variant-specific evidence selection. Native quantities
use an independent typed Scala payload, not numbers passed to a language encoder.
Model/tokenizer selection and training are still outside this representation test.

No CKB placement is claimed: this is a bounded post-engine research consumer,
not a new measured financial perspective or a GenevaERS runtime substitute.
No authoritative journal duplication, new sort, SJE generation or application
is introduced. Exported evidence must be consumed by the actual graph reader
and navigation transcript. Test multiple parents, exact signed/zero/missing
quantities, malformed/duplicate/dangling/cyclic records and measurable budget
overflow; preserve the original flat explorer/selector tests. Record CSV/encoding
bytes, counts and Windows JVM high-water/CPU separately from financial runs.

## 2026-11-29 09:31:13 AZT (UTC-07:00) - Annual recovery proof and proposed next development contracts

**Author:** Copilot. Direct implementation trace and bounded Windows execution;
the proposals below are not owner-approved wall/budget decisions or Q2-final.

The annual report does not match the monthly movement-history answer. Replaying
the retained raw sources through the existing monthly Scala TTL/ARE/post/report
path recovers all 21 reference views exactly, plus identical 224-source/448-SJE
financial controls. The unchanged FY03 baseline passes. See the
[audit outcome](../../docs/VERIFICATION_AUDIT_REGISTER.md) and external evidence
`G:\ledger-lab-runtime-data\phase2-annual-replay-20261129`.
This proves one recovery batch, not a total lifecycle cost or annual-journal-only
reconstruction. Existing sources, rules and source locators remain necessary
declared recovery operands; their retention is not free.

### Proposed initial four-state development comparison

Use the existing two-year synthetic fixture and 21 declared report views as a
finite starting answer catalog, not every possible financial question. These
would be **retention contracts**, not labels for the current identical runner:

| Configuration | Reusable state beyond common immutable sources/references | Required-answer route |
|---|---|---|
| Source-replay wall | No normalized journal, ledger or summary cache | Fresh Scala transformation, sort, post and reporting on each request batch |
| Annual | Annual-period SJE and GL/ledger state; no monthly answer cache | Annual-supported answers directly; measured source replay for missing subannual answers |
| Monthly | Monthly-period SJE and GL/ledger state; no required-report cache | Produce required answers from declared retained state |
| Precomputed-report wall | The complete required report catalog; no additional reusable journal/ledger cache | Read maintained report answers; missing scopes fail or incur declared replay |

Common source retention applies to all four; diagnostic experiment evidence is
separate from reusable state. Actual materialization, including incidental
partitions written by existing steps, must still be charged even if later
discarded. Enforce profile-specific production/retention and actual downstream
reads before measuring: a catalog or directory label alone is not enforcement.
The precomputed wall is finite, not an exhaustive permutation universe.
Combined-output CKB remains a separate engine/configuration comparison.

For a first **functional rehearsal**, use one cold build and one request batch
over FY2031-32, with no warm query cache or updates. Record build and recovery/
query work separately. This narrow rehearsal cannot establish a lifecycle
ranking: the publication protocol must subsequently fix a service horizon,
query/update cadence, common required answers and replication before pricing.
New DAG-driven answers may revise the catalog before Q2-final.

### Proposed first linked-aggregate budget

Start with an explicitly synthetic, Scala-produced graph fixture: at most
64 nodes, 128 directed links and 32 KiB of UTF-8 serialized evidence **per
encoding**. Reject an over-budget case for all variants rather than silently
dropping different evidence. Prose, text-number tuples and native typed
quantities must carry the same node identities, quantities, availability,
scopes and relationships. A 512-MiB reader JVM is a separate process allowance,
not proof of resident graph size or the language-model memory budget.

Exercise multiple parents, non-additive overlapping scopes, observed zero
versus unavailable values, signed amounts, units and unsupported detail.
Validate acyclicity and exact reference identities, then replay a small set of
multi-step development investigations. Record graph bytes/counts and process
memory; select a model/tokenizer and explicit context/weight-memory limits only
after this representation is useful. No model training or new Python is
authorized by this proposal. It is a bounded representation/interaction test,
not yet learned navigation, a financial execution DAG or a cost-curve engine.

Wall retention/catalog and initial graph budgets need an explicit starting
decision before their affected implementation. The full-corpus run stays paused.

## 2026-11-29 08:32:56 AZT (UTC-07:00) - Working Q2 established; Phase 2 development opened

**Author:** Copilot. Direct owner decisions on 2026-11-29. The owner accepted
the initial Q2 contract and directed: document it, then run the initial tests
as the first step of Phase 2. This opens development, not Q2-final or acceptance
of a cost curve. It supersedes earlier statements that Phase 2 entry is still
unapproved. No manuscript is stored or edited in this repository.

### Initial questions and paper progression

1. **Architecture/lifecycle cost:** On the same synthetic population and required
   answers, measure the annual, monthly and two separately wall-configured CKB
   alternatives. These are the four intended opening points for Paper 3,
   extending Paper 1. Declare each configuration's actual retained state and
   output capability before measuring it; four points do not establish a smooth
   bowl or a minimum. Annual must pay for recovering required subannual answers.
2. **Engine and configuration:** Compare the independently developed Control
   trajectory and declared CKB strategies, including a possible configuration
   answering both walls with shared work. Carry forward Phase 1 engine evidence
   with its original hardware/workload qualifications. Configuration is part of
   attainable engine behavior; changed state and strategy are not an isolated
   engine-speed effect. Lack of cost-curve visibility inhibiting configuration
   development is a hypothesis to investigate, not proof of impossibility.
3. **Quantity-informed exploration:** Extend Paper 2's development into Paper 4:
   compare prose, text-number tuples and native typed quantities over the same
   linked aggregate evidence. Can a model select useful, supported exploration
   paths beyond a rehearsed question catalog under a declared chat-sized memory
   budget? The existing fixed-branch selector is mechanism evidence, not the
   new conversational or DAG-aware model.
4. **Phase 3 anticipation:** Project what generated financial events, downstream
   application, correction propagation and controls could add to the cost
   progression. Label these projections unmeasured; opening Phase 2 does not
   require implementing allocation/reclass or all later engines.

### Common comparison contract

- Financial alternatives must serve identical required answers, financial
  processes, update/query cadence and service horizon. Freeze these operands
  before admitting a measured point. Missing capability requires measured replay
  or explicit failure, not a cheaper success on fewer questions.
- Account for preparation, retained inputs/state, compute, sort/spill passes,
  materialization, updates, query/replay, controls and orchestration. A genuinely
  shared pass is charged once. Existing cost proxies are not lifecycle prices.
- Distinguish the financial execution DAG from the aggregate-evidence DAG.
  Aggregate nodes carry identity, measure/unit, period, grain, population scope,
  availability and explicit links. Overlapping branches are not additive
  partitions. Unknown evidence, observed zero and unsupported detail differ.
- All three model encodings receive the same nodes, links and quantities.
  Preserve categorical identifiers and exact Scala reference values. Do not
  confer more evidence or answer-bearing labels on the native variant.
- Declare resident aggregate bytes, node/edge counts, language-context use and
  model/process memory for each prototype. A bounded working frontier may load
  and release branches; memory restricts resident breadth/detail, not necessarily
  ultimate drill depth. No duplicate authoritative event store is required.
  The existing explorer's 20,000-cell cap is not an approved new model budget.
- Freeze fresh, grouped evaluation cases after development. Include unseen
  combinations/paths, alternative useful continuations, quantity and graph-link
  ablations, empty/unsupported scopes, sign/unit/missingness checks and justified
  abstention. Useful navigation and exact financial answers are separate criteria.

### Development and publication machines

Use this larger Windows machine for initial configuration, implementation,
falsifiers and functional validation. Its observations remain development
evidence, separately identified by hardware, runtime, input and protocol.
Once tests/configurations are proven here, repeat the frozen experiments on the
Intel Mac for the measurements intended for publication. Do not substitute
Windows timings for those measurements or combine unlike-machine runs into one
matched curve. Publication still requires the full measurement/equivalence and
replication gates, not merely moving an executable to the Mac.

### Development sequence and independence

Working Q2 -> repository development and inspection -> evidence-driven revision
with versioned changes -> final comparison contract -> independent Control
handoff. Both systems must answer the same final version. Control receives the
requirements, data and acceptance criteria, not CKB solutions, this reasoning,
model results or prescribed architecture/curve choices. Observe which
configuration options Control develops independently.

Model architecture, graph loading and the final question suite may emerge during
development; they are not prerequisites for this opening. Numeric budgets,
wall-state contracts and lifecycle operands must be explicit before their
affected tests/measurements. Existing pilot cases are exposed development data.

### First authorized step: bounded preflight

Before new engine/model implementation, run the existing focused financial,
synthetic-generation, streaming/provenance, reporting-partition, Windows-resource,
tuple-explorer and QILM-fixture Scala tests; the admission/joint-gate Bash tests;
and the unchanged FY03 smoke fixture. Exercise the named two-year
`phase2_generation_v1/fixture.csv` through real Scala generation, TTL/ARE, posting
and concurrent financial/report validation for monthly and annual periods.
Use immutable runtime identities and new output roots outside the repository.

Falsifiable claim: the current development substrate still produces and consumes
the declared balanced, traceable financial records and bounded reporting outputs
under its existing contracts. This is not a claim that the four lifecycle
configurations, annual fallback or DAG-aware learned exploration are implemented.
Record commands, failures, controls and evidence in the
[audit register](../../docs/VERIFICATION_AUDIT_REGISTER.md) and
[Track D status](STATUS.md). Full-corpus execution is not part of this first
bounded step; the prior full-flow pause is not silently released.

**Initial outcome:** The documented first step completed on Windows: 55 Scala
tests, admission/11 joint-gate Bash cases, unchanged FY03 smoke, real 224-source/
448-SJE monthly and annual production, and four serial/two-worker joint
validations passed. File/stream financial controls and 21 full-record report
views per same-granularity worker comparison match exactly. A private-driver
admission initialization failure was preserved before the corrected attempt.
See the [audit outcome](../../docs/VERIFICATION_AUDIT_REGISTER.md) for commands,
receipts and limits. These four functional validations are not the four intended
lifecycle cost points; no new DAG-aware model or model training was performed.

## 2026-11-29 03:03:27 AZT (UTC-07:00) - From a cost curve to a progression of cost curves

**Author:** Copilot, current CKB-side session. This records direct discussion
with the owner on 2026-11-29, not a fresh reading or revision of the papers.
Earlier paper interpretations are inherited from the repository. Status:
owner-directed Q2 development reasoning, not Q2-final, a frozen workload, or
accepted performance evidence. Keep this document on the CKB side; do not
transfer it to the uninfluenced control or its builder without the established
exposure approval.

## Why this discussion started

The completed Windows monthly and annual synthetic runs passed financial and
reporting controls. They provide functional evidence and partial resource
measurements, but do not answer the lifecycle-cost question. The posting-only
plot was too narrow. Both reporting runs consumed events and their respective
ledgers; neither measured the annual configuration reconstructing the same
monthly answers served by the monthly ledger.

Annual's smaller output and faster reporting therefore do not establish a
lower lifecycle cost. Its missing subannual capability creates replay work
that must be measured under a common workload. Conversely, a more expensive
annual lifecycle is an expectation to test, not a conclusion from these runs.
See the [audit register](../../docs/VERIFICATION_AUDIT_REGISTER.md) for runtime
evidence and limitations. The implementation/evidence baseline was committed
as `b254650` before this reasoning was documented.

## Reasoning and corrections made in the discussion

1. **The first proposal forced the engine into the cost curve.** Defining
   retained-state alternatives alone overlooked that CKB can share production
   of several outputs. The owner challenged proposals that assumed the bowl
   or invented an axis merely to accommodate that sharing.
2. **Conventional engines and the control were considered.** The uninfluenced
   control might expose conventional costs, but it is expected to answer Q2
   with one independently developed solution, not a menu of Paper 1 points.
   Do not direct it to manufacture left/right configurations.
3. **Separately configuring CKB for the walls is an honest experiment.**
   Explicitly restrict each configuration's retained state and enabled outputs.
   Do not use shared production of both wall outputs in those separate runs.
   This measures architectural choices on a common engine, not conventional
   engine performance. These restrictions are experimental contracts, not
   claims that CKB lacks the combined capability.
4. **A combined run is different, not an average of the wall points.**
   Producing both sets of outputs in a shared pass changes execution strategy
   and may change retained state. Its pass is charged once. It belongs in the
   engine/configuration comparison rather than being forced onto Paper 1's
   architectural dial. It is comparable at the same architectural position
   only when allowed state and required answers are actually identical.
5. **Configuration can be part of the engine dimension.** The engine
   dimension is not limited to a different language, runtime, or codebase;
   execution strategy and shared versus separated production also matter.
   Do not infer shared-stream execution from a common JVM.
6. **A complex three-dimensional presentation would obscure the argument.**
   Present the engine dimension through understandable comparisons across
   increasing requirements rather than asking readers to decode one overloaded
   field.
7. **Paper 1 progresses as a set of curves.** Its simplified isoquant abstracts
   away the directed acyclic dependencies of events generating further events.
   Those dependencies are embedded in financial systems today. As required
   processes become more complex, measure another architectural cost curve;
   count generated events, downstream application, correction propagation,
   and controls, not just the final report.
8. **Configurability is itself part of the hypothesis.** The owner expects
   traditional architecture, including the independently evolving control,
   not to develop comparable configuration choices, much as actual systems
   have not exposed them. CKB deliberately exposes choices whose costs may
   have an interior minimum. The contrast is not merely faster implementation.
   Observe whether the control develops such choices; do not impose them or
   explain their absence away. An observed absence is not proof of impossibility.

## Working graph definitions

### Paper 1: architecture at a fixed requirements stage

- **Horizontal:** declared architectural/retention configuration, from event
  replay through IL-centered processing to specified precomputed wall outputs.
  Exact configurations, ordering and coordinate definitions remain to be frozen.
- **Vertical:** total lifecycle cost for the same required answers and financial
  processes over a declared service horizon.
- **Progression:** repeat this comparison at successive requirements stages,
  yielding a set of Paper 1 curves rather than assuming a single static bowl.

Configure CKB separately for the left wall, IL point(s), and right wall.
Allow efficient execution within each declared configuration; do not fabricate
one scan per question or per summary. Count source preparation, retained
events, sorting, materialization, query/replay, maintenance and controls under
consistent boundaries. Theoretical permutation capacity is a sizing bound,
not measured materialized storage or work. Expected expensive walls and an
interior minimum remain hypotheses requiring measured lifecycle evidence.

### Engine/configuration: an understandable view of the original third dimension

- **Horizontal:** cumulative requirements stages, beginning with Phase 1 and
  progressing through the agreed Q2/Phase 2 additions.
- **Vertical:** the same defined lifecycle-cost measure.
- **Lines/series:** the control's observed solution and declared CKB strategies,
  including separately wall-configured, combined-output and IL-centered
  configurations where applicable.

Each point must satisfy the same requirements at its stage, including required
event-generation dependencies and downstream financial results. Stage positions
are not an assumed equal-interval complexity scale.

The control supplies one observed solution per stage unless it independently
develops alternatives. Its Phase 1-to-Phase 2 trajectory can align with this
engine graph, without being forced to supply an architectural curve for
Paper 1. System comparisons may vary architecture and engine together; do not
claim they isolate a pure engine effect.

The discussed expectation is that IL-centered CKB points will be lowest over
the relevant lifecycle. Combined-output CKB may share work but must retain and
maintain its declared outputs. None of these rankings has been measured here.

## Work required before Phase 2 execution

Development discussion and Paper 2 exploration may continue while these gates
are open. This checklist is not an instruction to launch new full-corpus runs.

| Work | Required outcome before the affected measured execution |
|---|---|
| Freeze lifecycle workload and stage contracts | Same questions, financial processes, required answers, update/query cadence, service horizon and rejection criteria for each comparison. Separate common foundation cost from configuration-specific work without omitting it from lifecycle totals. |
| Define Paper 1 wall and IL configurations | Explicit allowed inputs, retained state, outputs and consumers. Separate wall runs must not silently retain or produce the other configuration's reusable answers. Declare source retention and shared work; no double-charging a shared pass. |
| Measure annual fallback | Replay retained events to produce the same monthly/quarterly answers as the monthly configuration; verify exact agreed equivalence and record costs at the declared frequency. Annual SJE periods were collapsed too: prove the source/date/lineage reconstruction contract rather than assuming the annual journal period retains the month. |
| Define engine-series and control protocol | Freeze comparable stages and resource boundaries. Preserve control independence, Phase 1 baseline and exposure rules. Do not prescribe control architecture or share this reasoning with its builder. |
| Machine-sized admission | One explicit shared admission budget across prep, posting, controls and reporting; no independent pools that can silently oversubscribe. Record CPU/memory assumptions and topology. |
| Configurable reporting partition count | Replace recovered three-worker restrictions with verified disjoint complete-key partitions and combination contracts; keep bounded state, conservation and immutable input identities. |
| Financial controls as final-sort exits | Stream final merges into the independent financial comparison, preserving balanced legs, duplicate/missing-source checks, dates, rule identity, lineage, cardinality, row/byte conservation, bounded memory, spills, error propagation and metrics. |
| Controls concurrent with reporting | Both consume immutable committed financial outputs; joint acceptance waits for both. Record contention and changed topology rather than combining the financial check into reporting. |
| Explicit synthetic taxpayer receipts | Scala source/adapter design with fictional taxpayer identities and lineage, retaining some agency-summary and unresolved cases. Do not attach fabricated observed identities to historical agency receipts. Verify distribution and partition skew. |
| Complete resource measurement | Separate engine compute, orchestration, sorts/spills, storage and reconciliation. Establish instrumentation overhead, per-process high-water marks and stream/partition boundaries; distinguish Windows working set from Unix process-tree RSS. |
| Verification and rerun admission | Reconstruct producers/consumers, state a falsifiable claim, run the cheapest falsifier and architecture gates, pass the unchanged baseline plus named new workloads and financial controls, freeze identities, then rerun the full configurations with replication and comparable conditions. |
| Evidence and plotting | Preserve prior failures and exploratory outputs. Plot lifecycle components and assumptions separately; do not relabel old runs as matched Intel evidence or accepted cost points. |

Scala remains the measured financial engine; Bash remains orchestration.
No Python implementation or new Python logic is authorized by this checklist.
Detailed follow-up is tracked in [TODO](../../TODO.md).

## Paper 2 handoff

The owner identified this discussion as the heart of Paper 1's Phase 2
progression and requested moving next to Paper 2 progression. No new Paper 2
claim, model design, training result, or scope expansion was agreed here.
Resume from the existing [Q2 exploration process](aim/Q2_PROCESS.md), preserving
its development/evaluation distinction. In particular, the existing proposed
Paper 2 exploration excludes allocation and reclass; the Paper 1 process
progression above does not silently override that scope. Relating evolving
financial requirements to financial-language learning is the next discussion,
not a conclusion of this one.

## 2026-11-29 03:13:49 AZT (UTC-07:00) - QILM and the closest numerical-language papers

**Author:** Copilot, current CKB-side session. Direct owner discussion and
targeted paper reading. The owner selected **QILM: Quantity-Informed Language
Model**, with labeled financial tuples and independently represented quantities
informing those tuples. The owner locates the proposed contribution in tying
this directly to accounting and financial-market reporting, not in inventing
continuous numerical encoding. These are development hypotheses, not a claim
that the architecture is implemented or its novelty established.

### Reading scope and sources

Read the main texts of
[xVal v2](https://arxiv.org/html/2310.02989v2) and
[TabDLM v3](https://arxiv.org/html/2602.22586v3), plus selected appendices:
xVal arithmetic, architecture, dataset/training details, categorical
fine-tuning, encoding leakage and exact lookup; TabDLM dataset/metric excerpts,
implementation and sampling, privacy/text-consistency excerpts, ablations and
limitations. This is not an exhaustive reading of every supplementary table,
a code audit, experimental reproduction or comprehensive novelty search.
HTML table conversion lost some row/column labels; numerical rankings were
not reconstructed from those malformed tables.

### What xVal actually does

- Extracts numerical values into a separate list and replaces their textual
  positions with a number placeholder. Values scale the placeholder embeddings
  before entering a shared transformer. Multiple magnitude-sensitive embeddings
  are available for wider dynamic ranges.
- Uses a token head and a separate scalar number head. Numbers therefore
  influence the shared representation, not just a numerical output attached
  after language processing. The paper tests masked learning on structured
  scientific data, not only ordinary autoregressive text.
- Reports advantages for numerical interpolation and token efficiency, but
  does not establish universally superior performance. Uncertain planetary mass
  inference is a failure case; a scalar MSE output may be unsuitable for
  multimodal uncertainty.
- Appendix C.1.3 probes a categorical land/ocean classification from learned
  representations. Quantity-informed categorical inference therefore already
  has precedent; it is not automatically a QILM novelty.
- Appendix C.6 is especially important for accounting: low numerical MSE
  did not give reliable exact copying in a dictionary lookup. Approximate
  numerical understanding and reporting exact known facts are separate tasks.

### What TabDLM actually does

- Jointly models numerical, categorical and free-form textual fields.
  Quantities are continuously noised, while language tokens are masked.
  Numeric encoders/projectors map quantities into the same bidirectional
  transformer that processes language. Numeric and text decoders use separate
  objectives, with a numerical-loss warm-up.
- Includes a fixed schema prompt describing feature types and meanings.
  Semantic labels plus separately represented quantities and bidirectional
  influence are already present here, not merely proposed by QILM.
- Its task is generating statistically faithful synthetic rows, including
  cross-field consistency, rather than accounting-grounded financial inquiry.
  It includes credit-default data, so it must not be described as wholly
  outside finance. The read experiments do not demonstrate financial-statement
  reconciliation, event lineage or financial-market reporting inquiry.
- Its appendix imputes missing numerical values with a column mean and applies
  per-column quantile transformations. Neither convention can be adopted
  silently for financial evidence: unknown, observed zero and unavailable
  amounts must remain distinct, and numerical learning transformations do not
  establish preservation of additive accounting relationships.
- A smaller 170M backbone is also evaluated, alongside the 8B model. The paper
  uses GPU experiments; those results are not evidence that the repository's
  present Windows machine can train the proposed model at useful scale.
- Reported generation fidelity and consistency are not guarantees of exact
  accounting identities. Sampling efficiency and coupled noise schedules are
  acknowledged limitations.

### Implications for the proposed financial contribution

The credible question is not simply whether numerical values can be separated
from word tokens. It is whether accounting-grounded quantity/tuple learning
improves useful financial exploration and interpretation: measure identity,
currency/unit, period and grain; stock versus flow; observed versus predicted
values; effective and availability dates; and traceable financial relationships.

For financial-market reporting, distinguish externally reported observations,
later restatements, forecasts and market outcomes at their actual availability
times. The Virginia synthetic workload does not itself establish a market-data
population or validation result.

Neither paper establishes the proposed accounting/reporting contribution, but
absence from these two papers is not evidence of uniqueness across the field.
Further targeted finance/accounting literature review is required. A financial
application, a new representation contract and a new learning mechanism are
different possible contributions; which QILM supplies remains to be determined.

Important boundaries for subsequent discussion:

- Independent numerical representation does not necessarily require a separate
  numerical model; both papers couple it through a shared learned trunk.
- Learned numerical coherence is not a replacement for exact accounting
  execution or retrieval of known amounts.
- Bidirectional attention across fields is not proof of modeling the financial
  event-generation dependency graph. It also does not waive as-known temporal
  boundaries or authorize training on facts unavailable at the prediction date.
- Quantities influencing categorical/relationship inference should be tested
  directly, not inferred from improved amount prediction alone.

No model implementation, training, benchmark launch, Paper 2 scope change or
control-side exposure occurred during this reading.

## 2026-11-29 03:19:44 AZT (UTC-07:00) - Returning to the three-model question

**Author:** Copilot, current CKB-side session. The owner challenged the emphasis
on feeding numerical values into a shared transformer: that mechanism is not
the research objective. The intended contrast is learned financial language
and quantity-informed relationships versus an assistant translating requests
into SQL and interpreting the returned records.

Re-read the three-model working plan, current AIM status and Q2 process.
The older plan compares Posted-FineTune, IL-FineTune and IL-Native; its middle
model verbalizes IL rather than GL data. The current Q2 encoding comparison
holds evidence constant and compares prose with text numbers, labeled financial
tuples with text numbers, and native tuples with a separate typed numerical
path. Neither comparison has a trained result.

The current middle encoding is **financial tuples with numbers as text**.
QILM names the proposed native quantity-informed direction, not an already
chosen transformer/head implementation. The goal is a reusable learned
representation that can propose relationships, associated quantities and useful
continuations as inquiry changes. Exact retrieval remains a reference and
baseline; it is not evidence that the model learned those relationships.
Learned proposals may generalize from patterns but must not be reported as
observed facts absent supporting evidence. The paper reading provides possible
mechanisms and cautions, not a substitute for this objective.

## 2026-11-29 03:33:39 AZT (UTC-07:00) - Historical XIF evidence

**Author:** Copilot, current CKB-side session. The owner redirected the quantity
discussion toward REA business events and accumulations: corpus-scale roll-ups
cannot generally be recomputed during online interaction, so balances retain
selected accumulations. The owner then asked about GenevaERS's historical XIF.

Found archived Geneva 3.3 Executive Information/drill-down source in
`genevaers/members` at revision `c71147d244ccf34808dd7a9006e56ec07a1a67a3`:

- [STGMR49](https://github.com/genevaers/members/blob/c71147d244ccf34808dd7a9006e56ec07a1a67a3/history/V2%3D3Geveva/ASM.BK001024/STGMR49.ASM)
  declares view metadata, key/data definitions with field formats and decimal
  counts, summary rows and detail rows. Summary records include their level,
  next-level relative byte address and next-level record count alongside keys,
  descriptions and summary data. Detail records have keys/data and level 99.
- [STGMR88C](https://github.com/genevaers/members/blob/c71147d244ccf34808dd7a9006e56ec07a1a67a3/history/V2%3D3Geveva/COPYASM.BK001024/STGMR88C.ASM)
  declares per-break-level relative-address and detail-count work tables.
- [STGML42](https://github.com/genevaers/members/blob/c71147d244ccf34808dd7a9006e56ec07a1a67a3/history/V2%3D3Geveva/CICSCOB.BK001024/STGML42.COB)
  describes online retrieval by relative byte address, with no DB2 tables.
  It browses/decompresses a bounded response and returns a continuation address.

This source supports a linked, typed hierarchy of prepared summaries and
detail, not merely disconnected balance totals. Its relevance is a possible
representation of quantities together with the roll-up relationships that
give them meaning, while avoiding a full-corpus scan for each drill-down.
That is a conceptual lead for QILM training/evidence design, not a chosen model
architecture. Source inspection does not prove accounting lineage to raw
business events, arbitrary new aggregation support, current GenevaERS support,
runtime behavior, or learned-model capability. No historical code was copied
into the engine or executed.

## 2026-11-29 03:49:20 AZT (UTC-07:00) - Quantity-informed exploration test authorized

**Author:** Copilot. Owner agrees that quantities should help choose where to
explore next, not merely supply numbers after retrieval, and authorized a
small synthetic proof-of-mechanism test. Explicit owner approval covers local
Python model training/scoring; Scala retains financial fixture preparation and
verification. No financial data upload or measured-engine substitution.

The owner's proposed event-access architecture does not duplicate original
business events inside an XIF-like summary file. Authoritative events would
reside in a database; a resident/started-task GenevaERS service could scan them
when inquiry reaches below the retained-summary frontier. This could reduce
fine-detail indexing requirements, not eliminate scan cost or all indexing.
It is design-only, not verified current-runtime capability.

The quantity path is now framed as learning quantitative structure across
linked accumulations, coupled to meaningful relationship choices. The first
test compares prose, text-number tuples and typed-quantity tuples using a
shared frozen language encoder and learned branch scorers. It is deliberately
smaller than a conversational QILM. The
[pilot declaration](aim/Q2_PROCESS.md#2026-11-29-034920-azt-utc-0700---authorized-synthetic-exploration-pilot)
records contracts, controls, isolation, ablations and thresholds before code.

## 2026-11-29 03:58:41 AZT (UTC-07:00) - First quantity-informed selector result

**Author:** Copilot, direct execution and independent score reconstruction.
The [synthetic mechanism pilot](../../data/test_evidence/qilm_exploration_20261129/README.md)
completed with Scala-owned event accumulation/control preparation and locally
trained post-engine selectors. Mean held-out next-branch accuracy: prose
83.33%, text tuples 77.60%, native linked quantities 99.22%. Disablement and
misalignment reduced native accuracy to 22.66% and 14.84%; a trained
misalignment capacity control scored 34.11%. Predeclared thresholds passed.

This gives a concrete existence example of quantities informing where to
explore next. It does not settle model architecture, novelty, language
generation, general financial discovery or Paper 2's broader objectives. The
language encoder is small and frozen; comparison with fully trained text LLMs
has not occurred. Pattern family/wording/candidate branches are fixed, and
all inspected test cases are now development evidence. Eight focused tests,
224 Scala controls, 2,304 independently rescored predictions and exact
ordinary-score replay support only the stated fixture/selector result.

## 2026-12-10 02:56 AZT (UTC-07:00) - Q2 revision: two tests, substrate removed from the model comparison

**Author: Bob (agent session), recording owner direction of 2026-12-09/10. Design record only; nothing was run.**

1. **Q2 is the Prior test.** The encoding comparison (prose, labeled tuples with numbers as text, native typed quantities)
   holds evidence, task, rows and split fixed and varies the learner/encoding. It no longer carries the posted-versus-IL
   substrate comparison.
2. **The substrate question is the Loss test.** It uses a structured learner on balances versus events and planted pairs
   with identical posted totals. No language model is needed.
3. **Forecasting is registered once.** AIM2 and the three-model forecasting task are one test, in the
   [run plan](../../docs/AIM_RUN_PLAN.md) §6.
4. **Thresholds are re-declared on the new corpus** and frozen by the owner before the first full run. They are not inherited
   from the Nov 29 selector pilot (native 99.22%, prose 83.33%, text tuples 77.60%) or the Nov 30 Phase 2 pilot (native
   63.78%, thresholds missed), which stay as development evidence for their fixtures.
5. **New requirement from the 2026-12-09 pilots.** The Qwen3-0.6B-Base LoRA pilots did not learn the regression task, so the
   Prior test uses a classification outcome and a learnability check; a non-learnable arm is inconclusive, not a null.
6. **Corpus.** The v2 synthetic corpus has vendor churn 0.0% and one agency, class and fund, so it cannot carry the test. A
   v3 generator with planted wording is drafted in the [gate](../../docs/AIM_GENERATOR_V3_GATE.md) §4.6, not approved.

Records: [`AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](../../docs/AIM_TWO_TESTS_AND_CCP_SEPARATION.md). Direct observations: the code
and run facts in the gate. Inherited: the Q2 pilot numbers above.
