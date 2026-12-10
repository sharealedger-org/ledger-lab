# Architecture Gate Declaration: EvaSourcePrep

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

**Declared:** 2026-12-01
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1

---

## 1. Research Question

Does information destroyed by the posting step carry predictive signal that the
pre-posting commitment layer preserves? The corpus produced by this preparation
job provides the controlled evidence for that comparison: for each vendor, the
commitment layer contains a planted archetype signal whose presence or absence in
the posted layer is known by construction, and the dimensional structure is drawn
from real VA procurement data with real agency, commodity, and seasonal variation.

---

## 2. Logical Owner

**Source preparation — same layer as `PhaseTwoCorpus` and `PhaseTwoWhollySources`.**
Reads external source data, derives signal distributions, emits synthetic source
records in the existing raw format. The existing financial engine (TTL → ARE → CKB)
processes the output unchanged. No new engine. No new cost point.

---

## 3. Physical Process

**Input:** `$UL_DATA_ROOT/VAPOData/eVA_opendata/eva_procurement_{2016..2027}.csv`
(12 files, ~20M PO line rows, 44-column eVA schema, downloaded 2026-12-01;
on this machine: `~/workspace/va_fresh_root/VAPOData/eVA_opendata/`)

**Process:**
One-pass streaming read across all 12 eVA files. Groups by `eVA ID` (vendor key).
Per vendor per fiscal year (derived from `Ordered Date`), computes:
- `ordering_q1_share` — fraction of annual PO rows with `Ordered Date` in fiscal
  Q1 (July–September)
- `amendment_rate` — fraction of rows where `Order #` carries a `-V\d+` version
  suffix (e.g. `A204_Z0007707-V3`), indicating the row is a PO amendment.
  (`Line_Total_Change` is a continuous financial delta, not an amendment flag.)
- `lag_days_median` — median of (`Most Recent Receiving Date` − `Ordered Date`)
  in days across rows with both dates present

Vendors are assigned to exactly one archetype by comparing their observed signal
profile to the archetype thresholds (see section 5). Assignment is deterministic
given a frozen seed used only to break ties when a vendor is equidistant between
two archetypes.

**Outputs (new directory, never overwrites):**

| File | Description |
|---|---|
| `eva_source_truth.csv` | vendor eVA ID → archetype; never read by engine |
| `eva_prep_sources/VA_opendata_AIM_FY{YYYY}.txt` | Synthetic source records in existing raw eVA tab-delimited format, one file per fiscal year covered |
| `prep_metrics.csv` | vendor count per archetype, rows written, signal distribution summary |
| `PREP_COMPLETE` | marker with vendor count, archetype distribution |

**Truth file is a sidecar — it is never placed in a directory the engine scans.**

---

## 4. Output Schema

### `eva_source_truth.csv`

```
eva_id, archetype, ordering_q1_share, amendment_rate, lag_days_median, assignment_basis
```

- `assignment_basis` — `OBSERVED` (clear signal in data), `TIE_BROKEN` (seed used),
  or `INSUFFICIENT_DATA` (vendor excluded from corpus)

### `VA_opendata_AIM_FY{YYYY}.txt` (tab-delimited, same as existing raw PO format)

Columns match `VA_opendata_FY2003_small.txt` exactly:
```
PONUMBER  AGENCY  ORDEREDDATE  VENDORCOMMODITYDESC  QUANTITYORDERED  PRICE
VENDORID  VENDORNAME  VENDORADDRESS  VENDORCITY  VENDORSTATE  VENDORPOSTALCODE
VENDORLOC_EMAILADDRESS  NIGPCODE  NIGPDESCRIPTION  UOMCode  UOMDesc
VENDORPARTNUMBER  MANPARTNUMBER
```

The archetype signal is embedded in the source record content:
- `SEASONALITY`: `ORDEREDDATE` values placed in fiscal Q1 for COMMITMENT-equivalent
  rows; payment rows (expense) distributed uniformly
- `FRICTION`: `PONUMBER` carries revision suffix (`-R1`, `-R2`, ...) on amendment rows
- `LAG`: `ORDEREDDATE` to `VENDORLOC_EMAILADDRESS` date field gap increases YoY
- `NO_INFORMATION_LOSS`: commitment and payment dates/amounts identical
- `COMMITMENT_MISLEADS`: commitment Q1, payment Q3 — both present, independent cycles

The engine sees standard source records. It does not interpret archetype fields.

---

## 5. Archetype Assignment Thresholds

| Archetype | Trigger condition |
|---|---|
| `SEASONALITY_PRESERVED_IN_COMMITMENT` | `ordering_q1_share >= 0.50` and `amendment_rate < 0.15` |
| `FRICTION_VISIBLE_IN_COMMITMENT` | `amendment_rate >= 0.20` |
| `STRESS_SIGNAL_IN_COMMITMENT_LAG` | `lag_days_median` increases ≥ 20 days per year over observed period |
| `NO_INFORMATION_LOSS` | `ordering_q1_share < 0.30` and `amendment_rate < 0.10` and lag stable (< 10 days YoY change) |
| `COMMITMENT_MISLEADS` | `ordering_q1_share >= 0.40` for COMMITMENT rows; `ordering_q1_share < 0.20` for payment rows |

Vendors not meeting any threshold are excluded (`INSUFFICIENT_DATA`). Priority
order when multiple thresholds fire: FRICTION > STRESS > SEASONALITY >
COMMITMENT_MISLEADS > NO_INFORMATION_LOSS.

**Observed distribution (2026-12-01, full 12-year corpus, 28,746 total vendors):**
NO_INFORMATION_LOSS 17,975 (67.0%), SEASONALITY 5,587 (20.8%), FRICTION 2,646 (9.9%),
COMMITMENT_MISLEADS 629 (2.3%), STRESS 1 (<0.1%), INSUFFICIENT_DATA 1,908 (excluded).

---

## 6. What This Does NOT Do

- Does not produce SJE, GL, or ledger output
- Does not modify any existing engine class
- Does not establish a new cost point or CCP measurement
- Does not load all 20M rows into memory simultaneously — streams file by file,
  accumulates per-vendor summary statistics only (bounded: one `VendorStats` object
  per distinct `eVA ID`, discarded after archetype assignment)
- Does not change the existing Phase 2 measured corpus or its relationships.csv

---

## 7. Memory Contract

Bounded streaming: reads one eVA file at a time. Accumulates one `VendorStats`
record per distinct vendor (eVA ID) per year. At ~20M rows across 12 years, with
~50K–100K distinct vendor-year combinations, peak in-memory state is O(vendor-years)
summary records — well within a standard JVM heap. The eVA files themselves are
never held in memory; they are streamed line-by-line.

---

## 8. Validation Sequence

1. `sbt compile` — touched package only
2. `sbt test` — unchanged baseline must still pass (213 tests as of 2026-12-01)
3. `EvaSourcePrepSpec` — new spec passes
4. Run full prep (from `02-foundation/va_pipeline/`):
   ```
   sbt "runMain org.universalledger.foundation.va.corpus.EvaSourcePrep \
     --evaDir $UL_DATA_ROOT/VAPOData/eVA_opendata \
     --out ../../data/aim_source_prep_v1"
   ```
   (On this machine: `--evaDir ~/workspace/va_fresh_root/VAPOData/eVA_opendata`)
5. Inspect `PREP_COMPLETE` for vendor count and archetype distribution
6. Verify `eva_source_truth.csv` row count matches `prep_metrics.csv` vendor total
7. Verify no archetype labels appear in any `VA_opendata_AIM_*.txt` file
8. Confirm output files are in `data/aim_source_prep_v1/`, not in an engine-scanned path

---

## 9. Downstream Consumption

The `VA_opendata_AIM_FY{YYYY}.txt` files are consumed by the existing
`transStandardize` / TTL / ARE / CKB pipeline — the same path as
`VA_opendata_FY2003_small.txt` and the Phase 1 historical corpus. That engine
run is a **separate step**, not part of this preparation job. The gate for that
run is the existing measured-run admission process (`run_phase2_measured_v2.sh`
or its successor).
