# Architecture Gate Declaration: Contract Dimension (vendor × voucher)

**Declared:** 2026-12-04
**Author:** Bob (agent session)
**Gate required by:** `docs/AGENTIC_ARCHITECTURE_GATES.md` §1
**Status:** Owner confirmed 2026-12-05 that synthetic contracts are part of source preparation independently of AIM. Fixture generation and SJE binding exercised. Expanded IL persistence and full-scale verification remain open.
**Plan:** `docs/implementation_plans/CORPUS_IDENTITY_AND_PARTITION_PLAN_2026-12-04.md` §3.5
**Depends on:** `TYPED_INSTRUMENT_SCHEMA_GATE.md` Amendment 1 (opaque IDs, crosswalk, meaning declarations).

---

## 1. Research question

Vouchers sit under vendors. Can the corpus carry a contract level
(`vendor × voucher`) in the SJE's existing `transContractID` field and
deliver a dated contract dimension with IPID leading, while preserving
amounts and source lineage?

## 2. Declaration

| Item | Value |
|---|---|
| Logical owner | 01 TTL (assigns), 05 reporting (reads) |
| Key | expenditures: `vendor × voucher`; PO: `vendor × purchase-order reference`; payroll: `vendor × batch`; revenue: `vendor × source-period` (agency-unattributed instrument where the source is agency-grain) |
| ID | opaque, deterministic, stable across years, constant shape (Amendment 1); no kind or year inside the ID |
| SJE field | `transContractID` (col 1), immediately after IPID in the expanded journal and ledger sort. The legacy sort spec retains its original columns. |
| Dimension | `ipid, contract_id, origin_marker, origin_kind, effective_from, effective_to`. The first two columns are the ascending delivery key. IPID identifies the owning party. |
| Crosswalk | Generated `contract_assignments.csv` maps the source locator to the contract. `ContractDimension.csv` retains the instrument, origin and effective dates. Per-source ordinal streams under `contract_inputs/` carry the assignment into TTL under the same manifest. |
| Meaning | `origin_marker` and `origin_kind` are opaque to the engine unless a consuming gate declares them |

Generation first checks unique contract origins, then streams the bounded
IPID and contract sort into the committed reference. Reporting merges that
stream by IPID with the journal and ledger streams and verifies its order
as it reads. This moves reference ordering into synthetic preparation,
outside the measured corpus, and removes the contract seek index from
reporting. The acceptance fixture must preserve IDs, effective dates,
financial amounts and reconciliation while reproducing the former block
cap failure on the old reference and avoiding it with the ordered delivery.

## 3. Evidence and limits

- Apr 2005: 211,161 vouchers cover 391,904 events; **3,783 vouchers span more than one vendor** (sampled parse by regex,
  one month). Because the key is `vendor × voucher`, a multi-vendor voucher yields one contract per vendor
  (**owner accepted 2026-12-04: every vendor/voucher pair gets its own contract**); state this in reports, not hidden.
- eVA has a `Contract Number` column (90.2% populated in a 200,000-row 2018 sample) but covers 2016–2027, the VA corpus
  FY2003–FY2016, and the crosswalk matches 1.1% of vendors (1,462 of 128,170). **Real eVA contracts cannot be attached to
  real VA payments.** eVA is used only for shape: lines per contract, type mix, amendment rate.

## 4. Controls

1. Amounts, accounts, periods, row counts and journal balance unchanged (compare to the Amendment 1 run).
2. Expanded journal and ledger keys keep IPID first and contract second. The contract reference uses the same leading order.
3. Each assigned source contract has a dimension row with the owning IPID and the effective dates covering its source event.
4. The crosswalk inverts every contract ID to its voucher/batch/source-period marker with no collisions.
5. Contract totals roll up to vendor totals exactly.

## 5. What this does NOT do

Does not add a contract-level posting key, change ledger granularity, or generate synthetic contract amendments (that is a
separate gate if wanted). Does not claim real contract identity: a voucher is a payment reference, not a negotiated
agreement; the dimension records it as `origin_kind`, not as a legal contract.

## 6. Implementation order

Freeze the contract assignments with the synthetic sources. TTL carries the
assigned contract on both journal legs. The expanded IL key decision and its
consumer checks are covered by the [IL model gate](../ccp/IL_MODEL_AND_KEY_GATE.md).
