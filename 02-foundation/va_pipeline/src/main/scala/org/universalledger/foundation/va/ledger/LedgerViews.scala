package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, File, FileOutputStream, OutputStreamWriter, PrintWriter}
import java.nio.charset.StandardCharsets
import scala.collection.mutable

//***************************************************************************************************************
//
//  LedgerViews — Views A, B, C, D, F and G computed from expanded-IL (LDGR) rows only.  Day-one corpus flow.
//
//  Spec: tracks/D-experiment/DAY_ONE_FLOW_SPEC_20261216.md.  Owner decisions 2026-12-16: the extract reads the
//  ledger and reference files and no SJE input; the month of A, F and G comes from the ledger period, not the
//  transaction date; View E and the event records are retired (this class writes neither).
//
//  Physical pass: none added.  ReportingPass reads each ledger row once; this class is handed those rows.
//  PartitionViews (SJE-fed) is untouched and stays the CCP path.
//
//  Each ledger row is one key (vendor, contract, commitment, event, 14 dimensions) with a direct side and an
//  offset side.  The SJE-fed views selected every line with amount >= 0 on both legs.  From a side:
//    lines  = NPos + NZero         (exact)
//    amount = SumPos               (exact: zero lines add nothing)
//    max    = Max when NPos > 0    (exact: a positive line exists, so the maximum is a nonnegative line)
//    min    = Min when NNeg = 0    (exact); otherwise unknown
//    sumSq  = SumSq when NNeg = 0  (exact); otherwise unknown
//  A side with negative lines and nonnegative lines is therefore INEXACT for View C's min_order_amount and
//  View F's stddev_line_amount only.  Policy until the owner decides otherwise: min contributes 0 (a valid lower
//  bound for nonnegative lines) and sumSq contributes the all-lines value (an upper bound).  Every such side is
//  counted in view_control.csv (ledger_inexact_sides, ledger_inexact_lines) so the effect is never silent.
//
//  Controls: the extract's own control (events + excluded = survival total, as View E's control 1 was) and the
//  reduce's ties to view_control.csv, unchanged.
//***************************************************************************************************************
private[ledger] final class LedgerViews(out: File, partialKeys: Int) extends AutoCloseable {
  import CKBViews._
  import ExpandedInstrumentLedger.{Side, Sides}
  require(partialKeys > 0, "viewPartialKeys must be positive")

  private val writerB = {
    val w = new PrintWriter(new BufferedWriter(new OutputStreamWriter(
      new FileOutputStream(new File(out, "view_vendor_year_survival.csv")), StandardCharsets.UTF_8), 1 << 16))
    w.println(ViewBHeader)
    w
  }
  private val partials = PartialViews.All.map(s => s.name -> new PartialView(s, out, partialKeys)).toMap

  private var curVendor: String = null
  private val groupYears = mutable.HashMap[String, VendorYearAcc]()
  private val groupNormFy = mutable.HashMap[String, Int]()
  private val groupAgencyAmt = mutable.HashMap[(String, Int), BigDecimal]()
  private val groupC = mutable.HashMap[(String, String, String), AgencyCommodityAcc]()
  private val groupF = mutable.HashMap[(String, Int), AgencyYearAcc]()
  private val groupG = mutable.HashMap[(String, String, Int), ClassMixAcc]()

  private var nVendor = 0L; private var survivalTotal = BigDecimal(0); private var survivalPoCount = 0L
  private var eventsTotal = BigDecimal(0); private var eventCount = 0L
  private var excludedEvents = 0L; private var excludedTotal = BigDecimal(0)
  private var monthFallbacks = 0L
  private var paymentTotal = BigDecimal(0); private var paymentCount = 0L
  private var inexactSides = 0L; private var inexactLines = 0L; private var negativeLinesExcluded = 0L
  private var ledgerRows = 0L
  private var finished = false

  private val Zero = BigDecimal(0)

  /** One ledger row, in the extract's vendor order.  `dims` is the 14 ledger dimensions (agency 3, fund 4, project 5,
    * period 13); `commitId` and `event` are the row's key fields. */
  def add(vendorId: String, commitId: String, event: String, dims: Vector[String], s: Sides): Unit = {
    if (vendorId != curVendor) { closeVendor(); curVendor = vendorId }
    ledgerRows += 1
    val agency = dims(3); val fundId = dims(4); val nigpCode = dims(5); val period = dims(13)
    val lines = s.direct.nonNeg + s.offset.nonNeg
    if (event == "COMMITMENT") {
      negativeLinesExcluded += s.direct.nNeg + s.offset.nNeg
      if (lines > 0) {
        val amount = s.direct.sumPos + s.offset.sumPos
        val nigp3 = if (nigpCode.length >= 3) nigpCode.take(3) else nigpCode.padTo(3, '0')
        val revisions = if (commitId.contains("-V")) lines else 0L
        // View A: the month is the ledger period (owner decision 2026-12-16), as a calendar YYYY/MM.
        partials("A").add(Vector(ledgerCalendarMonth(period), nigp3, agency),
          Array(BigDecimal(lines), amount, BigDecimal(revisions)))
        // View B
        val accB = groupYears.getOrElseUpdate(period, VendorYearAcc(firstOrderYear = period))
        if (accB.firstOrderYear.isEmpty || period < accB.firstOrderYear) accB.firstOrderYear = period
        accB.totalAmt += amount
        accB.poCount += lines
        accB.nigpClassFreq(nigp3) = accB.nigpClassFreq.getOrElse(nigp3, 0L) + lines
        accB.agencySet += agency
        if (!groupNormFy.contains(period)) groupNormFy(period) = virginiaFiscalYear(period)
        // Views F and G, keyed on the Virginia fiscal year of the ledger period
        val vaFy = groupNormFy(period)
        if (vaFy < 0) { excludedEvents += lines; excludedTotal += amount }
        else {
          val month = ledgerFiscalMonthIndex(period).getOrElse { monthFallbacks += lines; 1 }
          val accF = groupF.getOrElseUpdate((agency, vaFy), new AgencyYearAcc)
          accF.count += lines; accF.total += amount
          accF.sumSq += sumSqOf(s.direct) + sumSqOf(s.offset)
          accF.monthMask |= (1 << (month - 1))
          groupAgencyAmt((agency, vaFy)) = groupAgencyAmt.getOrElse((agency, vaFy), Zero) + amount
          val accG = groupG.getOrElseUpdate((agency, nigp3, vaFy), new ClassMixAcc)
          accG.count += lines; accG.total += amount
          eventsTotal += amount; eventCount += lines
        }
        // View C (per vendor, emitted as one partial per key at the group close)
        val accC = groupC.getOrElseUpdate((agency, period, nigp3), AgencyCommodityAcc())
        accC.poCount += lines; accC.totalAmt += amount; accC.revisionCount += revisions
        Seq(s.direct, s.offset).filter(_.nonNeg > 0).foreach { side =>
          val low = lowest(side); val high = highest(side)
          if (low < accC.minAmt) accC.minAmt = low
          if (high > accC.maxAmt) accC.maxAmt = high
          if (side.nNeg > 0) { inexactSides += 1; inexactLines += side.nonNeg }
        }
      }
    } else if (lines > 0) {
      // View D: every nonnegative line of a non-COMMITMENT event, both legs
      val amount = s.direct.sumPos + s.offset.sumPos
      partials("D").add(Vector(agency, period, fundId, nigpCode), Array(amount, BigDecimal(lines)))
      paymentTotal += amount; paymentCount += lines
    }
  }

  // Nonnegative-line measures of one side (side.nonNeg > 0).  Exact when the side has no negative lines.
  private def lowest(side: Side): BigDecimal = if (side.nNeg == 0) side.min.getOrElse(Zero) else Zero
  private def highest(side: Side): BigDecimal =
    if (side.nPos > 0) side.max.getOrElse(Zero) else Zero
  private def sumSqOf(side: Side): BigDecimal = if (side.nonNeg > 0) side.sumSq else Zero

  def closeVendor(): Unit = if (curVendor != null) {
    val normFys = groupNormFy.values.toSeq
    if (groupF.nonEmpty) {
      val firstYear = groupF.keys.map(_._2).min
      for (((ag, fy), acc) <- groupF) {
        partials("F").add(Vector(ag, fy.toString), Array(BigDecimal(acc.count), acc.total, acc.sumSq, BigDecimal(1),
          BigDecimal(if (fy == firstYear) 1 else 0), groupAgencyAmt((ag, fy)), BigDecimal(acc.monthMask)))
      }
      for (((ag, n3, fy), acc) <- groupG) {
        partials("G").add(Vector(ag, n3, fy.toString), Array(BigDecimal(acc.count), acc.total, BigDecimal(1)))
      }
    }
    for ((fy, acc) <- groupYears.toSeq.sortBy(_._1)) {
      val thisFy = groupNormFy.getOrElse(fy, -1)
      val presentNextYear = if (normFys.exists(_ > thisFy)) 1 else 0
      writerB.println(survivalRow(curVendor, fy, acc, presentNextYear))
      nVendor += 1; survivalTotal += acc.totalAmt; survivalPoCount += acc.poCount
    }
    for (((ag, fy, n3), acc) <- groupC) {
      partials("C").add(Vector(ag, fy, n3), Array(BigDecimal(acc.poCount), acc.totalAmt, BigDecimal(acc.revisionCount),
        BigDecimal(1), acc.minAmt, acc.maxAmt))
    }
    groupYears.clear(); groupNormFy.clear(); groupAgencyAmt.clear()
    groupC.clear(); groupF.clear(); groupG.clear()
    curVendor = null
  }

  /** Close the last vendor, run the extract control, flush partial runs and write `view_control.csv`. */
  def finish(): Unit = {
    closeVendor()
    if (eventsTotal + excludedTotal != survivalTotal)
      throw new IllegalStateException(
        s"Ledger views control failed: F/G total $eventsTotal + excluded $excludedTotal != View B total $survivalTotal")
    partials.values.foreach(_.finish())
    writerB.flush(); require(!writerB.checkError(), "Vendor view write failed")
    val control = new PrintWriter(new File(out, "view_control.csv"), "UTF-8")
    try {
      control.println("metric,value")
      Seq[(String, Any)]("survival_total" -> survivalTotal, "survival_po_count" -> survivalPoCount,
        "survival_rows" -> nVendor, "events_total" -> eventsTotal, "excluded_total" -> excludedTotal,
        "event_count" -> eventCount, "payment_total" -> paymentTotal, "payment_count" -> paymentCount,
        "events_excluded_unknown_fy" -> excludedEvents, "events_month_fallback" -> monthFallbacks,
        "ledger_rows_read" -> ledgerRows, "ledger_inexact_sides" -> inexactSides,
        "ledger_inexact_lines" -> inexactLines, "ledger_negative_commitment_lines_excluded" -> negativeLinesExcluded
      ).foreach { case (k, v) => control.println(s"$k,$v") }
    } finally control.close()
    finished = true
  }

  def metrics: Seq[(String, Any)] = Seq[(String, Any)](
    "vendor_views_survival_rows" -> nVendor,
    "vendor_views_partial_rows" -> partials.values.map(_.partialRows).sum,
    "vendor_views_partial_runs" -> partials.values.map(_.runs).sum,
    "vendor_views_partial_key_capacity" -> partialKeys,
    "ledger_views_inexact_sides" -> inexactSides, "ledger_views_inexact_lines" -> inexactLines,
    "ledger_views_negative_commitment_lines_excluded" -> negativeLinesExcluded,
    "vendor_views_finished" -> finished)

  override def close(): Unit = writerB.close()
}
