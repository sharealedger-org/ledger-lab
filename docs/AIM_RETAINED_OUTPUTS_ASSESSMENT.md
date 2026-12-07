# Exercising AIM on retained financial outputs

December 7, 2026. Read-only inventory of the retained reports, receipts and
current Scala readers. The [next-session plan](NEXT_SESSION_PLAN.md) holds the
execution sequence.

## What the retained outputs support

| Retained output | What to exercise | Evidence boundary |
|---|---|---|
| Retained CCP outputs, two-year snapshot through July 2037 | Use the eight IPID extracts for the first broad platform exercise. They carry relationships, movements, balances, dimensions, source locators, rule references and reconciliation controls. Across the eight extracts there are 24,618 AIM tuple rows. | The top-level report has a PASS receipt and cross-vendor totals. The AIM tuples and event details live under the individual partitions. The existing single-directory MILM loader needs a partition adapter for a whole-cutoff query. |
| Other retained CCP cutoffs and configurations | Test which insights survive at successive closes and compare answers using the same admitted snapshot and cutoff. | The measured CCP request and close parity receipts establish parity for their declared products. New AIM questions need their own expected results. |
| Fourteen-year expanded report | Exercise longer-history procurement, relationship and post-versus-event comparisons after the bounded evaluation. Existing relationship, movement, balance and analysis-packet files support deeper investigation. | The merged tuple file is about 205 MB and the MILM loader indexes it in memory. AIM3 was unevaluable with one survival class. AIM4 missed its threshold with one commodity class in its view. Use these as coverage limits when selecting tests. |

The [portable Git fixture](../data/test_evidence/ccp_20261206/README.md)
packages the eight extracts for platform development. The original first-row source is under
`session-run.tmp/ccp-aim-bounded-inputs-20261206/month-end-20261206_211827/replicate-1/2037-07/right-wall-report/`.
The extract detail contains commitment, expense-payment and revenue-receipt
lines, plus 1,422 payroll-accrual, 14,422 payroll-payment, 1,076 tax-assessment
and 3,538 tax-settlement lines. These are journal lines. Determine linkage
coverage and the number of business events separately before scoring any
lifecycle result. The longer report is under
`session-run.tmp/full-synthetic-expanded-20261205/report/`.

## Platform and engine responsibilities

AIM on the platform should interpret a question, resolve the period and
business scope, discover suitable data, bind filters, combine compatible
measures, navigate to detail, and explain the result with citations to the
retained records. MILM already provides typed binding, ranking, and drill-down
over its tuple inputs. Its existing dimensions reflect procurement-oriented
views. Use it for the mechanisms it supports and exercise the other domains
through their event detail and controls.

Scala owns the financial rules, posting, ledger state and deterministic
calculations that require a new engine process. When a question requires
financial replay, a new accounting rule, or a result too large for bounded
platform work, AIM should identify the required engine operation and its
scope. Any approved engine work should use the relevant IPID and time
partitions, preserve parallel lanes, and record its passes and cost separately.
A platform access layer can reuse the published manifests and partition-local
detail. A new flattening or sort of the full report set is unnecessary for the
first exercise.

## First MILM discovery exercise

Use the CCP outputs as the shared evidence substrate. The chosen local
receipt identifies the files inspected, and the CCP configuration records
how the equivalent products were produced and what they cost.

Put the local interactive platform in place before running discovery sessions.
The interface responds during typing with label matches and metric previews.
Confirmed choices update visible session context and invoke MILM's Scala
scoring over the retained evidence. Users can select a ranked completion,
inspect contributing rows, or backtrack. A submitted phrase can propose
changes to that same context. Existing financial outputs supply the measures.
Follow-up engine requirements should come from observed discovery needs,
such as a missing measure, a calculation requiring financial rules, or a
request that exceeds the platform's bounded access.

1. Pin the two-year snapshot, cutoff, partition manifests and control receipts.
   Admit the eight extracts as one evidence set. Check a bounded drill-down
   against a parent total as the load and reconciliation smoke test.
2. Start each session with a partial question. Seed it with a period, agency
   or measure and ask MILM which compatible dimensions or comparisons are
   worth opening. Show the values and support behind each ranked completion.
   Let the investigator choose a branch and inspect the supporting events.
   Use successive bindings, backtracking and requests for clarification.
   Declare the snapshot, admitted dimensions, read budget and stopping
   conditions. Include cross-domain paths where dimensions are compatible
   and an unsupported path that should end in a qualified answer.
3. Give AIM an evidence catalog and typed access to the published data. For
   each answer record the snapshot, scope, controls, supporting rows, result,
   and gaps. Score numerical agreement, lineage, cutoff discipline, coverage
   and appropriate abstention. Measure platform work separately from engine
   work, including partitions touched, bytes read, cold and warm latency,
   and peak memory where available.
4. Hold back the starting contexts and evidence checks. Score whether MILM
   surfaces a relevant branch, reranks coherently after a binding, and ties
   inspected evidence to the stated metric without exceeding its budget.
   Include more than one legitimate discovery path. A small procurement
   slice can exercise the current MILM dimensions first. Broader payroll
   and tax discovery needs explicit typed measures and supported links.
   Preserve the session traces as input to revised Q2. Defer a formal
   balance-only information-loss comparison to a later evaluation.

Start with the retained products. The first question set will show which
access gaps matter and whether repeated intra-month use or an engine extension
needs a separate approved test.
