# Next session

**2026-12-11 — MILM Feasibility Study. Start at §8.2 of [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md) (steps 0 to 8).** Plain names: Substrate test (was PostLoss, goes first) and Encoding test (was SpotTest). MILM is scoring on the metric; scores fall into working classes (§3.6 of the design record). "Kepler scoring" is now the Kepler-type family and the coded form is residual prediction-failure (identifiers renamed, behaviour unchanged). Earlier text: the MILM goal is organised as the Substrate test (goes first) and the Encoding test (uses its best substrate). The IL pivot has not been tested in MILM, and the next scan needs views for it. Read [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md) and its §8 plan before item 1 below.

**2026-12-10 — AIM1–5 closed by owner decision.** The MILM goal is now the focus: can MILM surface things the
Instrument Ledger or SJE stream shows that a posted (GL) approach hides? See the top entry of
[`SESSION_HANDOFF.md`](../SESSION_HANDOFF.md). Fold it into item 1 below rather than running it beside it.

**2026-12-07 — Research runs are paused for repository review and onboarding.**
Use the [root checkpoint](../STATUS.md#current-checkpoint) and
[contributor guide](../CONTRIBUTOR_ONBOARDING.md) to orient a new session.
The owner will resume research runs.

## Phase 2 when research resumes

1. **Start the metric-informed discipline case.** Ask how revenue and
   expenditure movements reconcile to closing fund balance, where funding
   came from, and whether the result agrees with published Virginia data.
   Begin with the [fund-balance and public-control case](AIM_RETAINED_OUTPUTS_ASSESSMENT.md#first-metric-informed-discipline-case).
   Use the verified FY2012 General Fund anchors to test extraction from the
   official table and exact roll-forward arithmetic. Separately inventory
   the retained CCP measures and identify the scope and accounting-basis
   mapping needed for a corpus comparison. Carry unresolved differences
   into the next turn and revise any conclusion the evidence contradicts.
   Use the [local MILM session](../99-interpretation/milm/README.md) and
   [Git-hosted CCP fixture](../data/test_evidence/ccp_20261206/README.md).
   The platform already supports drilldown and Guided Discovery. Keep the
   held-back evaluation separate from this exploratory case, and let
   observed access or accounting gaps guide proposals for engine work.
2. **Decide whether to measure repeated intra-month use.** (AIM is closed; this no longer waits on it.) Assess
   whether a bounded comparison varying query frequency and reuse against
   the same arrivals would change interpretation of the CCP cost curves.
   Use the [retained CCP findings](VERIFICATION_AUDIT_REGISTER.md#bounded-ccp-results-and-interpretation-december-2026).
3. **Revise and freeze Q2.** Specify the permitted inputs, cutoffs, held-back
   cases, scoring and matched protocol before the independent Control run.
   Keep held-back questions and answers outside build inputs.
4. **Run independent Control and complete the matched evaluation.** Preserve
   both arms' evidence and record any limitations before closing Phase 2.

## Repository follow-up

- The [supersession and duplicate review](DOCUMENT_CATALOG.md#supersession-decisions)
  is complete. Use the scope notes when returning to an older plan.
- Keep the six compact CCP CSVs in the repo as the reviewable results set.
  Use the Gold copy for analysis on another machine and keep bulk run
  artifacts with their recorded evidence locations.

The [December 3 MILM plan](archive/NEXT_SESSION_PLAN_2026-12-03.md) preserves
the original implementation proposal.
