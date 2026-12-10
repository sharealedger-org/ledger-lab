# Architecture Gate Declaration: Synthetic Source Populations

> **CLOSED to AIM development sessions (2026-12-10).** This document states generator design, planted mechanisms or truth-sidecar detail. See the AIM Blindness Rule in AGENTS.md. AIM1–5 are closed; read only if you are in a generation or investigation session.

**Declared:** 2026-12-01
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Owner decisions recorded:** 2026-12-01 session — approved all three populations and
the typed instrument schema change before vendor work.

---

## 1. Research Question

The posted VA data is a summary ledger. The source events that generated it —
individual paychecks, individual tax remittances, individual property transactions —
do not exist in the corpus. These source populations carry temporal and behavioral
variation (seasonal employment cycles, payroll frequency signals, tax filing patterns)
that is entirely destroyed by aggregation into batch/daily posted rows.

Synthetic source generation creates these missing source layers, anchored to real posted
control totals, so the financial engine can produce instrument-level SJEs for populations
that currently collapse into `0000000000`. This extends the corpus that QILM and the
three-model experiment can observe from 46% (vendor-attributed) toward the full 100% of
state financial activity.

---

## 2. Three Populations

### Population A: Synthetic State Employees (Payroll)

**Real anchor:** `VENDOR_NAME = "Payroll"` rows in APA expenditure files.
Observable posted constraint per row:
`AGENCY_NAME × OBJECT_NAME × PROGRAM_NAME × VOUCHER_NUMBER × VOUCHER_DATE × AMOUNT`

VOUCHER_NUMBER prefixes observed: `F0`, `F1`, `FB`, `P2`, `CS`, `J0` — distinct payroll
systems (university local funds, state classified, etc.). Each voucher batch is one payroll
run for one agency-program combination.

The generator reads the real posted payroll rows (streamed, never loaded whole), derives
per-batch total amounts, and decomposes each batch into N synthetic employees whose
salary components sum to the batch total. N is derived from the OBJECT_NAME (SALARIES,
WAGES, SOCIAL SECURITY, etc.) and plausible salary bands for that object class.

**Archetype signals embedded in source records:**
- `SEASONALITY`: employee hire date July–Sep, termination date May–Jun (seasonal state worker)
- `FRICTION`: employee record carries prior-period correction voucher on a later batch
- `NO_INFORMATION_LOSS`: steady 12-month employee, same salary, same program, same object
- `COMMITMENT_MISLEADS`: position opened in Q1 (commitment), hire occurs in Q3 (expense)

**Instrument type:** `PAYROLL_EMPLOYEE` keyed on synthetic employee ID (from
`StablePartyIdentity.opaque("synthetic-employee", population + "|" + batchKey + "|" + slot)`)

**Control:** sum of synthetic employee SJE debit amounts per
`AGENCY × OBJECT_CODE_2DIGIT × VOUCHER_DATE_MONTH` = real posted payroll batch total.
This is a hard control — if it fails, the synthetic run fails.

---

### Population B: Synthetic Tax Remitters (Revenue)

**Real anchor:** APA revenue rows where `SOURCE_TYPE = "TAXES"`.
Observable posted constraint per row:
`AGENCY_NAME × SOURCE × DEPOSIT_DATE × AMOUNT`

High-signal tax instruments (chosen for temporal structure):
- `EMPLOYER WITHHOLDING TAXES` — employers remit on payroll cycle (biweekly/monthly).
  Daily deposit pattern clusters around the 15th and last business day.
- `ESTIMATED INCOME TAX` — quarterly remittances from self-employed/high-income filers.
  Spikes at Q1/Q2/Q3/Q4 estimated-payment dates (Sep/Jan/Apr/Jun).
- `MOTOR VEHICLE RENTAL TAX` — daily remittances from rental agencies; seasonal summer peak.
- `EMPLOYER WITHHOLDING TAXES` — small employers file monthly; large employers file biweekly.

The generator reads the real revenue rows for these SOURCE values, derives daily/monthly
aggregate amounts, and decomposes each aggregate into N synthetic remitters whose payment
amounts sum to the posted aggregate.

**Archetype signals embedded in source records:**
- `SEASONALITY`: summer-only remitter (rental agency, seasonal business)
- `FRICTION`: amended return (late filing, correction to prior period)
- `NO_INFORMATION_LOSS`: steady monthly remitter, predictable amount
- `COMMITMENT_MISLEADS`: large quarterly estimated payment followed by small final payment
  (over-estimated quarterly) — commitment date Q1, settlement date Q4

**Instrument type:** `TAX_REMITTER` keyed on synthetic payer ID (from
`StablePartyIdentity.opaque("synthetic-payer", population + "|" + sourceKey + "|" + slot)`)

**Control:** sum of synthetic remitter SJE amounts per `SOURCE × DEPOSIT_DATE_MONTH` =
real posted revenue aggregate. Hard control.

---

### Population C: Synthetic Property Transactors (Revenue — Deed Recording)

**Real anchor:** APA revenue rows where `SOURCE` matches deed/property tax instruments
(`DEEDS OF CONVEYANCE`, `RECORDING DEEDS & CONTRACTS`, `DEEDS OF TRUST`, etc.).
These are the highest-volume TAX rows and have the richest temporal structure (housing
market cycles, seasonal real estate activity).

Observable constraint: `AGENCY_NAME × SOURCE × DEPOSIT_DATE × AMOUNT`

The generator decomposes daily recording-fee totals into individual property transactions.
Each transaction carries a synthetic buyer ID, property locality (derived from LOCALITY
field where present), transaction type, and date.

**Archetype signals:**
- `SEASONALITY`: spring/summer transaction peak (real estate season)
- `FRICTION`: deed correction, re-recording (observed as small negative reversals in data)
- `NO_INFORMATION_LOSS`: steady institutional buyer (bank, developer) with regular transactions

**Instrument type:** `DEED_RECORDING` keyed on synthetic transactor ID.

---

## 3. Logical Owner

**Source preparation — same layer as `EvaSourcePrep`, `PhaseTwoCorpus`, `PhaseTwoWhollySources`.**
Reads existing posted output files (APA expenditure + APA revenue), derives signal
distributions from real posted amounts, emits synthetic source records in the existing
raw APA format. The existing TTL engine (`standardizeAndSort.applyTTL`) processes them
unchanged. No engine modification.

---

## 4. Physical Process

```
Input A (Population A):
  VARawFiles/FY {year} Expenditure/*.csv    — real posted payroll rows (streamed)
  aRefObjectCSV.txt                          — 2-digit object code hierarchy

Input B+C (Populations B, C):
  VARawFiles/FY {year} Revenue/*.csv         — real posted revenue rows (streamed)
  aRefSourceCSV.txt                          — revenue source taxonomy

Outputs:
  data/synthetic_source_prep_v1/
    payroll_employees/
      VA_APA_EXP_SYNTHETIC_FY{YYYY}.csv      — employee payroll source records (APA expenditure format)
      employee_truth.csv                     — sidecar: employee_id → archetype (never engine-scanned)
      payroll_metrics.csv                    — batch control totals
      PREP_COMPLETE
    tax_remitters/
      VA_APA_REV_SYNTHETIC_FY{YYYY}.csv      — tax remitter source records (APA revenue format)
      remitter_truth.csv                     — sidecar: remitter_id → archetype (never engine-scanned)
      tax_metrics.csv                        — aggregate control totals
      PREP_COMPLETE
    deed_transactors/
      VA_APA_REV_DEED_SYNTHETIC_FY{YYYY}.csv — deed recording source records (APA revenue format)
      deed_truth.csv                         — sidecar: transactor_id → archetype
      deed_metrics.csv
      PREP_COMPLETE
```

**Output format: APA expenditure/revenue CSV format** — the same format that
`standardizeAndSort.applyTTL` already parses. The synthetic files are processed by
the TTL step exactly like the real files. No new parser required.

For payroll employees: `AGENCY_NAME, AMOUNT, FUND_NAME, LOCALITY, OBJECT_NAME, PROGRAM_NAME, VENDOR_NAME (= employee_id), VOUCHER_NUMBER (= batch_ref + slot), VOUCHER_DATE`

For tax remitters: `AGENCY_NAME, AMOUNT, FUND_NAME, LOCALITY, SOURCE_TYPE, SOURCE, DEPOSIT_DATE`
  — `SOURCE` carries the instrument-level category; individual remitter identity is preserved
  in a parallel sidecar keyed on `(SOURCE, DEPOSIT_DATE, slot)`.

---

## 5. CKB Placement and Pass Boundary

The generators run as a **separate preparation pass** before the TTL step, writing
synthetic source files. The TTL/ARE/CKB financial engine then processes the synthetic
source files in the same ordered pass as the real source files.

No new engine pass. No new sort boundary. The existing sort key
(`transIPID + transLedgerID + ... + transFiscalPeriod`) applies unchanged.

---

## 6. Instrument Schema Change (companion gate)

The synthetic populations require that the VendorMaster (loaded by TTL) contain the
synthetic employee/payer IDs so that `buildExpensePairs` resolves `employee_id →
instID` rather than falling to `UNKNOWN_INST`. Two options:

**Option A (preferred):** The synthetic source file writes the employee/payer synthetic ID
directly into the VENDOR_NAME field. The VendorMaster for the synthetic run contains a
pre-populated `instHolderName → instID` mapping for all synthetic party IDs (1:1, since
the IDs are deterministic from `StablePartyIdentity.opaque`).

**Option B:** Extend the TTL step to accept a `--syntheticMaster` parameter that maps
synthetic IDs directly without going through the VendorMaster name-lookup path.

Option A is simpler and requires no engine change. Option B is cleaner separation. The
gate decision defers to the implementation — Option A is the default unless Option B
is explicitly approved.

---

## 7. Control Totals Required

For each synthetic run:
1. `sum(synthetic_employee debit amounts per AGENCY × OBJECT_2DIGIT × MONTH)` =
   `sum(real payroll batch amounts per AGENCY × OBJECT_2DIGIT × MONTH)` — tolerance 0.01
2. `sum(synthetic_remitter amounts per SOURCE × MONTH)` =
   `sum(real revenue amounts per SOURCE × MONTH)` — tolerance 0.01
3. All synthetic SJE groups balance (debit = credit per jrnlID)
4. Truth sidecar row count = synthetic source row count / events_per_entity

---

## 8. What This Does NOT Establish

- Does not modify the existing Phase 2 synthetic corpus or its measurements
- Does not establish a new CCP cost point
- Does not replace real payroll or revenue data — the real data remains the anchor
- Does not claim employee or taxpayer identities are real people
- The truth sidecars are never placed in engine-scanned paths

---

## 9. Admission Prerequisites

- [ ] Real APA expenditure files accessible at declared path
- [ ] Real APA revenue files accessible at declared path
- [ ] `aRefObjectCSV.txt` populated (471 rows — available as of 2026-12-01)
- [ ] `aRefSourceCSV.txt` populated (2,258 rows — available as of 2026-12-01)
- [ ] 262+ Scala tests pass on current build before adding new tests
- [ ] Disk: ≥ 20 GiB free (synthetic files are proportional to real file count)

---

## 10. Scala Components to Write

1. `SyntheticPayrollPrep.scala` — corpus package, Population A
2. `SyntheticRevenuePrep.scala` — corpus package, Populations B + C
3. `SyntheticPayrollPrepSpec.scala` — unit tests
4. `SyntheticRevenuePrepSpec.scala` — unit tests
5. `LedgerApp.scala` additions — step `spp` (payroll prep) and `srp` (revenue prep)

**Gate: declare design before writing Scala.** This document is that declaration.
Implementation begins in the next session under this gate.
