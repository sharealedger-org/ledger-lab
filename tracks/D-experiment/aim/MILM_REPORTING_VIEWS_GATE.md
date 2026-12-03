# Architecture Gate Declaration: MILM Hierarchical Reporting Views

**Declared:** 2026-12-03
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Owner decision recorded:** 2026-12-03 — approved; labels stay out of corpus pass.

---

## 1. Research Question

`MilmSession` needs pre-aggregated observation tables to support sub-second
interaction (dimension binding, anomaly surface, narrative render). Loading and
aggregating 3.87M rows from `relationships.csv` at session open time is
unacceptably slow and OOM-prone in test. The fix is to produce five bounded
pre-aggregated views during the existing `ReportingPass` scan — one pass, no
extra sort, negligible cost.

---

## 2. Workload Declaration

| Field | Value |
|---|---|
| Logical owner | 02-foundation — analytical output of `ReportingPass` |
| Physical CKB process | `ReportingPass.closeVendor()` — existing per-vendor close hook |
| Input partitions | Same as `relationships.csv` — `relationships` ReportingSums already in memory at close time |
| Sort order | No new sort required; aggregation is in-memory per vendor, flushed at vendor close |
| Pass boundary | No new pass; writes happen inside the existing single-pass vendor loop |

---

## 3. Output Schema

All five files land in `REPORT/` alongside existing outputs. None flow through
the financial engine or sort path. They are analytical evidence only.

| File | Key | Schema |
|---|---|---|
| `aim_summary.csv` | `(fiscal_year, event, nigp_class)` | fiscal_year, event, nigp_class, total_amount, vendor_count, agency_count, row_count |
| `aim_by_agency.csv` | `(fiscal_year, event, nigp_class, agency_name)` | fiscal_year, event, nigp_class, agency_name, total_amount, vendor_count, row_count |
| `aim_by_vendor.csv` | `(vendor_id, fiscal_year, event, nigp_class)` | vendor_id, fiscal_year, event, nigp_class, total_amount, agency_count, row_count |
| `aim_tuples.csv` | `(vendor_id, fiscal_year, event, nigp_class, nigp_code, agency_name)` | vendor_id, fiscal_year, event, nigp_class, nigp_code, agency_name, total_amount, row_count |
| `aim_residuals.csv` | `(vendor_id, fiscal_year)` | vendor_id, fiscal_year, committed_amount, posted_amount, residual |

`nigp_class` = `commodity.take(2)` when commodity is numeric, else commodity.
`agency_name` = resolved description from `aRefAgencyCSV.txt` (already loaded).

---

## 4. What This Does NOT Do

- Does not change any amount, account, fiscal period, or instrument ID
- Does not add new engine steps, sort boundaries, or materialization profiles
- Does not invalidate Gold-archived outputs; prior runs remain correct on their
  own configuration
- Does not put NIGP display labels in the corpus pass — labels are resolved at
  session load time by `NigpLabelExtract` from raw PO files in `data/VAPOData/`

---

## 5. Controls

1. Row counts for all five files emitted in `extract_metrics.csv`
2. `aim_residuals.csv` row count == `aim_movements.csv` row count (same `(vendor, fy)` grain)
3. `aim_tuples.csv` total_amount sum ≈ `aim_summary.csv` total_amount sum (within rounding of multi-vendor aggregation)
4. All five files parseable by `MilmSession.loadFromReport()` without error

---

## 6. Implementation Location

`ReportingPass.scala` — five new `output()` declarations (lines ~118–120) and
accumulator/flush logic inside `closeVendor()` (after the existing
`relationships.foreach` block at line ~225).

`NigpLabelExtract.scala` — new `corpus` package utility, reads raw PO files
once, writes `data/aim_nigp_labels.csv`. Not wired into `ReportingPass`.
