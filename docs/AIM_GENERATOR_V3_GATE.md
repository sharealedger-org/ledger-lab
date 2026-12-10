# Architecture Gate Declaration: AIM Generator v3 (`component-variability-v3`)

**Written:** 2026-12-10 02:50 AZT (UTC−07:00), clock read at writing. **Author:** Bob (agent session).
**Gate required by:** [`AGENTIC_ARCHITECTURE_GATES.md`](AGENTIC_ARCHITECTURE_GATES.md).
**Status:** APPROVED by owner 2026-12-10 (gate, run plan, `view_vendor_year_events.csv` in the existing view pass, reassigned activity off, this machine only for the Prior test). Scale and signal strength use the *proposed* values unless the owner changes them. No Scala has been written under it. Items marked **OWNER** need a decision before
implementation. Values marked *proposed* are starting points, not decisions.
**Context:** [`AIM_TWO_TESTS_AND_CCP_SEPARATION.md`](AIM_TWO_TESTS_AND_CCP_SEPARATION.md) (two tests, CCP separation).
Run plan: [`AIM_RUN_PLAN.md`](AIM_RUN_PLAN.md).

---

## 1. Why a v3 generator

The v2 corpus cannot carry either AIM test (measured 2026-12-09):

| Fact in v2 | Cause | Consequence |
|---|---|---|
| Vendor churn 0.0% in all years (65,000 observable vendor-years) | `PhaseTwoCorpus` line 86 gives every component a context in every fiscal year | Survival and forecasting-with-entry cannot be evaluated |
| One agency, one commodity class, one fund, one program | Lines 224/226/228 hard-code `SIMULATED AGENCY`, `SIMULATED FUND`, `SIMULATED PROGRAM`, NIGP `06000` | No cross-sectional variation to forecast or compose |
| Vendor names carry no signal | `Fictional Supplier <id>` | The Prior test has no wording to test |
| No planted cases | v2 varies only event count, amount, month, delay | The Loss test has no known-answer case |

v3 adds structure to the generator for the two AIM tests. It does not change v2.

## 2. Research question the generator serves

**Loss test.** Posting maps many event histories to one posted key. Does a learner given event history predict an outcome
better than one given only posted balances, *when the two are constructed to share the same posted balances*?
**Prior test.** With evidence held fixed, does a language-prior text learner follow wording that has no economic link
to the outcome, while a typed-number learner does not?

Planted structure is a **declared assumption**. It shows that a method can or cannot recover a known mechanism
in a ledger produced by the real engine. It says nothing about how often the mechanism occurs in real data. Prevalence
evidence stays with AIM1 (Virginia collision counts).

## 3. Workload declaration

| Item | Declaration |
|---|---|
| Logical owner | Source preparation, same layer as `PhaseTwoCorpus`, `PhaseTwoCalibration`, `PhaseTwoLifecycle`. Emits raw source files in the existing formats. TTL, ARE and posting are unchanged. |
| Profile | `variability=component-variability-v3` in `config.csv`. `PhaseTwoCorpus.config` line 28 is widened to accept v2 or v3. |
| Years | 2031–2044 (14), as v2. |
| Seed | New seed for AIM, e.g. `aim-v3-1`. |
| Scale | **OWNER.** *Proposed:* 10,000 components (5,000 vendors, as v2), 12 agencies, 8 commodity classes, 3 funds, 6 programs. |
| Physical passes added | **None.** Generation stays one source-preparation pass. The engine reads the same raw file layout. See §9. |
| Sidecars | New truth files under `private/` only (§8). |

## 4. Structure to add

All structure below is a deterministic function of `(seed, entity, year)` using the v3 hash namespace.

### 4.1 Vendor lifecycle (entry and exit)

- Each vendor gets `entry_year` and `exit_year` (last active year). Both components of a vendor share them.
- *Proposed:* 60% of vendors active in 2031. The remaining 40% enter uniformly over 2032–2041. Annual exit hazard
  *proposed* 8% (varies by agency, §4.2), so most vendors have multi-year tenure. Vendors still active in 2044 are
  right-censored.
- Inactive vendor-years produce no context, no events and no PO/EXP rows. Revenue and employee families follow
  the same rule for the component's vendor.
- **Pre-exit patterns.** *Proposed:* exiters split into two declared classes:
  - **Abrupt** (60% of exiters): no change before exit. Hazard depends only on agency and tenure (balance-visible).
  - **Signalled** (40% of exiters): in the two years before exit, event count falls by a declared factor and
    amounts concentrate in fewer, larger lines. **The annual total is matched to a non-exiting vendor of the same agency and size band**
    so a balance-only learner sees no difference (a Loss planted case, §4.4).
- Minimum history: entrants need at least two active years before they can be scored. Reported in the receipt.

### 4.2 Agencies

- 12 agencies *proposed*, each with a base spend level (log-normal across agencies), an annual growth rate
  (declared per agency, some negative), and an exit-hazard multiplier.
- Agency is assigned per **vendor** (both of its components share it), so a vendor never spans agencies.
- `aRefAgencyCSV.txt`, `aRefFundCSV.txt`, `aRefProgramCSV.txt` in the synthetic reference bundle gain matching rows.
  An unknown agency name maps to key `"0"` in `standardizeAndSort`, so every generated name must exist in the
  reference files. A control checks this (§7).

### 4.3 Commodity classes and a true mix→future link

- 8 classes *proposed*, carried on PO rows as NIGP code and on EXP rows as the object name. Matching rows are added to
  `aRefObjectCSV.txt`.
- Each vendor has a persistent class mix. An agency-level latent variable "mix shift" in year *t* changes the
  agency's total expenditure in year *t+1* by a declared effect size. The mix is visible in vendor/class composition
  of year *t*. The effect is **not** visible in the agency's year-*t* posted total.
- This is the true-signal in the forecasting task. Effect size *proposed* large enough to detect, small enough that
  the naive last-year baseline stays competitive.

### 4.4 Loss planted cases

A **pair** is two entities (vendors, or agency-years) with identical posted totals per (agency, year, family) for a
declared run of years, and different event history (few large events versus many small; early-year versus late-year timing).
The future outcome differs by a declared rule that depends only on the event history.

- Pairs are built by redistributing amounts **inside** the annual envelope, never by creating them (§7 control).
- *Proposed:* 300 pairs. Pair membership and the rule go to `private/` only.
- Each pair is a known-answer test of non-injectivity: a balance-only learner cannot separate the pair. An
  event-history learner can.

### 4.5 No-signal controls

- *Proposed:* 20% of vendors are **null**: lifecycle and class mix are drawn independently of event patterns
  and of the planted effects. They are listed in the truth sidecar.
- Reported false-positive rate on null entities is part of the test (§ run plan).

### 4.6 Prior planted wording

The Prior test needs wording that predicts the outcome in the training window and does not in the test window.

- Vendor names are built from a declared token list (e.g. `Heritage`, `Global`, `Premier`, `Summit`, `Frontier`, …) plus
  a neutral suffix. *Proposed:* a "positive-sounding" token group and a "neutral" group.
- In training windows, the positive group has a declared higher survival/growth probability. In held-out windows the
  link is removed (primary) or reversed (stress variant). Switch year declared in `config.csv`.
- The numeric evidence (amounts, counts, timing) carries the true, stable signal in all windows.
- The wording-to-outcome link is **false by construction**. The true link is in the numbers.
- Vendor names flow through `registry.csv` and `VendorMaster.csv` (`instHolderName`). Wording is therefore visible to
  any process that reads the vendor name, and it is the *experiment's* job (run plan) to decide which learners see it.

### 4.7 Reassigned activity

`ReassignedRouting` reuses real Virginia expense amounts and classifications. That brings real agencies and objects
into the corpus and conflicts with planted agency structure. **Owner decision 2026-12-10: off for AIM** (no `reused`
input). If ever included, it is a separate declared population excluded from planted-structure controls.

### 4.8 Event-history view (gap found 2026-12-10; **owner approved adding it to the existing pass, 2026-12-10**)

The Loss test needs per-vendor-year event-history features. The existing `view_vendor_year_survival.csv` has only total
amount, order count and modal class, so it cannot carry them. Reading ledger detail in Python would add a physical pass,
which AGENTS.md forbids without approval.

**Approved:** one aggregation-only view, `view_vendor_year_events.csv`, emitted by the existing step `5v` view pass
(Scala, same ordering and inputs as the other views, no new sort and no new detail read). One row per (vendor, Virginia
fiscal year, July to June), with the monthly profile inside the row (see the grain note below). Perspectives aggregate only, so this fits the layer rules. Cost: a small increase in `5v` output and one more
control (row count equals the vendor-year view's row count). The file must contain no truth fields.

**Columns are generic descriptors, not tailored to the planted mechanism:** event count, mean and spread of line amount,
largest-line share, active-month count, first and last active month, and the change from the prior year of each. If the
view were built to expose exactly what the generator plants, recovering it would prove nothing.

**Arrival delay is not assumed available.** The `5v` input schema (`CKBViews.scala` lines 43–53, and a sample
`SortedJE` row) carries one date column (col 24, the order or accounting date) and no available-date column. Until a
check shows otherwise, planted patterns use event count, size dispersion and timing only, and delay is dropped from
the Loss features and from §4.1 and §4.4. Adding a date column to the SJE would be a TTL change and needs its own approval.

**Grain note (found 2026-12-10).** `view_vendor_year_survival.csv` is keyed on the raw column-22 value. In a monthly run that is
`YYYY/MM`, so its rows are vendor-**months** (v2 has 169 distinct values: 14 years x 12 months + header), not vendor-years. Only
`present_next_year` uses the Virginia fiscal year. The events view must therefore define its own year key: **Virginia fiscal
year (July to June), derived with `virginiaFiscalYear`, with the 12-month profile as columns.** That makes the wide set natural,
and one row is one vendor-year, as the Loss test needs. The survival view stays unchanged.

**Implementation point:** `CKBViews.closeGroup()` (line 310) already holds one vendor's rows by year while the key group is
open, so per-vendor-year event statistics fit in the existing accumulator, `VendorYearAcc` (line 150), with bounded
state per vendor. The current view counts `COMMITMENT` debit rows only. The new view uses the same event definition,
which is a PO-event history, not the payment history.

**Placement (owner note, 2026-12-10): SJE-derived outputs come from the posting-side view pass, not from reporting.**
The existing `5v` in `scripts/run_full_corpus.sh` (`views_pass`) reads `SortedJE*` from the posting output and writes to
`corpus/VIEWS`. It is not the reporting-stage `5v` in `run_reporting.sh`, which reads the expanded Instrument Ledger. The new
view is added to the posting-side `5v` (`CKBViews`, inputs `--viewInPaths`). It is not added to the reporting profile. The pass
starts when every prep has committed and overlaps posting. The view adds columns to that single pass. Its cost depends on
scale: **about 103 s at 4.8M records (10,000 components) and about 26 to 34 minutes at 224M records (Virginia)**. See the
scale table in the run plan §2a. Do not use the small-scale figure for the full corpus.

**Column budget (owner approved, 2026-12-10).** Two column sets from the same accumulator, both generic and task-agnostic:
- **Compact set:** about a dozen columns, sized so a tuple record fits about 64 tokens: key columns (`vendor_id`,
  `vendor_surrogate_key`, `fiscal_year`), event count, total and mean line amount, largest-line share, active-month count,
  first and last active month, and the prior-year value of event count and total.
- **Wide set:** the full 12-month profile of event count and amount, plus the compact set. Used by the Loss test's
  structured learner. It is wider so the learner is not limited to summaries chosen by the author.

Both sets are written to the one file (wide columns after the compact ones), so there is one pass and no second file to
reconcile. The Prior arms render text only from the compact columns.

**Rerun policy (owner direction, 2026-12-10).** The posting-side view pass is cheap at synthetic scale (about 2 minutes at 10,000 components, about 11 minutes at 40,000; run plan §2a) and about 26 to 34 minutes at Virginia scale. A further targeted question
that needs new SJE-derived columns may add a view and rerun this pass over the committed `SortedJE*`, without re-running
generation, TTL or posting. Each rerun is a **physical pass**: it needs owner approval under AGENTS.md, a recorded reason, the
expected cost, and a receipt naming the committed inputs it read. Targeted views are declared before use, are task-agnostic
unless the owner approves otherwise in writing, and are not tuned after looking at model results. This keeps broad data access
and targeted outputs apart: the broad file stays the default for learners, and targeted views are named, bounded and
owner-approved one at a time.

## 5. Changes needed in existing files

Verified against the current code on 2026-12-10. v2 behavior must not change.

| File | Change | Why |
|---|---|---|
| `PhaseTwoCorpus.scala` | line 28 accepts v3; line 61/72 vendor registry unchanged; line 86 skips inactive (component, year); emitted rows take agency/fund/program/class from v3 attributes when v3 is on; vendor name from v3 token list | Churn, agency, class, wording |
| `ComponentVariability.scala` | none for v2. v3 lives in a new object (below) so `Version` and the v2 hash stay byte-stable | v2 reproducibility |
| `PhaseTwoCalibration.scala` lines 45–72 | annual totals are divided across **active** components only, weight 0 otherwise, keeping the remainder logic and `require` bounds | Envelope still ties with inactive components |
| `PhaseTwoLifecycle.scala` lines 43–108 | same activity predicate | It loops every component and year |
| `PhaseTwoCheck.scala` line 35 | no change expected. Per (year, family) envelope must still equal the budget exactly | Control |
| Synthetic reference bundle | add agency, fund, program, object, NIGP rows | `standardizeAndSort` agency map |
| New `AimStructureV3.scala` | lifecycle, agency, class, pairs, wording, truth writer | One place for planted logic |
| `CKBViews.scala` (`closeGroup`, `VendorYearAcc`) | add `view_vendor_year_events.csv` (§4.8), owner approved 2026-12-10 | Event-history features without a new pass |
| New specs | see §7 | Controls |

## 6. Where it sits (CKB placement and materialization)

Source preparation emits the same raw layout (`VARawFiles/FY n Expenditure`, `Revenue`, `VAPOData`) that the engine
already reads. Posting, the Universal Journal, the Instrument Ledger and the Step 5 views are produced by the existing
Scala engine, unchanged. There is no new CKB layer and no new sort order. AIM features come from the existing views
and the Instrument Ledger.

## 7. Controls and evidence (all must pass before the full run)

1. **v2 regression.** A v2 config reproduces its previous `manifest.csv` hashes byte for byte on the named v2 fixture.
2. **Determinism.** Same seed and config run twice give identical manifests.
3. **Envelope.** For every (year, family), the sum of generated amounts equals the annual budget exactly
   (`context_controls.csv` PASS, `PhaseTwoCheck`).
4. **Pair control.** For every planted pair, posted totals per (agency, year, family) are equal to the cent, and event
   histories differ by the declared minimum.
5. **Balance and tie-out.** Existing SJE balance and GL-versus-IL expenditure agreement hold on the generated run.
6. **Reference coverage.** Every generated agency, fund, program, object name appears in the reference files. No row
   maps to key `"0"` by omission.
7. **Churn.** Observed entry and exit rates fall within declared tolerances of the config. Receipt records vendor-years,
   entrants, exiters and censored counts per year.
8. **Truth separation.** Truth files exist only under `private/`. A scan of paths the engine, views and AIM feature
   builders read shows none of them.
9. **Must-fail cases** (bounded fixture, run plan): a pair with unequal totals; an unknown agency name; an envelope off
   by one cent. Each must fail its control.
10. **Truth row counts** equal the declared structure: vendors, exiters by class, pairs, null entities, wording group.

## 8. Truth sidecars

Written to `private/aim_truth_v3/` alongside the existing `private/event_truth.csv`:

- `vendor_truth.csv`: vendor, agency, entry year, exit year, exit class (abrupt/signalled/none), null flag, wording group.
- `pair_truth.csv`: pair id, members, run of years, outcome rule.
- `mix_shift_truth.csv`: agency, year, latent mix-shift value.
- `structure_manifest.csv`: all declared parameters and their values.

Rule: no truth file is read by an engine, view builder, feature builder or model. Evaluation scripts read truth only
after predictions are frozen.

## 9. Pass plan and elapsed time

- **New physical passes: none.** Generation remains one source-preparation pass. The activity predicate shrinks
  `context_definitions.csv` (fewer inactive rows). The truth writers are streamed with the existing emit loop.
- **Critical path:** generation → engine corpus phase (v2: about 18 minutes with 4 lanes) → reporting → AIM feature
  extraction. Generation and reporting wall-clock were not logged for v2; the run plan gives approximate values from
  file modification times (about 28 and 21 minutes). They must be measured in the bounded fixture and recorded before
  the full launch. Python AIM scripts run after committed outputs only.
- **Parallelism:** the existing partitioning (by fiscal year and lane) is preserved. v3 does not add a global barrier.
  Pair construction works per (agency, year), so it adds no cross-partition dependency. If any step needs a global view
  (for example the matched non-exiter for a signalled exiter), it uses the agency/size band within the same year
  and is declared in the run plan. Any collapse of partition parallelism needs owner approval.

## 10. What this does NOT establish

- It does not change `component-variability-v2` or any CCP result. It does not produce a CCP point.
- It does not claim real vendors or agencies behave as planted.
- It does not run any model. Test protocols and thresholds are in the run plan.
- It does not supersede the Virginia exploratory evidence; that stays historical evidence.

## 11. Open owner decisions

1. **Scale:** components, agencies, classes, funds, programs (§3).
2. ~~Reassigned activity~~ **Decided 2026-12-10: off** (§4.7).
3. **Signal strength:** exit hazards, pre-exit effect, mix-shift effect size, wording link strength.
4. **Prior test:** held-out window removes the wording link (primary) and whether to also run the reversed stress variant.
5. ~~Hardware~~ **Decided 2026-12-10: this machine only; Prior test may run hours.** Sizing proposal is in the run plan §7.

## 12. Admission prerequisites

- [ ] Owner approves this gate and the run plan.
- [ ] Current Scala build and tests pass before changes.
- [ ] v2 fixture manifest recorded as the regression baseline.
- [ ] Disk for a 14-year run (v2 used about 35 GB).
- [ ] Named bounded fixture defined (run plan).

## 13. Scala to write (after approval)

1. `AimStructureV3.scala` and its spec.
2. Edits listed in §5.
3. Reference bundle additions and their spec.
4. Bounded fixture config and the three must-fail configs.
