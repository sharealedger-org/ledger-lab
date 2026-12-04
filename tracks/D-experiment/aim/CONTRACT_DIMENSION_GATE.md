# Architecture Gate Declaration: Contract Dimension (vendor × voucher)

**Declared:** 2026-12-04
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Status:** **accepted by owner 2026-12-04 13:51 AZT** (plan step S0c). Review edit: the ledger's contract field is not a fact (§3); the `arrangementReclass.scala:392` consumer must be settled before contracts are populated (before S6).
**Plan:** `docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md` §3.5
**Depends on:** `TYPED_INSTRUMENT_SCHEMA_GATE.md` Amendment 1 (opaque IDs, crosswalk, meaning declarations).

---

## 1. Research question

Vouchers sit under vendors. Can the corpus carry a contract level (`vendor × voucher`) in the SJE's existing
`transContractID` field (column 1) and in a `vendor_id,contract_id` dimension, without changing any amount, sort order or
partition? Reporting already reads `contract_id` (`ReportingPass.scala:91, 288`); today `transContractID` is `"0"` everywhere.

## 2. Declaration

| Item | Value |
|---|---|
| Logical owner | 01 TTL (assigns), 05 reporting (reads) |
| Key | expenditures: `vendor × voucher`; payroll: `vendor × batch`; revenue: `vendor × source-period` |
| ID | opaque, deterministic, stable across years, constant shape (Amendment 1); no kind or year inside the ID |
| SJE field | `transContractID` (col 1). **Not in the 15-field sort key** (`SortedJE.sortspec`), so order and partition are unchanged. |
| Dimension | `vendor_id, contract_id, origin_marker, origin_kind, effective_from, effective_to` |
| Crosswalk | contract IDs added to the retained `identity_crosswalk` with `origin_kind` and the origin marker (voucher, PO or batch reference) |
| Meaning | `origin_marker` and `origin_kind` are opaque to the engine unless a consuming gate declares them |

## 3. Evidence and limits

- Apr 2005: 211,161 vouchers cover 391,904 events; **3,783 vouchers span more than one vendor** (sampled parse by regex,
  one month). Because the key is `vendor × voucher`, a multi-vendor voucher yields one contract per vendor
  (**owner accepted 2026-12-04: every vendor/voucher pair gets its own contract**); state this in reports, not hidden.
- eVA has a `Contract Number` column (90.2% populated in a 200,000-row 2018 sample) but covers 2016–2027, the VA corpus
  FY2003–FY2016, and the crosswalk matches 1.1% of vendors (1,462 of 128,170). **Real eVA contracts cannot be attached to
  real VA payments.** eVA is used only for shape: lines per contract, type mix, amendment rate.

- **Ledger contract is not meaningful (review finding 2026-12-04).** Posting groups by the 15-field key, which excludes
  contract, and `formatBalwTran` (`post.scala:377`) copies `transContractID` from the first journal row of each key
  group. Once a vendor has several contracts in one agency/fund/object/period, `ldgrContractID` holds one of them while
  the amount is the sum of all. Rule: **contract-level answers come from SJE (movement) rows only; the ledger's contract
  field must not be read as a fact.** `ReportingPass` already reads contract from movement rows only. **Open consumer:**
  `arrangementReclass.scala:392` copies `ldgrContractID` into `transContractID`; before contracts are populated it must
  either be given a declared meaning or not carry the field. This is the same pattern as the source field.

## 4. Controls

1. Amounts, accounts, periods, row counts and journal balance unchanged (compare to the Amendment 1 run).
2. Output order unchanged: the 15-field key is untouched, so a sorted-check on the new files passes unchanged.
3. Every `contract_id` in the SJEs has one dimension row; every dimension row's `vendor_id` exists in the vendor dimension.
4. The crosswalk inverts every contract ID to its voucher/batch/source-period marker with no collisions.
5. Contract totals roll up to vendor totals exactly.

## 5. What this does NOT do

Does not add a contract-level posting key, change ledger granularity, or generate synthetic contract amendments (that is a
separate gate if wanted). Does not claim real contract identity: a voucher is a payment reference, not a negotiated
agreement; the dimension records it as `origin_kind`, not as a legal contract.

## 6. Implementation order

After S3 (opaque IDs and crosswalk). Runs beside S5/S7/S8. Scala only.
