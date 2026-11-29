# Q2 development: Paper 1 progression and Phase 2 readiness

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
