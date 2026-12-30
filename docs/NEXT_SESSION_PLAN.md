# Next session

**2026-12-30 — Encoding / See Spot Run next-session priority (plan only).** Read the [expanded test and time budget](MILM_ENCODING_PLAN.md) and [latest handoff](../SESSION_HANDOFF.md). Preserve 24/24 See Spot results; first analyze retained text-shuffle/paired predictions (new Python needs owner approval) and finish Stage 2 4/18 completed, paused (~48–65 h remaining on the Mac). Then seek approval for a single-seed Q3 labels-only, text-numeric and native-numeric × pretrained/random-backbone pilot (~8–12 h new runs if T controls match); three-seed exploratory expansion ~25–36 h including pilot; matched causal comparison deferred pending benchmark and budget. Nothing new is authorized to launch.

**2026-12-15 — Enriched Virginia full-corpus plan written (Phase 3 preparation).** Read [`ENRICHED_CORPUS_PLAN_20261215.md`](ENRICHED_CORPUS_PLAN_20261215.md) and the new AGENTS.md sections (enrichment model, two-mode AIM Blindness Rule). First work: review the 12-02 to 12-06 commits against every launch script, then make partitioned reporting the `run_full_corpus.sh` path. Nothing is authorized to launch.
**2026-12-15 — Unattended full-run plan written.** See [`UNATTENDED_FULL_RUN_PLAN_20261215.md`](UNATTENDED_FULL_RUN_PLAN_20261215.md): one driver from downloaded data to reporting outputs (download stays separate), stage receipts, dashboard `VA_RUN_ROOT`. First work: item A, read the partition-commit contract. Nothing authorized to launch.



**2026-12-15 00:36 AZT — View E implemented and unit-tested; not yet run.** The launch plan page was removed 2026-12-16 (View E retired). Owner decisions then open: (1) approve the bounded `views_pass` re-run over the committed v3 fixture (a rerun physical pass under view contract §3), (2) whether Virginia writes event files (any `run_full_corpus.sh` launch now writes View E), (3) whether control 3 should be re-derived from View B in Scala, (4) the left-censoring and stub-year caveats for the MILM design session. Nothing is authorized to launch.



**2026-12-14 15:30 AZT — Encoding synthetic generator built and run through the engine on a bounded fixture.** Profile `component-variability-v3` (2,000 components, FY2031–FY2040) passed source checks, the expanded-layout engine pass and its controls; v2 output is byte-identical. Generation-session detail is in the closed `docs/restricted/` page, so a blind session must not open it. Not done: View E, a full-scale run, manifest verification of a full corpus. Nothing is authorized to launch. See the [handoff](../SESSION_HANDOFF.md) and [data design §8](MILM_ENCODING_DATA_DESIGN.md).

**2026-12-14 11:20 AZT — Data design written.** Read [`MILM_ENCODING_DATA_DESIGN.md`](MILM_ENCODING_DATA_DESIGN.md) then [`MILM_ENCODING_PLAN.md`](MILM_ENCODING_PLAN.md). The MILM design session must NOT read the closed files (AGENTS.md); the data design page is written to be safe for it. Events view (View E) and the synthetic generator profile are not implemented. Nothing is authorized to run.


**2026-12-14 10:43 AZT — Bob to conclude Substrate.** Follow the [latest handoff](../SESSION_HANDOFF.md) for a one-page synthesis from existing evidence. The December 9 survival interval is already recorded. Preserve the limitations and leave Encoding as the next distinct stage. This replaces the discussion and deck queue below.

**2026-12-14 — Research discussion first.** Read the [follow-up handoff](../SESSION_HANDOFF.md) and [research argument](PHASE_2_RESEARCH_QUESTION.md). Lead with what Phase 2 has taught us about evaluating AI's contribution to judgment, including Bob's objection about measurable gain. Use existing evidence to explain the reach and limits of both tests. The deck and inventory below are secondary to that discussion.

**2026-12-14 — Bob paused after `30ffbd1`.** Read the [second-opinion handoff](../SESSION_HANDOFF.md) first. The FY2011 read has been built. Before seeking marks, review the [agency and instrument findings](VERIFICATION_AUDIT_REGISTER.md#fy2011-card-review). On resumption, summarize existing evidence and remaining work for the [two three-leg tests](MILM_STRUCTURAL_LOSS_DESIGN.md#phase-2-finish). Return the reader checkpoint and Step 7 choices to the owner. Preserve the held-out split and original thresholds. This updates the queue below without authorizing a run.

**2026-12-14 — Instrument bound version 2 frozen (40%, owner sign-off 00:27:38 AZT)** in [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md) §8.5.1. Scoring scope (owner, 2026-12-14): all three groups, PO commitments, payments and revenue. Scorer built and run on FY03/FY04 (design record §8.7.1) and FY10 to FY12 (§8.7.3); revenue dropped; event-grain pass run on FY10 to FY12 (§8.8.1; handoff 2026-12-14 05:58). Owner decisions first: is the small below-null gap enough for "distinct", and the next step (ranking read, Peer baseline, or Step 7 held-out).


**2026-12-12 — MILM step 6 moved from the agency-249 slice to whole-year FY03/FY04 exploration runs.** Both identity arms are on disk in `session-run.tmp/explore/`. Whole-year multi-instrument cells are 32.5% to 33.5% against the frozen §8.5 bound of 21.7%, in both arms, so the bound needs re-profiling on current output. Start with the first entry of [`SESSION_HANDOFF.md`](../SESSION_HANDOFF.md). Decisions first (evidence-tail skip, bound, commit, PO scope), then the Scala corpus-wide scorer. Use `scripts/explore_run.sh` for further exploration runs. This supersedes the next steps in the entry below.



**2026-12-11 (later) — Step 6 of the MILM Feasibility Study is paused for owner decisions.** The FY2003 agency-249 payment slice is built and its counts tie to earlier runs, but the frozen §8.5 instrument bound is mis-scoped for a single agency (Gold already exceeds it). Start with the first entry of [`SESSION_HANDOFF.md`](../SESSION_HANDOFF.md) and `MILM_STRUCTURAL_LOSS_DESIGN.md` §8.6.1. Four owner decisions come first (bound scope, keep or discard the slice, delete 17 GB of prep, PO commitments in or out). Then score the slice with the four Scala scorers, then steps 7 and 8.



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
