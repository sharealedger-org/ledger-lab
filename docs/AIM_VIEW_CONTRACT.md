# AIM View Contract: learner-facing views from the posting-side `5v` pass

**Written:** 2026-12-10 09:41 AZT (UTC−07:00), clock read shortly before writing. **Author:** Bob (agent session).
**Status:** **View E (§6.1) and the event-record output (§6.4) are retired (owner decision 2026-12-16).** Their launch and scope pages
were removed from `docs/`; the text below is kept as history, and the code in `CKBViews` and `PartitionViews` is untouched until the owner
decides on it. Views A to D, F and G are the live set. The events view was approved by the owner 2026-12-10 and implemented 2026-12-15. The agency views (§6.2, §6.3) were approved by the owner
2026-12-15 ("build F and G where a spec exists") and **implemented 2026-12-15** in `CKBViews` exactly as specified here (mode 1 implementation of
a mode 2 specification). The rest of the menu (§9) is a **DRAFT for owner review** and is not implemented.
**Blindness:** this document is deliberately free of generator and planted-structure content. A mode 2 (Learn) session
may read it (see the AIM Blindness Rule in [`AGENTS.md`](../AGENTS.md)). The generator gate,
[`AIM_GENERATOR_V3_GATE.md`](AIM_GENERATOR_V3_GATE.md), may not be read by a mode 2 session.
**Related:** [`AIM_RUN_PLAN.md`](AIM_RUN_PLAN.md) §2b (many views, one pass) and §7a (learner data selection).

---

## 1. Purpose

The PostLoss and SpotTest tests (formerly Loss and Prior; see [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md)), and any MILM comparison of posted versus event evidence, need per-entity event-history features
that the existing four views do not carry. This contract declares the added views before any run. Learners read only these
bounded views and the committed ledgers. They never read ledger detail.

## 2. Existing views (unchanged)

`CKBViews` (step `5v`) already writes four files from one ordered k-way merge over `SortedJE*`:

| File | Key | Note |
|---|---|---|
| `view_monthly_order_volume.csv` | fiscal period, NIGP class (3 digits), agency | |
| `view_vendor_year_survival.csv` | vendor, **raw column-22 value** | In a monthly run the raw value is `YYYY/MM`, so rows are vendor-**months**. Only `present_next_year` uses the Virginia fiscal year. |
| `view_agency_year_commodity_mix.csv` | agency, raw column-22 value, NIGP class | Month grain in a monthly run, for the same reason. |
| `view_agency_year_payment_totals.csv` | agency, fiscal year, fund, object | |

Input is the 39-field `SortedJE` row. It has one date column (column 24) and **no available-date column**, so arrival delay
is not computable and no view may claim it. Adding a date column is a TTL change and needs its own approval.

## 3. Placement and cost

The new views are accumulated in the **existing posting-side `5v` pass** (`views_pass` in `scripts/run_full_corpus.sh`, inputs
`--inPaths` over the posting output). They are not added to the reporting-stage `5v`. No new sort, no new detail read, no new
physical pass. The pass starts when every prep has committed and overlaps posting.

Scale reference for the pass wall time is in run plan §2a. Use the Virginia figures (about 26 to 34 minutes at 224M records)
for the full corpus. The small synthetic figures do not apply.

**Rerun policy.** A further view that needs new SJE-derived columns may rerun this pass over committed `SortedJE*` without
regenerating or reposting. Each rerun is a **physical pass**: it needs owner approval under AGENTS.md, a recorded reason, the
expected cost, and a receipt naming the committed inputs it read. Targeted views are declared before use, are task-agnostic
unless the owner approves otherwise in writing, and are not tuned after looking at model results.

## 4. Rule for what belongs in Scala

A column belongs in the `5v` pass only if it needs the SJE detail stream: counts, sums, per-month profile, distinct counts,
within-group maxima. A column that is a function of one already-emitted view row, or a join of rows within the same bounded
view, is computed by the Python learner script and is **not** a Scala view. That keeps these out of Scala: horizons of two or
three prior years (earlier years are rows of the same entity in the same file), quarterly resolution (a sum of the monthly
profile), log or rank amount buckets (rank needs the whole year, and `5v` streams one vendor key group at a time), and
eligibility or split flags (`vendor_surrogate_key` already supplies the split key).

## 5. Common rules for every new view

- Keyed on **Virginia fiscal year** (July to June), derived with `virginiaFiscalYear`. Never the raw column-22 value.
- Event definition is the existing View B definition: `COMMITMENT` debit rows. This is a purchase-order event history, not a
  payment history.
- Amounts are raw. No bucketing, no ranking, no precomputed task answers.
- **Task-agnostic:** columns are generic descriptors of event history. They are not built to expose any particular
  relationship. If a view were built to expose exactly what a test looks for, recovering it would prove nothing.
- No truth fields and no population label that identifies how a row was produced (real or synthetic) unless the owner
  approves one in writing for a named purpose.
- Learner-sized output. Marginal cost per view is not being measured (owner decision 2026-12-10). A view approaching tens of
  millions of rows is out of scope because it is useless for training.
- The four existing views are unchanged.

## 6. Menu

| File | One row is | State held in `5v` | Use |
|---|---|---|---|
| `view_vendor_year_events.csv` | vendor × fiscal year | one vendor key group (existing `VendorYearAcc` pattern) | vendor-level outcome tasks and text records |
| `view_vendor_event_records.csv` | vendor × event | one vendor key group (streamed in engine order) | event-level text-record rendering and sequence models |
| `view_agency_year_events.csv` | agency × fiscal year | bounded map, agency × year | agency-level tasks and agency context |
| `view_agency_class_year_mix.csv` | agency × NIGP class (3 digits) × fiscal year | bounded map, as View C | composition features |

### 6.1 `view_vendor_year_events.csv` (owner approved)

Two column sets in one file, so there is one pass and no second file to reconcile.

- **Compact set** (about a dozen columns, sized so a tuple record fits about 64 tokens): `vendor_id`, `vendor_surrogate_key`,
  `fiscal_year`, event count, total amount, mean line amount, standard deviation of line amount, largest-line share,
  active-month count, first active month, last active month, prior-year event count, prior-year total.
- **Wide set**, after the compact columns: `m01_count`…`m12_count` and `m01_amount`…`m12_amount` in fiscal-month order
  (July is `m01`).
- Prior-year values are **empty, not zero**, when the entity has no earlier fiscal year in the corpus, so "new" is distinguishable
  from "zero activity".
- Text records for the Prior arms are rendered only from the compact columns.

### 6.2 `view_agency_year_events.csv` (owner approved and implemented 2026-12-15)

`agency`, `fiscal_year`, event count, total amount, mean and standard deviation of line amount, active vendor count,
first-time vendor count (vendors whose first corpus fiscal year is this one), largest-vendor share of amount, active-month
count, prior-year event count, prior-year total. Vendor-derived columns accumulate when each vendor key group closes. That is
exact because a vendor's rows are contiguous, as `vendorCount` is in View C.

### 6.3 `view_agency_class_year_mix.csv` (owner approved and implemented 2026-12-15)

`agency`, `nigp_class_3digit`, `fiscal_year`, event count, total amount, active vendor count. Shares of the agency-year total
are computed downstream. This is View C re-keyed on fiscal year.

### 6.4 `view_vendor_event_records.csv` (owner approved in principle, implemented 2026-12-15)

Event-level record stream emitted alongside View E from the single read in `CKBViews`.

- **Granularity & Scope:** One row per `COMMITMENT` debit event whose raw fiscal year maps to a Virginia fiscal year. Rows with unmappable fiscal years are excluded (and counted in `events_excluded_unknown_fy`), matching View E.
- **Columns (9):** `vendor_id`, `vendor_surrogate_key`, `fiscal_year` (Virginia fiscal year, July–June), `fiscal_month` (1 to 12, July = 1), `transaction_date`, `commitment_id`, `agency`, `nigp_class_3digit`, `amount`.
- **Order:** Buffered per open vendor group and written in engine-key order as the vendor key group closes (vendor-ordered, and within a vendor, engine-key ordered).
- **Rules:** Task-agnostic, raw amounts, no truth field, no population label, no arrival delay.
- **Row-count caveat:** Extrapolates to roughly 27M rows on the full ~224M SJE Virginia corpus (~12% event rate). While §5 notes views approaching tens of millions of rows are out of scope for summary feature tables, this file is an event-level record extract for downstream sampling and text-record rendering by Python learners (data design §8.2, scope 2026-12-15 §3).

## 7. Controls (all must pass)

1. The sum of total amount over each new view equals the sum of `total_amount` over `view_vendor_year_survival.csv`.
2. Wide-set month columns sum to the compact event count and total for every row.
3. Rows in `view_vendor_year_events.csv` equal the number of distinct (vendor, Virginia fiscal year) pairs in the input. That
   is at most the survival view's row count in a monthly run and equal to it in an annual run.
4. Row counts of the agency views equal the distinct agency-year and agency-class-year counts in the input.
5. The files contain no column named in the truth-sidecar manifest. This check is run by the evaluation step, which may read
   that manifest. A development session does not.
6. A must-fail case: a view whose total differs from the survival total by one cent fails control 1.
7. The sum of `amount` over `view_vendor_event_records.csv` equals the View E total (`eventsTotal`).
8. The row count of `view_vendor_event_records.csv` equals the sum of `event_count` over `view_vendor_year_events.csv`.

## 8. Owner decisions needed

1. Accept the three-view menu, or add or remove a grain.
2. Accept the rule in §4 that Python derives single-row transformations, which keeps the menu at three files.
3. Whether the agency-year view needs vendor concentration beyond largest-vendor share.
4. Whether a real or synthetic population label may appear in any view (§5 default: no).
5. How the menu sizes against real Virginia cardinality (about 247 agencies, about 158 NIGP classes). Check before the first
   fixture run.

## 9. Draft additions for the MILM structural-loss scan (owner direction 2026-12-10; not approved, nothing implemented)

The three views above carry no CAR (vendor-master) attribute and no cell-structure columns. The next MILM scan needs both. The
requirements, the reason and the open checks are in [`MILM_STRUCTURAL_LOSS_DESIGN.md`](MILM_STRUCTURAL_LOSS_DESIGN.md) §7.
Summary of what is wanted, to be turned into a view declaration before any run:

- **Cell-structure view** per GL cell: event count, gross absolute amount, net amount, largest-event share, distinct instruments,
  active months. Check first whether step 20 or 21 can emit these with no new physical pass.
- **Instrument-to-cell link** (bounded) so the IL level can be read per cell.
- **CAR cuts** per cell per pivot attribute, from a task-agnostic attribute set fixed before results are seen. Name and address
  fields are not cuts.
- All §5 rules apply: Virginia fiscal year, raw amounts, task-agnostic, no truth fields, learner-sized, controls declared
  before use. Any new physical pass needs owner approval under AGENTS.md.
