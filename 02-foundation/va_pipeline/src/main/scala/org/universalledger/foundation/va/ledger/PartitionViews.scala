package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, File, FileOutputStream, OutputStreamWriter, PrintWriter}
import java.nio.charset.StandardCharsets
import scala.collection.mutable

//***************************************************************************************************************
//
//  PartitionViews — Views A to G and the event records, computed inside the partitioned reporting extract.
//
//  Design record: docs/UNATTENDED_FULL_RUN_PLAN_20261215.md §6b (work item A2).  Delivery classes follow
//  docs/CKB_LAYER_EXECUTION_MODEL.md "Views Across IPID Partitions".
//
//  Physical pass: none added.  ReportingPass already reads every movement row of its IPID range once, in
//  vendor groups; this class is handed those same rows (`--vendorViews true`).  Nothing is re-read.
//
//  Class 3, composed (no sort, no reduce): the vendor-keyed views B (survival), E (vendor-year events) and the
//  event records are written whole by the extract that owns the vendors, as `view_vendor_year_survival.csv`,
//  `view_vendor_year_events.csv` and `view_vendor_event_records.csv` under the extract's directory.  Ranges
//  are contiguous in the opaque ID space, so the files concatenated in range order equal the single-pass
//  output.
//
//  Class 1, reduce: the cross-vendor views A, C, D, F and G are written as partials.  Each partial row is a
//  key followed by value columns that combine by sum, min, max or bit-or (PartialViews.Shape.ops).  A bounded
//  map holds at most `viewPartialKeys` keys; on overflow it is sorted and written as a run
//  (`partials/<view>/run-NNNN.csv`).  PartitionViewReduce (step 5w) merges every partition's runs for one view
//  and streams the combined rows into the final file.
//
//  Vendors are disjoint across partitions, so vendor-derived columns (vendor counts, first-time vendors,
//  maximum vendor amount) are additive or max-combinable.  F's prior-year columns are computed at the reduce.
//
//  Controls: in-process, the same View E and event-record controls as CKBViews; each extract also writes
//  `view_control.csv`, which the reducers tie their totals to.
//***************************************************************************************************************

private[ledger] object PartialViews {
  /** `keyTypes` has one letter per key column: C compares as text, N numerically.  `ops` has one letter per
    * value column: S sum, m minimum, M maximum, O bitwise or. */
  final case class Shape(name: String, file: String, header: String, keyTypes: String, ops: String)

  // A: (fiscal_period, class, agency) -> lines, total, revisions
  val A = Shape("A", "view_monthly_order_volume.csv", CKBViews.ViewAHeader, "CCC", "SSS")
  // C: (agency, raw period, class) -> po count, total, revisions, vendors, min, max
  val C = Shape("C", "view_agency_year_commodity_mix.csv", CKBViews.ViewCHeader, "CCC", "SSSSmM")
  // D: (agency, raw period, fund, object) -> total, count
  val D = Shape("D", "view_agency_year_payment_totals.csv", CKBViews.ViewDHeader, "CCCC", "SS")
  // F: (agency, fiscal year) -> count, total, sum of squares, vendors, first-time vendors, max vendor amount, month mask
  val F = Shape("F", "view_agency_year_events.csv", CKBViews.ViewFHeader, "CN", "SSSSSMO")
  // G: (agency, class, fiscal year) -> count, total, vendors
  val G = Shape("G", "view_agency_class_year_mix.csv", CKBViews.ViewGHeader, "CCN", "SSS")
  val All: Vector[Shape] = Vector(A, C, D, F, G)

  def byName(name: String): Shape =
    All.find(_.name == name).getOrElse(throw new IllegalArgumentException(s"Unknown view '$name'; use one of A, C, D, F, G"))

  def sortSpec(shape: Shape): SortEngine.SortSpec = shape.keyTypes.zipWithIndex.map { case (t, i) =>
    SortEngine.SortField(s"key$i", i, if (t == 'N') "NU" else "CH", "A")
  }

  def combine(ops: String, into: Array[BigDecimal], from: Array[BigDecimal]): Unit = {
    var i = 0
    while (i < ops.length) {
      into(i) = ops.charAt(i) match {
        case 'S' => into(i) + from(i)
        case 'm' => if (from(i) < into(i)) from(i) else into(i)
        case 'M' => if (from(i) > into(i)) from(i) else into(i)
        case 'O' => BigDecimal(into(i).toBigInt | from(i).toBigInt)
        case other => throw new IllegalArgumentException(s"Unknown combine rule '$other'")
      }
      i += 1
    }
  }
}

/** One view's bounded partial map and its sorted runs.  The caller must pass a fresh value array to `add`. */
private[ledger] final class PartialView(val shape: PartialViews.Shape, out: File, capacity: Int) {
  private val spec = PartialViews.sortSpec(shape)
  private val nKey = shape.keyTypes.length
  private val nVal = shape.ops.length
  private val map = mutable.HashMap.empty[Vector[String], Array[BigDecimal]]
  private var runCount = 0
  var partialRows = 0L
  def runs: Int = runCount

  def add(key: Vector[String], vals: Array[BigDecimal]): Unit = map.get(key) match {
    case Some(current) => PartialViews.combine(shape.ops, current, vals)
    case None =>
      require(key.size == nKey && vals.length == nVal, s"View ${shape.name} partial has the wrong shape")
      require(key.forall(k => !k.exists(c => c == ',' || c == '\n' || c == '\r')),
        s"View ${shape.name} key contains a delimiter: ${key.mkString("|")}")
      map.put(key, vals)
      if (map.size >= capacity) flush()
  }

  def flush(): Unit = if (map.nonEmpty) {
    val dir = new File(out, s"partials/${shape.name}")
    require(dir.isDirectory || dir.mkdirs(), s"Cannot create $dir")
    val lines = map.iterator.map { case (k, v) => (k ++ v.map(_.toString)).mkString(",") }.toVector
    val sorted = SortEngine.sortChunk(lines, spec)
    val file = new File(dir, f"run-$runCount%04d.csv")
    val pw = new PrintWriter(new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), 1 << 16))
    try sorted.foreach(pw.println) finally pw.close()
    require(!pw.checkError(), s"Partial run write failed: $file")
    partialRows += sorted.size
    runCount += 1
    map.clear()
  }

  def finish(): Unit = flush()
}

private[ledger] final class PartitionViews(out: File, partialKeys: Int) extends AutoCloseable {
  import CKBViews._
  require(partialKeys > 0, "viewPartialKeys must be positive")

  private def newWriter(name: String, header: String): PrintWriter = {
    val w = new PrintWriter(new BufferedWriter(new OutputStreamWriter(new FileOutputStream(new File(out, name)), StandardCharsets.UTF_8), 1 << 16))
    w.println(header)
    w
  }
  private val writerB = newWriter("view_vendor_year_survival.csv", ViewBHeader)
  private val writerE = newWriter("view_vendor_year_events.csv", ViewEHeader)
  private val writerRecs = newWriter("view_vendor_event_records.csv", ViewEventRecordsHeader)
  private val partials = PartialViews.All.map(s => s.name -> new PartialView(s, out, partialKeys)).toMap
  private def engineKey(r: Vector[String]): String = ExpandedInstrumentLedger.KeyColumns.map(r).mkString("\u0000")

  // Vendor key-group state, as CKBViews.apply holds it
  private var curVendor: String = null
  private val groupYears   = mutable.HashMap[String, VendorYearAcc]()
  private val groupNormFy  = mutable.HashMap[String, Int]()
  private val groupEvents  = mutable.HashMap[Int, EventYearAcc]()
  private val groupRecords = mutable.ArrayBuffer[(String, EventRecord)]()
  private val groupAgencyAmt = mutable.HashMap[(String, Int), BigDecimal]()
  private val groupC = mutable.HashMap[(String, String, String), AgencyCommodityAcc]()
  private val groupF = mutable.HashMap[(String, Int), AgencyYearAcc]()
  private val groupG = mutable.HashMap[(String, String, Int), ClassMixAcc]()

  // Counters and control inputs
  private var nVendor = 0L; private var survivalTotal = BigDecimal(0); private var survivalPoCount = 0L
  private var nEvents = 0L; private var totalEventCount = 0L; private var expectedEventRows = 0L
  private var eventsTotal = BigDecimal(0); private var excludedEvents = 0L; private var excludedTotal = BigDecimal(0)
  private var monthFallbacks = 0L; private var nEventRecords = 0L; private var eventRecordsTotal = BigDecimal(0)
  private var paymentTotal = BigDecimal(0); private var paymentCount = 0L
  private var finished = false

  /** One movement row (39 fields) of the vendor stream, in the extract's vendor order. */
  def add(r: Vector[String]): Unit = {
    val vendorId = r(0)
    if (vendorId != curVendor) { closeVendor(); curVendor = vendorId }
    val bizEvent = r(5); val agency = r(12); val fundId = r(13); val nigpCode = r(14)
    val fiscYear = r(22); val rawAmt = r(25)
    val amt = try BigDecimal(rawAmt) catch { case _: Exception => BigDecimal(0) }
    if (amt >= BigDecimal(0)) {
      if (bizEvent == "COMMITMENT") {
        val commitId = r(2); val transDate = r(24)
        val fiscMonth = deriveFiscalMonth(transDate, fiscYear)
        val nigp3 = if (nigpCode.length >= 3) nigpCode.take(3) else nigpCode.padTo(3, '0')
        val revision = commitId.contains("-V")
        // View A
        partials("A").add(Vector(fiscMonth, nigp3, agency), Array(BigDecimal(1), amt, BigDecimal(if (revision) 1 else 0)))
        // View B
        val accB = groupYears.getOrElseUpdate(fiscYear, VendorYearAcc(firstOrderYear = fiscYear))
        if (accB.firstOrderYear.isEmpty || fiscYear < accB.firstOrderYear) accB.firstOrderYear = fiscYear
        accB.totalAmt += amt
        accB.poCount += 1
        accB.nigpClassFreq(nigp3) = accB.nigpClassFreq.getOrElse(nigp3, 0L) + 1L
        accB.agencySet += agency
        if (!groupNormFy.contains(fiscYear)) groupNormFy(fiscYear) = virginiaFiscalYear(fiscYear)
        // Views E, F, G and the event records, keyed on the Virginia fiscal year
        val vaFy = groupNormFy(fiscYear)
        if (vaFy < 0) { excludedEvents += 1; excludedTotal += amt }
        else {
          val (fiscalMonth, fellBack) = fiscalMonthIndex(transDate, fiscYear)
          if (fellBack) monthFallbacks += 1
          groupEvents.getOrElseUpdate(vaFy, new EventYearAcc).add(amt, fiscalMonth)
          groupRecords += ((engineKey(r), EventRecord(vaFy, fiscalMonth, transDate, commitId, agency, nigp3, rawAmt, amt)))
          groupF.getOrElseUpdate((agency, vaFy), new AgencyYearAcc).add(amt, fiscalMonth)
          groupAgencyAmt((agency, vaFy)) = groupAgencyAmt.getOrElse((agency, vaFy), BigDecimal(0)) + amt
          val accG = groupG.getOrElseUpdate((agency, nigp3, vaFy), new ClassMixAcc)
          accG.count += 1; accG.total += amt
        }
        // View C (per vendor, emitted as one partial per key at the group close)
        val accC = groupC.getOrElseUpdate((agency, fiscYear, nigp3), AgencyCommodityAcc())
        accC.poCount += 1; accC.totalAmt += amt
        if (revision) accC.revisionCount += 1
        if (amt < accC.minAmt) accC.minAmt = amt
        if (amt > accC.maxAmt) accC.maxAmt = amt
      } else {
        // View D
        partials("D").add(Vector(agency, fiscYear, fundId, nigpCode), Array(amt, BigDecimal(1)))
        paymentTotal += amt; paymentCount += 1
      }
    }
  }

  def closeVendor(): Unit = if (curVendor != null) {
    val normFys = groupNormFy.values.toSeq
    expectedEventRows += normFys.filter(_ >= 0).toSet.size
    // View E: fiscal years ascending; prior-year is the previous fiscal year's row, empty for the first year
    if (groupEvents.nonEmpty) {
      val ordered = groupEvents.toSeq.sortBy(_._1)
      val firstYear = ordered.head._1
      val surrogate = vendorSurrogateKey(curVendor)
      for ((fy, acc) <- ordered) {
        val (priorCount, priorTotal) = groupEvents.get(fy - 1) match {
          case Some(p)                => (p.count.toString, p.total.toString)
          case None if fy > firstYear => ("0", "0")
          case None                   => ("", "")
        }
        writerE.println(eventYearRow(curVendor, surrogate, fy, acc, priorCount, priorTotal))
        nEvents += 1; eventsTotal += acc.total; totalEventCount += acc.count
      }
      for (((ag, fy), acc) <- groupF) {
        partials("F").add(Vector(ag, fy.toString), Array(BigDecimal(acc.count), acc.total, acc.sumSq, BigDecimal(1),
          BigDecimal(if (fy == firstYear) 1 else 0), groupAgencyAmt((ag, fy)), BigDecimal(acc.monthMask)))
      }
      for (((ag, n3, fy), acc) <- groupG) {
        partials("G").add(Vector(ag, n3, fy.toString), Array(BigDecimal(acc.count), acc.total, BigDecimal(1)))
      }
    }
    // Event records, in engine-key order within the vendor.  ReportingPass delivers a vendor's rows file by file
    // (month commits), not merged, so the bounded per-vendor buffer is sorted here; the sort is stable, so equal
    // keys keep arrival order.  All key columns are CH ascending, so a \u0000-joined string compares identically.
    if (groupRecords.nonEmpty) {
      val surrogate = vendorSurrogateKey(curVendor)
      for ((_, rec) <- groupRecords.sortBy(_._1)) {
        writerRecs.println(eventRecordRow(curVendor, surrogate, rec))
        nEventRecords += 1; eventRecordsTotal += rec.amt
      }
    }
    // View B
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
    groupYears.clear(); groupNormFy.clear(); groupEvents.clear(); groupRecords.clear()
    groupAgencyAmt.clear(); groupC.clear(); groupF.clear(); groupG.clear()
    curVendor = null
  }

  /** Close the last vendor, run the in-process controls, flush partial runs and write `view_control.csv`. */
  def finish(): Unit = {
    closeVendor()
    checkEventsViewControls(eventsTotal, excludedTotal, survivalTotal, nEvents, expectedEventRows,
      nEventRecords, totalEventCount, eventRecordsTotal)
    partials.values.foreach(_.finish())
    Seq(writerB, writerE, writerRecs).foreach { w => w.flush(); require(!w.checkError(), "Vendor view write failed") }
    val control = new PrintWriter(new File(out, "view_control.csv"), "UTF-8")
    try {
      control.println("metric,value")
      Seq[(String, Any)]("survival_total" -> survivalTotal, "survival_po_count" -> survivalPoCount,
        "survival_rows" -> nVendor, "events_total" -> eventsTotal, "excluded_total" -> excludedTotal,
        "event_count" -> totalEventCount, "event_rows" -> nEvents, "event_record_rows" -> nEventRecords,
        "event_records_total" -> eventRecordsTotal, "payment_total" -> paymentTotal, "payment_count" -> paymentCount,
        "events_excluded_unknown_fy" -> excludedEvents, "events_month_fallback" -> monthFallbacks
      ).foreach { case (k, v) => control.println(s"$k,$v") }
    } finally control.close()
    finished = true
  }

  def metrics: Seq[(String, Any)] = Seq[(String, Any)](
    "vendor_views_survival_rows" -> nVendor, "vendor_views_event_rows" -> nEvents,
    "vendor_views_event_record_rows" -> nEventRecords,
    "vendor_views_partial_rows" -> partials.values.map(_.partialRows).sum,
    "vendor_views_partial_runs" -> partials.values.map(_.runs).sum,
    "vendor_views_partial_key_capacity" -> partialKeys, "vendor_views_finished" -> finished)

  override def close(): Unit = Seq(writerB, writerE, writerRecs).foreach(_.close())
}
