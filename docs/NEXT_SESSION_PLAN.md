# Next session

**2026-12-07 — Research runs are paused for repository review and onboarding.**
Use the [root checkpoint](../STATUS.md#current-checkpoint) and
[contributor guide](../CONTRIBUTOR_ONBOARDING.md) to orient a new session.
The owner will resume research runs.

## Phase 2 when research resumes

1. **Exercise AIM on the expanded environment.** Identify the admitted
   synthetic reporting outputs, layout, control receipts, and time cutoffs.
   The retained 14-year report has all five hierarchical files and a PASS
   receipt. Smoke-test MILM on a bounded report before loading the full
   report: its tuple CSV is 205 MB and the loader builds an in-memory index.
   Check the label reference separately for the chosen report. Exercise drill-down and questions held back from report design.
   Record usable cohorts and evidence gaps. The earlier run had inadequate
   variation for some tests. See [AIM status](../tracks/D-experiment/aim/STATUS.md).
2. **Decide whether to measure repeated intra-month use.** After AIM, assess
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
