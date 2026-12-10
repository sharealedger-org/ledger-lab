# AIM: Two Tests, and the Separation from CCP

**Written:** 2026-12-10 02:45 AZT (UTC−07:00), clock read at writing. **Author:** Bob (agent session), recording the owner's
direction of 2026-12-09/10. This is the orienting record for AIM. Read it before the three-model plan,
the Q2 development log or the AIM track page. It does not close any research phase and does not upgrade
any audit state.

## 0. AIM scope: closed 2026-12-10

**Owner decision, 2026-12-10 (recorded by Bob, agent session): AIM1–AIM5 are closed. They are not pursued further.**
The owner's words: "we're wasting time on AIM. Let's close those tests and focus our energy elsewhere."
Closure is a scope decision. It upgrades nothing and verifies nothing. Evidence states are unchanged:

| Test | State (unchanged) | Last recorded result |
|---|---|---|
| AIM0 | closed | not reopened |
| AIM1 | partially_verified | Non-injectivity counts in all 14 years (FY2012: 17,163 ledger keys hold multiple patterns). Not predictive superiority. |
| AIM2 | subsumed; never ran under its locked protocol | Exploratory sMAPE 0.230–0.238 against 0.182 for naive last-year. |
| AIM3 | partially_verified | Commitment-only C = 0.7527; balance-only 0.7683; combined 0.7761 (provisional). |
| AIM4 | never ran to its locked STL method | Q4-ratio proxy FAIL (2 of 5 classes). Not a verdict. |
| AIM5 | verified for its narrow test | Precision 1.0 on 312 matches. |

What the closure means for the rest of this page:

- **Corpus.** The test corpus is real Virginia (about 224M SJE records, FY2003–FY2016) supplemented by synthetic data.
  Virginia supplies realism and prevalence; the synthetic part supplies known-answer cases.
- **Parked, not deleted.** [`AIM_GENERATOR_V3_GATE.md`](AIM_GENERATOR_V3_GATE.md) and [`AIM_RUN_PLAN.md`](AIM_RUN_PLAN.md)
  are parked. Their scale, disk and timing figures describe an abandoned pure-synthetic design and are stale.
- **Focus.** The continuing work is MILM: can it identify, in simple ways, things the Instrument Ledger or SJE stream
  shows that a posted (GL) approach hides? See the MILM goal entry at the top of
  [`SESSION_HANDOFF.md`](../SESSION_HANDOFF.md) and [`MILM_DESIGN.md`](MILM_DESIGN.md).
- **Renamed 2026-12-10 (owner): Loss is now PostLoss and Prior is now SpotTest.** Both are kept. PostLoss goes first and
  SpotTest uses its best substrate. See [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md). Sections 2–4 below
  keep the old names as history and design context, not an active work order.
- **Monograph.** The monograph (outside this repository) cites AIM1 and AIM3. It was not edited; the owner has said it is fine as is.
- **CCP** is separate and final, with separate runs (§5).



## 1. Why this page exists

Across several sessions AIM accumulated one blended question ("does the information posting discards help
a model?") and one blended experiment (the three-model comparison), and the CCP cost-curve work was tied
to the same corpus runs. The December 9 session showed that blending makes every result hard to interpret.
This page records the separation so it does not have to be rediscovered.

## 2. Two tests, not one

Working names (rename freely; the content is what matters):

| | **Loss** test | **Prior** test |
|---|---|---|
| Claim | Posting is lossy: distinct event histories collapse to one posted key, and the lost distinctions carry information about outcomes. | A pretrained language model fine-tuned on verbalized records learns patterns from the wording ("See Spot Run"), not from the economics. |
| Source | Monograph Paper 2 §2.1 (Theorem 1) and §5.3. | Monograph Paper 2 §1 and §5.3, Gap 2→3. |
| What varies | The **substrate**: posted balances versus events. | The **learner and its encoding**: language-prior text model versus a model with no language prior. |
| What is held fixed | Model class, task, rows, split. | Evidence, task, rows, split. |
| Needs planted truth | Cases where two entities share identical posted totals and differ in outcome because of event history. | Wording that carries a false signal (no economic link to the outcome) alongside a true signal in the numbers. |
| Already established | Non-injectivity is a structural property of posting. AIM1 counts collisions (FY2012, Virginia). GL and IL expenditure debits agree to the cent. | Nothing. No trained comparison exists. |
| Not needed | Any language model. A structured learner on balances versus events is sufficient. | Any claim about posting. The substrate is held fixed. |

The Q2 encoding comparison (prose, labeled tuples with numbers as text, native typed quantities) belongs to
the **Prior** test: it holds evidence constant and varies the learner/encoding.

The monograph's three-model table (Posted-FineTune, IL-FineTune, IL-Native) mixes the two: its Gap 1→2 is
Loss and its Gap 2→3 is Prior. Treat them as two experiments with their own designs. The three-model plan
document is retained as history; its decisions D1–D9 apply to the Prior test only where restated.

## 3. What is already established, and what is not

**Established (with the evidence states recorded in the audit register):**
- Posting is non-injective by construction. This is an argument, not an experiment, and the Loss test needs
  only a short, clear write-up plus one planted-case demonstration.
- AIM1 collision counts and the exact-cent GL/IL agreement (14 years, Virginia).

**Exploratory only (Virginia Gold data; not Q2 evidence):**
`data/test_evidence/three_model_exploratory_20261209/` holds a structured-learner comparison and two LoRA
pilot runs from 2026-12-09. Read it as follows:
- The Gold-set files verified against `MANIFEST.csv` (32 of 32 files).
- Forecasting next-year agency expenditure: posted-GL features, same-features-from-LDGR (control) and
  LDGR with vendor-composition features gave sMAPE 0.230, 0.232 and 0.238. The naive last-year baseline was
  0.182. The control matched. No substrate gap was detected on this task.
- Vendor survival (IL features only; GL cannot attempt it): C = 0.806 with balance-type features and 0.819
  with event-sequence features (gain +0.013). Fiscal-year-only control C = 0.500.
- The two LoRA pilots (Qwen3-0.6B-Base, 1,200 training records each) did not learn the task: sMAPE 0.94 (GL)
  and 1.45 (LDGR) against 0.19–0.21 for a per-agency median. The arms used different rows, so they are not
  paired. This is a failed pilot, not evidence about substrates or language priors.
- These runs read the Virginia Gold set, which AGENTS.md classes as historical evidence. They also used a
  different fiscal-year rule from the older AIM3 scripts, so they are not comparable with
  `AIM3_balance_baseline.csv`.

**Not established:** any language-prior effect; any AIM2 result (never run under its locked protocol); any
claim that event data beats posted data on prediction; any result on the synthetic corpus.

## 4. Why the synthetic corpus cannot yet carry either test

The 14-year synthetic run (`session-run.tmp/full-synthetic-expanded-20261205/`, 10,000 components,
`component-variability-v2`) was built for AIM1, AIM4 and reporting handoffs. Measured on 2026-12-09:
- AIM3: 65,000 observable vendor-years, all present next year, **churn 0.0%** in every year. Recorded as
  unevaluable. Cause: `PhaseTwoCorpus` gives every component a context for every fiscal year.
- One expenditure agency (`101`), one commodity class (`06000`), one fund, one program. Cause: the
  wholly-generated rows hard-code `SIMULATED AGENCY`, `SIMULATED FUND`, `SIMULATED PROGRAM` and NIGP `06000`.
- Vendor names are generated and carry no planted wording signal.

The data design did not anticipate these tests. The generator is not frozen. The redesign gate
declaration ([`AIM_GENERATOR_V3_GATE.md`](AIM_GENERATOR_V3_GATE.md)) and the run plan
([`AIM_RUN_PLAN.md`](AIM_RUN_PLAN.md)) were written 2026-12-10 as **drafts, not approved**, and are now parked (§0). Both list the owner
decisions still open.

## 5. CCP is separate from AIM

Owner decision, 2026-12-10: **CCP and AIM are separate programmes with separate corpus runs.**

- CCP means Cost Curve Point (Paper 1). Its measurements are timing, storage and pass-plan evidence for a
  fixed workload and a fixed physical layout.
- The ledger layout changed after the November CCP runs (monthly period granularity and the expanded IL:
  31 columns in the Virginia Gold ledger, 45 in the current synthetic ledger). A point measured on one
  layout is not comparable with a point on the other. The CCP results stand as measured; they are not
  re-run to support AIM and are not constrained by AIM corpus design.
- AIM draws its views and ledgers from its own run. The Step 5 views are still the AIM feature tables (same
  mechanism and pass), but an AIM run does not produce a CCP point and must not be quoted as one.
- AIM runs record their own launch receipt. They read committed outputs only and never trigger a CCP
  timing run. CCP runs make no AIM claim.
- Generator changes for AIM (a new variability version) must not alter the output of
  `component-variability-v2`, so existing CCP and fixture evidence stays reproducible.

## 6. Rules that change, and rules that do not

**Unchanged:** the Scala/Bash/Python boundary; Python approved for AIM post-engine work (2026-12-09);
the synthetic-corpus rule for new experiments; the owner approval needed for any new physical pass;
truth sidecars never in engine-scanned paths.

**Changed by this record:**
- The substrate comparison (posted versus IL) is removed from the model comparison. It is the Loss test's
  subject and is tested with a structured learner.
- AIM2 and the three-model forecasting task are one registered test, not two. Register it once.
- AIM2/AIM3 acceptance thresholds are re-declared against the new corpus before any run, not inherited from
  Virginia results.

## 7. Next steps (in order)

1. Owner decisions listed in the gate §11 and the run plan (scale, reassigned activity, signal strength, thresholds,
   Prior-test hardware).
2. Owner approval of both drafts, then Scala implementation under the gate, a bounded fixture with must-fail cases,
   then the full run.
