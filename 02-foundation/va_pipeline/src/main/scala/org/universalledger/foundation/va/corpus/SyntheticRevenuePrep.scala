package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.{Files, StandardCopyOption}
import scala.collection.mutable
import scala.io.Source

/**
 * SyntheticRevenuePrep — corpus preparation layer, Populations B + C.
 *
 * Population B: Synthetic Tax Remitters (employer withholding, estimated income
 *   tax, motor vehicle rental tax).
 * Population C: Synthetic Deed Transactors (deed recording revenue).
 *
 * Reads real APA revenue CSV files, identifies high-signal tax/deed rows,
 * decomposes each aggregate into synthetic payer source records, and emits
 * them in APA revenue CSV format for downstream TTL processing.
 *
 * Memory contract: accumulates one RevenueBatch per distinct
 * (AGENCY × SOURCE × YYYY-MM) key; individual source rows are discarded
 * after contributing to the running total.
 *
 * Truth file (remitter_truth.csv) must NEVER enter engine-scanned directories.
 *
 * Gate: SYNTHETIC_SOURCE_POPULATIONS_GATE.md, Populations B + C.
 */
object SyntheticRevenuePrep {

  // ── Archetype constants ──────────────────────────────────────────────────
  val SEASONALITY         = "SEASONALITY"
  val FRICTION            = "FRICTION"
  val NO_LOSS             = "NO_INFORMATION_LOSS"
  val COMMITMENT_MISLEADS = "COMMITMENT_MISLEADS"

  // ── High-signal source instruments ──────────────────────────────────────

  private val RemitterClasses = Map(
    "EMPLOYER WITHHOLDING TAXES" -> "employer_withholding",
    "INDIVIDUAL INCOME TAX WITHHELD-STATE EMPLOYEES" -> "employer_withholding",
    "ESTIMATED INCOME TAX" -> "individual_estimated_income",
    "INDIVIDUAL INCOME TAX" -> "individual_income",
    "ESTIMATED CORPORATE INCOME TAX PAYMENTS" -> "corporate_income",
    "GENERAL STATE SALES AND USE TAX" -> "sales_and_use",
    "MOTOR VEHICLE RENTAL TAX" -> "vehicle_rental",
    "DEEDS OF CONVEYANCE" -> "property_recording",
    "RECORDING DEEDS & CONTRACTS" -> "property_recording",
    "DEEDS OF TRUST" -> "property_recording"
  )

  private val EstimatedIncomeByTaxYear = """ESTIMATED INCOME TAX - [0-9]{4}""".r

  def remitterClass(source: String): Option[String] = source.trim.toUpperCase(java.util.Locale.ROOT) match {
    case EstimatedIncomeByTaxYear() => RemitterClasses.get("ESTIMATED INCOME TAX")
    case label => RemitterClasses.get(label)
  }

  def isHighSignalSource(source: String): Boolean =
    remitterClass(source).nonEmpty

  def isDeedSource(source: String): Boolean =
    remitterClass(source).contains("property_recording")

  // ── Data model ───────────────────────────────────────────────────────────

  /** A single row from an APA revenue CSV, pre-parsed. */
  case class RevenueRow(
    agencyName:  String,
    amount:      String,
    fundName:    String,
    sourceType:  String,
    source:      String,
    depositDate: String
  )

  /** Aggregated revenue batch: sum for one (AGENCY × SOURCE × YYYY-MM). */
  case class RevenueBatch(
    agencyName: String,
    fundName:   String,
    source:     String,
    year:       Int,
    month:      Int,    // calendar month 1–12
    total:      BigDecimal
  )

  /** One synthetic remitter/transactor record derived from a batch. */
  case class SyntheticRemitter(
    remitterId:   String,
    archetype:    String,
    amount:       BigDecimal,
    agencyName:   String,
    fundName:     String,
    source:       String,
    depositDate:  String,
    depositMonth: Int,
    isAmendment:  Boolean
  )

  // ── Date parsing (reuse SyntheticPayrollPrep.parseVoucherDate) ───────────

  def parseDepositDate(raw: String): (Int, Int) =
    SyntheticPayrollPrep.parseVoucherDate(raw)

  // ── Batch aggregation ────────────────────────────────────────────────────

  /**
   * Aggregate high-signal revenue rows into batches.
   * Public for unit testing.
   */
  def aggregateRevenueBatches(rows: Seq[RevenueRow]): Vector[RevenueBatch] = {
    type Key = (String, String, Int, Int)
    val acc = mutable.LinkedHashMap[Key, (String, BigDecimal)]()
    for (row <- rows if isHighSignalSource(row.source)) {
      val (yr, mo) = parseDepositDate(row.depositDate)
      if (yr > 0 && mo > 0) {
        val key: Key = (row.agencyName, row.source.trim.toUpperCase, yr, mo)
        val (fn, tot) = acc.getOrElse(key, (row.fundName, BigDecimal(0)))
        val newAmt = try tot + BigDecimal(row.amount.replace(",", "")) catch { case _: Exception => tot }
        acc(key) = (fn, newAmt)
      }
    }
    acc.map { case ((agency, src, yr, mo), (fn, total)) =>
      RevenueBatch(agency, fn, src, yr, mo, total)
    }.toVector
  }

  /**
   * Stream one APA revenue directory, returning relevant rows.
   */
  def streamRevFiles(files: Seq[File]): Vector[RevenueRow] = {
    val rows = mutable.ArrayBuffer[RevenueRow]()
    for (f <- files if f.isFile) {
      implicit val codec = scala.io.Codec.UTF8
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
      val src = Source.fromFile(f)(codec)
      try {
        val lines = src.getLines()
        if (!lines.hasNext) { System.err.println(s"[SyntheticRevenuePrep] empty: ${f.getName}") }
        else {
          val rawHeader = lines.next().stripPrefix("\uFEFF")
          val header = rawHeader.split(",", -1)
            .map(_.trim.stripPrefix("\"").stripSuffix("\"").toUpperCase)
          // Required: AGENCY_NAME AMOUNT FUND_NAME LOCALITY SOURCE_TYPE SOURCE DEPOSIT_DATE
          val colIdx = header.zipWithIndex.toMap
          val required = Seq("AGENCY_NAME", "AMOUNT", "SOURCE", "DEPOSIT_DATE")
          if (!required.forall(colIdx.contains)) {
            System.err.println(s"[SyntheticRevenuePrep] missing columns in ${f.getName}, skipping")
          } else {
            val iAgency  = colIdx("AGENCY_NAME")
            val iAmount  = colIdx("AMOUNT")
            val iFund    = colIdx.getOrElse("FUND_NAME", -1)
            val iSrcType = colIdx.getOrElse("SOURCE_TYPE", -1)
            val iSrc     = colIdx("SOURCE")
            val iDate    = colIdx("DEPOSIT_DATE")
            val maxIdx   = Seq(iAgency, iAmount, iSrc, iDate).max
            for (line <- lines if line.trim.nonEmpty) {
              val cols = line.split(",", -1).map(_.trim.stripPrefix("\"").stripSuffix("\""))
              if (cols.length > maxIdx) {
                rows += RevenueRow(
                  agencyName  = cols(iAgency),
                  amount      = cols(iAmount),
                  fundName    = if (iFund >= 0 && iFund < cols.length) cols(iFund) else "",
                  sourceType  = if (iSrcType >= 0 && iSrcType < cols.length) cols(iSrcType) else "",
                  source      = cols(iSrc),
                  depositDate = cols(iDate)
                )
              }
            }
          }
        }
      } finally src.close()
    }
    rows.toVector
  }

  // ── Batch decomposition ──────────────────────────────────────────────────

  /**
   * Decompose a RevenueBatch into N synthetic remitters.
   *
   * N is derived from typical remitter payment sizes per instrument type.
   * The last remitter absorbs any rounding remainder.
   * Remitter IDs are deterministic via StablePartyIdentity.opaque.
   */
  def decomposeBatch(batch: RevenueBatch, population: String): Vector[SyntheticRemitter] = {
    // Plausible per-remitter payment size by source instrument
    val typicalPayment: BigDecimal = {
      val src = batch.source.toUpperCase
      if (src.contains("EMPLOYER WITHHOLDING"))  BigDecimal("1500")
      else if (src.contains("ESTIMATED INCOME")) BigDecimal("2000")
      else if (src.contains("MOTOR VEHICLE"))    BigDecimal("500")
      else if (src.contains("DEED") || src.contains("RECORDING")) BigDecimal("1000")
      else BigDecimal("1000")
    }
    val n = math.max(1, (batch.total / typicalPayment).setScale(0, BigDecimal.RoundingMode.CEILING).toInt)
    val baseAmt  = (batch.total / n).setScale(2, BigDecimal.RoundingMode.DOWN)
    val remainder = batch.total - baseAmt * n

    val srcKey = s"${batch.agencyName}|${batch.source}|${batch.year}|${batch.month}"

    // Deed sources: summer months (Jul–Sep fiscal Q1) → SEASONALITY for slot 0
    // EWT sources:  amendment slot (slot 0 of a correction batch) → FRICTION
    val isDeed       = isDeedSource(batch.source)
    val isSummerDeed = isDeed && batch.month >= 7 && batch.month <= 9
    // For EWT, treat January batches (Q3 — after year-end correction) as friction
    val isAmendBatch = !isDeed && (batch.month == 1 || batch.month == 4)

    (0 until n).map { slot =>
      val amt      = if (slot == n - 1) baseAmt + remainder else baseAmt
      val remId    = StablePartyIdentity.opaque("synthetic-payer",
        population + "|" + srcKey + "|" + slot, "RS")
      val isAmend  = slot == 0 && isAmendBatch
      val rem = SyntheticRemitter(
        remitterId   = remId,
        archetype    = "",
        amount       = amt,
        agencyName   = batch.agencyName,
        fundName     = batch.fundName,
        source       = batch.source,
        depositDate  = f"${batch.month}%02d-15-${batch.year % 100}%02d",
        depositMonth = batch.month,
        isAmendment  = isAmend
      )
      rem.copy(archetype = assignArchetype(rem))
    }.toVector
  }

  // ── Archetype assignment ─────────────────────────────────────────────────

  def assignArchetype(rem: SyntheticRemitter): String = {
    if (rem.isAmendment) FRICTION
    else if (isDeedSource(rem.source) && (rem.depositMonth >= 7 && rem.depositMonth <= 9)) SEASONALITY
    else if (!isDeedSource(rem.source) && (rem.depositMonth >= 6 && rem.depositMonth <= 9)) SEASONALITY
    else NO_LOSS
  }

  // ── Output writers ───────────────────────────────────────────────────────

  // APA revenue header (7 columns)
  private val ApaRevHeader =
    "AGENCY_NAME,AMOUNT,FUND_NAME,LOCALITY,SOURCE_TYPE,SOURCE,DEPOSIT_DATE"

  /**
   * Write synthetic remitters to per-year APA revenue CSV files.
   * Output filename: VA_APA_REV_SYNTHETIC_FY{YYYY}.csv
   */
  def writeSources(remitters: Seq[SyntheticRemitter], outDir: File, years: Seq[Int]): Long = {
    outDir.mkdirs()
    val writers = mutable.LinkedHashMap[Int, PrintWriter]()
    var rowsWritten = 0L
    for (yr <- years) {
      val pw = new PrintWriter(new File(outDir, s"VA_APA_REV_SYNTHETIC_FY$yr.csv"), "UTF-8")
      writers(yr) = pw
      pw.println(ApaRevHeader)
    }
    for (rem <- remitters; yr <- years) {
      val pw = writers(yr)
      val dateYY = f"${yr % 100}%02d"
      val adjustedDate = rem.depositDate.replaceAll("\\d{2}$", dateYY)
      def q(s: String) = s.replace(",", " ")
      pw.println(s"${q(rem.agencyName)},${rem.amount},${q(rem.fundName)},VIRGINIA,TAXES,${q(rem.source)},$adjustedDate")
      rowsWritten += 1
    }
    writers.values.foreach(_.close())
    rowsWritten
  }

  /**
   * Write the truth sidecar. Must NEVER be placed in engine-scanned directories.
   */
  def writeTruth(remitters: Seq[SyntheticRemitter], out: File): Long = {
    val pw = new PrintWriter(out, "UTF-8")
    try {
      pw.println("remitter_id,archetype,agency_name,source,deposit_month,amount,is_amendment")
      remitters.foreach { rem =>
        pw.println(s"${rem.remitterId},${rem.archetype},${rem.agencyName.replace(",", " ")},${rem.source.replace(",", " ")},${rem.depositMonth},${rem.amount},${rem.isAmendment}")
      }
    } finally pw.close()
    remitters.size.toLong
  }

  // ── Control total check ──────────────────────────────────────────────────

  def checkControlTotals(
      batches:   Vector[RevenueBatch],
      remitters: Vector[SyntheticRemitter]
  ): Vector[String] = {
    val remByKey = remitters.groupBy { rem =>
      val (yr, mo) = parseDepositDate(rem.depositDate)
      (rem.agencyName, rem.source.trim.toUpperCase, yr, mo)
    }
    batches.flatMap { b =>
      val key    = (b.agencyName, b.source.trim.toUpperCase, b.year, b.month)
      val actual = remByKey.getOrElse(key, Vector.empty).map(_.amount).sum
      if ((actual - b.total).abs > BigDecimal("0.01"))
        Some(s"batch ${b.agencyName}/${b.source}/${b.year}/${b.month}: expected=${b.total} actual=$actual")
      else None
    }
  }

  // ── Top-level preparation entry point ────────────────────────────────────

  def prepare(
      rootDir:    File,
      outDir:     File,
      years:      Seq[Int]  = (2003 to 2016).toSeq,
      population: String    = "synthetic-revenue-v1"
  ): Unit = {
    val attempt = new File(outDir.getPath + ".attempt")
    require(!outDir.exists() && !attempt.exists(), s"Output already exists: $outDir")
    require(attempt.mkdirs(), s"Cannot create attempt directory: $attempt")

    val revFiles = years.flatMap { yr =>
      val candidates = Option(rootDir.listFiles()).getOrElse(Array.empty[File])
        .filter(d => d.isDirectory && d.getName.contains(yr.toString) &&
          (d.getName.toLowerCase.contains("revenue") || d.getName.toLowerCase.contains("revenues")))
      if (candidates.isEmpty) {
        System.err.println(s"[SyntheticRevenuePrep] No revenue dir found for $yr under $rootDir")
        Seq.empty[File]
      } else {
        val dir = candidates.sortBy(_.getName).head
        Option(dir.listFiles()).getOrElse(Array.empty[File])
          .filter(f => f.isFile && f.getName.toLowerCase.endsWith(".csv"))
          .toSeq
      }
    }

    if (revFiles.isEmpty) {
      System.err.println(s"[SyntheticRevenuePrep] No revenue files found under $rootDir")
      Files.write(new File(attempt, "PREP_COMPLETE").toPath,
        s"batches=0 remitters=0 source_rows=0\n".getBytes("UTF-8"))
      Files.move(attempt.toPath, outDir.toPath, StandardCopyOption.ATOMIC_MOVE)
      return
    }

    val rows      = streamRevFiles(revFiles)
    val batches   = aggregateRevenueBatches(rows)
    val remitters = batches.flatMap(b => decomposeBatch(b, population)).toVector

    val failures = checkControlTotals(batches, remitters)
    require(failures.isEmpty, s"[SyntheticRevenuePrep] Control total failures:\n${failures.mkString("\n")}")

    writeTruth(remitters, new File(attempt, "remitter_truth.csv"))

    val rowsWritten = writeSources(remitters, attempt, years)

    val mp = new PrintWriter(new File(attempt, "tax_metrics.csv"), "UTF-8")
    try {
      mp.println("metric,value")
      mp.println(s"total_batches,${batches.size}")
      mp.println(s"total_remitters,${remitters.size}")
      mp.println(s"source_rows_written,$rowsWritten")
      mp.println(s"control_failures,${failures.size}")
      Seq(SEASONALITY, FRICTION, NO_LOSS, COMMITMENT_MISLEADS).foreach { a =>
        mp.println(s"archetype_${a.toLowerCase}_count,${remitters.count(_.archetype == a)}")
      }
      val deedCount = remitters.count(r => isDeedSource(r.source))
      val taxCount  = remitters.size - deedCount
      mp.println(s"population_b_tax_remitters,$taxCount")
      mp.println(s"population_c_deed_transactors,$deedCount")
    } finally mp.close()

    Files.write(new File(attempt, "PREP_COMPLETE").toPath,
      s"batches=${batches.size} remitters=${remitters.size} source_rows=$rowsWritten\n".getBytes("UTF-8"))

    Files.move(attempt.toPath, outDir.toPath, StandardCopyOption.ATOMIC_MOVE)
    println(s"RESULT synthetic_revenue_prep batches=${batches.size} remitters=${remitters.size} source_rows=$rowsWritten output=$outDir")
  }
}
