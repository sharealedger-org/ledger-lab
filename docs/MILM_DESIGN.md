# Metric-Informed Language Model (MILM)

Status — proposed. The November 29 and 30 QILM pilots remain the evidence for the earlier branch-scoring experiments. The November 30 pilot detected quantity sensitivity and missed its overall mechanism thresholds.

## Interaction and model input

As a user types, the language component predicts label completions and resolves them to qualified metric IDs. The interface previews exact observed values. After selection, PyTorch scores related metric IDs using their typed values and the selected metric's context. The interface resolves those IDs to display labels. Display names and verbalized records stay outside the native economic scorer, avoiding the monograph's “See Spot Run” failure mode.

The reporting CKB view supplies metric ID, unit, measure kind, dimension IDs, period or as-of date, snapshot, and exact value or missing status. Its schema gives operands their meaning. Deterministic accounting computes classifications, comparable changes, and reconciliation residuals. The model consumes those values directly and can use scaled numeric features for scoring. Exact arithmetic and display use the authoritative values. Rule IDs are unnecessary for this input contract.

## Linked drill-down

A ranked metric can carry a logical reference to a bounded detail slice and its next model. Bind the slice to the selected metric's scope and snapshot. A reconciling breakdown ties back to the parent in exact units. An investigative link, such as a payment's candidate purchase orders, retains candidate status. The model ranks routes and the view contract resolves their targets.

In GenevaERS XIF, a relative byte address and record count let the viewer seek directly to the next level. The same bounded-read principle applies here. The first iteration can use logical slice IDs. Storage-specific locators can follow when needed. See [Balancing Act, Chapter 46](https://ledgerlearning.com/books/balancing-act-financial-systems-textbook/on-line-balancing-act-text-book/chapter-46-format-phase/).

## First constructed iteration

Use Virginia's independent program and expenditure-object dimensions as the template. Hold metric IDs, labels, candidate set, and program totals fixed across two held-out versions. Both go from $1,000 to $1,100. Salaries go from $800 to $820 in both. Overtime and retirement both start at $100. They end at $170 and $110 in one version, and $110 and $170 in the other.

Train on other constructed examples with varying object contributions, scales, and row order. Use exact contribution ranking as the reference for the fixed question of which object contributed most. Check that the ranked ID switches between overtime and retirement and that selection reaches the correct bounded detail slice for a second scorer or model, with an exact tie-back. This checks the typed input and navigation mechanism. A follow-on case can vary an independently observed reconciliation residual and ask whether it redirects the inquiry.

See [Virginia accounting classification](VA_ACCOUNTING_CLASSIFICATION.md) and [vendor identity investigation](VENDOR_IDENTITY_INVESTIGATION.md).

## Why this design

The December 1 discussion started with label completion. A user should see quantities while choosing a label, then be able to use the selected metric as a measured starting point for the next prediction. Holding the wording fixed while changing the quantities distinguishes this behavior from label similarity alone.

Kepler's Mars example motivates a stronger behavior. A discrepancy can change which explanation is worth investigating. An exact reconciliation residual is therefore a model input in its own right. It can redirect the next suggestion and stay unresolved until the records support an explanation. A deterministic accounting calculation establishes the discrepancy. A learned scorer can help decide where to look next.

Paper 2's “See Spot Run” example explains why the economic scorer receives types and values directly. Place names can share linguistic fragments even when their transactions share no economic relationship. CKB should produce structured measures and linked slices. Language is used for labels and interaction. The native model can learn from ordered event data where the task requires detail that a reporting aggregate discards.

Rick Roth's actuarial example separates two predictions. A supervised model can score a defined outcome such as future claim cost against a holdout. Its actual-versus-expected result could become an input to MILM, which would suggest where to inspect the difference. The constructed ledger checks whether the mechanism works. A later case should establish whether the suggested path helps an analyst discover something beyond a conventional report or scoring baseline.
