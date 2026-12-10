# External Reference Data

> **MIXED, partly CLOSED to AIM development sessions (2026-12-10).** Historical entries in this file name eVA behavioural archetype classes and synthetic-population design. Do not use them as specification; stop at such detail. See the AIM Blindness Rule in AGENTS.md.

Downloaded 2026-12-01. These files are **dimensional scaffolding** for the
AI-substrate corpus generation slice. They are not consumed by the financial
engine and are not part of any measured CKB path.

All files live in the **external data root** (`~/workspace/va_fresh_root/` on
this machine; set `UL_DATA_ROOT` to override). They are not in the repo.
Do not modify them. Record any downstream derivation in the generation job's
own manifest.

---

## eVA Procurement Data (`eva/`)

**Location on disk:** `$UL_DATA_ROOT/VAPOData/eVA_opendata/` (i.e. `~/workspace/va_fresh_root/VAPOData/eVA_opendata/` on this machine)

**Source:** Virginia Department of General Services — eVA electronic procurement
system. Published at `data.virginia.gov` under open data terms.

**Schema (42 columns, confirmed via `eva_data_dictionary.csv`):**

| Column | Type | Scaffolding use |
|---|---|---|
| Entity Code / Entity Description | text | Agency assignment (326 real VA agencies) |
| NIGP # / NIGP Description | text | Commodity class (5-digit NIGP → archetype) |
| Order # / Order Line Number | text/num | PO identity; amendment detection via `-V\d+` version suffix on Order # (e.g. `A204_Z0007707-V3`) |
| Ordered Date / Most Recent Receiving Date | timestamp | Commitment date vs receiving date = commitment-to-payment lag |
| Requisition Submitted / Approved Date | timestamp | Requisition-to-order lag = procurement friction signal |
| Line Total / Line Total Change | numeric | Amendment magnitude; non-zero change = PO was revised |
| Contract Number / Contract Type | text | Statewide vs agency vs optional contract classification |
| Order Type | text | EXT=external, EP=emergency, PCO=purchasing card, DO=delivery order |
| SWAM Minority/Woman/Small/Micro | boolean | Vendor size/status flags (links to VendorMaster instSizeTier) |
| Vendor Name / eVA ID / VLIN ID | text | Vendor identity across years |
| Shipping City/State/Postal/Geolocation | text | Delivery geography (seasonal/regional pattern source) |

**Files:**

| File | Year | Rows | Size |
|---|---|---|---|
| `eva_procurement_2016.csv` | 2016 | 1,885,917 | 977 MB |
| `eva_procurement_2017.csv` | 2017 | 1,916,061 | 1,009 MB |
| `eva_procurement_2018.csv` | 2018 | 1,946,652 | 1,025 MB |
| `eva_procurement_2019.csv` | 2019 | 1,878,716 | 993 MB |
| `eva_procurement_2020.csv` | 2020 | 1,729,206 | 913 MB |
| `eva_procurement_2021.csv` | 2021 | 1,488,361 | 849 MB |
| `eva_procurement_2022.csv` | 2022 | 1,712,914 | 897 MB |
| `eva_procurement_2023.csv` | 2023 | 1,719,880 | 849 MB |
| `eva_procurement_2024.csv` | 2024 | 1,948,265 | 1,105 MB |
| `eva_procurement_2025.csv` | 2025 | 2,037,263 | 1,009 MB |
| `eva_procurement_2026.csv` | 2026 | 1,977,683 | 993 MB |
| `eva_procurement_2027.csv` | 2027 (partial) | 736,893 | 369 MB |
| `eva_data_dictionary.csv` | — | 42 rows | 3 KB |

**Total: ~20.1 million PO line rows across 12 years (2016–2027). ~10 GB.**

**Key observations for archetype calibration:**
- Contract types present: `2-Mandatory Statewide Contract`, `5-Optional Statewide
  Contract`, `51-Agency Optional Contract`, `50-Agency Mandatory Contract`,
  `60-Cooperative Contract`, `1-Mandatory Source`, `8-Purchasing Agreement`
- Order types: `EXT` (external), `EP` (emergency), `PCO` (purchasing card),
  `DO` (delivery order)
- Strong July–August ordering surge (new VA fiscal year starts July 1) —
  directly observable in the Ordered Date distribution. This is the real
  seasonality signal for the `SEASONALITY_PRESERVED_IN_COMMITMENT` archetype.
- Amendment rows carry a `-V\d+` version suffix on `Order #` (e.g. `A204_Z0007707-V3`) —
  the `FRICTION_VISIBLE_IN_COMMITMENT` archetype signal. `Line_Total_Change` is a continuous
  financial delta (non-zero on nearly every row) and is not the amendment flag.
- `Ordered Date` → `Most Recent Receiving Date` gap = real commitment-to-payment
  lag for the `STRESS_SIGNAL_IN_COMMITMENT_LAG` archetype.
- 247+ distinct entities (agencies) across 2022 alone.
- 158+ distinct NIGP 3-digit commodity classes in 2023 sample.

---

## VA Reference Tables

**Location on disk:** `$UL_DATA_ROOT/` (root of the external data root, e.g. `~/workspace/va_fresh_root/`)

Five dimensional lookup tables from the Universal Ledger project repository
(`github.com/KipTwitchell/universal_ledger`, `data/` directory):

| File | Rows | Contents |
|---|---|---|
| `aRefAgencyCSV.txt` | 326 | Agency codes and names |
| `aRefFundCSV.txt` | 10,645 | Fund codes and names |
| `aRefObjectCSV.txt` | 472 | Object/expenditure codes |
| `aRefProgramCSV.txt` | 2,486 | Program codes |
| `aRefSourceCSV.txt` | 2,275 | Revenue source codes |

---

## DPB Employment Data (`dpb/`)

**Location on disk:** `$UL_DATA_ROOT/dpb/` (i.e. the repo's `data/external/dpb/` directory for this small file)

**Source:** Virginia Department of Planning and Budget — Commonwealth FTE
employment data. Published at `data.virginia.gov`.

| File | Contents | Rows |
|---|---|---|
| `va_fte_employment.xlsx` | Agency-level FTE employment by fiscal year | ~37 KB |

Provides agency staffing context. Useful for calibrating which agencies are
large (high PO volume) vs. small (fewer vendors, simpler commitment layer).

---

## Not Downloaded — Access Limitations

| Source | Status | Reason |
|---|---|---|
| DGS COVITS statewide term contracts | Not accessible | Portal (`covits.dgs.virginia.gov`) returns no response; DGS site returns 404 for all contract paths |
| DPB appropriations detail | Not accessible as CSV | Only available through interactive reports (`reports.dpb.virginia.gov`) — no bulk download endpoint |
| eVA contract awards (3-layer structure) | Partially covered | The eVA procurement CSV includes `Contract Number` and `Contract Type` fields that identify which orders are against statewide contracts — the commitment layer is implicit in the data |

**Note on DGS COVITS:** The contract type field in the eVA data (`Contract Type`)
already distinguishes mandatory statewide contracts, optional statewide contracts,
and agency-specific contracts. The COVITS portal would add the specific statewide
contract expiration/renewal dates, but the classification itself is in the eVA data.

---

## Usage Note for Generation Job

The eVA data is dimensional scaffolding only. The generation job reads it to
derive real frequency distributions (which NIGP classes appear with which
agencies, what seasonal ordering patterns exist, what amendment rates look like).
It does not reproduce individual eVA transactions. The generated
`ai_substrate_relationships.csv` will contain synthetic vendor records whose
dimensional assignments are drawn from these real distributions.

The eVA files are too large to load in full for a small generation slice. The
generation job should build a compact summary table (agency × NIGP class ×
contract type × ordering month frequency) from a sampled subset, then use that
summary as the dimensional pool. Record the summary and the sampling parameters
in the generation job's manifest.
