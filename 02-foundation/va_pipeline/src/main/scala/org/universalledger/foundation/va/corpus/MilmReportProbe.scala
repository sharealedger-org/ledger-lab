package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, FileReader}

/**
 * MilmReportProbe — real-data MILM probe over the saved corpus REPORT/ output.
 *
 * Purpose: demonstrate the MILM mechanism (typed quantity ranking + bounded drill-down)
 * on a real Virginia vendor's multi-year commitment history from `aim_movements.csv`.
 *
 * This is analytical/interpretation evidence (layer 99 / Track D AIM).
 * It is a pure read-only Scala reader over immutable REPORT/ output.
 * No corpus run dependency — works against the saved stamp 20261202_082648 REPORT/.
 *
 * Design (from MILM_DESIGN.md):
 *   "The reporting CKB view supplies metric ID, unit, measure kind, dimension IDs,
 *    period or as-of date, snapshot, and exact value or missing status."
 *
 * Mapping from aim_movements.csv to MilmFixture.MetricRow:
 *   metricId   = "<vendor_id>.<fiscal_year>.committed_amount"
 *   programId  = vendor_id  (instrument identity, the independent dimension)
 *   objectCode = "COMMITMENT"  (the event type / measure kind)
 *   period     = fiscal_year (annual grain)
 *   prior      = committed_amount of (fiscal_year - 1), or 0 if absent
 *   current    = committed_amount of this fiscal_year
 *
 * The ranker asks: which fiscal year had the largest year-over-year change in
 * committed_amount for this vendor?
 *
 * First iteration uses logical slice IDs (the aim_movements row is the detail slice).
 * Storage-specific locators (rowindex BST) can follow for the full movement_history cut.
 */
object MilmReportProbe {

  /** One year's row from aim_movements.csv, parsed to the fields we need. */
  case class AimMovementRow(
    vendorId:            String,
    fiscalYear:          Int,
    committedAmount:     BigDecimal,
    poCount:             Int,
    maxMonthlyAgencies:  Int,
    attributed:          Boolean
  )

  /**
   * Parse `aim_movements.csv` and return all rows for the given vendorId,
   * sorted by fiscalYear ascending.
   *
   * @param aimMovementsPath  path to the aim_movements.csv file from REPORT/
   * @param vendorId          the vendor to select
   */
  def readVendor(aimMovementsPath: String, vendorId: String): Vector[AimMovementRow] = {
    val br = new BufferedReader(new FileReader(aimMovementsPath))
    try {
      val header = br.readLine()
      if (header == null) return Vector.empty
      val cols = header.split(",", -1).map(_.trim).zipWithIndex.toMap

      val viCol  = cols.getOrElse("vendor_id",           0)
      val fyCol  = cols.getOrElse("fiscal_year",         1)
      val amtCol = cols.getOrElse("committed_amount",    9)
      val poCol  = cols.getOrElse("po_count",            6)
      val agCol  = cols.getOrElse("max_monthly_agencies",7)
      val atCol  = cols.getOrElse("attributed",          4)

      val buf = scala.collection.mutable.ArrayBuffer.empty[AimMovementRow]
      var line = br.readLine()
      while (line != null) {
        val f = line.split(",", -1)
        if (f.length > math.max(amtCol, atCol) && f(viCol).trim == vendorId) {
          val amt = try BigDecimal(f(amtCol).trim) catch { case _: Exception => BigDecimal(0) }
          val po  = try f(poCol).trim.toInt  catch { case _: Exception => 0 }
          val ag  = try f(agCol).trim.toInt  catch { case _: Exception => 0 }
          val att = f(atCol).trim.equalsIgnoreCase("true")
          val fy  = try f(fyCol).trim.toInt  catch { case _: Exception => 0 }
          if (fy > 0) buf += AimMovementRow(vendorId, fy, amt, po, ag, att)
        }
        line = br.readLine()
      }
      buf.sortBy(_.fiscalYear).toVector
    } finally br.close()
  }

  /**
   * Convert a vendor's AimMovementRows into MilmFixture.MetricRow instances
   * (year-over-year delta: current year vs. prior year).
   *
   * Rows are only produced for years that have a known prior year in the data
   * (i.e., the first observed year is excluded because there is no prior).
   *
   * @param rows  sorted AimMovementRows for one vendor
   */
  def toMetricRows(rows: Vector[AimMovementRow]): Vector[MilmFixture.MetricRow] = {
    if (rows.length < 2) return Vector.empty
    rows.sliding(2).map { case Vector(prev, curr) =>
      MilmFixture.MetricRow(
        metricId   = s"${curr.vendorId}.${curr.fiscalYear}.committed_amount",
        programId  = curr.vendorId,
        objectCode = "COMMITMENT",
        period     = curr.fiscalYear.toString,
        prior      = prev.committedAmount,
        current    = curr.committedAmount
      )
    }.toVector
  }

  /**
   * Run the full MILM probe for a vendor:
   *  1. Load vendor rows from aim_movements.csv
   *  2. Convert to MetricRows (year-over-year)
   *  3. Rank by absolute delta
   *  4. Select the top metric and resolve its detail slice
   *  5. Verify exact tie-back
   *
   * @return (ranked metrics, drill-down result for top metric)
   */
  def probe(
    aimMovementsPath: String,
    vendorId:         String
  ): Either[String, (Vector[MilmRanker.RankedMetric], MilmDrillDown.DrillDownResult)] = {
    val aimRows = readVendor(aimMovementsPath, vendorId)
    if (aimRows.isEmpty) return Left(s"No rows found for vendor $vendorId")
    val metricRows = toMetricRows(aimRows)
    if (metricRows.isEmpty) return Left(s"Need at least 2 years of data for vendor $vendorId")
    val ranked    = MilmRanker.rank(metricRows)
    val topId     = ranked.head.metricId
    // Detail slice: the AimMovementRow for the top fiscal year (1 record — exact tie-back)
    MilmDrillDown.select(topId, metricRows, 1) match {
      case Left(e)   => Left(e)
      case Right(dd) => Right((ranked, dd))
    }
  }
}
