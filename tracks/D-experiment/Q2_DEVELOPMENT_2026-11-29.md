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
