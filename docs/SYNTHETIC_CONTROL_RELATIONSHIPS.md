# Synthetic generation and detail control relationships

Each relationship defines an independently declared parent balance and the
detail population that must reproduce it. Carry the parent forward from the
generation inputs and accumulate the actual value as the corpus reads the
details. A published control identifies the relationship, grouping, amount
basis, parent source, detail count, expected and actual amounts, exact
difference, and status.

| Relationship | Parent balance | Detail and aggregation | Evidence |
|---|---|---|---|
| `phase2_annual_nominal_envelope_v1` | Phase 2 annual USD envelope by generated fiscal year and family. EXP and REV use `annual_calibration.csv` when supplied. Other values use configured per-component amounts multiplied by component count. The generator and control both use `PhaseTwoCalibration.Budgets`. | Sum signed nominal SJE lines (`D`) across agencies, funds and instruments in the committed annual journal. `Payment Sys` maps to EXP, `Revenue Sys` to REV, and `PO Sys` to PO. The amount is the nominal movement, including signed corrections. | `financial_checks/generation_balance_controls.csv` |

On retained snapshots, the annual control uses the standalone source-to-SJE reconciliation read. It
holds only per-year and per-family totals and needs no extra detail scan.
The reconciliation attempt retains the result on a mismatch and withholds
its completion marker. The pair-level checks separately verify the lineage,
accounting rules, dates, exact signed amounts and offset balance.

Record additional relationships here before making them acceptance checks.
In particular, taxpayer and payroll detail will need the original aggregate
grain, the signed detail and adjustment conventions, and the explicit
unattributed residual. An annual total alone cannot verify that distribution.

## Remitter assignment handoff

The two-year synthetic workload tests whether revenue events retain their
prepared remitter identity from generation through transformation and
posting. Each APA file consumes its ordered one-ID-per-record stream before
the canonical SJE sort. Contract preparation and financial reconciliation
read the public locator crosswalk in source-lineage order. The existing SJE
and expanded IL schemas apply. The readers hold one assignment at a time
and introduce no sort or new posting barrier. TTL retains one crosswalk
entry per encountered remitter. Shared supplier IDs retain their vendor
entry and their separate remitter dimension role. Compare each pair's
identity and contract, annual revenue controls, unchanged GL, and each
ledger writer's digest against the digest of its own posted bytes.

The inline source-control profile carries the generated source expectation
with each contract delivery record in its existing file-and-ordinal order.
The adapters check both SJE legs before handing them to the sort. A
count and order-independent SHA-256 fingerprint then verify conservation
when posting reads the ordered journal. The posting read also accumulates
the annual signed nominal envelope and the agency-unattributed control.
The corpus gate can publish these controls from bounded fiscal-year
receipts. For expanded runs on a retained snapshot without an inline control
marker, the launcher requires explicit owner approval and
`--allowLegacyReconciliation` to run the earlier standalone checker.
