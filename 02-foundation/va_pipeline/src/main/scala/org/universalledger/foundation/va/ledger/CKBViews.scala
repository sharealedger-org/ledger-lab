package org.universalledger.foundation.va.ledger

//***************************************************************************************************************
//
//  Program:  CKBViews — Step 5v: Extract-Time Summarization Views from the SortedJE Stream
//
//  Workload declaration (AGENTIC_ARCHITECTURE_GATES.md §1):
//
//    Research question:
//      Do ordering seasonality, vendor survival, commodity mix, and agency payment patterns
//      carry predictive signal for Paper 2 research questions (AIM1–AIM4)?
//      Produce the four small feature tables that Python statistical fitting (Sub-Tasks 4–5)
//      consumes without requiring it to scan the 133M-record source corpus.
//
//    Logical owner: 02-foundation/va_pipeline — runs after Step 3 (post) or Step 2/2m as a
//      separate view-extraction pass.  Step ID: 5v (distinct from legacy step 5 dataAggregation).
//
//    Physical process (revised 2026-11-10): ONE ordered k-way merge over the SortedJE partitions of
//      every year supplied, keyed by the engine key (SortedJE.sortspec: column 0 = vendor, then columns
//      9–22, compared byte-wise exactly as SortEngine.extractKey/mergeSpills).  The stream is therefore
//      vendor-grouped across ALL years, and a vendor's whole history is in memory only while that
//      vendor's key group is being processed (CKB: memory is one key group, not the key space and not
//      the number of years).  Each year contributes its merged file (SortedJEInputs.oneRead: a year with
//      a merged file does not also contribute its 2m inputs, so no row is read twice).
//
//      Intended placement: the last year's CKB pass of a corpus run, with inPaths = every year's output
//      directory.  The standard ledger WRITE of that pass still selects only the current year; this is
//      an extra pass for an odd (cross-period) view, chosen because it is easier to control-total than
//      changing the standard path.
//
//    Order guard (stops processing): every input is read through SortEngine.extractKey; a row whose key
//      is lower than the previous row of the same file stops the step (IllegalStateException naming the
//      file and line).  A vendor whose key group reappears after another vendor stops the step too, since
//      per-vendor counts would silently be wrong.  This guard is local to 5v; a shared guard for other
//      CKB readers is a follow-up.
//
//    Parameters:
//      inPaths   comma-separated directories; all SortedJE* files in each are merged (no year filter).
//      inPath    single directory (used when inPaths is absent); `year` then filters to that year.
//      outPath   directory receiving the four view files (overwritten on every call).
//      sortspec  optional path to SortedJE.sortspec (defaults as in step 2m).
//
//    Input schema: 39-field comma-delimited Transaction rows.
//      col  0  transIPID              — vendor / instrument ID
//      col  2  transCommitmentID      — PONUMBER for PO rows; "0" for payments
//      col  5  transBusinessEventCode — "COMMITMENT" (PO) or payment event code
//      col 12  transLegalEntityID     — agency
//      col 13  transCenterID          — fund code (payments); "0000" (PO rows)
//      col 14  transProjectID         — NIGP code for PO rows; object code for payments
//      col 22  transFiscalPeriod      — "YYYY" (annual) or "YYYY/MM" (monthly) for PO rows;
//                                       file period such as "0003/07" for payment rows
//      col 24  transTransDate         — order date or accounting date
//      col 25  transTransAmount       — signed amount (debit positive, credit negative)
//
//    Output schema (analytical outputs — not canonical state, not posted to ledger):
//
//    View A  view_monthly_order_volume.csv
//      key  : (fiscal_period, nigp_class_3digit, agency)
//      cols : fiscal_period, nigp_class_3digit, agency, po_line_count,
//             total_committed_amount, revision_count
//      notes: agency added to key so AIM4 can produce per-agency Q4 seasonality flags.
//             revision_count enables intra-year revision-surge detection.
//
//    View B  view_vendor_year_survival.csv
//      key  : (vendor_id, fiscal_year)   — fiscal_year is the raw column-22 value of the PO row
//      cols : vendor_id, vendor_surrogate_key, fiscal_year, first_order_year,
//             present_next_year, total_amount, po_count,
//             nigp_class_modal, agency_count, distinct_nigp_classes
//      notes:
//        vendor_surrogate_key = first 8 hex chars of SHA-256(vendor_id).
//          Used as semantically-neutral shuffle/split key for ML train/test splits:
//          vendorSurrogateKey mod 5 → partition index (VA analog of insurance corpus key §5.2).
//        present_next_year = 1 when the vendor has a COMMITMENT debit in a LATER Virginia fiscal year
//          (July–June).  The fiscal year compared is derived from column 22 for this flag only:
//          "YYYY" is taken as the fiscal year; "YYYY/MM" is a calendar month and maps to
//          YYYY (month 01–06) or YYYY+1 (month 07–12).  Column and key values are unchanged.
//        nigp_class_modal = most frequent 3-digit NIGP class this vendor-year.
//          Captures commodity identity; enables AIM3 year-over-year commodity class shift.
//        agency_count = distinct agencies served by this vendor in this year.
//          Measures market concentration; feeds AIM3 agency-dependency feature.
//        distinct_nigp_classes = count of distinct 3-digit NIGP classes this vendor-year.
//          Measures product breadth; extension point for Papers 3–7 allocation rules.
//        Rows are written when the vendor's key group closes (order: key-group order, then fiscal_year).
//
//    View C  view_agency_year_commodity_mix.csv
//      key  : (agency, fiscal_year, nigp_class_3digit)
//      cols : agency, fiscal_year, nigp_class_3digit, po_count,
//             total_committed_amount, revision_count,
//             vendor_count, min_order_amount, max_order_amount
//      notes:
//        vendor_count = distinct vendors supplying this agency-year-class (counted once per vendor
//          key group, which is exact because a vendor's rows are contiguous).
//        min_order_amount, max_order_amount = range of individual line amounts.
//
//    View D  view_agency_year_payment_totals.csv
//      key  : (agency, fiscal_year, fund_id, object_code)
//      cols : agency, fiscal_year, fund_id, object_code,
//             total_payment_amount, payment_count
//      notes:
//        fund_id = transCenterID (col 13); populated on payment rows.
//        object_code = transProjectID (col 14); populated on payment rows.
//
//    View E  view_vendor_year_events.csv  (IMPLEMENTED 2026-12-15; owner approved 2026-12-10)
//      Design: docs/AIM_VIEW_CONTRACT.md §6.1.  Key (vendor_id, fiscal_year) where fiscal_year is the
//      VIRGINIA fiscal year (virginiaFiscalYear of column 22), so a monthly run does not make this a
//      month-grain table as View B is.  Event definition is the View B definition (COMMITMENT debit rows).
//      Task-agnostic, no truth fields, no population label, no arrival-delay column.
//      cols (37): vendor_id, vendor_surrogate_key, fiscal_year, event_count, total_amount, mean_line_amount,
//             stddev_line_amount (population, 4 dp), largest_line_share (4 dp), active_month_count,
//             first_active_month, last_active_month (fiscal months, July = 1),
//             prior_year_event_count, prior_year_total,
//             m01_count..m12_count, m01_amount..m12_amount (fiscal-month order, July = m01).
//      prior_year_*: the previous Virginia fiscal year's row; EMPTY for the vendor's first year in the input
//             (so "new" is distinguishable); "0" when the vendor has an earlier year but no events in the
//             immediately preceding one.  "First year" means first year in the files read by this pass.
//      Fiscal month comes from the transaction date (deriveFiscalMonth, as View A); an unreadable date falls
//             back to the month in a YYYY/MM column 22, else January, and is counted in events_month_fallback.
//      An event whose column 22 maps to no Virginia fiscal year is excluded from E and counted in
//             events_excluded_unknown_fy; control 1 includes it so nothing is lost silently.
//      Controls enforced in-process (the step stops on failure): (1) E total + excluded total == sum of
//             View B total_amount; (3) E rows == distinct (vendor, Virginia fiscal year) pairs counted from
//             the per-vendor fiscal-year map.  (2) month columns sum to the compact totals by construction.
//             Controls 4 and 5 of the contract apply to the draft agency views and to the evaluation step.
//      State: one vendor key group (like View B); no new sort, no new detail read, no new physical pass.
//
//    Event records  view_vendor_event_records.csv  (IMPLEMENTED 2026-12-15)
//      Design: docs/AIM_VIEW_CONTRACT.md §6.4 (retired 2026-12-16; scope page removed, see git history).
//      One row per COMMITMENT debit event whose column 22 maps to a Virginia fiscal year.
//      cols (9): vendor_id, vendor_surrogate_key, fiscal_year, fiscal_month,
//                transaction_date, commitment_id, agency, nigp_class_3digit, amount.
//      Written in engine-key order per vendor as the vendor key group closes.
//      Controls: (7) sum of amount == View E eventsTotal; (8) row count == sum of View E event_count.
//
//    View F  view_agency_year_events.csv  (IMPLEMENTED 2026-12-15; owner: build F and G where a spec exists)
//      Design: docs/AIM_VIEW_CONTRACT.md §6.2.  Key (agency, Virginia fiscal year); same event definition and
//      fiscal-year rule as View E (events with no Virginia fiscal year are excluded here as in E).
//      cols (12): agency, fiscal_year, event_count, total_amount, mean_line_amount, stddev_line_amount
//             (population, 4 dp), active_vendor_count, first_time_vendor_count (vendors whose first Virginia
//             fiscal year in the files read is this one), largest_vendor_share (4 dp; empty when total <= 0),
//             active_month_count, prior_year_event_count, prior_year_total.
//      prior_year_*: EMPTY for the agency's first year in the input, "0" when an earlier year exists but not the
//             immediately preceding one.  Vendor-derived columns accumulate when each vendor key group closes
//             (exact, because a vendor's rows are contiguous).  Bounded state: agency x fiscal year.
//
//    View G  view_agency_class_year_mix.csv  (IMPLEMENTED 2026-12-15)
//      Design: docs/AIM_VIEW_CONTRACT.md §6.3.  Key (agency, nigp_class_3digit, Virginia fiscal year).
//      cols (6): agency, nigp_class_3digit, fiscal_year, event_count, total_amount, active_vendor_count.
//      Bounded state: agency x class x fiscal year, as View C.
//      Controls (in-process, step stops on failure): F and G total == View E total; F and G event_count sum ==
//             View E event count; rows written == distinct keys held; contract control 4 is therefore a
//             consistency check against the keys the pass saw, not an independent file read.
//      No new sort, no new detail read, no new physical pass.  Not carried by the expanded ReportingPass path.
//      For partitioned (IPID) delivery F and G are reduced views: partial results per partition are additive
//             (vendors are disjoint across partitions; max-vendor amount is a max, the month mask is an OR);
//             prior-year and first-year columns are computed at the reduction.  Not yet built.
//
//    Materialization: one merge pass, no spill.  Views A, C, D are bounded maps over their declared keys;
//    View B is streamed per vendor key group.  The completed-vendor set used by the split-group guard is
//    O(distinct vendor IDs) strings.
//
//    Controls emitted:
//      RESULT step=5v year=... rc=0 records_read=N rows_skipped_short=N files_read=N
//             view_monthly=N view_vendor=N view_agency_commodity=N view_agency_payment=N
//             view_events=N events_excluded_unknown_fy=N events_month_fallback=N events_total=X elapsed_s=N ... view_event_records=N
//      RESOURCE step=5v year=... jvm_heap_bytes=N
//
//  Canonical state vs analytical output: these files are analytical outputs only.
//  They are not SJE, are not posted, and do not require balancing controls.
//
//  Schema design session: 2026-11-04. See SESSION_HANDOFF.md for design rationale.
//  Three-question design principle per view (RESEARCH_STRATEGY.md §View schema design):
//    (a) minimum for paper 2 AIM model
//    (b) cross-model interaction features (AIM3→AIM2, AIM4→AIM2)
//    (c) extension point for papers 3–7
//
//  *(c) Copyright IBM Corporation. 2018
//  * SPDX-License-Identifier: Apache-2.0
//  * By Kip Twitchell
//  2026 — Sub-Task 3 implementation (Bob AI, Session N+1)
//  2026 — Enriched view schemas (Bob AI, Session N+2)
//  2026 — Cross-year k-way merge, order guard, Virginia fiscal year for present_next_year (Bob AI)
//***************************************************************************************************************

import java.io.{BufferedReader, File, FileInputStream, InputStreamReader, PrintWriter}
import java.nio.charset.{CodingErrorAction, StandardCharsets}
import java.security.MessageDigest
import java.util.Calendar

import scala.collection.mutable

object CKBViews {

  // ── Accumulator types ─────────────────────────────────────────────────────

  // View A: monthly order volume
  //   key: (fiscalPeriod, nigpClass3, agency)
  private[ledger] case class MonthlyVolumeAcc(
    var poLineCount:    Long       = 0L,
    var totalAmt:       BigDecimal = 0,
    var revisionCount:  Long       = 0L
  )

  // View B: vendor-year survival panel — lives only while its vendor key group is open
  //   key: fiscalYear (raw column 22) within the current vendor
  private[ledger] case class VendorYearAcc(
    var firstOrderYear: String                        = "",
    var totalAmt:       BigDecimal                    = 0,
    var poCount:        Long                          = 0L,
    nigpClassFreq:      mutable.HashMap[String, Long] = mutable.HashMap.empty,
    agencySet:          mutable.HashSet[String]        = mutable.HashSet.empty
  )

  // View C: agency-year commodity mix
  //   key: (agency, fiscalYear, nigpClass3)
  //   vendorCount is incremented once per vendor key group that touches the key.
  private[ledger] case class AgencyCommodityAcc(
    var poCount:       Long       = 0L,
    var totalAmt:      BigDecimal = 0,
    var revisionCount: Long       = 0L,
    var minAmt:        BigDecimal = BigDecimal(Long.MaxValue),
    var maxAmt:        BigDecimal = BigDecimal(Long.MinValue),
    var vendorCount:   Long       = 0L
  )

  // View D: agency-year payment totals
  //   key: (agency, fiscalYear, fundId, objectCode)
  private[ledger] case class AgencyPaymentAcc(var totalAmt: BigDecimal = 0, var paymentCount: Long = 0L)

  // View E: vendor-year events — lives only while its vendor key group is open
  //   key: Virginia fiscal year within the current vendor.  Holds both column sets of the view
  //   (compact summary and the 12-month wide profile, July = index 0).
  private[ledger] final class EventYearAcc {
    var count:  Long       = 0L
    var total:  BigDecimal = BigDecimal(0)
    var sumSq:  BigDecimal = BigDecimal(0)
    var maxAmt: BigDecimal = BigDecimal(0)
    val monthCount: Array[Long]       = new Array[Long](12)
    val monthAmt:   Array[BigDecimal] = Array.fill(12)(BigDecimal(0))

    def add(amt: BigDecimal, fiscalMonth: Int): Unit = {
      count += 1
      total += amt
      sumSq += amt * amt
      if (amt > maxAmt) maxAmt = amt
      monthCount(fiscalMonth - 1) += 1
      monthAmt(fiscalMonth - 1)   += amt
    }
  }

  // View F: agency-year events.  key: (agency, Virginia fiscal year).  Vendor-derived fields are
  // updated when each vendor key group closes.
  private[ledger] final class AgencyYearAcc {
    var count:            Long       = 0L
    var total:            BigDecimal = BigDecimal(0)
    var sumSq:            BigDecimal = BigDecimal(0)
    var vendorCount:      Long       = 0L
    var firstTimeVendors: Long       = 0L
    var maxVendorAmt:     BigDecimal = BigDecimal(0)
    var monthMask:        Int        = 0

    def add(amt: BigDecimal, fiscalMonth: Int): Unit = {
      count += 1
      total += amt
      sumSq += amt * amt
      monthMask |= (1 << (fiscalMonth - 1))
    }
  }

  // View G: agency x class x fiscal year mix.
  private[ledger] final class ClassMixAcc {
    var count:       Long       = 0L
    var total:       BigDecimal = BigDecimal(0)
    var vendorCount: Long       = 0L
  }

  // Event-level record representation for buffering per vendor key group
  private[ledger] case class EventRecord(
    vaFy:        Int,
    fiscalMonth: Int,
    transDate:   String,
    commitId:    String,
    agency:      String,
    nigp3:       String,
    rawAmt:      String,
    amt:         BigDecimal
  )

  // Headers and row formatters for Views A, C and D, shared with the partitioned reduce (PartitionViews).
  private[ledger] val ViewAHeader: String =
    "fiscal_period,nigp_class_3digit,agency,po_line_count,total_committed_amount,revision_count"
  private[ledger] val ViewCHeader: String =
    "agency,fiscal_year,nigp_class_3digit,po_count,total_committed_amount,revision_count," +
    "vendor_count,min_order_amount,max_order_amount"
  private[ledger] val ViewDHeader: String =
    "agency,fiscal_year,fund_id,object_code,total_payment_amount,payment_count"

  private[ledger] def monthlyRow(fp: String, n3: String, ag: String, lines: Long, total: BigDecimal, revisions: Long): String =
    s"$fp,$n3,$ag,$lines,$total,$revisions"
  private[ledger] def commodityRow(ag: String, fy: String, n3: String, poCount: Long, total: BigDecimal, revisions: Long,
                                   vendors: Long, minAmt: BigDecimal, maxAmt: BigDecimal): String =
    s"$ag,$fy,$n3,$poCount,$total,$revisions,$vendors,$minAmt,$maxAmt"
  private[ledger] def paymentRow(ag: String, fy: String, fund: String, obj: String, total: BigDecimal, count: Long): String =
    s"$ag,$fy,$fund,$obj,$total,$count"

  private[ledger] val ViewBHeader: String =
    "vendor_id,vendor_surrogate_key,fiscal_year,first_order_year,present_next_year," +
    "total_amount,po_count,nigp_class_modal,agency_count,distinct_nigp_classes"

  private[ledger] val ViewEHeader: String =
    "vendor_id,vendor_surrogate_key,fiscal_year,event_count,total_amount,mean_line_amount," +
    "stddev_line_amount,largest_line_share,active_month_count,first_active_month,last_active_month," +
    "prior_year_event_count,prior_year_total," +
    (1 to 12).map(m => f"m$m%02d_count").mkString(",") + "," +
    (1 to 12).map(m => f"m$m%02d_amount").mkString(",")

  private[ledger] val ViewFHeader: String =
    "agency,fiscal_year,event_count,total_amount,mean_line_amount,stddev_line_amount," +
    "active_vendor_count,first_time_vendor_count,largest_vendor_share,active_month_count," +
    "prior_year_event_count,prior_year_total"

  private[ledger] val ViewGHeader: String =
    "agency,nigp_class_3digit,fiscal_year,event_count,total_amount,active_vendor_count"

  private[ledger] val ViewEventRecordsHeader: String =
    "vendor_id,vendor_surrogate_key,fiscal_year,fiscal_month,transaction_date,commitment_id,agency,nigp_class_3digit,amount"

  // One open input of the k-way merge
  private final class MergeInput(val file: File, val reader: BufferedReader) {
    var prevKey: SortEngine.ExtractedKey = null
    var lineNo:  Long   = 0L
  }

  private val FiscalYear4   = """(\d{4})""".r
  private val FiscalYearMon = """(\d{4})/(\d{2})""".r

  // ── Entry point called by LedgerApp dispatcher ─────────────────────────────
  def apply(params: Map[String, String]): Unit = {
    if (params.getOrElse("reportProfile", "legacy") == "expanded") {
      ReportingPass(params)
      return
    }
    val t0 = System.currentTimeMillis()

    println("*" * 100)
    println("                     Step 5v — CKB View Extraction (CKBViews)")
    println("Start Time: " + Calendar.getInstance.getTime)
    println("*" * 100)

    val inPath  = params.getOrElse("inPath",  "data/output/")
    val outPath = params.getOrElse("outPath", "data/output/")
    val yearStr = params.getOrElse("year",    "")
    val inPaths = params.getOrElse("inPaths", "").split(",").map(_.trim).filter(_.nonEmpty).toSeq

    // ── Resolve input file list ────────────────────────────────────────────
    val dirs: Seq[File] = if (inPaths.nonEmpty) inPaths.map(new File(_)) else Seq(new File(inPath))
    val candidates: Seq[File] = dirs.flatMap { d =>
      if (d.exists() && d.isDirectory) {
        // .csv only: a SortedJE*.csv.sha256 receipt beside a merged file is not a journal partition.
        val all = d.listFiles().filter(f => f.isFile && f.getName.startsWith("SortedJE") && f.getName.endsWith(".csv")).toSeq
        if (inPaths.isEmpty && yearStr.nonEmpty) {
          val shortYr = if (yearStr.length == 4) yearStr.substring(2, 4) else yearStr
          all.filter(_.getName.contains(s"FY$shortYr"))
        } else all
      } else {
        System.err.println(s"WARNING: Input directory not found: $d — no SortedJE files processed from it.")
        Seq.empty[File]
      }
    }
    val jeFiles: Seq[File] = SortedJEInputs.oneRead(candidates.sortBy(_.getName))

    println(s"  Input director${if (dirs.size == 1) "y " else "ies"}: ${dirs.mkString(", ")}")
    println(s"  Output directory: $outPath")
    println(s"  Year filter     : ${if (inPaths.isEmpty && yearStr.nonEmpty) yearStr else "(all)"}")
    println(s"  SortedJE files  : ${jeFiles.size}")
    jeFiles.foreach(f => println(s"    ${f.getPath}"))

    val spec = ExpandedInstrumentLedger.sortSpec(SortEngine.loadSpec(resolveSortSpec(params)), params)

    // ── Aggregation maps (A, C, D) ─────────────────────────────────────────
    val monthlyMap   = mutable.HashMap[(String, String, String), MonthlyVolumeAcc]()
    val commodityMap = mutable.HashMap[(String, String, String), AgencyCommodityAcc]()
    val paymentMap   = mutable.HashMap[(String, String, String, String), AgencyPaymentAcc]()

    // View D bounded aggregation buffer (GERS-003)
    val viewDBufferCapacity = params.getOrElse("viewDBufferCapacity", "150000").toInt
    val viewDSpillFiles     = mutable.ArrayBuffer[File]()
    var peakViewDKeys       = 0
    var partialAggRows      = 0L

    new File(outPath).mkdirs()
    val viewAFile = new File(outPath, "view_monthly_order_volume.csv")
    val viewBFile = new File(outPath, "view_vendor_year_survival.csv")
    val viewCFile = new File(outPath, "view_agency_year_commodity_mix.csv")
    val viewDFile = new File(outPath, "view_agency_year_payment_totals.csv")

    val viewEFile = new File(outPath, "view_vendor_year_events.csv")
    val viewEventRecordsFile = new File(outPath, "view_vendor_event_records.csv")
    val viewFFile = new File(outPath, "view_agency_year_events.csv")
    val viewGFile = new File(outPath, "view_agency_class_year_mix.csv")

    // Views F and G: bounded maps over their declared keys
    val agencyYearMap = mutable.HashMap[(String, Int), AgencyYearAcc]()
    val classMixMap   = mutable.HashMap[(String, String, Int), ClassMixAcc]()

    var totalRecordsRead = 0L
    var rowsSkippedShort = 0L
    var nVendor          = 0L

    // View E & event-record counters and control inputs (docs/AIM_VIEW_CONTRACT.md §7)
    var nEvents             = 0L          // rows written to View E
    var totalEventCount     = 0L          // sum of View E event_count
    var expectedEventRows   = 0L          // distinct (vendor, Virginia fiscal year) pairs, counted from View B's own map
    var eventsTotal         = BigDecimal(0)
    var excludedEvents      = 0L          // COMMITMENT debit rows whose column 22 maps to no Virginia fiscal year
    var excludedTotal       = BigDecimal(0)
    var monthFallbacks      = 0L          // events whose fiscal month could not be read from the date
    var survivalTotal       = BigDecimal(0)  // sum of total_amount written to View B
    var nEventRecords       = 0L          // rows written to view_vendor_event_records.csv
    var eventRecordsTotal   = BigDecimal(0)  // sum of amount in view_vendor_event_records.csv

    def flushViewDSpill(): Unit = {
      if (paymentMap.nonEmpty) {
        val spillFile = new File(outPath, s"viewD_spill_${viewDSpillFiles.size}.tmp")
        val pw = new PrintWriter(spillFile)
        try {
          for (((ag, fy, fund, obj), acc) <- paymentMap.toSeq.sortBy(_._1)) {
            pw.println(s"$ag,$fy,$fund,$obj,${acc.totalAmt},${acc.paymentCount}")
          }
        } finally pw.close()
        partialAggRows += paymentMap.size
        viewDSpillFiles += spillFile
        paymentMap.clear()
      }
    }

    val inputs = jeFiles.map { f =>
      val decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
      new MergeInput(f, new BufferedReader(new InputStreamReader(new FileInputStream(f), decoder), 1 << 20))
    }

    val writerB = new PrintWriter(viewBFile)
    val writerE = new PrintWriter(viewEFile)
    val writerEventRecs = new PrintWriter(viewEventRecordsFile)
    try {
      writerEventRecs.println(ViewEventRecordsHeader)
      writerE.println(ViewEHeader)
      writerB.println(ViewBHeader)

      // k-way merge queue ordered by ascending engine key
      val pq = new mutable.PriorityQueue[(SortEngine.ExtractedKey, Int)]()(
        Ordering.fromLessThan[(SortEngine.ExtractedKey, Int)] { case ((ka, _), (kb, _)) =>
          SortEngine.compareKeys(ka, kb, spec) > 0
        }
      )

      def advance(idx: Int): Unit = {
        val in = inputs(idx)
        var line = in.reader.readLine()
        if (line != null) in.lineNo += 1
        while (line != null && line.trim.isEmpty) {
          line = in.reader.readLine()
          if (line != null) in.lineNo += 1
        }
        if (line != null) {
          val key = SortEngine.extractKey(line.trim, spec)
          if (in.prevKey != null && SortEngine.compareKeys(key, in.prevKey, spec) < 0)
            throw new IllegalStateException(
              s"5v order guard: ${in.file.getPath} line ${in.lineNo} is out of engine-key order " +
              s"(key '${key.keyStr}' < previous '${in.prevKey.keyStr}'); CKB input must be sorted by SortedJE.sortspec")
          in.prevKey = key
          pq.enqueue((key, idx))
        }
      }

      inputs.indices.foreach(advance)

      // ── Vendor key-group state ───────────────────────────────────────────
      var curVendor: String = null
      val completed    = mutable.HashSet[String]()
      val groupYears   = mutable.HashMap[String, VendorYearAcc]()
      val groupNormFy  = mutable.HashMap[String, Int]()            // raw col-22 -> Virginia fiscal year
      val groupTouched = mutable.HashSet[(String, String, String)]()  // View C keys touched by this vendor
      val groupEvents       = mutable.HashMap[Int, EventYearAcc]()     // View E, by Virginia fiscal year
      val groupEventRecords = mutable.ArrayBuffer[EventRecord]()       // Event records, buffered in engine-key order
      val groupAgencyAmt    = mutable.HashMap[(String, Int), BigDecimal]()  // View F: this vendor's amount per (agency, FY)
      val groupMixTouched   = mutable.HashSet[(String, String, Int)]()      // View G keys touched by this vendor

      def closeGroup(): Unit = {
        val normFys = groupNormFy.values.toSeq
        expectedEventRows += normFys.filter(_ >= 0).toSet.size
        writeEventRows(curVendor, groupEvents)
        if (groupEvents.nonEmpty) {
          val vendorFirstFy = groupEvents.keys.min
          for (((ag, fy), vAmt) <- groupAgencyAmt) {
            val accF = agencyYearMap((ag, fy))
            accF.vendorCount += 1
            if (fy == vendorFirstFy) accF.firstTimeVendors += 1
            if (vAmt > accF.maxVendorAmt) accF.maxVendorAmt = vAmt
          }
          groupMixTouched.foreach(k => classMixMap(k).vendorCount += 1)
        }
        writeEventRecords(curVendor, groupEventRecords)
        for ((fy, acc) <- groupYears.toSeq.sortBy(_._1)) {
          val thisFy          = groupNormFy.getOrElse(fy, -1)
          val presentNextYear = if (normFys.exists(_ > thisFy)) 1 else 0
          writerB.println(survivalRow(curVendor, fy, acc, presentNextYear))
          nVendor += 1
          survivalTotal += acc.totalAmt
        }
        groupTouched.foreach(k => commodityMap(k).vendorCount += 1)
        completed += curVendor
        groupYears.clear(); groupNormFy.clear(); groupTouched.clear(); groupEvents.clear(); groupEventRecords.clear()
        groupAgencyAmt.clear(); groupMixTouched.clear()
      }

      // View E rows for one closed vendor group: fiscal years ascending.  Prior-year values are the
      // previous Virginia fiscal year's row; empty for the vendor's first year in the corpus; zero
      // when the vendor has an earlier year but no events in the immediately preceding one.
      def writeEventRows(vendor: String, years: mutable.HashMap[Int, EventYearAcc]): Unit = {
        if (years.isEmpty) return
        val ordered   = years.toSeq.sortBy(_._1)
        val firstYear = ordered.head._1
        val surrogate = vendorSurrogateKey(vendor)
        for ((fy, acc) <- ordered) {
          val (priorCount, priorTotal) = years.get(fy - 1) match {
            case Some(p)                  => (p.count.toString, p.total.toString)
            case None if fy > firstYear   => ("0", "0")
            case None                     => ("", "")
          }
          writerE.println(eventYearRow(vendor, surrogate, fy, acc, priorCount, priorTotal))
          nEvents += 1
          eventsTotal += acc.total
          totalEventCount += acc.count
        }
      }

      // Event-level records for one closed vendor group: written in engine-key order as delivered.
      def writeEventRecords(vendor: String, records: Seq[EventRecord]): Unit = {
        if (records.isEmpty) return
        val surrogate = vendorSurrogateKey(vendor)
        for (r <- records) {
          writerEventRecs.println(eventRecordRow(vendor, surrogate, r))
          nEventRecords += 1
          eventRecordsTotal += r.amt
        }
      }

      while (pq.nonEmpty) {
        val (key, idx) = pq.dequeue()
        advance(idx)

        val cols = key.originalRow.split(",", -1)
        if (cols.length >= 26) {
          totalRecordsRead += 1
          val vendorId   = cols(0)
          val commitId   = cols(2)
          val bizEvent   = cols(5)
          val agency     = cols(12)
          val fundId     = cols(13)
          val nigpCode   = cols(14)
          val fiscYear   = cols(22)
          val transDate  = cols(24)  // YYYY/MM/DD or MM/DD/YYYY
          val rawAmt     = cols(25)

          if (vendorId != curVendor) {
            if (curVendor != null) closeGroup()
            if (completed.contains(vendorId))
              throw new IllegalStateException(
                s"5v order guard: vendor '$vendorId' key group reappears after other vendors " +
                s"(split group in ${inputs(idx).file.getPath}); per-vendor views would be wrong")
            curVendor = vendorId
          }

          val amt = try BigDecimal(rawAmt) catch { case _: Exception => BigDecimal(0) }

          // Fiscal period = "YYYY/MM" derived from transDate (only debit rows counted)
          val fiscMonth = deriveFiscalMonth(transDate, fiscYear)

          val nigp3 = if (nigpCode.length >= 3) nigpCode.take(3) else nigpCode.padTo(3, '0')

          // Only accumulate debit rows (positive sign) to avoid double-counting.
          // Credits are structural offsets — they carry no additional information.
          val isDebit = amt >= BigDecimal(0)

          if (bizEvent == "COMMITMENT" && isDebit) {
            // ── View A: monthly order volume ─────────────────────────────
            val accA = monthlyMap.getOrElseUpdate((fiscMonth, nigp3, agency), MonthlyVolumeAcc())
            accA.poLineCount += 1
            accA.totalAmt    += amt
            if (commitId.contains("-V")) accA.revisionCount += 1

            // ── View B: vendor-year survival (current vendor group only) ──
            val accB = groupYears.getOrElseUpdate(fiscYear, VendorYearAcc(firstOrderYear = fiscYear))
            if (accB.firstOrderYear.isEmpty || fiscYear < accB.firstOrderYear)
              accB.firstOrderYear = fiscYear
            accB.totalAmt += amt
            accB.poCount  += 1
            accB.nigpClassFreq(nigp3) = accB.nigpClassFreq.getOrElse(nigp3, 0L) + 1L
            accB.agencySet += agency
            if (!groupNormFy.contains(fiscYear)) groupNormFy(fiscYear) = virginiaFiscalYear(fiscYear)

            // ── View E: vendor-year events, keyed on the Virginia fiscal year ──
            val vaFy = groupNormFy(fiscYear)
            if (vaFy < 0) {
              excludedEvents += 1
              excludedTotal  += amt
            } else {
              val (fiscalMonth, fellBack) = fiscalMonthIndex(transDate, fiscYear)
              if (fellBack) monthFallbacks += 1
              groupEvents.getOrElseUpdate(vaFy, new EventYearAcc).add(amt, fiscalMonth)
              groupEventRecords += EventRecord(vaFy, fiscalMonth, transDate, commitId, agency, nigp3, rawAmt, amt)

              // ── View F: agency-year events ──
              agencyYearMap.getOrElseUpdate((agency, vaFy), new AgencyYearAcc).add(amt, fiscalMonth)
              groupAgencyAmt((agency, vaFy)) = groupAgencyAmt.getOrElse((agency, vaFy), BigDecimal(0)) + amt

              // ── View G: agency-class-year mix ──
              val keyG = (agency, nigp3, vaFy)
              val accG = classMixMap.getOrElseUpdate(keyG, new ClassMixAcc)
              accG.count += 1
              accG.total += amt
              groupMixTouched += keyG
            }

            // ── View C: agency-year commodity mix ─────────────────────────
            val keyC = (agency, fiscYear, nigp3)
            val accC = commodityMap.getOrElseUpdate(keyC, AgencyCommodityAcc())
            accC.poCount  += 1
            accC.totalAmt += amt
            if (commitId.contains("-V")) accC.revisionCount += 1
            if (amt < accC.minAmt) accC.minAmt = amt
            if (amt > accC.maxAmt) accC.maxAmt = amt
            groupTouched += keyC
          }

          if (bizEvent != "COMMITMENT" && isDebit) {
            // ── View D: agency-year payment totals (GERS-003 bounded buffer) ──
            val keyD = (agency, fiscYear, fundId, nigpCode)
            val accD = paymentMap.getOrElseUpdate(keyD, AgencyPaymentAcc())
            accD.totalAmt     += amt
            accD.paymentCount += 1
            if (paymentMap.size > peakViewDKeys) peakViewDKeys = paymentMap.size
            if (paymentMap.size >= viewDBufferCapacity) {
              flushViewDSpill()
            }
          }
        } else rowsSkippedShort += 1
      }
      if (curVendor != null) closeGroup()
    } finally {
      writerB.close()
      writerE.close()
      writerEventRecs.close()
      inputs.foreach(i => try i.reader.close() catch { case _: Exception => })
    }

    // View E and event-record controls (AIM_VIEW_CONTRACT §7 controls 1, 3, 7, 8); the step stops on a failure.
    checkEventsViewControls(eventsTotal, excludedTotal, survivalTotal, nEvents, expectedEventRows,
      nEventRecords, totalEventCount, eventRecordsTotal)

    // Views F and G
    val nAgencyYear = writeAgencyYearView(viewFFile, agencyYearMap)
    val nClassMix   = writeClassMixView(viewGFile, classMixMap)
    checkAgencyViewControls(
      eventsTotal, totalEventCount,
      agencyYearMap.values.map(_.total).sum, agencyYearMap.values.map(_.count).sum, nAgencyYear, agencyYearMap.size.toLong,
      classMixMap.values.map(_.total).sum, classMixMap.values.map(_.count).sum, nClassMix, classMixMap.size.toLong)

    // ── Write the bounded views ────────────────────────────────────────────
    // View A
    val writerA = new PrintWriter(viewAFile)
    try {
      writerA.println(ViewAHeader)
      for (((fp, nigp3, ag), acc) <- monthlyMap.toSeq.sortBy(_._1))
        writerA.println(monthlyRow(fp, nigp3, ag, acc.poLineCount, acc.totalAmt, acc.revisionCount))
    } finally writerA.close()

    // View C
    val writerC = new PrintWriter(viewCFile)
    try {
      writerC.println(ViewCHeader)
      for (((ag, fy, n3), acc) <- commodityMap.toSeq.sortBy(_._1)) {
        // Guard min/max against the initial sentinel values (no rows accumulated)
        val minAmt = if (acc.poCount == 0L) BigDecimal(0) else acc.minAmt
        val maxAmt = if (acc.poCount == 0L) BigDecimal(0) else acc.maxAmt
        writerC.println(commodityRow(ag, fy, n3, acc.poCount, acc.totalAmt, acc.revisionCount, acc.vendorCount, minAmt, maxAmt))
      }
    } finally writerC.close()

    // View D — key (agency, fiscal_year, fund_id, object_code) with GERS-003 conditional reduce
    var finalReduceRows    = 0L
    var finalReduceSeconds = 0L
    var nPayment           = 0L

    val tReduceStart = System.currentTimeMillis()
    if (viewDSpillFiles.isEmpty) {
      // In-memory completion (no buffer overflow)
      val writerD = new PrintWriter(viewDFile)
      try {
        writerD.println(ViewDHeader)
        for (((ag, fy, fund, obj), acc) <- paymentMap.toSeq.sortBy(_._1)) {
          writerD.println(paymentRow(ag, fy, fund, obj, acc.totalAmt, acc.paymentCount))
          nPayment += 1
        }
      } finally writerD.close()
    } else {
      // Buffer overflow occurred: flush remaining memory and execute k-way reduce
      flushViewDSpill()
      finalReduceRows = partialAggRows

      case class SpillRow(agency: String, fy: String, fund: String, obj: String, amt: BigDecimal, count: Long) {
        val keyTuple: (String, String, String, String) = (agency, fy, fund, obj)
      }

      val spillReaders = viewDSpillFiles.map { f =>
        new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), 1 << 16)
      }

      def readSpillRow(reader: BufferedReader): SpillRow = {
        val line = reader.readLine()
        if (line == null || line.trim.isEmpty) null
        else {
          val parts = line.split(",", -1)
          SpillRow(parts(0), parts(1), parts(2), parts(3), BigDecimal(parts(4)), parts(5).toLong)
        }
      }

      val spillPq = new mutable.PriorityQueue[(SpillRow, Int)]()(
        Ordering.fromLessThan[(SpillRow, Int)] { case ((a, _), (b, _)) =>
          if (a.agency != b.agency) a.agency > b.agency
          else if (a.fy != b.fy) a.fy > b.fy
          else if (a.fund != b.fund) a.fund > b.fund
          else a.obj > b.obj
        }
      )

      for (idx <- spillReaders.indices) {
        val row = readSpillRow(spillReaders(idx))
        if (row != null) spillPq.enqueue((row, idx))
      }

      val writerD = new PrintWriter(viewDFile)
      try {
        writerD.println(ViewDHeader)

        var curKey: (String, String, String, String) = null
        var curAmt: BigDecimal = BigDecimal(0)
        var curCount: Long = 0L

        def emitCurGroup(): Unit = {
          if (curKey != null) {
            writerD.println(paymentRow(curKey._1, curKey._2, curKey._3, curKey._4, curAmt, curCount))
            nPayment += 1
          }
        }

        while (spillPq.nonEmpty) {
          val (row, idx) = spillPq.dequeue()
          val nextRow = readSpillRow(spillReaders(idx))
          if (nextRow != null) spillPq.enqueue((nextRow, idx))

          if (curKey == null || curKey != row.keyTuple) {
            emitCurGroup()
            curKey   = row.keyTuple
            curAmt   = row.amt
            curCount = row.count
          } else {
            curAmt   += row.amt
            curCount += row.count
          }
        }
        emitCurGroup()
      } finally {
        writerD.close()
        spillReaders.foreach(r => try r.close() catch { case _: Exception => })
        viewDSpillFiles.foreach(f => try f.delete() catch { case _: Exception => })
      }
      finalReduceSeconds = ((System.currentTimeMillis() - tReduceStart) / 1000).max(0)
    }

    val reductionRatio = if (totalRecordsRead > 0) finalReduceRows.toDouble / totalRecordsRead else 0.0

    // ── Emit structured metrics ────────────────────────────────────────────
    val elapsedS   = ((System.currentTimeMillis() - t0) / 1000).max(1)
    val peakRss    = Runtime.getRuntime.totalMemory()
    val nMonthly   = monthlyMap.size
    val nCommodity = commodityMap.size

    println("*" * 100)
    println(s"Files processed     : ${jeFiles.size}")
    println(s"Records read        : $totalRecordsRead")
    println(s"Rows skipped (short): $rowsSkippedShort")
    println(s"View A rows (monthly order volume)      : $nMonthly")
    println(s"View B rows (vendor-year survival)      : $nVendor")
    println(s"View E rows (vendor-year events)        : $nEvents")
    println(s"Event record rows (vendor event records): $nEventRecords")
    println(s"View F rows (agency-year events)        : $nAgencyYear")
    println(s"View G rows (agency-class-year mix)     : $nClassMix")
    println(s"View C rows (agency-year commodity mix) : $nCommodity")
    println(s"View D rows (agency-year payments)      : $nPayment")
    println(s"RESULT step=5v year=$yearStr rc=0 records_read=$totalRecordsRead rows_skipped_short=$rowsSkippedShort files_read=${jeFiles.size} view_monthly=$nMonthly view_vendor=$nVendor view_agency_commodity=$nCommodity view_agency_payment=$nPayment view_events=$nEvents events_excluded_unknown_fy=$excludedEvents events_month_fallback=$monthFallbacks events_total=$eventsTotal elapsed_s=$elapsedS aggregation_buffer_peak_keys=$peakViewDKeys buffer_overflow=${viewDSpillFiles.nonEmpty} partial_aggregate_rows=$finalReduceRows final_reduce_rows=$finalReduceRows final_reduce_seconds=$finalReduceSeconds reduction_ratio=${"%.4f".format(reductionRatio)} view_event_records=$nEventRecords view_agency_year_events=$nAgencyYear view_agency_class_year_mix=$nClassMix")
    println(s"RESOURCE step=5v year=$yearStr jvm_heap_bytes=$peakRss")
    println("Process End Time: " + Calendar.getInstance.getTime)
    println("*" * 100)
  }

  // ── Sort spec resolution (same defaults as step 2m) ────────────────────────
  private[ledger] def resolveSortSpec(params: Map[String, String]): String = {
    val specParam  = params.getOrElse("sortspec", "")
    val candidates = if (specParam.nonEmpty) Seq(specParam) else Seq.empty[String]
    val defaults   = Seq("../sort_specs/SortedJE.sortspec", "../../sort_specs/SortedJE.sortspec")
    (candidates ++ defaults).find(p => new File(p).exists()).getOrElse(defaults.head)
  }

  // ── View E & Event Record controls ──────────────────────────────────────────
  //
  //  Control 1: View E's total plus the total of events that carry no Virginia fiscal year equals the
  //             sum of View B's total_amount (both accumulate the same COMMITMENT debit rows).  The
  //             excluded part is reported in RESULT and is expected to be zero in a launch run.
  //  Control 3: View E's row count equals the number of distinct (vendor, Virginia fiscal year) pairs,
  //             counted from View B's own per-vendor map.
  //  Control 2 (months sum to the compact totals) holds by construction: both come from the same accumulator.
  //  Control 7: Sum of event-record amounts equals View E total (eventsTotal).
  //  Control 8: Event-record row count equals sum of View E event_count.
  private[ledger] def checkEventsViewControls(
    eventsTotal: BigDecimal, excludedTotal: BigDecimal, survivalTotal: BigDecimal,
    eventRows: Long, expectedRows: Long,
    eventRecordRows: Long = -1L, expectedEventRecordRows: Long = -1L,
    eventRecordsTotal: BigDecimal = null
  ): Unit = {
    if (eventsTotal + excludedTotal != survivalTotal)
      throw new IllegalStateException(
        s"5v View E control 1 failed: events total $eventsTotal + excluded $excludedTotal != View B total $survivalTotal")
    if (eventRows != expectedRows)
      throw new IllegalStateException(
        s"5v View E control 3 failed: $eventRows rows written, $expectedRows distinct (vendor, Virginia fiscal year) pairs")
    if (eventRecordsTotal != null && eventRecordsTotal != eventsTotal)
      throw new IllegalStateException(
        s"5v event records control 7 failed: event records total $eventRecordsTotal != View E total $eventsTotal")
    if (eventRecordRows >= 0 && eventRecordRows != expectedEventRecordRows)
      throw new IllegalStateException(
        s"5v event records control 8 failed: $eventRecordRows event record rows written != View E event count sum $expectedEventRecordRows")
  }

  // ── Views F and G: writers and controls ────────────────────────────────────

  // View F rows: agency, then fiscal year ascending.  Prior-year values are the previous Virginia fiscal
  // year's row; empty for the agency's first year in the input; "0" when an earlier year exists but the
  // immediately preceding one has no events.
  private[ledger] def writeAgencyYearView(file: File, map: mutable.HashMap[(String, Int), AgencyYearAcc]): Long = {
    val firstYear = map.keys.groupBy(_._1).map { case (ag, ks) => ag -> ks.map(_._2).min }
    var rows = 0L
    val pw = new PrintWriter(file)
    try {
      pw.println(ViewFHeader)
      for (((ag, fy), acc) <- map.toSeq.sortBy(k => (k._1._1, k._1._2))) {
        val (priorCount, priorTotal) = map.get((ag, fy - 1)) match {
          case Some(p)                           => (p.count.toString, p.total.toString)
          case None if fy > firstYear(ag)        => ("0", "0")
          case None                              => ("", "")
        }
        pw.println(agencyYearRow(ag, fy, acc, priorCount, priorTotal))
        rows += 1
      }
    } finally pw.close()
    rows
  }

  // Row formatters for Views B, E and the event records.  Shared by the single-pass step and the
  // per-partition extract (PartitionViews) so the two cannot diverge.
  private[ledger] def survivalRow(vendor: String, fy: String, acc: VendorYearAcc, presentNextYear: Int): String = {
    val modalClass = if (acc.nigpClassFreq.isEmpty) "" else acc.nigpClassFreq.maxBy(_._2)._1
    s"$vendor,${vendorSurrogateKey(vendor)},$fy,${acc.firstOrderYear},$presentNextYear," +
    s"${acc.totalAmt},${acc.poCount},$modalClass,${acc.agencySet.size},${acc.nigpClassFreq.size}"
  }

  private[ledger] def eventYearRow(vendor: String, surrogate: String, fy: Int, acc: EventYearAcc,
                                   priorCount: String, priorTotal: String): String = {
    val scale4   = (x: BigDecimal) => x.setScale(4, BigDecimal.RoundingMode.HALF_UP)
    val n        = BigDecimal(acc.count)
    val mean     = scale4(acc.total / n)
    val variance = ((n * acc.sumSq - acc.total * acc.total) / (n * n)).max(BigDecimal(0))
    val stddev   = scale4(BigDecimal(math.sqrt(variance.toDouble)))
    val share    = if (acc.total > BigDecimal(0)) scale4(acc.maxAmt / acc.total).toString else ""
    val active   = acc.monthCount.indices.filter(i => acc.monthCount(i) > 0)
    s"$vendor,$surrogate,$fy,${acc.count},${acc.total},$mean,$stddev,$share," +
    s"${active.size},${active.head + 1},${active.last + 1},$priorCount,$priorTotal," +
    acc.monthCount.mkString(",") + "," + acc.monthAmt.mkString(",")
  }

  private[ledger] def eventRecordRow(vendor: String, surrogate: String, r: EventRecord): String =
    s"$vendor,$surrogate,${r.vaFy},${r.fiscalMonth},${r.transDate},${r.commitId},${r.agency},${r.nigp3},${r.rawAmt}"

  // One View F row.  Shared by the single-pass writer and the partitioned reduce so the two cannot diverge.
  private[ledger] def agencyYearRow(ag: String, fy: Int, acc: AgencyYearAcc, priorCount: String, priorTotal: String): String = {
    val scale4   = (x: BigDecimal) => x.setScale(4, BigDecimal.RoundingMode.HALF_UP)
    val n        = BigDecimal(acc.count)
    val mean     = scale4(acc.total / n)
    val variance = ((n * acc.sumSq - acc.total * acc.total) / (n * n)).max(BigDecimal(0))
    val stddev   = scale4(BigDecimal(math.sqrt(variance.toDouble)))
    val share    = if (acc.total > BigDecimal(0)) scale4(acc.maxVendorAmt / acc.total).toString else ""
    s"$ag,$fy,${acc.count},${acc.total},$mean,$stddev,${acc.vendorCount},${acc.firstTimeVendors}," +
    s"$share,${Integer.bitCount(acc.monthMask)},$priorCount,$priorTotal"
  }

  private[ledger] def classMixRow(ag: String, n3: String, fy: Int, acc: ClassMixAcc): String =
    s"$ag,$n3,$fy,${acc.count},${acc.total},${acc.vendorCount}"

  private[ledger] def writeClassMixView(file: File, map: mutable.HashMap[(String, String, Int), ClassMixAcc]): Long = {
    var rows = 0L
    val pw = new PrintWriter(file)
    try {
      pw.println(ViewGHeader)
      for (((ag, n3, fy), acc) <- map.toSeq.sortBy(k => (k._1._1, k._1._2, k._1._3))) {
        pw.println(classMixRow(ag, n3, fy, acc))
        rows += 1
      }
    } finally pw.close()
    rows
  }

  //  Contract §7 controls for the agency views: (1) each view's total equals View E's total (E ties to View B
  //  in checkEventsViewControls); event counts tie to View E's; (4) rows written equal the keys the pass held.
  private[ledger] def checkAgencyViewControls(
    eventsTotal: BigDecimal, eventCount: Long,
    fTotal: BigDecimal, fCount: Long, fRowsWritten: Long, fKeys: Long,
    gTotal: BigDecimal, gCount: Long, gRowsWritten: Long, gKeys: Long
  ): Unit = {
    if (fTotal != eventsTotal)
      throw new IllegalStateException(s"5v View F control 1 failed: agency-year total $fTotal != View E total $eventsTotal")
    if (gTotal != eventsTotal)
      throw new IllegalStateException(s"5v View G control 1 failed: class-mix total $gTotal != View E total $eventsTotal")
    if (fCount != eventCount)
      throw new IllegalStateException(s"5v View F control failed: agency-year event count $fCount != View E event count $eventCount")
    if (gCount != eventCount)
      throw new IllegalStateException(s"5v View G control failed: class-mix event count $gCount != View E event count $eventCount")
    if (fRowsWritten != fKeys)
      throw new IllegalStateException(s"5v View F control 4 failed: $fRowsWritten rows written, $fKeys distinct (agency, fiscal year) keys")
    if (gRowsWritten != gKeys)
      throw new IllegalStateException(s"5v View G control 4 failed: $gRowsWritten rows written, $gKeys distinct (agency, class, fiscal year) keys")
  }

  // ── Fiscal month (July = 1 … June = 12) for View E's monthly profile ───────
  //
  //  The month comes from the transaction date through deriveFiscalMonth (the View A definition).  When the
  //  date is unreadable the month of a "YYYY/MM" column 22 is used, else January; either way `fellBack`
  //  is true so the count is visible in RESULT.
  private val YearMonthParts = """\d{4}/(\d{2})""".r

  private[ledger] def fiscalMonthIndex(transDate: String, fiscYear: String): (Int, Boolean) = {
    val probe     = deriveFiscalMonth(transDate, "?")
    val dateFails = probe == "?/01"
    val ym        = if (dateFails) fiscYear else probe
    val month = ym match {
      case YearMonthParts(mm) if mm.toInt >= 1 && mm.toInt <= 12 => Some(mm.toInt)
      case _                                                      => None
    }
    val m = month.getOrElse(1)
    (((m + 5) % 12) + 1, dateFails || month.isEmpty)
  }

  // ── Calendar month of a ledger period (day-one flow: views A, C, D, F, G, B take the month from the ledger period) ─
  //
  //  "00YY/MM" is fiscal year 20YY, month MM (calendar): MM 07-12 belong to calendar year 20YY-1.  Any other
  //  "YYYY/MM" period already carries its calendar year and is returned unchanged.  Used by View A's key, so the
  //  value has the same "YYYY/MM" shape as the transaction-date month it replaces.
  private[ledger] def ledgerCalendarMonth(period: String): String = period match {
    case FiscalYearMon(y, m) if y.startsWith("00") =>
      val fy = 2000 + y.toInt
      f"${if (m.toInt >= 7) fy - 1 else fy}%04d/$m"
    case other => other
  }

  // Fiscal month index (July = 1 ... June = 12) from the month part of a ledger period; None when there is none.
  private[ledger] def ledgerFiscalMonthIndex(period: String): Option[Int] = period match {
    case YearMonthParts(mm) if mm.toInt >= 1 && mm.toInt <= 12 => Some(((mm.toInt + 5) % 12) + 1)
    case _ => None
  }

  // ── Virginia fiscal year (July–June) for the present_next_year flag only ───
  //
  //  "YYYY"     → YYYY (already a fiscal year)
  //  "YYYY/MM"  → calendar month: MM 01–06 → YYYY; MM 07–12 → YYYY+1
  //  anything else → -1 (never later than another year)
  private[ledger] def virginiaFiscalYear(period: String): Int = period match {
    case FiscalYear4(y)       => y.toInt
    case FiscalYearMon(y, m)  => y.toInt + (if (m.toInt >= 7) 1 else 0)
    case _                    => -1
  }

  // ── Compute vendor surrogate key ───────────────────────────────────────────
  //
  //  Returns the first 8 hex characters of the SHA-256 digest of the vendor ID string.
  //  This produces a value that is:
  //    - deterministic (same vendor always gets the same key)
  //    - semantically neutral (carries no registration-era or business ordering)
  //    - suitable for mod-N train/validate/test splits without explicit shuffling
  //
  //  Used by Python fitting scripts as: vendorSurrogateKey mod 5 → partition index.
  //  Formula locked 2026-11-04: SHA256(VENDORID) first 8 hex chars ≡ mod 2^32.
  //  Do not change after any split assignment has been computed.
  private[ledger] def vendorSurrogateKey(vendorId: String): String = {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes  = digest.digest(vendorId.getBytes("UTF-8"))
    bytes.take(4).map(b => f"${b & 0xff}%02x").mkString
  }

  // ── Derive "YYYY/MM" fiscal period from a transaction date string ──────────
  //
  //  Handles two formats observed in the SortedJE stream:
  //    "YYYY/MM/DD" — standard SortedJE acctDate format (standardizeAndSort)
  //    "MM/DD/YYYY" — ORDEREDDATE format from PO source files
  //  Falls back to the record's fiscal year with "/01" when the date is unparseable.
  private[ledger] def deriveFiscalMonth(transDate: String, fiscYear: String): String = {
    val fallback = s"$fiscYear/01"
    if (transDate.isEmpty) return fallback
    val parts = transDate.split("/")
    if (parts.length != 3) return fallback
    if (parts(0).length == 4) {
      // YYYY/MM/DD
      s"${parts(0)}/${parts(1)}"
    } else if (parts(2).length == 4) {
      // MM/DD/YYYY
      s"${parts(2)}/${parts(0)}"
    } else {
      fallback
    }
  }
}
