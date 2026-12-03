package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, FileReader}

/**
 * MilmCommodityRanker — second-level MILM scorer input from NIGP commodity breakdown.
 *
 * Purpose: given a vendor×year drill-down result from MilmReportProbe (level 1), read the
 * ranked NIGP commodity contributions from `relationships.csv` (level 2) and produce a
 * new set of MetricRows for the selected year vs. the prior year.
 *
 * This demonstrates the two-level linked drill-down described in MILM_DESIGN.md:
 *   Level 1: vendor × fiscal year  → ranked by committed_amount YoY delta
 *            (MilmReportProbe / aim_movements.csv)
 *   Level 2: vendor × year × NIGP commodity → ranked by commodity YoY delta
 *            (MilmCommodityRanker / relationships.csv)
 *
 * Each level is a bounded, exact-tie-back read from an immutable REPORT/ snapshot.
 * The NIGP commodity MetricRows become the input to the next scorer or model.
 *
 * Schema of relationships.csv (relevant columns):
 *   vendor_id, fiscal_year, event, currency, agency, fund, commodity, contract_id,
 *   amount, rows, absolute_amount, absolute_share_within_event_currency,
 *   contract_status, agency_description, fund_description
 *
 * "commodity" is the 5-digit NIGP code.  "amount" is the net signed commitment amount
 * for that vendor × year × NIGP combination.  We use absolute_amount for ranking so
 * that the direction of the commitment does not suppress a large-magnitude swing.
 */
object MilmCommodityRanker {

  /** One commodity row read from relationships.csv. */
  case class CommodityRow(
    vendorId:       String,
    fiscalYear:     Int,
    event:          String,
    commodityCode:  String,
    amount:         BigDecimal,
    absoluteAmount: BigDecimal
  )

  /**
   * Read relationships.csv and return all rows for the given vendor, filtered to
   * the two fiscal years of interest (selectedYear and priorYear), sorted by
   * (fiscalYear asc, commodityCode asc).
   */
  def readVendorYears(
    relationshipsPath: String,
    vendorId:          String,
    selectedYear:      Int,
    priorYear:         Int
  ): Vector[CommodityRow] = {
    val br = new BufferedReader(new FileReader(relationshipsPath))
    try {
      val header = br.readLine()
      if (header == null) return Vector.empty
      val cols = header.split(",", -1).map(_.trim).zipWithIndex.toMap

      val viCol   = cols.getOrElse("vendor_id",                  0)
      val fyCol   = cols.getOrElse("fiscal_year",                1)
      val evCol   = cols.getOrElse("event",                      2)
      val cmCol   = cols.getOrElse("commodity",                  6)
      val amCol   = cols.getOrElse("amount",                     8)
      val abCol   = cols.getOrElse("absolute_amount",           10)

      val buf = scala.collection.mutable.ArrayBuffer.empty[CommodityRow]
      var line = br.readLine()
      while (line != null) {
        val f = line.split(",", -1)
        if (f.length > math.max(abCol, cmCol)) {
          val vid = f(viCol).trim
          val fyRaw = f(fyCol).trim
          if (vid == vendorId) {
            val fy = try fyRaw.toInt catch { case _: Exception => 0 }
            if (fy == selectedYear || fy == priorYear) {
              val ev  = f(evCol).trim
              val cm  = f(cmCol).trim
              val amt = try BigDecimal(f(amCol).trim) catch { case _: Exception => BigDecimal(0) }
              val ab  = try BigDecimal(f(abCol).trim) catch { case _: Exception => BigDecimal(0) }
              buf += CommodityRow(vid, fy, ev, cm, amt, ab)
            }
          }
        }
        line = br.readLine()
      }
      buf.sortBy(r => (r.fiscalYear, r.commodityCode)).toVector
    } finally br.close()
  }

  /**
   * Convert commodity rows for two years into MilmFixture.MetricRow instances
   * (prior year vs. selected year), one row per commodity code.
   *
   * Commodity codes present only in the selected year get prior=0.
   * Commodity codes present only in the prior year get current=0.
   *
   * @param rows         output of readVendorYears (both years)
   * @param vendorId     vendor ID (used in metricId construction)
   * @param selectedYear the current year
   * @param priorYear    the prior year
   */
  def toCommodityMetricRows(
    rows:         Vector[CommodityRow],
    vendorId:     String,
    selectedYear: Int,
    priorYear:    Int
  ): Vector[MilmFixture.MetricRow] = {
    // Group absolute_amount by (year, commodityCode).  Sum across events/contracts.
    val byYearComm = rows.groupBy(r => (r.fiscalYear, r.commodityCode))
      .mapValues(rs => rs.foldLeft(BigDecimal(0))(_ + _.absoluteAmount))

    val allCodes = rows.map(_.commodityCode).toSet
    allCodes.toVector.sorted.map { code =>
      val prior   = byYearComm.getOrElse((priorYear,    code), BigDecimal(0))
      val current = byYearComm.getOrElse((selectedYear, code), BigDecimal(0))
      MilmFixture.MetricRow(
        metricId   = s"$vendorId.$selectedYear.NIGP$code",
        programId  = vendorId,
        objectCode = s"NIGP$code",
        period     = selectedYear.toString,
        prior      = prior,
        current    = current
      )
    }
  }

  /**
   * Full two-level drill-down:
   *  1. Load commodity rows for vendor × (selectedYear, priorYear) from relationships.csv
   *  2. Convert to MetricRows (YoY delta per commodity)
   *  3. Rank by absolute delta (MilmRanker.rank)
   *  4. Select the top commodity metric and verify exact tie-back
   *
   * @return (all ranked commodity metrics, drill-down result for top commodity)
   */
  def probe(
    relationshipsPath: String,
    vendorId:          String,
    selectedYear:      Int,
    priorYear:         Int
  ): Either[String, (Vector[MilmRanker.RankedMetric], MilmDrillDown.DrillDownResult)] = {
    val commodityRows = readVendorYears(relationshipsPath, vendorId, selectedYear, priorYear)
    if (commodityRows.isEmpty)
      return Left(s"No commodity rows for vendor $vendorId years $priorYear/$selectedYear")

    val metricRows = toCommodityMetricRows(commodityRows, vendorId, selectedYear, priorYear)
    if (metricRows.isEmpty)
      return Left(s"No MetricRows derived for vendor $vendorId")

    val ranked = MilmRanker.rank(metricRows)
    val topId  = ranked.head.metricId
    MilmDrillDown.select(topId, metricRows, 1) match {
      case Left(e)   => Left(e)
      case Right(dd) => Right((ranked, dd))
    }
  }
}
