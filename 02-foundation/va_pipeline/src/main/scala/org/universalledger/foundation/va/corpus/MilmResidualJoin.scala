package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, FileReader}
import scala.collection.mutable

/**
 * MilmResidualJoin — one-pass join of aim_movements.csv × aim_balances.csv
 * to produce vendor×year accounting residuals.
 *
 * Purpose: populate TupleObservation.residual with the gap between what was
 * committed and what was posted for each vendor×year.  This gap — the Kepler
 * residual at the tuple level — feeds back into the label completion ranking:
 * an observation that is both cross-hierarchy anomalous AND accounting-unsettled
 * surfaces above a larger but fully-reconciled observation when ranked by residualFailureScore.
 *
 * Residual definition:
 *   residual(vendorId, fiscalYear) = |committedAmount − |postedDebit||
 *
 * where:
 *   committedAmount = aim_movements.csv committed_amount column
 *   postedDebit     = aim_balances.csv  debit_amount column (absolute value,
 *                     since the balance is signed — debit is positive direction)
 *
 * Zero means fully reconciled: every dollar committed was settled in the posted ledger.
 * Non-zero means the accounting system's records disagree — either more was committed
 * than posted (pending settlement) or more was posted than committed (over-posting).
 *
 * Note on the Virginia corpus: the ReportingPass enforces `failed == 0` for all
 * reconciliation rows, meaning period-level balance = movement at every posting key.
 * The residual here is therefore a commitment-vs-posting gap (pre-posting vs.
 * post-posting), not an internal ledger imbalance.  It is non-zero when PO commitments
 * were made but the corresponding payment expense entry did not arrive in the same
 * fiscal year.  This is a real procurement phenomenon: multi-year contracts where the
 * commitment is recorded in year T but the payment expense settles in year T+1 or later.
 */
object MilmResidualJoin {

  /**
   * Load vendor×year accounting residuals from aim_movements.csv and aim_balances.csv.
   *
   * Reads each file once; joins on (vendor_id, fiscal_year).  Returns a map from
   * (vendorId, fiscalYear) to |committedAmount − |postedDebit||.
   *
   * Vendors×years present only in movements (no posted balance yet) get residual =
   * committedAmount.  Vendors×years present only in balances (posted with no commitment
   * record) get residual = |postedDebit|.
   *
   * @param aimMovementsPath  path to aim_movements.csv
   * @param aimBalancesPath   path to aim_balances.csv
   * @return                  map (vendorId, fiscalYear) → residual (always >= 0)
   */
  def load(
    aimMovementsPath: String,
    aimBalancesPath:  String
  ): Map[(String, Int), BigDecimal] = {

    val committed = readColumn(aimMovementsPath, "committed_amount")
    val posted    = readColumn(aimBalancesPath,  "debit_amount")

    val allKeys = committed.keySet ++ posted.keySet
    allKeys.map { key =>
      val c = committed.getOrElse(key, BigDecimal(0))
      val p = posted.getOrElse(key, BigDecimal(0)).abs
      key -> (c - p).abs
    }.toMap
  }

  /**
   * Annotate a set of TupleObservations with residuals from the join map.
   * Observations with event == "COMMITMENT" receive the residual for their
   * vendor×year; other event types receive zero (the residual is defined
   * relative to what was committed).
   *
   * Returns a new Vector with residual fields populated; original is unchanged.
   */
  def annotate(
    observations: Vector[MilmTupleIndex.TupleObservation],
    residuals:    Map[(String, Int), BigDecimal]
  ): Vector[MilmTupleIndex.TupleObservation] =
    observations.map { obs =>
      val r = if (obs.event == "COMMITMENT")
        residuals.getOrElse((obs.vendorId, obs.fiscalYear), BigDecimal(0))
      else BigDecimal(0)
      obs.copy(residual = r)
    }

  // ── Private reader ─────────────────────────────────────────────────────────

  /**
   * Read one numeric column from aim_movements.csv or aim_balances.csv,
   * returning a map (vendorId, fiscalYear) → value.
   * When a vendor×year appears multiple times (multiple currency rows),
   * values are summed.
   */
  private def readColumn(
    path:       String,
    columnName: String
  ): mutable.HashMap[(String, Int), BigDecimal] = {
    val result = mutable.HashMap[(String, Int), BigDecimal]()
    val br = new BufferedReader(new FileReader(path))
    try {
      val header = br.readLine()
      if (header == null) return result
      val cols  = header.split(",", -1).map(_.trim).zipWithIndex.toMap
      val viCol = cols.getOrElse("vendor_id",   0)
      val fyCol = cols.getOrElse("fiscal_year", 1)
      val amCol = cols.getOrElse(columnName, -1)
      if (amCol < 0) return result  // column absent — return empty map

      var line = br.readLine()
      while (line != null) {
        val f = line.split(",", -1)
        if (f.length > math.max(amCol, fyCol)) {
          val vid = f(viCol).trim
          val fy  = try f(fyCol).trim.toInt catch { case _: Exception => 0 }
          val amt = try BigDecimal(f(amCol).trim) catch { case _: Exception => BigDecimal(0) }
          if (fy > 0) {
            val key = (vid, fy)
            result(key) = result.getOrElse(key, BigDecimal(0)) + amt
          }
        }
        line = br.readLine()
      }
    } finally br.close()
    result
  }
}
