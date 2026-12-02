package org.universalledger.foundation.va.corpus

/**
 * MilmDrillDown — bounded linked drill-down with exact tie-back for MILM mechanism check.
 *
 * When a ranked metric is selected, this module resolves the logical reference to its
 * bounded detail slice and verifies that the slice ties back exactly to the parent
 * MetricRow's current amount.
 *
 * Design (from MILM_DESIGN.md §"Linked drill-down"):
 *  "A ranked metric can carry a logical reference to a bounded detail slice and its next
 *   model.  Bind the slice to the selected metric's scope and snapshot.  A reconciling
 *   breakdown ties back to the parent in exact units."
 *
 * The first iteration uses logical slice IDs (metricId as the slice key).
 * Storage-specific locators (e.g. GenevaERS XIF byte address) can follow when needed.
 */
object MilmDrillDown {

  /**
   * Result of a drill-down selection.
   * @param metricId     the selected metric's qualified ID
   * @param sliceRecords the bounded detail records for this metric
   * @param parentAmount the parent MetricRow's current value (the tie-back target)
   * @param sliceSum     exact sum of sliceRecords amounts
   * @param tieback      true iff sliceSum == parentAmount (exact, no tolerance)
   */
  case class DrillDownResult(
    metricId:     String,
    sliceRecords: Vector[MilmFixture.DetailRecord],
    parentAmount: BigDecimal,
    sliceSum:     BigDecimal,
    tieback:      Boolean
  )

  /**
   * Select a MetricRow by metricId from the ranked results, resolve its detail slice,
   * and verify exact tie-back.
   *
   * @param metricId     the qualified metricId to drill into
   * @param rows         the full set of MetricRows for this snapshot
   * @param detailParts  number of synthetic detail records per metric (default 3)
   * @return             DrillDownResult with tieback flag
   */
  def select(
    metricId:    String,
    rows:        Vector[MilmFixture.MetricRow],
    detailParts: Int = 3
  ): Either[String, DrillDownResult] = {
    rows.find(_.metricId == metricId) match {
      case None =>
        Left(s"metricId not found in snapshot: $metricId")
      case Some(row) =>
        val slice   = MilmFixture.detailSlice(row, detailParts)
        val sliceSum = slice.foldLeft(BigDecimal(0))(_ + _.amount)
        Right(DrillDownResult(
          metricId     = metricId,
          sliceRecords = slice,
          parentAmount = row.current,
          sliceSum     = sliceSum,
          tieback      = sliceSum == row.current
        ))
    }
  }
}
