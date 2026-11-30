# Q2 exploration process

## Aggregate evidence emitted by reporting

The shared Scala reporting pass writes `aggregate_nodes.csv` and
`aggregate_links.csv` at the vendor break. Each relationship cell supplies
signed amount and row-count facts. Each leaf links to an event and an agency
roll-up under a vendor, fiscal year and currency root. Those two paths overlap.

From `02-foundation/va_pipeline`, load a vendor's graph directly from the
report output with the existing bounded reader.

```bash
sbt "runMain org.universalledger.foundation.va.ledger.AggregateEvidenceGraph --engine REPORT/aggregate_nodes.csv REPORT/aggregate_links.csv VENDOR"
```

Use `parents NODE` to inspect both links from a leaf and
`export NEW_DIRECTORY` to write the three matched evidence encodings. The
reader applies its 32 KiB input and 64-node limits to the selected vendor.
The reader scans both report files to select that vendor. The CLI reports the
total size of the two files as `input_bytes`.

## Report-derived evidence graph, 2026-11-29

`ReportEvidenceGraph` (main sources, beside the reader) derives a bounded
aggregate-evidence graph from one accepted engine `relationships.csv` and a
fiscal year: verbatim leaf cells plus exact Scala roll-ups (root, vendor,
event, vendor-x-event) with partition reconciliation enforced before writing.
Mixed currencies, duplicate cells and budget overflows fail closed. Output
feeds the existing reader/encodings unchanged. Usage:

```bash
cd 02-foundation/va_pipeline
sbt "runMain org.universalledger.foundation.va.ledger.ReportEvidenceGraph REPORT/relationships.csv 2031 NEW_OUTPUT_DIRECTORY"
```

Roll-ups are derived research evidence over accepted report cells, labeled in
`GRAPH_SOURCE.txt`; they are not engine-emitted canonical state, and the
synthetic-fixture graph remains available via `QilmFixture --graph`. See the
[audit outcome](../../../docs/VERIFICATION_AUDIT_REGISTER.md) and evidence
`G:\ledger-lab-runtime-data\phase2-report-graph-20261129`.

## Bounded linked-aggregate development prototype, 2026-11-29

The owner approved the [starting graph/state contracts](../Q2_DEVELOPMENT_2026-11-29.md).
The new Scala `AggregateEvidenceGraph` is packaged beside `FinancialTupleExplorer`
in the standalone Foundation project, following the existing research-interface
pattern. Its logical role is Track D post-engine research, not financial
processing, CKB placement, production perspective aggregation or a trained model.

The existing `QilmFixture` can now generate a named graph fixture. Headered
`nodes.csv` holds node/source identity, grain, a nested CSV of categorical scope
pairs, measure, unit, period, availability and exact value. `links.csv` holds
parent/child identity and `refines_scope`. An independent native typed payload
has `node_id,measure,unit,period,availability,value`; quantity values are markers
in native language text, while digit-bearing categorical identifiers remain text.
Prose/text tuples/native text-plus-payload use the
same evidence, including unavailable records.

The complete graph is limited to 64 nodes, 128 links and 32 KiB of combined
input CSV bytes; each complete encoding is independently limited to 32 KiB.
Actual reads and incremental serialization are bounded, including decimal
precision/scale expansion. Invalid or oversized cases fail explicitly; variants
are not independently truncated. The 512-MiB JVM heap allowance and OS working
set are separate from serialized evidence and future model context/weight memory.

From the repository root, generate a **new** fixture directory and open the reader:

```bash
cd 02-foundation/va_pipeline
sbt "Test / runMain org.universalledger.foundation.va.ledger.QilmFixture --graph ../../session-run.tmp/q2-aggregate-graph"
sbt "runMain org.universalledger.foundation.va.ledger.AggregateEvidenceGraph ../../session-run.tmp/q2-aggregate-graph/nodes.csv ../../session-run.tmp/q2-aggregate-graph/links.csv"
```

Example development interaction:

```text
next root
next period-group-0
parents agency-0__period-0
show agency-0__period-0
show observed-empty
show unavailable-detail
show unsupported-event-detail
export NEW_DIRECTORY
quit
```

An optional third CLI argument is a bounded UTF-8 commands file. Use it for
admitted/background execution, where stdin is not reliably inherited.
Export produces matched encoding files, `native_quantities.csv`, byte/count
receipts and `GRAPH_COMPLETE`; an existing output directory is rejected.
Links refine scope, not additive partitions: shared children cannot justify
summing overlapping parents.

Windows execution passes: 47 nodes/78 links, 27,738 input bytes and encoded sizes
22,017/20,137/30,064 bytes. Actual reader exports match the producer byte-for-byte;
multiple parents, exact signed/zero/unavailable values and unsupported-detail
errors are demonstrated. Tests cover malformed/duplicate/dangling/cyclic evidence,
unit mismatch, literal quoted IDs, extreme decimal scales and all budget boundaries.
See the [audit](../../../docs/VERIFICATION_AUDIT_REGISTER.md) and final external
evidence `G:\ledger-lab-runtime-data\phase2-graph-budget-final-20261129`.

This graph is explicitly synthetic and development-exposed. The first link
contract is same-source/grain scope refinement only; general cross-grain/source/
derived-measure DAG edges and a larger external loading frontier are unsupported.
No learned ranking, conversational response, quantity/link ablation or held-out
model result follows. Select a model/tokenizer, context/weight budgets and fresh
grouped investigation cases after inspecting useful interactions. No new Python
or model training is authorized by this prototype.

## Working Q2 and Phase 2 opening, 2026-11-29

The owner approved the [initial Q2 contract](../Q2_DEVELOPMENT_2026-11-29.md)
and directed documentation followed by initial bounded tests. Phase 2 is open
for development; Q2-final, the four lifecycle cost points and a DAG-aware model
are not established by that approval.

The model direction is now a memory-bounded working view of linked aggregate
evidence supporting useful investigations beyond predefined questions.
Distinguish this evidence DAG from the financial execution DAG. Give prose,
text-number tuples and native typed quantities identical nodes, relationships,
scope and quantities. Test unseen combinations/paths, quantity and graph-link
ablations, unsupported requests and abstention; graph-loading and model choices
remain development decisions. Preserve exact engine facts and do not duplicate
the authoritative business-event store in the model representation.

Initial implementation/tests run on the larger Windows machine. After the
tests and configurations are proven, repeat frozen experiments on the Intel Mac
for publication measurements, with comparable workload/resource boundaries.
The existing selector results below remain development mechanism evidence.
Allocation/reclass and broader generated-process work remain Phase 3 extensions,
not prerequisites for the initial Phase 2 model.

## Explore before freezing the test

Phase 2 explores whether an LLM can learn a financial language from native tuples and use it for interactive, multidimensional inquiry. The two experimental dimensions are how the model learns and which financial substrate it sees. Candidate substrates are source events, posted GL, and Instrument Ledger evidence. Allocation and reclass are outside this proposed Phase 2 scope.

Use the accepted reports to try an interaction, inspect the actuals, and change the question when the result warrants it. Record the source, the attempted interaction, failures, and what changed in the design. Use a query-generating assistant as an interactive baseline and a route to verified actuals. The same interface can later query the trained models. Cases inspected during exploration are development examples.

## 2.1 Financial tuple and metric learning

The local explorer is a post-report development consumer. It reads the accepted
relationship CSV at its existing vendor, year, event, currency, agency, fund,
commodity, and contract grain using the pipeline's CSV library. A session holds
at most 20,000 cells for one vendor and fiscal year. It filters and ranks existing
cells and displays paired encodings. The scan has no key-order dependency or
intermediate materialization. It has no posting, CKB, new financial aggregation,
or cost-curve measurement role. Check displayed values against the acceptance
manifest's report and label results at cell grain.

Start with one small Instrument Ledger-derived slice and encode the same evidence three ways.

1. Verbalized records with numbers as text.
2. Financial tuples with numbers as text.
3. The same tuples with an independent typed quantity path that informs
   relationship/continuation choices. A numerical prediction head is optional,
   not the definition of success.

Encode measure identity, unit or currency, grain, period, and availability. Keep identifiers categorical, even when written as digits. Preserve sign and distinguish observed zero, unavailable evidence, and values deliberately hidden for a training task. Keep exact ledger values in the engine-produced reference outputs.

Try predicting a field and its associated measure from a partial tuple. Reverse the direction by supplying a measure or range and asking for matching fields. Rotate the starting fields and inspect what happens when amount is replaced by count. Compare categorical completion and numerical error separately. Use the same underlying training evidence and comparable model conditions when the experiment is measured.

## What could follow

If both directions work, test new combinations of familiar dimensions and measures. If only one works, probe that direction explicitly and inspect sensitivity to zeros, sign, scale, missingness, and ambiguity. When the interaction is useful, compare achievable inquiry across financial substrates and replay whole investigations against the trained variants and the query baseline.

Freeze definitions, comparison conditions, and fresh evaluation cases once exploratory results identify what is worth measuring.

## First exploration, 2026-11-18

**Question.** Holding vendor, period, event, currency, fund, commodity, and contract fixed, does changing from signed amount to row count change the leading agency? Does supplying a different amount range change which agencies qualify?

**Evidence.** Read the corrected `report/relationships.csv` from `session-run.tmp/phase2_reporting_three_way_v1`. Its SHA-256 matched the accepted [report manifest](../../../data/test_evidence/reporting_three_way_20261117/completion/report_hashes.csv). The Scala report groups direct movement records. Its count is the number of contributing rows. Signed amount and sum of absolute input amounts are separate measures.

The first candidate used the known PO placeholder `999999999999`. The agency drilldown is meaningful for that group, but treating it as a supplier profile would misstate the evidence. I repeated the search with the report's attributed-vendor convention and checked the complete selected slice against the accepted report. The case was selected for a ranking change, so it supplies an example rather than a frequency estimate.

| FY2044 USD commitment, fund 0000, commodity 45000, contract 0 | Signed amount | Contributing rows |
|---|---:|---:|
| College of William and Mary | $3,631.42 | 5 |
| New River Community College | $170.17 | 3 |
| Virginia Tech | $1,504.41 | 16 |

Vendor key `v000624713229648432276230057853276173`. William and Mary leads by amount. Virginia Tech leads by count. For half-open amount ranges, $0–$500 returns New River, $500–$2,000 returns Virginia Tech, $2,000–$4,000 returns William and Mary, and $4,000–$5,000 returns an empty result within this slice.

The inspection also found a represented zero commitment with one contributing row and a signed expense-payment amount of −$1,073.70 with an absolute amount of $1,073.70. The negative aggregate alone does not establish an event's reversal lineage.

**What changed for 2.1.** Include a task that changes the ranking measure while keeping the context fixed. Include reverse queries with several different ranges and an explicit empty-result case. Carry identity attribution and contract status into the tuple. Preserve reported zero, an empty result within the selected scope, and unknown evidence as distinct conditions.

One development example can be rendered as “For the selected vendor, Virginia Tech had $1,504.41 in USD commitments in FY2044, from 16 direct movement rows, in fund 0000 and commodity 45000, with contract unattributed.” The equivalent tuple carries the same dimensions, contract status, and the two typed measures. The exact report queries demonstrated the interaction and supplied reference answers. No model was trained or scored.

## Run the interactive explorer

For a fresh checkout, the versioned [starter data](../../../data/q2-development/README.md)
and `bash scripts/start_q2_explorer.sh` restore the report and launch the standalone
Scala project. The historical machine-local paths below describe the first replay.

Run this from the repository root. It opens the full accepted local report and retains only the selected vendor and fiscal year. Filters are exact and intersect. The explorer displays report cells at their stored grain, so select the event, currency, fund, commodity, and contract before interpreting a rank as a comparison among agencies.

```bash
report="$PWD/session-run.tmp/phase2_reporting_three_way_v1/report/relationships.csv"
vendor=v000624713229648432276230057853276173
main=org.universalledger.foundation.va.ledger.FinancialTupleExplorer
sbt "va_pipeline/runMain $main $report $vendor 2044"
```

The workspace also has a fresh build from the cached Scala compiler and dependencies. Launch it directly when sbt cannot write to its boot cache.

```bash
java -Xmx512m -cp "$(cat session-run.tmp/q2-explorer/fresh-classpath.txt)" \
  "$main" "$report" "$vendor" 2044
```

Try these commands in the same session.

```text
where event COMMITMENT
where currency USD
where fund 0000
where commodity 45000
where contract_id 0
values agency
rank amount
rank rows
range amount 500 2000
example 1
mask 1 agency
mask 1 amount
range amount 4000 5000
reset
export session-run.tmp/q2-explorer/my-development-cases.csv
quit
```

The export creates a new CSV from the active dimension filters. It emits one masked example per cell and target, with the same evidence in prose, text tuple, and numeric-marker tuple. Pass `typed_tuple` and its ordered `numeric_payload` together. Use `cell_id` to group renderings and `reference_answer` for supervision or scoring. Neither column belongs in the model prompt. Exclude absolute amount from all three paired inputs because it can reveal the hidden signed amount. Retain it in the explorer as a separate measure.

## Interactive replay and implications for 2.1

- The FY2044 replay reproduced the previous amount and count rankings and exercised range selection, an empty range, and numeric and categorical masks. The all-cell export contains 240 paired examples across 80 cells, with two observed zero amounts. The CSV check verified one example per cell and target, a mask in each rendering, and a numeric payload entry per numeric marker.
- In a separate attributed FY2041 expense-payment slice, the explorer preserved `-1073.7` as a numeric value and agency code `32` as a category. When the amount was masked, the numeric payload contained only the row count.
- Replaying the FY2044 commitment filters in FY2043 returned just William and Mary at $2,300 across four rows. The $500–$2,000 band was empty in FY2043 and returned Virginia Tech in FY2044. A range-conditioned question needs a period even when its other dimensions stay fixed.
- These examples reveal the difference between completing a field from a known exact measure and returning a set of plausible fields from a measure range. The current export supplies the first task. The exact range replay supplies reference answers for the second task. A future training batch should represent range endpoints, wildcard fields, and empty results explicitly if we want to test learned range-conditioned suggestions.
- Keep related cases together when preparing fresh test data. All three target masks for a cell share a cell ID, and nearby years can repeat the same vendor, agency, and commodity context. A row-random split could reward recall of that context. Current exports are development data.

Local transcripts, example CSV, and verification logs are under `session-run.tmp/q2-explorer/`. The standard sbt launch could not write its boot lock in the restricted session. A fresh cached Scala compilation of the pipeline and test sources succeeded, and ScalaTest reported 165 passed. The connected identity fixture passed separately using its retained output. The explorer replay used the accepted reports. This run supplies no trained-model result.

## Session log: 2026-11-18, language interface and learned continuation

The ARM session restored the owner-provided OneDrive relationship report after
verifying its archive checksum. Standalone Scala compilation succeeded and the
documented FY2044 vendor loaded 80 cells. The explorer was opened in Terminal.
`rank amount` sorts existing cells by signed amount; it does not aggregate agency
totals. Payroll exploration was discussed, but payroll categories were not mapped
and no payroll result was produced. Employee counts cannot be inferred from
contributing-row counts.

The owner accepted an LLM conversational interface to this exact explorer and
preferred the term **explorations**, rather than queries suggesting generated SQL.
The assistant initially proposed translating language into explicit financial
dimensions, filters and requested measures. The owner corrected that narrowing:
requiring users to specify categories adds little new functionality. The intended
experiment should expose prediction of the next response with an associated
measure, allowing relevant fields or learned concepts to emerge from context.

Working interpretation: financial tuples are a learned representation, not a
form the user must complete. An open request such as “Where should we look next?”
may elicit a proposed financial relationship and numerical prediction with stated
uncertainty. This remains a hypothesis. The current Scala explorer provides exact
reference cells; no trained financial model, conversational continuation score,
or numerical-head result has been demonstrated. Scala mainline financial
processing remains unchanged; a learned consumer does not replace its accounting.

### Continuation pilot design — scale and sequence

The pilot has three phases, not one. The phases must run in order because the
response format defined in phase 1 constrains what can be generated at scale in
phase 2 and trained in phase 3.

**Phase 1 — Stabilise the response format (small, by hand, ~8–10 conversations)**

Author a small number of conversations against the real report output. Each
conversation starts with an open interest expressed in natural language,
has 2–3 turns where the question shifts (measure changes, period shifts,
direction reverses), and includes at least one empty-result case and one
request the data cannot support (abstention). The candidate next response
for each turn must carry: a proposed financial relationship, associated
signed measure and unit, period, grain, and stated uncertainty or abstention.
Do not require every dimension in the user's turn — that is exactly the
narrowing the owner rejected. The purpose of phase 1 is not to produce
training data; it is to discover what a good continuation response actually
looks like, and to stabilise that definition before generating at scale.

Each turn of each conversation is a *development example*. Label retrieved
facts separately from predictions. Verify supported cells against the Scala
explorer; broader totals need a declared computation. Record cases where the
proposed response is wrong or empty — those inform the response format as
much as the successful cases.

**Phase 2 — Industrialise once the format is stable (50–600+ conversations)**

Once phase 1 produces a stable response format, the same authoring process
can be applied systematically against the full 5000-vendor, 14-year corpus.
The financial substrate is already there; the bottleneck is not data, it is
knowing what a good response is. With a fixed format:
- 50–60 conversations give enough variety for a first meaningful training run.
- 600+ give a solid training set with a proper held-out split.
- Reserve entire vendor groups and fiscal-year ranges for held-out evaluation
  before any training begins. Do not use a row-random split: nearby years and
  related vendors share context that a random split would leak.

**Phase 3 — Training comparison (follows from phase 2)**

Use the conversation set to specify a matched prose / text-tuple / typed-numeric
training comparison on the continuation task. This is a different and harder
task than the branch-selector classification already run: the model must propose
a next relationship, not pick from a pre-listed set. The batch selector result
(quantities load-bearing, −20pp when disabled) is supporting evidence for one
mechanical pre-condition, not a demonstration of open exploration. Reserve fresh
conversation contexts and related entity/year groups before training; development
examples are not the final evaluation. Model choice, numerical architecture, and
context budget remain future decisions.

**Why the sequence matters**

Generating 600 conversations under a response format that later proves wrong
means discarding or relabelling them. The small pilot costs little; it protects
the larger investment. The same logic applies to training: do not start a
training run until the held-out evaluation cases are defined and reserved.

**Concrete steps for phase 1**

1. Author ~8 conversations directly against the Phase 2 report output
   (`session-run.tmp/phase2_measured_v2_20261130/validation/report/relationships.csv`).
   Use at least four distinct vendor profiles: one stable, one volatile,
   one with a sharp single-year event, one with a measure-direction contrast
   (commitment count vs payment amount telling different stories).
2. For each turn, write the user's open request and the candidate next response
   in a structured format: `USER`, `RESPONSE`, `REFERENCE_CELLS`, `STATUS`
   (supported / partial / abstain), `GROUNDING_NOTE`.
3. After authoring, review the response format: is it specific enough to train
   on? Does it carry the right fields? Are abstention and uncertainty represented
   consistently? Revise before moving to phase 2.
4. Commit the conversations to `data/q2-development/continuation_conversations_v1/`.
   They are development examples; label them as such and do not use them as
   held-out evaluation.

This proposes a concrete pilot; it does not authorize or report a training run.
The owner also requested committing the OneDrive starter packages so collaborators
can reproduce the exact-data baseline without access to the original machine.

## 2026-11-29 03:49:20 AZT (UTC-07:00) - Authorized synthetic exploration pilot

**Author:** Copilot. Owner authorized the small synthetic test and explicitly
approved new local Python ML training/scoring code, dependencies and public
model-weight downloads. No financial evidence is uploaded. Scala prepares and
verifies the bounded fixture; Python is solely a post-engine learned consumer.

### Question and falsifier, declared before implementation

Can an independently represented quantity path improve the next exploration
choice over prose and text-number tuples with identical underlying evidence?
The cheapest falsifier is a held-out next-branch comparison plus quantity
disablement/shuffling, not a full conversational model or cost-curve run.

The prototype uses one frozen small pretrained language encoder
(`prajjwal1/bert-tiny`, revision pinned in the run manifest) and matched
learned scoring heads. The native variant couples the language representation
with a small numerical network over linked reference/current child summaries.
It is a branch-selection mechanism test, not a trained conversational QILM.
Frozen text features and a small supervised fixture limit any interpretation
of a difference from the text baselines.

### Workload and contracts

- Logical owner: Track D AIM, fixture preparation and post-engine research.
  No new 01-05 financial engine/perspective, production CKB placement, SJE
  generation, canonical-state change or measured financial path is introduced.
- Scala test fixture creates bounded expense-event populations for reference
  and current contexts, each with four periods, vendors and agencies. Integer
  cents and contributing-event counts are accumulated exactly. Original events
  remain transient fixture data, not duplicated in the exploration file.
- Both contexts have equal top-level amount/count. Independently change the
  subordinate composition for amount and count, or leave either unchanged.
  Ask both measure questions against each population. Candidate branches are
  period, vendor, agency and no supported difference.
- Scala exports three renderings and an ordered typed payload with reference/
  current root and child amounts/counts. Separate references identify the
  uniquely explanatory branch from actual accumulated evidence, not from
  wording, an entity ID or an exposed generator label.
- Fixed train/validation/test populations use disjoint identities and random
  streams. Paired amount/count questions stay together. Randomize child labels
  and candidate order. Retain the same evidence and candidates across variants.
- Memory/materialization: bounded fixture populations; one summary CSV and one
  reference CSV, no sort/CKB pass and no database/started-task implementation.
  Python reads only these bounded summaries. Numeric normalization is model
  preprocessing; exact controls and accumulations are Scala-owned.
- Required controls: unique event identities, integer-cent/count root
  conservation, every branch reconciling to its root, identical paired
  evidence, split isolation, and exactly one reference answer per question.

### Predeclared evaluation

Train on training populations only; select checkpoints with validation loss.
Evaluate three fixed training seeds on untouched test populations. Report
first-choice accuracy, per-measure/no-difference accuracy, and a simulated
ranked expansion count to the supported reference (not actual scan timings).
An incorrectly chosen no-difference response stops the simulated inquiry.
There is no event-scan implementation or generated-language correctness score.

Include quantity-disabled and within-question shuffled-payload evaluations,
and a separately trained shuffled-payload capacity control with the same head.
Mechanism support requires mean native accuracy at least 75%, an advantage of
at least 10 percentage points over the better text baseline, and at least
10-point drops for both disablement and shuffling. Report failure without
tuning against test outcomes. These exploratory thresholds are not statistical
significance, real-world utility, scale evidence or novelty proof.

Implementation and run evidence are pending at declaration time. The proposed
future database-backed resident GenevaERS event scan is design-only; most
exploration would remain in linked summaries before accessing original events.

## 2026-11-29 03:58:41 AZT (UTC-07:00) - First synthetic mechanism result

**Author:** Copilot, direct local execution. The
[pilot evidence](../../../data/test_evidence/qilm_exploration_20261129/README.md)
records 224 Scala-controlled populations, 448 questions and three training
seeds. On the 64 held-out populations, mean first-choice accuracy was 83.33%
for prose, 77.60% for text tuples and 99.22% for native quantities. Native
disablement scored 22.66%; evaluation misalignment 14.84%; a separately trained
misalignment capacity control 34.11%. All predeclared thresholds passed.

Four Scala tests (including the unchanged explorer) and four Python tests
passed. Independent scoring checked all 2,304 saved predictions and recorded
hashes. A fixed-revision rerun reproduced ordinary test scores exactly, without
changing training conditions or tuning to test outcomes.

This supports the proposed coupling in this small pattern family, not a
conversational QILM or superiority over fully fine-tuned text LLMs. The text
backbone was frozen in every variant; only selectors/numerical components were
trained. Candidates, wording and pattern family were fixed. No original-event
scan, real-world task, market reporting or cost-curve result was produced.
Reserve new pattern families, inquiry wording and untouched populations before
the next evaluation. These cases are now development evidence.
