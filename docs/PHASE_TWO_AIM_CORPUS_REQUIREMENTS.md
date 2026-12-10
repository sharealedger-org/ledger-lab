# Synthetic corpus requirements for AIM inquiry and outcome evaluation

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

The [constructed MILM fixture](MILM_DESIGN.md) checks quantity-sensitive prediction and linked drill-down. The full-scale eVA preparation below addresses the separate information-loss experiment.
2026-11-16. Status: `active — generation design finalized 2026-12-01`.
Owner direction and proposed experimental requirements for Phase 2 preparation,
with future Phase 3 consumers. Phase 1 edits of Papers 1/2 proceed independently.

## 2026-12-01 generation design: EvaSourcePrep — full-scale source preparation from real eVA data

**Status:** design finalized; Scala implementation in progress.

The AI-substrate corpus is built by a **source preparation job** (`EvaSourcePrep`),
not a small test fixture. This is the same layer as `PhaseTwoCorpus` and
`PhaseTwoWhollySources` — source preparation in Scala with Bash orchestration,
per AGENTS.md. The existing financial engine (TTL → ARE → CKB) processes the
output unchanged.

**Why full-scale from eVA, not a small synthetic slice:**

The Phase 2 corpus has 5,000 vendors and 14 fiscal years, but only 2 agencies,
2 funds, and 2 commodities — identical dimensional structure for every vendor.
Running a small synthetic slice from reference tables would add no information-loss
signal beyond what the QILM Phase 2 pilot already found (63.78%, thresholds not
met). The eVA data provides 20M real PO lines across 247+ agencies, 158+ NIGP
commodity classes, with real ordering seasonality, real amendment rates, and real
commitment-to-payment lags. That is the dimensional variety the experiment requires.

**What EvaSourcePrep does:**

1. Reads `data/external/eva/eva_procurement_{2016..2027}.csv` — 20M real PO rows.
2. Groups by eVA vendor identity, derives observed signal distributions per vendor
   per year: ordering quarter frequencies, amendment rates (`Line Total Change != 0`
   row counts), ordering-to-receiving lag (`Ordered Date` → `Most Recent Receiving
   Date` gap in days).
3. Assigns each vendor to one of the five archetypes based on those observed
   patterns. Assignment is deterministic given a frozen seed.
4. Writes `eva_source_truth.csv` — the truth file recording vendor → archetype.
   This file never enters the engine.
5. Emits synthetic source records in the existing raw eVA PO format (tab-delimited,
   same columns as `VA_opendata_FY2003_small.txt`) with commitment-layer signals
   embedded in the PONUMBER/ORDEREDDATE/PRICE fields by archetype.

The existing TTL → ARE → CKB engine processes those records exactly as today.
Output is `relationships.csv` with real dimensional variety across the full vendor
population. The truth file is a sidecar — written by prep, never read by the engine.

**What does NOT need regeneration:**

- The Phase 2 measured run v2 (`phase2_measured_v2_20261130`) — stays, accepted.
- The QILM batch selector fixture (`phase2_qilm_fixture_v1`) — stays as mechanism
  evidence.
- The Phase 2 continuation conversations v1 — stays as format-design evidence.

**Gate declaration:** `tracks/D-experiment/aim/EVA_SOURCE_PREP_GATE.md`

---

This preparation has not included extensive design of the envisioned AIM models
or their features. Their architectures, feature representations, learning
objectives and training procedures remain undetermined. The focus is imagining
what source-data conditions might provide a useful foundation for richer economic
inquiry. Possible functionality motivates the corpus conditions below; it is not
a specification of models already designed or evidence that those conditions
will be sufficient for the desired capabilities.

---

## 2026-11-30 design revision: information loss framing and real VA scaffolding

**Supersedes** the dimensional design table in SESSION_HANDOFF.md (2026-11-30
14:44 AZT). The generation contract, what does NOT need regeneration, and the
component and process conditions table below are unchanged.

### The primary question the AI-substrate corpus must answer

The monograph (Paper 2 §5.1, §5.3, §2.1) frames the experiment more precisely
than the previous "relationship navigation" framing: **does information destroyed
by the posting step carry predictive signal that the pre-posting commitment layer
preserves?**

This determines how the corpus must be organized. The corpus is not primarily a
test of whether the model can navigate varied agency-commodity dimensions. It is a
test of whether the model extracts signal from the commitment layer that the posted
layer cannot supply. The posting step is the treatment; the commitment layer is the
control condition.

### Three testable information-loss cases

The posting step destroys three things that are testable with a small corpus:

1. **Commodity timing.** A vendor whose ordering clusters in Q1 of each year looks
   identical to one with uniform ordering, once both are posted to the same
   expenditure total. The commitment layer preserves the ordering seasonality; the
   posted layer does not. A model that sees the commitment layer should predict
   payment timing better than one that sees only expenditures.

2. **Revision rate.** A purchase order amended 3–5 times before payment carries
   procurement friction signal. The expenditure record carries only the final
   payment. The commitment layer carries the full amendment history. Amendment rate
   predicts vendor relationship instability; that signal is absent from the posted
   layer by design.

3. **Commitment-to-payment lag.** The interval between commitment and expenditure is
   the pre-default signal analog from the monograph (§1 intro). A vendor whose lag
   increases year-over-year shows a stress pattern invisible in the expenditure
   ledger. The commitment layer preserves the lag; the posted layer destroys it.

### Vendor archetype design organized by commitment-layer signal strength

Replace the dimensional variety framing (agencies 1–4 per vendor, etc.) with
archetypes organized by what the posting step destroys:

| Archetype | Commitment layer signal | Posted layer signal | Truth label |
|---|---|---|---|
| **Strong seasonal** | Ordering clusters Q1 of each year | Payments uniform across year | `SEASONALITY_PRESERVED_IN_COMMITMENT` |
| **High amendment rate** | 3–5 PO amendments before final payment | Single expenditure record per period | `FRICTION_VISIBLE_IN_COMMITMENT` |
| **Lag drift** | Commitment-to-payment lag increases year-over-year | Expenditure amounts stable across same period | `STRESS_SIGNAL_IN_COMMITMENT_LAG` |
| **Null signal (control)** | Commitment and payment layers carry identical timing | Expenditure reproduces commitment exactly | `NO_INFORMATION_LOSS` |
| **Misleading commitment** | Commitment layer shows seasonal pattern; payments unrelated | Payments follow independent seasonal pattern | `COMMITMENT_MISLEADS` |

The control case (`NO_INFORMATION_LOSS`) is required. A model that always improves
on the commitment layer is not confirming the information-loss hypothesis; it may
be overfitting to the dimensional scaffolding. The misleading case
(`COMMITMENT_MISLEADS`) tests whether the model can abstain rather than be fooled.

### Real VA open data as dimensional scaffolding

Use real VA dimensional data with **owner-assigned associations** rather than fully
synthetic dimensions. The model cannot recover real VA relationships because those
are not being used — the associations are assigned by the owner. The real dimensional
scaffolding (agency spending volumes, commodity frequency distributions, fund type
patterns, contract cycle lengths) provides honest variability the generation cannot
fabricate.

**VA data sources available for dimensional scaffolding:**

All five `aRef*` tables below are now populated in `data/` (downloaded 2026-12-01
from `github.com/KipTwitchell/universal_ledger/data`). `aRefFundCSV.txt` and
`aRefObjectCSV.txt` were previously empty locally; `aRefProgramCSV.txt` and
`aRefSourceCSV.txt` are new additions. Owner decision #4 (dimensional scaffolding
scope) is resolved: use the full five-table pool for the first generation slice.

| Source | Fields available | Scaffolding use |
|---|---|---|
| `data/aRefAgencyCSV.txt` | 326 agency codes/names, real rename history | Agency assignment pool; rename ambiguity cases |
| `data/aRefObjectCSV.txt` | 472 object codes (24 2-digit classes, 4-digit hierarchy) | Object code assignment pool; archetype-to-object mapping (see below) |
| `data/aRefFundCSV.txt` | 10,645 fund-detail rows, 24 distinct fund types | Fund assignment pool: General, Special Revenue, Highway, Enterprise, Internal Service, Trust & Agency, Higher Ed |
| `data/aRefProgramCSV.txt` | 2,486 sub-programs, 10 program functions | Program/function assignment; links vendor commodity to mission area (Education, Transportation, Justice, etc.) |
| `data/aRefSourceCSV.txt` | 2,275 source codes | Revenue/funding source: General Fund vs Federal Grants vs Dedicated Special Revenue |
| `data/VendorMaster_real_sample.csv` | NIGP class assignments, geographic region | Commodity class pool; real vendor-class concentrations |
| **eVA contract awards** (`eva.virginia.gov/pages/eva-data-download.htm`) | Contract award → PO → expenditure three-layer structure; delivery confirmations; vendor performance ratings | Commitment-to-payment lag (real); third layer above PO |
| **DGS COVITS** (`dgs.virginia.gov/procurement-services/state-contracts/`) | Statewide contract vs. one-off; contract expiration/renewal events | Structurally different vendor relationship types; temporal signal invisible in expenditure ledger |
| **DPB appropriations** (`dpb.virginia.gov/budget/`) | Budget by agency/program/object as codes; appropriations-to-expenditure gaps | Underspend/overspend signal per agency-commodity; real gap the generation cannot invent |

**Object-class-to-archetype mapping** (drives commitment-layer signal assignment):

| 2-digit object class | Name | Archetype |
|---|---|---|
| 12 | CONTRACTUAL SERVICES | `FRICTION_VISIBLE_IN_COMMITMENT` — amendment-prone, multi-revision POs |
| 13 | SUPPLIES AND MATERIALS | `SEASONALITY_PRESERVED_IN_COMMITMENT` — Q1 stocking pattern |
| 14 | TRANSFER PAYMENTS | `STRESS_SIGNAL_IN_COMMITMENT_LAG` — high-volume; lag drift measurable |
| 15 | CONTINUOUS CHARGES | `NO_INFORMATION_LOSS` — recurring; commitment mirrors payment |
| 21 | PROPERTY IMPROVEMENTS | `STRESS_SIGNAL_IN_COMMITMENT_LAG` — multi-year capital; large lag drift |
| 22 | EQUIPMENT | `FRICTION_VISIBLE_IN_COMMITMENT` — capital procurement; high amendment rate |

**Experimental discipline required:**

- Ground truth (which archetype each vendor has) goes in the truth file only. The
  model never sees it.
- Real VA dimensional data populates the visible records.
- The planted signal is present in the commitment layer and absent from the posted
  layer by construction.
- Run the same test twice — once on the posted substrate, once on the commitment
  layer — to measure what the posting step destroyed. This is the core comparison.

### Owner decisions required before writing any Scala

1. ~~**Which VA open data sources to access first.**~~ **RESOLVED 2026-12-01.**
   eVA procurement data downloaded for all 12 available years (2016–2027):
   ~20.1 million PO line rows, ~10 GB, in `data/external/eva/`. The eVA data
   includes `Ordered Date`, `Most Recent Receiving Date`, `Line Total Change`
   (amendment signal), and `Contract Type` (statewide vs. agency vs. optional).
   This provides real commitment-to-payment lag, amendment rate, and ordering
   seasonality signals for all five archetypes.
   DGS COVITS portal is not programmatically accessible (no bulk download).
   The `Contract Type` field in the eVA data covers the statewide-vs-one-off
   distinction COVITS would have added. DPB appropriations are only available
   through interactive reports, not bulk CSV. `BudgetRules.csv` already
   simulates the appropriations-gap signal for the generation slice.
   See `data/external/README.md` for the full manifest and usage notes.

2. ~~**Truth file format.**~~ **RESOLVED 2026-12-01.** All five archetype labels
   are used in the first generation slice. The goal is testing broad data
   approaches, not narrow VA discoveries; the full label set is required to
   avoid a model that games the test by always predicting signal present.
   Truth labels: `SEASONALITY_PRESERVED_IN_COMMITMENT`,
   `FRICTION_VISIBLE_IN_COMMITMENT`, `STRESS_SIGNAL_IN_COMMITMENT_LAG`,
   `NO_INFORMATION_LOSS`, `COMMITMENT_MISLEADS`.

3. ~~**Abstention scoring.**~~ **RESOLVED 2026-12-01.** A correct abstention on
   a `COMMITMENT_MISLEADS` vendor scores identically to a correct identification
   on any other archetype. A wrong confident answer on a `COMMITMENT_MISLEADS`
   vendor scores as a failure. No partial credit for the first evaluation pass.

4. ~~**Dimensional scaffolding scope.**~~ **RESOLVED 2026-12-01.** All five `aRef*`
   tables downloaded from `github.com/KipTwitchell/universal_ledger/data` and
   verified in `data/`: 326 agencies, 10,645 fund rows (24 fund types), 472 object
   codes (24 2-digit classes), 2,486 sub-programs, 2,275 source codes. eVA
   procurement data (2016–2027, ~20.1M rows) adds real NIGP class frequencies,
   ordering seasonality, amendment rates, and lag distributions. The
   dimensional pool for the first generation slice is the five `aRef*` tables
   plus `VendorMaster_real_sample.csv` calibrated by the eVA frequency
   distributions.

**All four owner decisions are resolved. Scala generation job may now be written.**

---

The synthetic population should support reconstruction of connected economic
activity from historically disconnected process records, followed by evaluation
of tentative outputs against later evidence and realized outcomes. It should also
support conditional projections and probabilistic forecasts under temporary,
future-dated reference and rule versions. These capabilities connect financial
and risk inquiry through shared economic evidence without making scenario
arithmetic itself a probability model.

The owner identifies Papers 5/6 in Phase 3 as a home for the later AIM results,
with a possible addition to Paper 5's engine work. This extends the earlier
Phase 2/Papers 3/4 preparation rather than moving every future engine into the
initial generator. Exact manuscript structure remains with the writing sessions.

## Self contained population and empirical calibration

Build one versioned fictional population containing source events, masters,
reference histories, process-specific identifiers, generation specifications and
controls. Preserve the observed Virginia corpus separately. The completed
[reporting execution](../data/test_evidence/report_sorted_v3_20261116/README.md)
can inform activity distributions and workloads; it does not identify the missing
real actors or prove component relationships. Generated vendor, employee and
revenue-party identities retain distinct roles and namespaces. Preserve controlled
missing identity, ambiguous relationships and legitimate summary-grain records.

A component business model supplies a generating account of an activity spanning
several processes. The simulated operational systems need not know that complete
account: some grew independently, retain incompatible identifiers or classify the
same activity differently. A private generating context ID must not become a
universal join key in the model's evidence. A known private connection is not
necessarily inferable from the exported records.

## Component and process conditions

| Condition | Generated evidence and source behavior | Candidate AIM or engine question | Evidence needed to evaluate it |
|---|---|---|---|
| Connected component with integrated sources | Procurement, delivery, payment, staffing and receipt records share supported business references | What economic activity and obligations does this component represent? | Declared relationships, actual process outputs and independent totals |
| Historically disconnected sources | Local identifiers, different classifications, partial crosswalks, inconsistent names and process-specific dates | Which records can reasonably be connected, and what remains unresolved? | Private relationship truth plus an explicit inferability class |
| Partial modernization | New business references arrive prospectively; earlier history has only incomplete evidence | Which source-system changes improve linkage and inquiry? | Matched scenario variants with the same underlying activity and declared added fields |
| Tentative component output | Proposal, commitment, expected delivery, staffing plan and projected receipts precede actual activity | What was expected, on what evidence, and with what uncertainty? | Versioned proposal, assumptions, forecast issue time and intended outcome measure |
| Later completion or correction | Delivery, invoice, settlement, cancellation, revised responsibility or late reference records arrive afterward | What happened, how did it differ, and which earlier interpretation should change? | Stable lineage to the tentative output; separate effective and availability dates |
| Misleading overlap | Shared location, person name or organizational membership without the hypothesized relationship | Should the model abstain or reject a connection? | Negative and ambiguous cases across independent generation mechanisms |
| Partial or never observed outcome | A commitment is canceled, measurement arrives late or an outcome remains unavailable | Can the model distinguish uncertainty, censoring and failure? | Outcome observation status and evaluation rules that do not score missing as zero |

Include multiple business components and independent background activity; do not
make every employee, payer or expense part of one vendor story. Components may
share participants, divide or merge over time, and produce outputs consumed by
several processes. Preserve many-to-many relationships rather than replacing them
with an always-correct one-to-one linkage.

## Temporal and outcome contracts

Retain the following separately, using explicit versioned fields or sidecars
before choosing executable headers and parsers:

- Economic event/effective time: when an event or business version applies.
- Availability/recorded time: when the evidence became available to the consumer.
- Proposal or forecast issue time and target horizon: when an expectation was made
  and what later period or outcome it concerns.
- Scenario identity, parent baseline and reference/rule versions: which conditional
  world produced the output, including temporary future-dated versions.
- Proposal/output lineage and later resolution: what a completion, correction,
  replacement or cancellation refers to, including partial and disputed matches.
- Outcome occurrence, outcome availability and observation status: what happened,
  when it could be evaluated, and which outcomes remain unknown.

Produce three distinct evaluation views: the evidence available at decision time;
the later interpretation of that same historical activity using subsequently
available evidence; and realized outcomes at a declared observation cutoff. A
recast view may revise interpretation or classification without rewriting the
original evidence available to a historical model. An outcome match is itself
versioned evidence when it depends on inferred linkage.

Interpret “projected recast condition” here as a scenario's proposed interpretation
or classification of economic state. It is not automatically an accounting
reclassification journal. If a policy requires reclass, a separately declared SJE
engine and posting contract must implement it. If it requires only a conditional
view, keep the result analytical.

## Forecasting and risk conditions

| Candidate experiment | Corpus requirements | Conditional calculation and probabilistic question |
|---|---|---|
| Payment and delivery timing | Due dates, expected and realized delivery/payment dates, amendments and partial settlement | Calculate scheduled exposure; estimate delay or noncompletion risk |
| Cash and funding pressure | Obligations, expected receipts, opening state and compatible scope/currency | Project cash under a scenario; estimate likelihood and severity of a shortfall |
| Concentration and shared dependencies | Supported vendor/component/agency links plus common drivers and misleading overlaps | Calculate linked exposure; estimate joint disruption rather than assume independence |
| Future reference change | Temporary hierarchy, ownership, responsibility or rule versions with explicit issue/effective dates | Recast future financial views; evaluate forecast changes against the relevant realized outcomes |
| Stress and regime change | Explicit driver scenarios, probability assumptions where supplied, alternative mechanisms and rare cases | Show conditional losses; separately test calibration and sensitivity of probability estimates |

Scenario weights may be assumptions, generator frequencies or estimated
probabilities; label their source. Executing a balanced stress scenario establishes
its conditional accounting consequence, not its probability or causal realism.
Use realized observations and independently specified mechanisms to assess
probabilistic claims. Rare-event evidence and sample sufficiency constrain which
risk results are defensible.

Financial and risk outputs should refer to the same exposure/event lineage,
cutoff, units, scope and scenario version. Risk measures remain distinct from
accounting balances. A valuation, provision or other risk-related accounting
consequence requires its own policy, balanced SJE rules and actual downstream
posting consumer; a risk score does not silently create a journal.

## Proposed lifecycle inspection case

A fictional public-service component plans delivery, procures a vendor service,
assigns employee responsibility and anticipates a program receipt. Its separate
systems initially lack a complete shared business reference. It emits a tentative
cost, completion date and expected receipt schedule. Later, a partial delivery,
revised invoice, changed employee responsibility and delayed receipt complete or
contradict parts of that view. Some evidence arrives after its effective date.
An unrelated component shares an address to provide a plausible false match.

At the earlier cutoff, ask for the supported obligations, conditional cash view,
uncertain connections and forecast. Then introduce a temporary future hierarchy
and revised delivery assumptions in a separate scenario. After the later evidence
arrives, measure the actual outcome, forecast error and supported explanation of
the differences. Re-run matched variants with a new source-system correlation
field and observation timestamps to measure what those changes enable. Keep the
underlying economic activity fixed in these source-quality comparisons.

This is an inspection case, not a frozen Q2 task or sufficient model evaluation.
Include cases where improved fields do not resolve the question and where a
plausible projection fails under a held-out mechanism.

## Source system implications to test

Treat source-system improvements as experimental variables: stable local record
identity, explicit obligation-to-settlement references, dated participant roles,
versioned corrections, effective/availability timestamps, forecast versions and
resolution links. Compare disconnected, partially connected and integrated
source profiles over matched generated activity. Evaluate both utility and the
additional capture, maintenance, processing and storage requirements.

The resulting evidence could identify which changes are useful prerequisites for
an AIM capability and which are unnecessary. Synthetic results alone do not
establish that an organization can obtain the required fields accurately or
inexpensively; that remains a question for observed deployments.

## Envisioned AIM functionality and possible evaluation

These are functional hypotheses and candidate comparisons to inform data
preparation, not selected model designs, feature sets or a frozen evaluation.

| Prototype capability | Initial comparison | Measures to define before evaluation |
|---|---|---|
| Supported relationship reconstruction | Declared exact/rule linkage, selected current-model baseline and proposed AIM approach | Precision/recall where truth is observable, calibration, supported abstention and false assertions |
| Historical and later-completed inquiry | Exact reconciled query/reference results and matched model inputs | Numerical correctness, evidence support, cutoff violations, coverage and response consistency |
| Tentative-to-realized outcome explanation | Explicit lifecycle matching plus selected model baselines | Resolution accuracy, error attribution, unsupported causal claims and usefulness under a stated rubric |
| Conditional financial projection | Declared deterministic engine/reference outputs | Balance, lineage, scope/currency agreement, reproducibility and measured processing cost |
| Probabilistic forecasting and risk | Selected simple forecasts/risk baselines and matched information sets | Forecast error, proper probability scores where applicable, interval coverage/sharpness and tail uncertainty |

“More useful” must specify the task, user decision and scoring rubric. “Trusted”
means demonstrated properties under stated conditions, including uncertainty and
abstention; it is not a general label earned by balancing arithmetic. Separate
model architecture comparisons on identical evidence from source-quality
comparisons and combined system comparisons.

Envisioned AIM functionality intentionally influences source-condition and corpus
design. Describe that influence in Papers 5/6 without implying that extensive model
or feature design preceded generation; record the resulting scope and selection
bias. Detailed model/feature design and corpus inspection can subsequently inform
each other. Freeze named corpus,
feature, baseline and evaluation versions after exploratory inspection. Reserve
independent mechanism families and context groups, not just shuffled rows or new
seeds from the same recipes. Keep outcome truth out of historical model features;
expose training labels only under the declared training contract. Publication of
an inspection corpus does not make it a blind test set.

## Architecture and implementation boundary

Generation remains source preparation in Scala, with Bash orchestration. Context
order emits process/entity-addressed instructions; determining-key assignment and
entity/effective-date order remain declared sort/merge boundaries. Disconnected
business references may require multiple sorted bridges. A conceptual business
component does not imply that every process shares one execution key or physical
scan. Current context/entity state must remain bounded; declare additional sorts
or materializations where required.

Future financial engines consume canonical SJE/ledger contracts and produce
balanced, traceable SJE structures where accounting is generated. Perspectives
aggregate only. Scenario state is isolated from accepted baseline state, with
explicit parentage and publication/completion status. Later outcome evidence
reaches its declared reconciliation/evaluation consumer through a versioned
resolution contract; merely writing an engine output is insufficient.

Before implementing any new slice, enumerate schemas/parsers, CKB keys and order,
state limits, process/partition boundaries, lineage, temporal selection, controls
and actual downstream consumers under the [architecture gates](AGENTIC_ARCHITECTURE_GATES.md).
Run the unchanged baseline and the cheapest adversarial fixture first. Existing
bounded pilot and full reporting results do not verify these proposed capabilities.
Record any missing target-runtime capability in the
[gap register](GENEVAERS_CAPABILITY_GAP_REGISTER.md) before claiming measured support.

The immediate deliverable is an inspectable, self-contained synthetic sample and
its capability/evidence matrix. Define data families needed for later scenarios
now, but do not require full forecasting, allocation or reclass engines before
initial inspection. Full-scale generation, Q2 protocol freeze and later Phase 3
execution retain separate admission and evidence requirements.
