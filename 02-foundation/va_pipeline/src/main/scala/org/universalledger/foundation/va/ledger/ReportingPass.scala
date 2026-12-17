package org.universalledger.foundation.va.ledger

import java.io.{File, PrintWriter}
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.time.LocalDate
import org.universalledger.foundation.va.corpus.{OpaqueIdRanges, StablePartyIdentity}
import scala.collection.mutable

/** Expanded 5v: read committed financial streams once; all outputs are analytical. */
object ReportingPass {
  import ReportingSupport._
  case class Financial(vendor: String, dimensions: Vector[String], amount: BigDecimal,
    flag: String, event: String, contract: String, source: Input, ordinal: Long, raw: Vector[String]) {
    lazy val fy: Int = fiscalYear(dimensions(13))
  }
  case class Bucket(var movement: BigDecimal = 0, var balance: BigDecimal = 0,
    var opening: BigDecimal = 0, var movements: Long = 0, var balances: Long = 0, var openings: Long = 0)
  private case class LedgerMeasures(direct: BigDecimal, offset: BigDecimal, negativeDirect: Long,
                                    directCount: Long, offsetCount: Long, directAbs: BigDecimal)
  private def ledgerMeasures(row: Vector[String]): LedgerMeasures = {
    val direct = BigDecimal(row(25))
    val offset = BigDecimal(row(37))
    require(BigDecimal(row(18)) == 0 && direct + offset == BigDecimal(row(19)) &&
      BigDecimal(row(19)) == BigDecimal(row(20)), "Inconsistent expanded period movement")
    LedgerMeasures(direct, offset, row(23).toLong, row(21).toLong, row(33).toLong,
      BigDecimal(row(26)) - BigDecimal(row(27)))
  }
  class Features {
    var stateKeys = 0
    private def distinct(s: mutable.Set[String], v: String): Unit = if (s.add(v)) stateKeys += 1
    var debit = BigDecimal(0); var credit = BigDecimal(0); var rows = 0L
    var poAmount = BigDecimal(0); var poCount = 0L; var reversals = 0L
    var directPoAmount = BigDecimal(0); var directPoCount = 0L
    val accounts = mutable.HashSet[String](); val periods = mutable.HashSet[String]()
    val poAgencies = mutable.HashMap[String, mutable.Set[String]]()
    val poClasses = mutable.HashMap[String, mutable.Set[String]]()
    val agencies = mutable.HashSet[String](); val classes = mutable.HashSet[String]()
    class Activity {
      var rows = 0L; var direct = BigDecimal(0); var offset = BigDecimal(0); var negative = 0L
      val periods = mutable.HashSet[String]()
    }
    val events = mutable.HashMap[String, Activity]()
    private[ReportingPass] def addExpandedBalance(r: Financial, measures: LedgerMeasures): Unit = {
      rows += 1
      debit += measures.direct
      credit += measures.offset
      distinct(accounts, r.dimensions(7))
      distinct(periods, r.dimensions(13))
      val activity = events.getOrElseUpdate(r.event, { stateKeys += 1; new Activity })
      activity.rows += measures.directCount + measures.offsetCount
      activity.direct += measures.direct
      activity.offset += measures.offset
      activity.negative += measures.negativeDirect
      distinct(activity.periods, r.dimensions(13))
    }
    /** Movement-side features from one ledger row (day-one flow, no SJE input). Exact for every measure the old
      * per-line `add` produced: counts come from N, NPos and NZero, amounts from Sum and SumPos. */
    private[ReportingPass] def addLedgerMovement(r: Financial, s: ExpandedInstrumentLedger.Sides): Unit = {
      val lines = s.direct.n + s.offset.n
      rows += lines
      debit += s.direct.sum; credit += s.offset.sum
      distinct(accounts, r.dimensions(7)); distinct(periods, r.dimensions(13))
      val activity = events.getOrElseUpdate(r.event, { stateKeys += 1; new Activity })
      activity.rows += lines; distinct(activity.periods, r.dimensions(13))
      activity.direct += s.direct.sum; activity.offset += s.offset.sum; activity.negative += s.direct.nNeg
      reversals += s.direct.nNeg
      if (r.event == "COMMITMENT") {
        directPoAmount += s.direct.sum; directPoCount += s.direct.n
        val selected = s.direct.nonNeg + s.offset.nonNeg
        if (selected > 0) {
          poCount += selected; poAmount += s.direct.sumPos + s.offset.sumPos
          val agency = r.dimensions(3); val cls = r.dimensions(5).take(3).padTo(3, '0'); val p = r.dimensions(13)
          distinct(poAgencies.getOrElseUpdate(p, { stateKeys += 1; mutable.HashSet[String]() }), agency)
          distinct(poClasses.getOrElseUpdate(p, { stateKeys += 1; mutable.HashSet[String]() }), cls)
          distinct(agencies, agency); distinct(classes, cls)
        }
      }
    }
    def add(r: Financial): Unit = {
      rows += 1; if (r.flag == "D") debit += r.amount else credit += r.amount
      distinct(accounts, r.dimensions(7)); distinct(periods, r.dimensions(13))
      val activity = events.getOrElseUpdate(r.event, { stateKeys += 1; new Activity })
      activity.rows += 1; distinct(activity.periods, r.dimensions(13))
      if (r.flag == "D") { activity.direct += r.amount; if (r.amount < 0) activity.negative += 1 }
      else activity.offset += r.amount
      if (r.flag == "D" && r.amount < 0) reversals += 1
      if (r.event == "COMMITMENT" && r.flag == "D") { directPoAmount += r.amount; directPoCount += 1 }
      // Exact old view selection: nonnegative sign, including zero offsets. Keep it named.
      if (r.event == "COMMITMENT" && r.amount >= 0) {
        poCount += 1; poAmount += r.amount
        val agency = r.dimensions(3); val cls = r.dimensions(5).take(3).padTo(3, '0'); val p = r.dimensions(13)
        distinct(poAgencies.getOrElseUpdate(p, { stateKeys += 1; mutable.HashSet[String]() }), agency)
        distinct(poClasses.getOrElseUpdate(p, { stateKeys += 1; mutable.HashSet[String]() }), cls)
        distinct(agencies, agency); distinct(classes, cls)
      }
    }
    def movementValues: Seq[Any] = Seq(poCount, poAgencies.values.map(_.size).foldLeft(0)(math.max),
      poClasses.values.map(_.size).foldLeft(0)(math.max), poAmount, agencies.size, classes.size, directPoCount, directPoAmount)
    def balanceValues: Seq[Any] = Seq(debit, credit, rows, accounts.size, periods.size)
  }
  case class Dimension(kind: String, values: Map[String, String], source: String, ordinal: Long)

  private def presortedViewsAllowed(params: Map[String, String]): Boolean =
    params.get("viewPartialKeys").exists(v => scala.util.Try(v.toInt).toOption.exists(_ > 0))

  def apply(params: Map[String, String]): Unit = {
    val start = System.nanoTime()
    val out = new File(params("outPath")); out.mkdirs()
    require(!new File(out, "input_manifest.csv").exists(), "Output already contains a reporting attempt")
    val basis = params.getOrElse("balanceBasis", "period_movements")
    require(!params.contains("maxVendorRows"), "maxVendorRows is obsolete; use maxFeatureKeys and aggregateKeys")
    require(Set("period_movements", "opening_plus_movements")(basis))
    val maxFeatureKeys = params.getOrElse("maxFeatureKeys", "250000").toInt
    val aggregateKeys = params.getOrElse("aggregateKeys", "50000").toInt
    val mergeFanIn = params.getOrElse("mergeFanIn", "16").toInt
    val maxInputs = params.getOrElse("maxInputs", "128").toInt
    val inputOrder = params.getOrElse("inputOrder","indexed")
    require(Set("indexed","presorted","expanded-il")(inputOrder),"Unknown reporting input order")
    val presorted = inputOrder == "presorted"
    val expandedLedger = inputOrder == "expanded-il"
    val ledgerPeriodTotals = if (expandedLedger) Some(new ExpandedLedgerControlView.PeriodTotals) else None
    val granularity = params.getOrElse("periodGranularity", "monthly")
    require(granularity == "monthly" || (expandedLedger && granularity == "annual"),
      "Annual reporting requires expanded-il input order")
    val partition = params.get("ipidPartition").map { value =>
      val count = params("ipidPartitionCount").toInt
      val index = value.toInt
      require(expandedLedger && index >= 0 && index < count, "Invalid reporting IPID partition")
      new OpaqueIdRanges(count) -> index
    }
    require(!expandedLedger || basis == "period_movements", "Expanded IL reporting requires period movements")
    val balanceHeader = if (expandedLedger) ExpandedInstrumentLedger.Header else ledgerHeader
    // ledgerOnly (corpus day-one flow): the extract reads LDGR and reference files and no SJE input. SJE files that sit in the
    // same month directories (hard links) are not opened and not listed in input_manifest.csv.
    val ledgerOnly = params.get("ledgerOnly").contains("true")
    require(!ledgerOnly || (expandedLedger && !params.contains("movementSourceView") && !params.contains("syntheticHistories") &&
      params.getOrElse("packetVendors", "").isEmpty), "ledgerOnly requires expanded-il input and no SJE-derived outputs")
    val reportFlow = params.getOrElse("reportFlow", "legacy")
    require(Set("legacy", "ckb")(reportFlow), "Unknown reporting flow")
    require(reportFlow != "ckb" || presorted, "CKB reporting requires full-key presorted input")
    var syntheticReady = false
    require(maxFeatureKeys > 0 && maxInputs > 0)
    val dirs = params.getOrElse("inPaths", "").split(",").filter(_.nonEmpty).map(p => new File(p).getCanonicalFile).toVector
    require(dirs.nonEmpty && dirs.forall(_.isDirectory), "Committed input directories required")
    val files = dirs.flatMap(d => Option(d.listFiles()).getOrElse(Array.empty[File]).filter(_.isFile))
    val sjes = if (ledgerOnly) Seq.empty[File]
      else SortedJEInputs.oneRead(files.filter(f => f.getName.startsWith("SortedJE") && f.getName.endsWith(".csv")))
    val balances = files.filter(_.getName.matches("LDGR[0-9]{4}\\.csv"))
    require(balances.nonEmpty && (ledgerOnly || sjes.nonEmpty), "Both SJE and posted-balance streams required")
    val opening = params.getOrElse("openingFiles", "").split(",").filter(_.nonEmpty).map(new File(_)).toVector
    require((basis == "opening_plus_movements") == opening.nonEmpty, "Opening basis requires explicit openingFiles, and vice versa")
    val dimensions = Seq("vendorMaster" -> "vendor", "contractDimensions" -> "contract",
      "remitterDimensions" -> "remitter", "syntheticAssignments" -> "synthetic_assignment").flatMap {
      case (arg, kind) => params.get(arg).filter(_.nonEmpty).map(p => new File(p) -> kind)
    }
    val selected = (sjes.map(_ -> "movement") ++ balances.map(_ -> "balance") ++ opening.map(_ -> "opening") ++ dimensions)
      .map { case (f, k) => f.getCanonicalFile -> k }.sortBy { case (f, k) => (k, f.getPath) }
    require(selected.size <= maxInputs, s"Input handle bound exceeded: ${selected.size} > $maxInputs")
    require(selected.map(_._1).distinct.size == selected.size, "Duplicate physical input path")
    require(selected.forall(_._1.isFile), "Missing declared input")
    val writers = mutable.ArrayBuffer[PrintWriter]()
    // Views A to G and the event records, computed from the movement rows this pass already reads (no added pass).
    val vendorViews = params.get("vendorViews").contains("true")
    require(!vendorViews || (expandedLedger && presortedViewsAllowed(params)),
      "vendorViews requires expanded-il input order and a viewPartialKeys bound")
    val partitionViews = if (vendorViews && !ledgerOnly) Some(new PartitionViews(out, params("viewPartialKeys").toInt)) else None
    val ledgerViews = if (vendorViews && ledgerOnly) Some(new LedgerViews(out, params("viewPartialKeys").toInt)) else None
    try {
    def output(name: String, header: Seq[String]): PrintWriter = { val p = writer(out, name, header); writers += p; p }
    val manifest = output("input_manifest.csv", Seq("kind", "path", "rows", "bytes", "sha256"))
    val ledgerChecksums = if (expandedLedger) Some(output("ledger_checksum_controls.csv",
      Seq("path", "rows", "expected_sha256", "observed_sha256", "read_hash_nanos", "status"))) else None
    val common = Seq("vendor_id") ++ dimensionNames
    val movementOut = output("movement_history.csv", common ++ Seq("amount", "rows"))
    val movementSources = if (params.get("movementSourceView").contains("true"))
      Some(output("movement_source_detail.csv", Seq("ipid", "contract_id", "commitment_id",
        "journal_id", "journal_line", "event", "source_system", "agency", "fund", "project",
        "account", "posting_period", "transaction_date", "source_currency", "signed_amount",
        "direction", "rule_set", "rule", "source_locator", "rule_version_ref")))
    else None
    val balanceOut = output("balance_history.csv", common ++ Seq("amount", "rows", "opening_amount"))
    val recon = output("reconciliation.csv", common ++ Seq("basis", "movement", "opening", "balance", "delta", "status", "movement_rows", "balance_rows"))
    val coverage = output("coverage.csv", Seq("vendor_id", "fiscal_year", "dimension", "key", "status"))
    val attrs = output("dimension_attributes.csv", Seq("vendor_id", "dimension", "attribute", "value", "source", "record"))
    val refOut = output("reference_attributes.csv", Seq("table", "key", "attribute", "value", "source", "record"))
    val packets = output("analysis_packets.csv", Seq("vendor_id", "kind", "source", "record", "canonical_record_csv"))
    val relationOut = output("relationships.csv", Seq("vendor_id", "fiscal_year", "event", "currency", "agency", "fund", "commodity", "contract_id", "amount", "rows", "absolute_amount", "absolute_share_within_event_currency", "contract_status", "agency_description", "fund_description", "commodity_description"))
    val aggregateNodes = output("aggregate_nodes.csv", Seq("vendor_id") ++ AggregateEvidenceGraph.nodeHeader)
    val aggregateLinks = output("aggregate_links.csv", Seq("vendor_id") ++ AggregateEvidenceGraph.linkHeader)
    val activity = output("vendor_activity.csv", Seq("vendor_id", "fiscal_year", "side", "event", "rows", "direct_amount", "offset_amount", "negative_direct_rows", "observed_periods", "largest_inactive_month_gap", "period_grain"))
    val movementNames = Seq("po_count", "max_monthly_agencies", "max_monthly_classes", "committed_amount", "annual_distinct_agencies", "annual_distinct_classes", "signed_direct_po_count", "signed_direct_po_amount")
    val balanceNames = Seq("debit_amount", "offset_amount", "ledger_rows", "distinct_accounts", "distinct_periods")
    val featureKey = Seq("vendor_id", "fiscal_year", "cutoff", "feature_version", "attributed", "currency")
    val moveFeatures = output("aim_movements.csv", featureKey ++ movementNames)
    val balFeatures = output("aim_balances.csv", featureKey ++ balanceNames)
    val combined = output("aim_combined.csv", featureKey ++ movementNames ++ balanceNames ++ Seq("has_movements", "has_balances", "eligible_matched_vendor", "vendor_name", "name_status"))
    // MILM hierarchical views — pre-aggregated at vendor-close time for fast session load.
    // See tracks/D-experiment/aim/MILM_REPORTING_VIEWS_GATE.md
    val aimSummary   = output("aim_summary.csv",    Seq("fiscal_year", "event", "nigp_class", "total_amount", "vendor_count", "agency_count", "row_count"))
    val aimByAgency  = output("aim_by_agency.csv",  Seq("fiscal_year", "event", "nigp_class", "agency_code", "agency_name", "total_amount", "vendor_count", "row_count"))
    val aimByVendor  = output("aim_by_vendor.csv",  Seq("vendor_id", "fiscal_year", "event", "nigp_class", "total_amount", "agency_count", "row_count"))
    val aimTuples    = output("aim_tuples.csv",      Seq("vendor_id", "fiscal_year", "event", "nigp_class", "nigp_code", "agency_name", "total_amount", "row_count"))
    val aimResiduals = output("aim_residuals.csv",   Seq("vendor_id", "fiscal_year", "committed_amount", "posted_amount", "residual"))
    // Cross-vendor summary accumulators for aim_summary.csv and aim_by_agency.csv.
    // Flushed once at the end after all vendors are processed.
    // Memory discipline: no vendor-ID sets; vendor_count is a simple increment per vendor close.
    // Agency codes (k(3), short 3–6 char strings, ~324 distinct values) are tracked in a compact
    // HashSet per cell — bounded by (14 years × 2 events × ~100 nigpClass × 324 agencies) = ~900K
    // entries max, well within heap budget.  Agent names are NOT stored in these sets.
    case class SummaryCell(var amount: BigDecimal = 0, var vendorCount: Long = 0, agencyCodes: mutable.HashSet[String] = mutable.HashSet(), var rows: Long = 0)
    case class AgencyCell(var amount: BigDecimal = 0, var vendorCount: Long = 0, var rows: Long = 0)
    val summaryAcc  = mutable.HashMap[(String, String, String), SummaryCell]()   // (fy, event, nigpClass)
    val byAgencyAcc = mutable.HashMap[(String, String, String, String), AgencyCell]() // (fy, event, nigpClass, agencyCode)
    var aimSummaryRows = 0L; var aimByAgencyRows = 0L; var aimByVendorRows = 0L
    var aimTuplesRows = 0L; var aimResidualsRows = 0L
    // Per-vendor aim_by_vendor accumulator — cleared at each closeVendor(); bounded by (years × events × nigpClass).
    case class VendorCell(var amount: BigDecimal = 0, agencyCodes: mutable.HashSet[String] = mutable.HashSet(), var rows: Long = 0)
    val byVendorAcc = mutable.HashMap[(String, String, String), VendorCell]() // (fy, event, nigpClass)
    val synthetic = params.get("syntheticHistories").map(_ => new SyntheticReporting(params, out, manifest))
    val refs = mutable.HashMap[(String, String), Vector[String]]()
    val refHeaders = mutable.HashMap[String, Vector[String]]()
    val refFiles = params.get("refPath").toVector.flatMap { p =>
      val d = new File(p); require(d.isDirectory, "Missing reference directory")
      d.listFiles().filter(f => f.isFile && f.getName.startsWith("aRef") && f.getName.endsWith(".txt")).sortBy(_.getName)
    }
    val maxRefBytes = params.getOrElse("maxReferenceBytes", "16777216").toLong
    require(refFiles.map(_.length()).sum <= maxRefBytes, "Reference byte allowance exceeded")
    // Explicit known VA lookup contracts; all other reference attributes remain available by first-column key.
    val refSpec = Map("aRefAgencyCSV.txt" -> (1, 2), "aRefFundCSV.txt" -> (0, 2),
      "aRefObjectCSV.txt" -> (0, 4), "aRefProgramCSV.txt" -> (0, 7), "aRefSourceCSV.txt" -> (0, 5),
      "aRefNigpCSV.txt" -> (0, 3))
    // Dated reference tables (nigp_code,effective_start_fy,effective_end_fy,description) repeat a key once per
    // description run. The join keys on the code alone and takes the run with the latest effective_end_fy;
    // dates stay in reference_attributes.csv so a date-effective join can be added later.
    val datedLatestWins = Set("aRefNigpCSV.txt")
    def effectiveEnd(v: Vector[String]): Int = v.lift(2).flatMap(s => scala.util.Try(s.trim.toInt).toOption).getOrElse(-1)
    def lookup(table: String, key: String): (String, String) = refs.get((table, key)) match {
      case Some(r) if r.isEmpty => ("", "ambiguous_reference")
      case Some(r) => (r.lift(refSpec.getOrElse(table, (0, 1))._2).getOrElse(""), "matched_current_reference")
      case None => ("", if (refHeaders.contains(table)) "missing" else "table_unavailable")
    }
    val inputs = mutable.ArrayBuffer[Input]()
    var readRows = 0L; var vendorRows = 0L; var peakVendorRows = 0L; var peakVendorKeys = 0
    var failed = 0L; var vendorCount = 0L
    var agencyUnattributed = false
    var peakFeatureKeys = 0; var vendorCrossBytes = 0L; var vendorCrossPasses = 0L
    var orderPreparationNanos = 0L
    val spills = new Spills(out, params.getOrElse("spillRows", "50000").toInt)
    val selectedPackets = params.getOrElse("packetVendors", "").split(",").filter(_.nonEmpty).toSet
    var current = ""
    def reportSums(name: String) = new ReportingSums(new File(out, name), aggregateKeys, mergeFanIn,
      reportFlow == "ckb", if (reportFlow == "ckb") params.getOrElse("aggregateBytes", "33554432").toLong else Long.MaxValue)
    val buckets = reportSums("bucket_partials")
    val mf = mutable.HashMap[Int, Features](); val bf = mutable.HashMap[Int, Features]()
    val dims = mutable.ArrayBuffer[Dimension]()
    val contracts = mutable.HashMap.empty[String, mutable.ArrayBuffer[Dimension]]
    var contractRows = 0
    val relationships = reportSums("relationship_partials")
    val eventAbs = mutable.HashMap[(String, String, String), BigDecimal]()
    val currencies = mutable.HashMap[Int, String]()
    def active(d: Dimension, cutoff: LocalDate): Boolean = {
      val from = d.values.getOrElse(if (d.kind == "vendor") "instEffectDate" else "effective_from", "")
      val to = d.values.getOrElse(if (d.kind == "vendor") "instEffectEndDate" else "effective_to", "")
      (from.isEmpty || !date(from).isAfter(cutoff)) &&
        (to.isEmpty || to == "9999-99-99" || !date(to).isBefore(cutoff))
    }
    def dimension(kind: String, fy: Int, contract: String = ""): (String, String) = {
      val cutoff = LocalDate.of(fy, 6, 30)
      val versions = if (kind == "contract") contracts.get(contract).iterator.flatMap(_.iterator)
        else dims.iterator.filter(_.kind == kind)
      val candidates = versions.filter(active(_, cutoff)).take(2).toVector
      if (candidates.isEmpty) ("", "missing")
      else if (candidates.size > 1) ("", "ambiguous")
      else {
        val d = candidates.head
        val dated = d.values.getOrElse(if (kind == "vendor") "instEffectDate" else "effective_from", "").nonEmpty
        (d.values.getOrElse(if (kind == "vendor") "instHolderName" else "contract_id", ""), if (dated) "matched_asof" else "undated")
      }
    }
    def masterAttribute(fy: Int, field: String): (String, String) = {
      val candidates = dims.filter(d => d.kind == "vendor" && active(d, LocalDate.of(fy, 6, 30)))
      if (candidates.isEmpty) ("", "missing_vendor")
      else if (candidates.size > 1) ("", "ambiguous_vendor")
      else candidates.head.values.get(field).filter(_.nonEmpty).map(v => (v, "matched_fy_cutoff")).getOrElse(("", "missing_attribute"))
    }
    // nigp_class: leading two digits when commodity is a numeric code, else the full value.
    def nigpClass(commodity: String): String =
      if (commodity.length >= 2 && commodity.forall(_.isDigit)) commodity.take(2) else commodity

    def closeVendor(): Unit = if (current.nonEmpty) {
      vendorCount += 1
      peakVendorKeys = peakVendorKeys.max(buckets.peak + relationships.peak + mf.size + bf.size + dims.size + contractRows)
      val cross = reportSums("vendor_cross_partials")
      buckets.foreach { (k, v) =>
        val b = Bucket(v(0), v(1), v(2), v(3).toLongExact, v(4).toLongExact, v(5).toLongExact)
        if (b.movements > 0) movementOut.println(csv(Seq(current) ++ k ++ Seq(b.movement, b.movements)))
        if (b.balances > 0 || b.openings > 0) balanceOut.println(csv(Seq(current) ++ k ++ Seq(b.balance, b.balances, b.opening)))
        // ledgerOnly: no SJE movement is read, so there is nothing to reconcile here; the SJE-to-IL tie is in posting.
        if (!ledgerOnly) {
          val delta = b.balance - b.opening - b.movement
          val ok = delta == 0 && b.balances > 0 && (b.movements > 0 || b.openings > 0)
          if (!ok) failed += 1
          recon.println(csv(Seq(current) ++ k ++ Seq(basis, b.movement, b.opening, b.balance, delta, if (ok) "PASS" else "FAIL", b.movements, b.balances)))
        }
        Seq(("movement", b.movement, b.movements), ("balance", b.balance, b.balances)).foreach { case (side, amt, n) =>
          if (n > 0) cross.add(Seq(side, fiscalYear(k(13)).toString, k(3), k(4), k(7), k(9)), amt, BigDecimal(n))
        }
      }
      cross.foreach { (k, v) => spills.add(key(k), v(0), v(1).toLongExact, 1) }
      vendorCrossBytes += cross.bytes; vendorCrossPasses += cross.passes; cross.close()
      (mf.keySet ++ bf.keySet).toVector.sorted.foreach { fy =>
        val m = mf.getOrElse(fy, new Features); val b = bf.getOrElse(fy, new Features)
        val knownParty = attributed(current) && !agencyUnattributed
        val featurePrefix = Seq(current, fy, s"$fy-06-30", "legacy_sign_v1_plus_annual_distinct", knownParty, currencies(fy))
        if (mf.contains(fy)) moveFeatures.println(csv(featurePrefix ++ m.movementValues))
        val balancePrefix = if (expandedLedger) featurePrefix.updated(3, "expanded_il_direction_sums_v1") else featurePrefix
        if (bf.contains(fy)) balFeatures.println(csv(balancePrefix ++ b.balanceValues))
        val (name, nameStatus) = dimension("vendor", fy)
        combined.println(csv(balancePrefix ++ m.movementValues ++ b.balanceValues ++ Seq(mf.contains(fy), bf.contains(fy), knownParty && m.poCount > 0 && bf.contains(fy), name, nameStatus)))
        row(coverage, current, fy, "vendor", current, if (knownParty) nameStatus else "unattributed")
        Seq("movement" -> m, "balance" -> b).foreach { case (side, f) =>
          f.events.toVector.sortBy(_._1).foreach { case (event, a) =>
            val annual = a.periods.exists(!_.contains("/"))
            val months = a.periods.filter(_.contains("/")).map { p => (p.takeRight(2).toInt + 5) % 12 }.toVector.sorted
            val gap = if (annual || months.size < 2) "" else months.sliding(2).map(x => x(1) - x(0) - 1).max.toString
            row(activity, current, fy, side, event, a.rows, a.direct, a.offset, a.negative, a.periods.size, gap, if (annual) "annual_or_mixed" else "monthly")
          }
        }
      }
      // Aggregate-evidence DAG view: same streamed signed relationship cells.
      // Roll-ups use the existing bounded/spilling sums; leaves emit inline.
      val rollups = reportSums("aggregate_rollup_partials")
      def aggregateGuard(value: String): String = if (value.isEmpty) "(empty)" else value
      def aggregateId(scope: Vector[(String, String)]): String =
        scope.map { case (d, value) => s"$d=$value" }.mkString("|")
      def aggregateNode(scope: Vector[(String, String)], fy: String, currency: String,
                        amount: BigDecimal, n: Long): Unit = {
        val id = aggregateId(scope); val rendered = AggregateEvidenceGraph.scopeCsv(scope)
        row(aggregateNodes, current, id, "reporting_pass_relationships", "relationships_signed_rollup",
          rendered, "amount", currency, s"FY$fy", "observed", amount)
        row(aggregateNodes, current, id, "reporting_pass_relationships", "relationships_signed_rollup",
          rendered, "rows", "count", s"FY$fy", "observed", n)
      }
      relationships.foreach { (k, v) =>
        val s = Sum(v(0), v(1).toLongExact); val absolute = v(2)
        val denom = eventAbs((k(0), k(1), k(2)))
        val status = if (k(6).isEmpty || k(6) == "0") "unattributed" else dimension("contract", k(0).toInt, k(6))._2
        val agencyDesc = lookup("aRefAgencyCSV.txt", k(3))._1
        relationOut.println(csv(Seq(current) ++ k ++ Seq(s.amount, s.rows, absolute, if (denom == 0) BigDecimal(0) else absolute / denom, status, agencyDesc, lookup("aRefFundCSV.txt", k(4))._1, lookup("aRefNigpCSV.txt", k(5))._1)))
        // ── MILM hierarchical views ──────────────────────────────────────────
        // Only debit-side rows contribute (consistent with aim_movements.csv which uses poAmount).
        // k(1)=event, k(5)=commodity (NIGP code), agencyDesc already resolved above.
        if (s.amount >= 0) {
          val nc = nigpClass(k(5))
          val fyStr = k(0); val evStr = k(1)
          val agencyCode = k(3)
          // aim_summary accumulator — vendor_count incremented once per vendor×cell below at flush
          val sc = summaryAcc.getOrElseUpdate((fyStr, evStr, nc), SummaryCell())
          sc.amount += s.amount; sc.agencyCodes += agencyCode; sc.rows += s.rows
          // aim_by_agency accumulator — keyed by agency code (not description; resolve at flush)
          val ac = byAgencyAcc.getOrElseUpdate((fyStr, evStr, nc, agencyCode), AgencyCell())
          ac.amount += s.amount; ac.rows += s.rows
          // aim_by_vendor accumulator (flushed after relationships.foreach)
          val vc = byVendorAcc.getOrElseUpdate((fyStr, evStr, nc), VendorCell())
          vc.amount += s.amount; vc.agencyCodes += agencyCode; vc.rows += s.rows
          // aim_tuples (finest grain: vendor × fy × event × nigpCode × agencyName)
          aimTuplesRows += 1
          aimTuples.println(csv(Seq(current, fyStr, evStr, nc, k(5), agencyDesc, s.amount, s.rows)))
        }
        val rootScope = Vector("currency" -> aggregateGuard(k(2)), "fiscal_year" -> k(0), "vendor" -> current)
        val eventScope = (rootScope :+ ("event" -> aggregateGuard(k(1)))).sortBy(_._1)
        val agencyScope = (rootScope :+ ("agency" -> aggregateGuard(k(3)))).sortBy(_._1)
        val leafScope = (rootScope ++ Vector("event" -> aggregateGuard(k(1)), "agency" -> aggregateGuard(k(3)),
          "fund" -> aggregateGuard(k(4)), "commodity" -> aggregateGuard(k(5)),
          "contract_id" -> (if (k(6).isEmpty) "0" else k(6)))).sortBy(_._1)
        Seq(rootScope, eventScope, agencyScope).foreach { scope =>
          rollups.add(scope.flatMap(p => Seq(p._1, p._2)), s.amount, BigDecimal(s.rows))
        }
        aggregateNode(leafScope, k(0), aggregateGuard(k(2)), s.amount, s.rows)
        row(aggregateLinks, current, aggregateId(eventScope), aggregateId(leafScope), "refines_scope")
        row(aggregateLinks, current, aggregateId(agencyScope), aggregateId(leafScope), "refines_scope")
        row(coverage, current, k(0), "contract", k(6), status)
        Seq("agency" -> ("aRefAgencyCSV.txt", k(3)), "fund" -> ("aRefFundCSV.txt", k(4))).foreach {
          case (label, (table, value)) => row(coverage, current, k(0), label, value, lookup(table, value)._2)
        }
      }
      rollups.foreach { (k, v) =>
        val scope = k.grouped(2).map(p => p(0) -> p(1)).toVector
        val dims = scope.toMap
        aggregateNode(scope, dims("fiscal_year"), dims("currency"), v(0), v(1).toLongExact)
        if (scope.size == 4)
          row(aggregateLinks, current, aggregateId(scope.filter(p => Set("currency", "fiscal_year", "vendor")(p._1))),
            aggregateId(scope), "refines_scope")
      }
      vendorCrossBytes += rollups.bytes; vendorCrossPasses += rollups.passes; rollups.close()
      // Flush per-vendor aim_by_vendor accumulator; increment summary vendorCount per cell
      byVendorAcc.toVector.sortBy(k => (k._1._1, k._1._2, k._1._3)).foreach { case ((fy, ev, nc), vc) =>
        aimByVendor.println(csv(Seq(current, fy, ev, nc, vc.amount, vc.agencyCodes.size, vc.rows)))
        aimByVendorRows += 1
        // One vendor contributed to this (fy, ev, nc) cell — increment summary vendorCount
        summaryAcc.get((fy, ev, nc)).foreach(_.vendorCount += 1)
        // Increment vendorCount on all agency cells this vendor touched
        vc.agencyCodes.foreach { agCode =>
          byAgencyAcc.get((fy, ev, nc, agCode)).foreach(_.vendorCount += 1)
        }
      }
      byVendorAcc.clear()
      val assignments = dims.filter(_.kind == "synthetic_assignment")
      require(assignments.size <= 1, s"Ambiguous synthetic assignment: $current")
      // aim_residuals: one row per (vendor, fy) — committed vs posted gap
      (mf.keySet ++ bf.keySet).toVector.sorted.foreach { fy =>
        val m = mf.getOrElse(fy, new Features); val b = bf.getOrElse(fy, new Features)
        val committed = m.poAmount; val posted = b.debit
        val residual  = (committed - posted.abs).abs
        aimResiduals.println(csv(Seq(current, fy, committed, posted, residual)))
        aimResidualsRows += 1
      }
      val untemplatedScope =
        if (agencyUnattributed) Some("agency_unattributed")
        else if (dims.exists(d => d.kind == "remitter" && d.values("identity_origin") == "fictional_remitter"))
          Some("remitter_only")
        else None
      synthetic.foreach(_.finishVendor(current, masterAttribute, assignments.headOption.map(_.values("template_instrument_id")), untemplatedScope))
      agencyUnattributed = false
      mf.clear(); bf.clear(); dims.clear(); contracts.clear(); contractRows = 0
      eventAbs.clear(); currencies.clear(); vendorRows = 0; syntheticReady = false
    }
    try {
      refFiles.foreach { f =>
        val in = new Input(f, "reference", true)
        try {
          refHeaders(f.getName) = in.header
          var r = in.next()
          while (r.nonEmpty) {
            val values = r.get
            require(values.size == in.header.size, s"Reference shape: $f record ${in.count}")
            val id = values(refSpec.getOrElse(f.getName, (0, 1))._1)
            refs((f.getName, id)) = refs.get((f.getName, id)) match {
              case Some(prev) if datedLatestWins(f.getName) => if (effectiveEnd(values) >= effectiveEnd(prev)) values else prev
              case Some(_) => Vector.empty
              case None => values
            }
            in.header.zip(values).foreach { case (h, v) => row(refOut, f.getName, id, h, v, f.getCanonicalPath, in.count) }
            r = in.next()
          }
          row(manifest, "reference", f.getCanonicalPath, in.count, f.length(), in.hash)
        } finally in.close()
      }
      selected.foreach { case (f, kind) =>
        val orderStart = System.nanoTime()
        val financial = Set("movement", "balance", "opening")(kind)
        val maxRecordBytes = params.getOrElse("maxRecordBytes", "1048576").toInt
        def indexed() = new OrderedInput(f, kind, new File(out, s"order_index_${inputs.size}.csv"),
          params.getOrElse("maxIndexedBlocks", "100000").toInt, maxRecordBytes)
        val in = if (kind == "contract") {
          val reference = new Input(f, kind, headerRequired = true, maxRecordBytes = maxRecordBytes)
          if (reference.header.take(2) == Vector("ipid", "contract_id") || presorted) reference
          else {
            reference.close()
            indexed()
          }
        }
        else if (expandedLedger && kind == "balance") new Input(f, kind, headerRequired = true,
          maxRecordBytes = maxRecordBytes) {
          override protected def newDigest(): PartitionChecksum.TimedSha256 = new PartitionChecksum.TimedSha256
        }
        else if (expandedLedger && financial) new Input(f, kind, kind != "movement",
          literalCanonical = kind == "movement", maxRecordBytes = maxRecordBytes)
        else if (partition.nonEmpty) new Input(f, kind, headerRequired = true, maxRecordBytes = maxRecordBytes)
        else if (presorted) new Input(f, kind, kind != "movement", financial)
        else indexed()
        inputs += in
        orderPreparationNanos += System.nanoTime() - orderStart
        if (Set("balance", "opening")(kind)) require(in.header == balanceHeader, s"Ledger schema mismatch: $f")
        if (kind == "vendor") require(in.header.contains("instID"), "Vendor dimension requires instID")
        if (kind == "contract") require(in.header.take(2) == Vector("ipid", "contract_id") ||
          (!in.header.contains("ipid") && Set("vendor_id", "contract_id").subsetOf(in.header.toSet)),
          "Contract dimension requires IPID and contract ID")
        if (kind == "remitter") require(in.header.head == "remitter_id" && in.header.contains("identity_origin"),
          "Remitter dimension requires remitter_id and identity_origin")
        if (kind == "synthetic_assignment") require(in.header == Vector("vendor_id", "template_instrument_id"), "Synthetic assignment schema mismatch")
      }
      case class Head(vendor: String, index: Int, values: Vector[String], ordinal: Long, key: String)
      val queue = mutable.PriorityQueue[Head]()(Ordering.by[Head, (String, Int)](h => (h.key, h.index)).reverse)
      def advance(i: Int): Unit = inputs(i).next().foreach { raw =>
        val in = inputs(i)
        val values = if (Set("balance", "opening")(in.kind) && raw.size == 31 && raw.last.isEmpty) raw.dropRight(1) else raw
        val expected = if (in.kind == "movement") 39 else in.header.size
        require(values.size == expected, s"Schema mismatch ${in.file}:${in.count}")
        val orderedContract = in.kind == "contract" && in.header.head == "ipid"
        val idIndex = if (in.kind == "vendor") in.header.indexOf("instID")
          else if (in.kind == "contract" && !orderedContract) in.header.indexOf("vendor_id")
          else 0
        val id = values(idIndex)
        require(id.nonEmpty, s"Empty instrument key ${in.file}:${in.count}; use explicit unattributed sentinel")
        partition.foreach { case (ranges, index) =>
          require(ranges.partitionOf(id) == index, s"IPID outside reporting partition $index: $id in ${in.file}")
        }
        in.checkVendor(id)
        val k=if(presorted && Set("movement","balance","opening")(in.kind)) reportingKey(values,in.kind) else id+"\u0000"
        if (orderedContract || presorted) {
          val orderKey = if (orderedContract) k + values(1) else k
          require(orderKey >= in.previousReportingKey, s"Unsorted reporting common key: ${in.file}:${in.count}")
          in.previousReportingKey = orderKey
        }
        queue.enqueue(Head(id, i, values, in.ordinal, k))
      }
      inputs.indices.foreach(advance)
      while (queue.nonEmpty) {
        val h = queue.dequeue(); val in = inputs(h.index); val r = h.values
        if (h.vendor != current) { closeVendor(); current = h.vendor }
        vendorRows += 1; readRows += 1; peakVendorRows = peakVendorRows.max(vendorRows)
        if (Set("vendor", "contract", "remitter", "synthetic_assignment")(in.kind)) {
          if (in.kind == "synthetic_assignment") require(attributed(current), "No assignment permitted for an unattributed key")
          val d = Dimension(in.kind, in.header.zip(r).toMap, in.sourcePath, h.ordinal)
          // Validate dates even when no financial row later matches this dimension.
          Seq("instEffectDate", "instEffectEndDate", "effective_from", "effective_to").foreach { field =>
            d.values.get(field).filter(s => s.nonEmpty && s != "9999-99-99").foreach(date)
          }
          if (in.kind == "contract") {
            contracts.getOrElseUpdate(d.values("contract_id"), mutable.ArrayBuffer.empty) += d
            contractRows += 1
          } else dims += d
          in.header.zip(r).foreach { case (field, value) => row(attrs, current, in.kind, field, value, in.sourcePath, h.ordinal) }
        } else {
          val movement = in.kind == "movement"
          if (movement) partitionViews.foreach(_.add(r))
          val measures = if (expandedLedger && in.kind == "balance") Some(ledgerMeasures(r)) else None
          if (in.kind == "balance") ledgerPeriodTotals.foreach(_.add(r))
          val rawDims = if (movement) r.slice(9, 23) else if (measures.nonEmpty) r.slice(4, 18) else r.slice(5, 19)
          val dimsKey = if (movement && granularity == "annual")
            rawDims.updated(13, fiscalYear(rawDims(13)).toString) else rawDims
          if (expandedLedger && mf.isEmpty && bf.isEmpty) {
            agencyUnattributed = current == StablePartyIdentity.opaque(
              StablePartyIdentity.AgencyUnattributedNamespace, dimsKey(3))
          }
          val amount = BigDecimal(r(if (movement) 25 else if (measures.nonEmpty) 20 else 19))
          val flag = if (measures.nonEmpty) "" else r(if (movement) 31 else 22)
          require(measures.nonEmpty || Set("D", "O")(flag), s"Invalid direction $flag")
          val event = if (movement) r(5) else if (measures.nonEmpty) r(3) else "POSTED"
          val record = Financial(current, dimsKey, amount, flag, event, r(1), in, h.ordinal, r)
          if (movement) movementSources.foreach { target =>
            row(target, current, r(1), r(2), r(3), r(4), event, r(6), r(12), r(13), r(14),
              r(16), rawDims(13), r(24), r(18), amount, flag, r(29), r(30), r(35), r(34))
          }
          synthetic.foreach { s =>
            if (reportFlow == "ckb" && !syntheticReady) {
              val assignments = dims.filter(_.kind == "synthetic_assignment")
              require(assignments.size <= 1, s"Ambiguous synthetic assignment: $current")
              s.prepareVendor(current, masterAttribute, assignments.headOption.map(_.values("template_instrument_id")))
              syntheticReady = true
            }
            measures match {
              case Some(m) =>
                if (m.directCount > 0) s.add(record.copy(amount = m.direct, flag = "D"), in.kind, m.directCount, Some(m.directAbs))
                if (m.offsetCount > 0) s.add(record.copy(amount = m.offset, flag = "O"), in.kind, m.offsetCount)
              case None => s.add(record, in.kind)
            }
          }
          require(!currencies.contains(record.fy) || currencies(record.fy) == dimsKey(9), "AIM vendor-year mixes currencies; partition inference features by currency before running")
          currencies(record.fy) = dimsKey(9)
          in.kind match {
            case "movement" => buckets.add(dimsKey, amount, 0, 0, 1, 0, 0); mf.getOrElseUpdate(record.fy, new Features).add(record)
            case "balance" =>
              buckets.add(dimsKey, 0, amount, 0, 0, 1, 0)
              val features = bf.getOrElseUpdate(record.fy, new Features)
              measures match {
                case Some(m) => features.addExpandedBalance(record, m)
                case None => features.add(record)
              }
              if (ledgerOnly) {
                val sides = ExpandedInstrumentLedger.sides(r)
                buckets.add(dimsKey, BigDecimal(r(19)), 0, 0, sides.direct.n + sides.offset.n, 0, 0)
                ledgerViews.foreach(_.add(current, r(2), event, dimsKey, sides))
                mf.getOrElseUpdate(record.fy, new Features).addLedgerMovement(record, sides)
                if (sides.direct.n > 0) {
                  val k = Vector(record.fy.toString, record.event, dimsKey(9), dimsKey(3), dimsKey(4), dimsKey(5), record.contract)
                  val directAbs = sides.direct.sumPos - sides.direct.sumNeg
                  relationships.add(k, sides.direct.sum, BigDecimal(sides.direct.n), directAbs)
                  val ek = (k(0), k(1), k(2)); eventAbs(ek) = eventAbs.getOrElse(ek, BigDecimal(0)) + directAbs
                }
              }
            case "opening" => buckets.add(dimsKey, 0, 0, amount, 0, 0, 1)
          }
          if (movement && flag == "D") {
            val k = Vector(record.fy.toString, record.event, dimsKey(9), dimsKey(3), dimsKey(4), dimsKey(5), record.contract)
            relationships.add(k, amount, 1, amount.abs)
            val ek = (k(0), k(1), k(2)); eventAbs(ek) = eventAbs.getOrElse(ek, BigDecimal(0)) + amount.abs
          }
          if (selectedPackets(current)) row(packets, current, in.kind, in.sourcePath, h.ordinal, csv(r))
        }
        val featureKeys = mf.valuesIterator.map(_.stateKeys).sum + bf.valuesIterator.map(_.stateKeys).sum +
          mf.size + bf.size + currencies.size + dims.size + contractRows + eventAbs.size
        peakFeatureKeys = peakFeatureKeys.max(featureKeys)
        require(featureKeys <= maxFeatureKeys, s"Reporting feature/dimension key allowance exceeded: $current")
        advance(h.index)
      }
      closeVendor(); buckets.close(); relationships.close(); spills.flush(); synthetic.foreach(_.close())
      partitionViews.foreach(_.finish())
      ledgerViews.foreach(_.finish())
      // Flush cross-vendor summary accumulators to aim_summary.csv and aim_by_agency.csv
      summaryAcc.toVector.sortBy(k => (k._1._1, k._1._2, k._1._3)).foreach { case ((fy, ev, nc), sc) =>
        aimSummary.println(csv(Seq(fy, ev, nc, sc.amount, sc.vendorCount, sc.agencyCodes.size, sc.rows)))
        aimSummaryRows += 1
      }
      // aim_by_agency: resolve agency description at flush time (refs map already loaded)
      byAgencyAcc.toVector.sortBy(k => (k._1._1, k._1._2, k._1._3, k._1._4)).foreach { case ((fy, ev, nc, agCode), ac) =>
        val agencyDesc = lookup("aRefAgencyCSV.txt", agCode)._1
        aimByAgency.println(csv(Seq(fy, ev, nc, agCode, agencyDesc, ac.amount, ac.vendorCount, ac.rows)))
        aimByAgencyRows += 1
      }
      inputs.foreach { in =>
        val hash = in.hash
        if (expandedLedger && in.kind == "movement" && Files.isRegularFile(PartitionChecksum.sidecar(in.file.toPath)))
          require(hash == PartitionChecksum.expected(in.file.toPath), s"Committed journal checksum mismatch: ${in.file}")
        if (in.kind == "balance") ledgerChecksums.foreach { checksums =>
          val expected = PartitionChecksum.expected(in.file.toPath)
          val matches = hash == expected
          row(checksums, in.file.getPath, in.count, expected, hash,
            in.sha.asInstanceOf[PartitionChecksum.TimedSha256].nanos, if (matches) "PASS" else "FAIL")
          require(matches, s"Expanded ledger checksum mismatch: ${in.file}")
        }
        row(manifest, in.kind, in.file.getPath, in.count, in.manifestBytes, hash)
      }
      ledgerPeriodTotals.foreach(_.write(out))
      val metrics = output("extract_metrics.csv", Seq("metric", "value"))
      Seq("records_read" -> readRows, "vendors" -> vendorCount, "peak_vendor_rows" -> peakVendorRows,
        "report_flow" -> reportFlow,
        "financial_input_order" -> inputOrder,
        "peak_vendor_state_keys" -> peakVendorKeys,
        "aggregate_capacity_keys" -> aggregateKeys, "aggregate_merge_fan_in" -> mergeFanIn,
        "aggregate_spill_bytes" -> (buckets.bytes + relationships.bytes + vendorCrossBytes),
        "peak_feature_keys" -> peakFeatureKeys, "feature_capacity_keys" -> maxFeatureKeys,
        "order_preparation_seconds" -> (orderPreparationNanos / 1e9),
        "reporting_input_passes" -> (if(presorted || expandedLedger) 1 else 2),
        "order_index_blocks" -> inputs.collect { case in: OrderedInput => in.indexedBlocks.toLong }.sum,
        "order_index_bytes" -> out.listFiles().filter(_.getName.startsWith("order_index_")).map(_.length()).sum,
        "aggregate_merge_passes" -> (buckets.passes + relationships.passes + vendorCrossPasses), "peak_buffer_keys" -> spills.peak,
        "spill_chunks" -> spills.chunks, "partial_rows" -> spills.partials, "spill_bytes" -> spills.bytes,
        "reference_bytes" -> refFiles.map(_.length()).sum, "reconciliation_failures" -> failed,
        "labels_missing" -> (if (refHeaders.contains("aRefNigpCSV.txt")) 0 else 1),
        "aim_summary_rows" -> aimSummaryRows, "aim_by_agency_rows" -> aimByAgencyRows,
        "aim_by_vendor_rows" -> aimByVendorRows, "aim_tuples_rows" -> aimTuplesRows,
        "aim_residuals_rows" -> aimResidualsRows,
        "elapsed_seconds" -> ((System.nanoTime() - start) / 1e9)).foreach { case (k, v) => row(metrics, k, v) }
      partitionViews.foreach(_.metrics.foreach { case (k, v) => row(metrics, k, v) })
      ledgerViews.foreach(_.metrics.foreach { case (k, v) => row(metrics, k, v) })
      row(metrics, "ledger_only", ledgerOnly)
      writers.foreach(_.flush()); require(!writers.exists(_.checkError()), "Reporting output write failed")
      require(failed == 0, s"Reporting reconciliation failed at $failed posting keys")
      Files.write(new File(out, "EXTRACT_COMPLETE").toPath, s"${spills.chunks}\n".getBytes(StandardCharsets.UTF_8))
      println(s"RESULT step=5v profile=expanded rc=0 records_read=$readRows vendors=$vendorCount spills=${spills.chunks}")
    } finally { inputs.foreach(_.close()); synthetic.foreach(_.abort()); writers.foreach(_.close()); partitionViews.foreach(_.close()) }
    } finally writers.foreach(_.close())
  }
}
