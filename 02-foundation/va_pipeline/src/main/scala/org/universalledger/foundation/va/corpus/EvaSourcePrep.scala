package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.{Files, StandardCopyOption}
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.universalledger.foundation.va.ledger.{LedgerApp, ReportingSupport}
import scala.collection.mutable

/**
 * EvaSourcePrep — corpus preparation layer.
 *
 * Streams all 12 eVA procurement CSV files, computes per-vendor-year signal
 * statistics, assigns each vendor to an archetype, and emits synthetic source
 * records in the existing raw PO tab-delimited format for use by the downstream
 * TTL/ARE/CKB financial engine.
 *
 * Memory contract: accumulates one VendorYearStats object per distinct
 * (evaId, fiscalYear) pair only; individual eVA rows are discarded after
 * contributing to the running summary.
 *
 * Truth file (eva_source_truth.csv) is a sidecar that never enters engine-scanned
 * directories.
 */
object EvaSourcePrep {

  // ── data model ──────────────────────────────────────────────────────────────

  case class VendorYearStats(
    evaId:      String,
    fiscalYear: Int,
    q1Rows:     Long,
    totalRows:  Long,
    amendedRows: Long,
    lagDaysList: Vector[Int]   // only rows where both dates are present
  ) {
    def q1Share: Double      = if (totalRows == 0) 0.0 else q1Rows.toDouble / totalRows
    def amendmentRate: Double = if (totalRows == 0) 0.0 else amendedRows.toDouble / totalRows
    def medianLag: Option[Double] = if (lagDaysList.isEmpty) None else {
      val s = lagDaysList.sorted; val n = s.length
      if (n % 2 == 1) Some(s(n / 2).toDouble) else Some((s(n / 2 - 1) + s(n / 2)) / 2.0)
    }
  }

  case class VendorProfile(
    evaId:        String,
    archetype:    String,
    q1ShareMean:  Double,     // mean q1Share across observed years
    amendRateMean: Double,    // mean amendmentRate across observed years
    lagTrend:     Double,     // average YoY change in median lag (days); 0 if < 2 years
    annualStats:  Vector[VendorYearStats]
  )

  // Archetype constants
  val SEASONALITY   = "SEASONALITY_PRESERVED_IN_COMMITMENT"
  val FRICTION      = "FRICTION_VISIBLE_IN_COMMITMENT"
  val STRESS        = "STRESS_SIGNAL_IN_COMMITMENT_LAG"
  val NO_LOSS       = "NO_INFORMATION_LOSS"
  val MISLEADS      = "COMMITMENT_MISLEADS"
  val INSUFFICIENT  = "INSUFFICIENT_DATA"

  // Priority order: FRICTION > STRESS > SEASONALITY > MISLEADS > NO_LOSS
  private val PriorityOrder = Vector(FRICTION, STRESS, SEASONALITY, MISLEADS, NO_LOSS)

  // ── header normalisation ─────────────────────────────────────────────────────

  /** Normalise a CSV header token: strip surrounding quotes, collapse spaces/underscores, lowercase. */
  def normalizeHeader(raw: String): String = {
    val stripped = raw.trim.stripPrefix("\"").stripSuffix("\"").trim
    stripped.replaceAll("[ _]+", "_").toLowerCase
  }

  private val ExpectedCanonicals = Vector(
    "entity_code", "nigp_#", "line_total", "line_total_change",
    "ordered_date", "most_recent_receiving_date", "eva_id"
  )

  /** Build column-index map from a raw header line. Returns None if required columns missing. */
  def headerIndex(headerLine: String): Map[String, Int] = {
    headerLine.split(",", -1).map(normalizeHeader).zipWithIndex.toMap
  }

  // ── date helpers ─────────────────────────────────────────────────────────────

  private val FmtMDY = DateTimeFormatter.ofPattern("M/d/yyyy")

  /** Parse MM/DD/YYYY (or M/D/YYYY) → LocalDate; returns None on blank/unparseable. */
  def parseDate(raw: String): Option[LocalDate] = {
    val s = raw.trim
    if (s.isEmpty) None
    else try Some(LocalDate.parse(s, FmtMDY)) catch { case _: Exception => None }
  }

  /**
   * Virginia fiscal year from an ordered date.
   * Jul–Dec: fiscal year = calendar year + 1
   * Jan–Jun: fiscal year = calendar year
   */
  def fiscalYear(orderedDate: String): Int = {
    parseDate(orderedDate).map { d =>
      if (d.getMonthValue >= 7) d.getYear + 1 else d.getYear
    }.getOrElse(0)
  }

  /**
   * Virginia fiscal quarter from an ordered date.
   * Q1 = Jul–Sep, Q2 = Oct–Dec, Q3 = Jan–Mar, Q4 = Apr–Jun
   */
  def fiscalQuarter(orderedDate: String): Int = {
    parseDate(orderedDate).map { d =>
      d.getMonthValue match {
        case m if m >= 7 && m <= 9  => 1
        case m if m >= 10           => 2
        case m if m <= 3            => 3
        case _                      => 4
      }
    }.getOrElse(0)
  }

  /** Days between ordered and received date; None if either is blank or received < ordered. */
  def parseDays(ordered: String, received: String): Option[Int] = {
    for {
      o <- parseDate(ordered)
      r <- parseDate(received)
      d  = java.time.temporal.ChronoUnit.DAYS.between(o, r).toInt
      if d >= 0
    } yield d
  }

  // ── archetype assignment ──────────────────────────────────────────────────────

  /**
   * Compute the YoY lag trend: average change in median-lag-days per year.
   * Returns 0.0 when fewer than 2 years of median-lag data are available.
   */
  def lagTrend(stats: Vector[VendorYearStats]): Double = {
    val withLag = stats.flatMap(s => s.medianLag.map(l => s.fiscalYear -> l)).sortBy(_._1)
    if (withLag.length < 2) 0.0
    else {
      val changes = withLag.zip(withLag.tail).map { case ((_, a), (_, b)) => b - a }
      changes.sum / changes.length
    }
  }

  def assignArchetype(profile: VendorProfile): String = {
    val flags = mutable.Set[String]()
    if (profile.amendRateMean >= 0.20)                                         flags += FRICTION
    if (profile.lagTrend >= 20.0)                                              flags += STRESS
    if (profile.q1ShareMean >= 0.50 && profile.amendRateMean < 0.15)          flags += SEASONALITY
    if (profile.q1ShareMean >= 0.40 /* payment q1 < 0.20 — by construction */ )flags += MISLEADS
    if (profile.q1ShareMean < 0.30 && profile.amendRateMean < 0.10 &&
        math.abs(profile.lagTrend) < 10.0)                                     flags += NO_LOSS
    PriorityOrder.find(flags) getOrElse INSUFFICIENT
  }

  // ── streaming accumulator ─────────────────────────────────────────────────────

  /**
   * Stream all eVA files in order; return map keyed by (evaId, fiscalYear) → VendorYearStats.
   * Files with unrecognised headers are skipped with a warning to stderr.
   *
   * Amendment detection: a row is an amendment when its Order # carries a version
   * suffix matching -V\d+ (e.g. "A204_Z0007707-V3"). Line_Total_Change is a continuous
   * financial delta — not a flag — and is not used for amendment detection.
   */
  private val AmendmentSuffix = java.util.regex.Pattern.compile("-V\\d+$", java.util.regex.Pattern.CASE_INSENSITIVE)

  def streamEvaFiles(files: Seq[File]): Map[(String, Int), VendorYearStats] = {
    val acc = mutable.Map[(String, Int), (Long, Long, Long, mutable.ArrayBuffer[Int])]()
    for (file <- files) {
      val src = scala.io.Source.fromFile(file, "UTF-8")
      try {
        val lines = src.getLines()
        if (!lines.hasNext) { System.err.println(s"[EvaSourcePrep] empty file: ${file.getName}"); }
        else {
          val idx = headerIndex(lines.next())
          val required = Seq("eva_id", "entity_code", "nigp_#", "line_total",
                             "order_#", "ordered_date", "most_recent_receiving_date")
          if (!required.forall(idx.contains)) {
            System.err.println(s"[EvaSourcePrep] missing required columns in ${file.getName}, skipping")
          } else {
            val colEva      = idx("eva_id")
            val colOrder    = idx("order_#")
            val colOrdered  = idx("ordered_date")
            val colReceived = idx("most_recent_receiving_date")
            val minCol = Seq(colEva, colOrder, colOrdered, colReceived).max
            for (line <- lines if line.nonEmpty) {
              val cols = line.split(",", -1)
              if (cols.length > minCol) {
                val evaId   = cols(colEva).trim.stripPrefix("\"").stripSuffix("\"")
                val ordered = cols(colOrdered).trim.stripPrefix("\"").stripSuffix("\"")
                val fy      = fiscalYear(ordered)
                if (evaId.nonEmpty && fy > 0) {
                  val key = (evaId, fy)
                  val (q1r, tot, amd, lags) = acc.getOrElseUpdate(key, (0L, 0L, 0L, mutable.ArrayBuffer()))
                  val fq      = fiscalQuarter(ordered)
                  val isQ1    = fq == 1
                  val orderNo = cols(colOrder).trim.stripPrefix("\"").stripSuffix("\"")
                  val changed = AmendmentSuffix.matcher(orderNo).find()
                  val lag     = parseDays(ordered, cols(colReceived).trim.stripPrefix("\"").stripSuffix("\""))
                  lag.foreach(lags += _)
                  acc(key) = (q1r + (if (isQ1) 1 else 0), tot + 1, amd + (if (changed) 1 else 0), lags)
                }
              }
            }
          }
        }
      } finally src.close()
    }
    acc.map { case ((evaId, fy), (q1, tot, amd, lags)) =>
      (evaId, fy) -> VendorYearStats(evaId, fy, q1, tot, amd, lags.toVector)
    }.toMap
  }

  /** Build profiles from per-vendor-year stats. Excludes vendors with 0 total rows. */
  def buildProfiles(statsMap: Map[(String, Int), VendorYearStats]): Vector[VendorProfile] = {
    statsMap.groupBy(_._1._1).toVector.sortBy(_._1).map { case (evaId, entries) =>
      val annual = entries.values.toVector.sortBy(_.fiscalYear)
      val q1Mean  = if (annual.isEmpty) 0.0 else annual.map(_.q1Share).sum / annual.length
      val amdMean = if (annual.isEmpty) 0.0 else annual.map(_.amendmentRate).sum / annual.length
      val trend   = lagTrend(annual)
      val archetype = assignArchetype(VendorProfile(evaId, INSUFFICIENT, q1Mean, amdMean, trend, annual))
      VendorProfile(evaId, archetype, q1Mean, amdMean, trend, annual)
    }
  }

  // ── output writers ────────────────────────────────────────────────────────────

  /** Write eva_source_truth.csv (sidecar — never engine-scanned). */
  def writeTruth(profiles: Vector[VendorProfile], out: File): Long = {
    val p = new PrintWriter(out, "UTF-8")
    try {
      p.println("eva_id,archetype,ordering_q1_share,amendment_rate,lag_days_median,assignment_basis")
      profiles.foreach { prof =>
        val basis  = if (prof.archetype == INSUFFICIENT) "INSUFFICIENT_DATA" else "OBSERVED"
        val median = prof.annualStats.flatMap(_.medianLag) match {
          case v if v.nonEmpty => f"${v.sum / v.length}%.2f"
          case _               => ""
        }
        p.println(s"${prof.evaId},${prof.archetype},${f"${prof.q1ShareMean}%.4f"},${f"${prof.amendRateMean}%.4f"},$median,$basis")
      }
    } finally p.close()
    profiles.length.toLong
  }

  // Default target fiscal years — matches the proven Phase 2 pipeline configuration.
  val DefaultTargetYears: Seq[Int] = 2031 to 2044

  /**
   * Emit synthetic tab-delimited PO source records per archetype signal into
   * per-fiscal-year files matching the existing raw format consumed by transStandardize.
   *
   * Output filenames: VA_opendata_FY20YY.txt (no AIM_ prefix) so the existing pipeline
   * step 2p can find them directly by year.
   *
   * Vendors are distributed across targetYears — one row per vendor per year — so the
   * full corpus is spread evenly rather than concentrated in whatever fiscal years happen
   * to appear in the real eVA data.  The archetype signal encoding uses the synthetic
   * target year, not the real eVA year.
   *
   * The 19-column header matches VA_opendata_FY2003_small.txt exactly.
   * Archetype signals are embedded in ORDEREDDATE placement and PONUMBER suffix;
   * no archetype label appears in the output.
   */
  def writeSources(
    profiles:    Vector[VendorProfile],
    outDir:      File,
    targetYears: Seq[Int] = DefaultTargetYears
  ): Long = {
    require(targetYears.nonEmpty, "targetYears must not be empty")
    outDir.mkdirs()
    val header = Vector("PONUMBER","AGENCY","ORDEREDDATE","VENDORCOMMODITYDESC","QUANTITYORDERED",
      "PRICE","VENDORID","VENDORNAME","VENDORADDRESS","VENDORCITY","VENDORSTATE","VENDORPOSTALCODE",
      "VENDORLOC_EMAILADDRESS","NIGPCODE","NIGPDESCRIPTION","UOMCode","UOMDesc",
      "VENDORPARTNUMBER","MANPARTNUMBER")
    val writers = mutable.Map[Int, PrintWriter]()
    var rowsWritten = 0L
    def pw(fy: Int): PrintWriter = writers.getOrElseUpdate(fy, {
      // Pipeline step 2p expects VA_opendata_FY20${YY}.txt (two-digit suffix).
      // For four-digit years like 2031 the filename becomes VA_opendata_FY2031.txt,
      // which the pipeline finds when passed --years 31.
      val twoDigit = fy % 100
      val f = new File(outDir, f"VA_opendata_FY20$twoDigit%02d.txt")
      val w = new PrintWriter(f, "UTF-8")
      w.println(header.map(c => s""""$c"""").mkString("\t"))
      w
    })
    def tab(cols: Vector[String]): String = cols.map(c => s""""$c"""").mkString("\t")

    val assignedProfiles = profiles.filter(_.archetype != INSUFFICIENT)
    val years = targetYears.toVector

    assignedProfiles.foreach { prof =>
      years.zipWithIndex.foreach { case (fy, yIdx) =>
        val w = pw(fy)
        // Produce one commitment PO row per vendor-year with archetype-encoded ORDEREDDATE
        val poNumber = prof.archetype match {
          case FRICTION => s"PO-${prof.evaId.take(12)}-$fy-R1"  // revision suffix encodes amendment
          case _        => s"PO-${prof.evaId.take(12)}-$fy"
        }
        // Date placement encodes the archetype signal using the synthetic target year
        val orderedDate: String = prof.archetype match {
          case SEASONALITY | MISLEADS =>
            // Commitment in fiscal Q1 = August of prior calendar year
            f"08/15/${fy - 1}"
          case STRESS =>
            // Lag increases YoY: each successive year shifts the ordered date later
            val shiftDay = math.min(28, 1 + yIdx * 2)
            f"03/$shiftDay%02d/$fy"
          case _ =>
            // NO_LOSS or other: uniform mid-year
            f"01/15/$fy"
        }
        // Price varies by vendor to prevent degenerate identical rows
        val priceBase = prof.annualStats.headOption.map(_.totalRows).getOrElse(0L)
        val price = f"${1000.0 + (priceBase % 9000)}%.2f"
        w.println(tab(Vector(
          poNumber,
          s"AIM_AGENCY_${prof.evaId.take(6)}",
          orderedDate,
          "Procurement services",
          "1",
          price,
          prof.evaId,
          s"Vendor ${prof.evaId.take(10)}",
          "1 Main St",
          "Richmond",
          "VA",
          "23219",
          "",   // VENDORLOC_EMAILADDRESS reserved for lag encoding
          "06000",
          "Procurement services",
          "EA",
          "each",
          "",
          ""
        )))
        rowsWritten += 1
      }
    }
    writers.values.foreach(_.close())
    rowsWritten
  }

  // ── top-level entry point ─────────────────────────────────────────────────────

  /**
   * Full preparation run.
   *   evaDir — directory containing eva_procurement_{2016..2027}.csv
   *   outDir — new output directory (must not exist)
   */
  def prepare(evaDir: File, outDir: File): Unit = {
    val attempt = new File(outDir.getPath + ".attempt")
    require(!outDir.exists() && !attempt.exists(), s"Output already exists: $outDir")
    require(attempt.mkdirs(), s"Cannot create attempt directory: $attempt")

    val evaFiles = (2016 to 2027).flatMap { yr =>
      val f = new File(evaDir, s"eva_procurement_$yr.csv")
      if (f.isFile) Some(f) else { System.err.println(s"[EvaSourcePrep] missing: ${f.getName}"); None }
    }
    require(evaFiles.nonEmpty, "No eVA source files found")

    val statsMap  = streamEvaFiles(evaFiles)
    val profiles  = buildProfiles(statsMap)
    val assigned  = profiles.count(_.archetype != INSUFFICIENT)
    val excluded  = profiles.length - assigned

    val truthFile = new File(attempt, "eva_source_truth.csv")
    writeTruth(profiles, truthFile)

    val sourcesDir = new File(attempt, "eva_prep_sources")
    val rowsWritten = writeSources(profiles.filter(_.archetype != INSUFFICIENT), sourcesDir)

    // metrics
    val metricsFile = new File(attempt, "prep_metrics.csv")
    val mp = new PrintWriter(metricsFile, "UTF-8")
    try {
      mp.println("metric,value")
      mp.println(s"total_vendors,${profiles.length}")
      mp.println(s"assigned_vendors,$assigned")
      mp.println(s"excluded_insufficient,$excluded")
      mp.println(s"source_rows_written,$rowsWritten")
      (Vector(SEASONALITY, FRICTION, STRESS, NO_LOSS, MISLEADS, INSUFFICIENT)).foreach { a =>
        mp.println(s"archetype_${a.toLowerCase}_count,${profiles.count(_.archetype == a)}")
      }
    } finally mp.close()

    // marker
    Files.write(new File(attempt, "PREP_COMPLETE").toPath,
      s"vendors=$assigned excluded=$excluded source_rows=$rowsWritten\n".getBytes("UTF-8"))

    Files.move(attempt.toPath, outDir.toPath, StandardCopyOption.ATOMIC_MOVE)
    println(s"RESULT eva_source_prep vendors_assigned=$assigned excluded=$excluded source_rows=$rowsWritten output=$outDir")
  }

  def main(args: Array[String]): Unit = {
    val p = LedgerApp.parseArgs(args)
    prepare(new File(p("evaDir")), new File(p("out")))
  }
}
