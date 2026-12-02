package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.{Files, StandardCopyOption}
import scala.collection.mutable
import scala.io.Source

/**
 * SyntheticPayrollPrep — corpus preparation layer, Population A.
 *
 * Reads real APA expenditure CSV files, identifies payroll batch rows
 * (VENDOR_NAME matching payroll prefixes), decomposes each batch total
 * into N synthetic employee source records, and emits them in APA
 * expenditure CSV format for downstream TTL processing.
 *
 * Memory contract: accumulates one PayrollBatch per distinct
 * (AGENCY × OBJ_2DIGIT × MONTH) key; individual source rows are
 * discarded after contributing to the running total.
 *
 * Truth file (employee_truth.csv) is a sidecar that must never enter
 * engine-scanned directories.
 *
 * Gate: SYNTHETIC_SOURCE_POPULATIONS_GATE.md, Population A.
 */
object SyntheticPayrollPrep {

  // ── Archetype constants (mirror EvaSourcePrep naming conventions) ────────
  val SEASONALITY          = "SEASONALITY"
  val FRICTION             = "FRICTION"
  val NO_LOSS              = "NO_INFORMATION_LOSS"
  val COMMITMENT_MISLEADS  = "COMMITMENT_MISLEADS"

  // ── Data model ───────────────────────────────────────────────────────────

  /** A single row from an APA expenditure CSV, pre-parsed. */
  case class PayrollRow(
    agencyName:  String,
    amount:      String,
    fundName:    String,
    obj2Digit:   String,   // leading 2 digits of OBJECT_NAME (resolved below)
    objectName:  String,
    programName: String,
    vendorName:  String,
    voucherNumber: String,
    voucherDate:   String
  )

  /** Aggregated payroll batch: sum of all payroll rows for one (agency × obj2Digit × YYYY-MM). */
  case class PayrollBatch(
    agencyName:  String,
    fundName:    String,
    obj2Digit:   String,
    objectName:  String,
    programName: String,
    year:        Int,
    month:       Int,       // calendar month 1–12
    total:       BigDecimal,
    batchRef:    String     // first voucher number seen in this batch
  )

  /** One synthetic employee record derived from a batch. */
  case class SyntheticEmployee(
    employeeId:          String,
    archetype:           String,
    amount:              BigDecimal,
    agencyName:          String,
    fundName:            String,
    objCode:             String,
    programName:         String,
    voucherRef:          String,
    voucherDate:         String,
    hireMonthCalendar:   Option[Int],   // Some(m) for seasonal hires (Aug/Sep)
    isCorrectionSlot:    Boolean        // true for the first slot in a correction batch
  )

  // ── Payroll prefix detection ─────────────────────────────────────────────

  // VENDOR_NAME values that identify payroll disbursement rows in APA expenditure data.
  // These are batch identifiers, not vendor names; matching is case-insensitive prefix.
  private val PayrollPrefixes = Set("PAYROLL", "PAY ROLL")

  def isPayrollRow(vendorName: String): Boolean = {
    val upper = vendorName.trim.toUpperCase
    PayrollPrefixes.exists(p => upper == p || upper.startsWith(p + " ") || upper.startsWith(p + "_"))
  }

  // ── Object-code 2-digit class extraction ────────────────────────────────

  /** Extract the leading 2-digit class from an object key string (e.g. "1101" → "11"). */
  def obj2DigitClass(objKey: String): String =
    if (objKey.length >= 2) objKey.take(2) else objKey

  // ── Batch key ────────────────────────────────────────────────────────────

  /** Parse "MM-DD-YY" or "MM/DD/YYYY" voucher dates; returns (year, month) or (0,0). */
  def parseVoucherDate(raw: String): (Int, Int) = {
    if (raw == null || raw.trim.isEmpty) return (0, 0)
    val s = raw.trim
    // Try MM-DD-YY (APA format)
    val parts1 = s.split("-")
    if (parts1.length == 3) {
      try {
        val m  = parts1(0).toInt
        val yy = parts1(2).toInt
        val yr = if (yy < 100) 2000 + yy else yy
        return (yr, m)
      } catch { case _: NumberFormatException => }
    }
    // Try MM/DD/YYYY
    val parts2 = s.split("/")
    if (parts2.length == 3) {
      try {
        val m  = parts2(0).toInt
        val yr = parts2(2).toInt
        return (yr, m)
      } catch { case _: NumberFormatException => }
    }
    (0, 0)
  }

  // ── Stream APA expenditure files for payroll rows ────────────────────────

  /**
   * Aggregate payroll batch rows from a list of APA expenditure CSV files.
   *
   * Caller-visible for unit testing.
   */
  def aggregateBatches(rows: Seq[PayrollRow]): Vector[PayrollBatch] = {
    // Key: (agencyName, obj2Digit, year, month)
    type BatchKey = (String, String, Int, Int)
    val acc = mutable.LinkedHashMap[BatchKey, (String, String, String, String, BigDecimal, String)]()
    for (row <- rows if isPayrollRow(row.vendorName)) {
      val (yr, mo) = parseVoucherDate(row.voucherDate)
      if (yr > 0 && mo > 0) {
        val cls = obj2DigitClass(row.obj2Digit)
        val key: BatchKey = (row.agencyName, cls, yr, mo)
        val (fn, on, pn, existing, tot, ref) = acc.getOrElse(key,
          (row.fundName, row.objectName, row.programName, "", BigDecimal(0), row.voucherNumber))
        val newAmt = try tot + BigDecimal(row.amount.replace(",", "")) catch { case _: Exception => tot }
        acc(key) = (fn, on, pn, existing, newAmt, ref)
      }
    }
    acc.map { case ((agency, cls, yr, mo), (fn, on, pn, _, total, ref)) =>
      PayrollBatch(agency, fn, cls, on, pn, yr, mo, total, ref)
    }.toVector
  }

  /**
   * Stream one APA expenditure directory, returning all payroll rows.
   * Tolerates missing/unreadable files with a warning.
   */
  def streamExpFiles(files: Seq[File]): Vector[PayrollRow] = {
    val rows = mutable.ArrayBuffer[PayrollRow]()
    for (f <- files if f.isFile) {
      implicit val codec = scala.io.Codec.UTF8
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
      val src = Source.fromFile(f)(codec)
      try {
        val lines = src.getLines()
        if (!lines.hasNext) { System.err.println(s"[SyntheticPayrollPrep] empty: ${f.getName}") }
        else {
          val rawHeader = lines.next().stripPrefix("\uFEFF")
          val header = rawHeader.split(",", -1).map(_.trim.stripPrefix("\"").stripSuffix("\"").toUpperCase)
          // Required: AGENCY_NAME AMOUNT FUND_NAME LOCALITY OBJECT_NAME PROGRAM_NAME VENDOR_NAME VOUCHER_NUMBER VOUCHER_DATE
          val colIdx = header.zipWithIndex.toMap
          val required = Seq("AGENCY_NAME", "AMOUNT", "OBJECT_NAME", "PROGRAM_NAME", "VENDOR_NAME", "VOUCHER_DATE")
          if (!required.forall(colIdx.contains)) {
            System.err.println(s"[SyntheticPayrollPrep] missing required columns in ${f.getName}, skipping")
          } else {
            val iAgency  = colIdx("AGENCY_NAME")
            val iAmount  = colIdx("AMOUNT")
            val iFund    = colIdx.getOrElse("FUND_NAME", -1)
            val iObject  = colIdx("OBJECT_NAME")
            val iProgram = colIdx("PROGRAM_NAME")
            val iVendor  = colIdx("VENDOR_NAME")
            val iVoucher = colIdx.getOrElse("VOUCHER_NUMBER", -1)
            val iDate    = colIdx("VOUCHER_DATE")
            val maxIdx   = Seq(iAgency, iAmount, iObject, iProgram, iVendor, iDate).max
            for (line <- lines if line.trim.nonEmpty) {
              val cols = line.split(",", -1).map(_.trim.stripPrefix("\"").stripSuffix("\""))
              if (cols.length > maxIdx) {
                val objKey  = if (iObject >= 0 && iObject < cols.length) cols(iObject) else ""
                val cls     = obj2DigitClass(objKey)
                rows += PayrollRow(
                  agencyName   = cols(iAgency),
                  amount       = cols(iAmount),
                  fundName     = if (iFund >= 0 && iFund < cols.length) cols(iFund) else "",
                  obj2Digit    = cls,
                  objectName   = objKey,
                  programName  = if (iProgram < cols.length) cols(iProgram) else "",
                  vendorName   = if (iVendor < cols.length) cols(iVendor) else "",
                  voucherNumber = if (iVoucher >= 0 && iVoucher < cols.length) cols(iVoucher) else "",
                  voucherDate  = if (iDate < cols.length) cols(iDate) else ""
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
   * Decompose a PayrollBatch into N synthetic employee records.
   *
   * N is derived from the total and a plausible annual salary band for the
   * object class.  The last employee absorbs any rounding remainder so that
   * sum(employee.amount) = batch.total exactly.
   *
   * Employee IDs are deterministic: StablePartyIdentity.opaque keyed on
   * (population, batchKey, slot).
   */
  def decomposeBatch(batch: PayrollBatch, population: String): Vector[SyntheticEmployee] = {
    // Plausible annual salary by object 2-digit class (approximate; not financial fact)
    val annualSalaryBand: BigDecimal = batch.obj2Digit match {
      case "11" => BigDecimal("5000")   // personal services — monthly average ~$5k
      case "12" => BigDecimal("4000")   // other personal services
      case _    => BigDecimal("4000")
    }
    val n = math.max(1, (batch.total / annualSalaryBand).setScale(0, BigDecimal.RoundingMode.CEILING).toInt)
    val baseAmt = (batch.total / n).setScale(2, BigDecimal.RoundingMode.DOWN)
    val remainder = batch.total - baseAmt * n

    val batchKey = s"${batch.agencyName}|${batch.obj2Digit}|${batch.year}|${batch.month}"

    // Assign archetypes: fiscal Q1 batches (Jul–Sep) → one seasonal hire slot;
    // batches with VOUCHER_NUMBER starting with correction prefix → friction slot.
    val isFiscalQ1  = batch.month >= 7 && batch.month <= 9
    val isCorrBatch = batch.batchRef.toUpperCase.startsWith("CS") ||
                      batch.batchRef.toUpperCase.startsWith("J0")

    (0 until n).map { slot =>
      val amt = if (slot == n - 1) baseAmt + remainder else baseAmt
      val empId = StablePartyIdentity.opaque("synthetic-employee",
        population + "|" + batchKey + "|" + slot, "PE")
      val hireMonth: Option[Int] = if (slot == 0 && isFiscalQ1) Some(batch.month) else None
      val isCorrection = slot == 0 && isCorrBatch
      val emp = SyntheticEmployee(
        employeeId        = empId,
        archetype         = "",   // assigned below
        amount            = amt,
        agencyName        = batch.agencyName,
        fundName          = batch.fundName,
        objCode           = batch.obj2Digit,
        programName       = batch.programName,
        voucherRef        = batch.batchRef + f"$slot%02d",
        voucherDate       = f"${batch.month}%02d-15-${batch.year % 100}%02d",
        hireMonthCalendar = hireMonth,
        isCorrectionSlot  = isCorrection
      )
      emp.copy(archetype = assignArchetype(emp))
    }.toVector
  }

  // ── Archetype assignment ─────────────────────────────────────────────────

  def assignArchetype(emp: SyntheticEmployee): String = {
    if (emp.isCorrectionSlot)                              FRICTION
    else if (emp.hireMonthCalendar.exists(m => m == 8 || m == 9)) SEASONALITY
    else                                                   NO_LOSS
  }

  // ── Output writers ───────────────────────────────────────────────────────

  // APA expenditure header (9 columns, matching the downstream TTL contract).
  private val ApaExpHeader =
    "AGENCY_NAME,AMOUNT,FUND_NAME,LOCALITY,OBJECT_NAME,PROGRAM_NAME,VENDOR_NAME,VOUCHER_NUMBER,VOUCHER_DATE"

  /**
   * Write synthetic employees to per-year APA expenditure CSV files.
   *
   * Output filename: VA_APA_EXP_SYNTHETIC_FY{YYYY}.csv
   * Column order matches the APA expenditure 9-column format consumed by step ttl.
   * VENDOR_NAME = employee synthetic ID (resolved by TTL via VendorMaster or typed fallback).
   */
  def writeSources(employees: Seq[SyntheticEmployee], outDir: File, years: Seq[Int]): Long = {
    outDir.mkdirs()
    // For the synthetic files we emit all employees for each requested year,
    // varying the voucherDate year component to match the target year.
    val writers = mutable.LinkedHashMap[Int, PrintWriter]()
    var rowsWritten = 0L
    for (yr <- years) {
      val pw = new PrintWriter(new File(outDir, s"VA_APA_EXP_SYNTHETIC_FY$yr.csv"), "UTF-8")
      writers(yr) = pw
      pw.println(ApaExpHeader)
    }
    for (emp <- employees; yr <- years) {
      val pw = writers(yr)
      // Adjust voucherDate to the target fiscal year
      val dateYY = f"${yr % 100}%02d"
      val adjustedDate = emp.voucherDate.replaceAll("\\d{2}$", dateYY)
      def q(s: String) = s.replace(",", " ")
      pw.println(s"${q(emp.agencyName)},${emp.amount},${q(emp.fundName)},VIRGINIA,${q(emp.objCode)},${q(emp.programName)},${emp.employeeId},${q(emp.voucherRef + dateYY)},$adjustedDate")
      rowsWritten += 1
    }
    writers.values.foreach(_.close())
    rowsWritten
  }

  /**
   * Write the truth sidecar: one row per synthetic employee with archetype.
   * This file must NEVER be placed in an engine-scanned directory.
   */
  def writeEmployeeTruth(employees: Seq[SyntheticEmployee], out: File): Long = {
    val pw = new PrintWriter(out, "UTF-8")
    try {
      pw.println("employee_id,archetype,agency_name,obj_code,program_name,amount,is_correction,hire_month")
      employees.foreach { emp =>
        pw.println(s"${emp.employeeId},${emp.archetype},${emp.agencyName.replace(",", " ")},${emp.objCode},${emp.programName.replace(",", " ")},${emp.amount},${emp.isCorrectionSlot},${emp.hireMonthCalendar.getOrElse("")}")
      }
    } finally pw.close()
    employees.size.toLong
  }

  // ── Control total check ──────────────────────────────────────────────────

  /**
   * Verify the hard control: sum(employee amounts per AGENCY × OBJ × MONTH) =
   * real batch totals.  Returns list of failing batch keys (empty = pass).
   */
  def checkControlTotals(
      batches:   Vector[PayrollBatch],
      employees: Vector[SyntheticEmployee]
  ): Vector[String] = {
    val empByKey = employees.groupBy { emp =>
      val (yr, mo) = parseVoucherDate(emp.voucherDate)
      (emp.agencyName, emp.objCode, yr, mo)
    }
    batches.flatMap { b =>
      val key = (b.agencyName, b.obj2Digit, b.year, b.month)
      val empTotal = empByKey.getOrElse(key, Vector.empty).map(_.amount).sum
      if ((empTotal - b.total).abs > BigDecimal("0.01"))
        Some(s"batch ${b.agencyName}/${b.obj2Digit}/${b.year}/${b.month}: expected=${b.total} actual=$empTotal")
      else None
    }
  }

  // ── Top-level preparation entry point ────────────────────────────────────

  /**
   * Full preparation run.
   *
   * @param rootDir  root that contains "FY YYYY Expenditure" subdirectories
   * @param outDir   destination directory (must not exist)
   * @param years    target fiscal years for the synthetic output files
   * @param population  namespace for deterministic ID generation
   */
  def prepare(
      rootDir:    File,
      outDir:     File,
      years:      Seq[Int]  = (2003 to 2016).toSeq,
      population: String    = "synthetic-payroll-v1"
  ): Unit = {
    val attempt = new File(outDir.getPath + ".attempt")
    require(!outDir.exists() && !attempt.exists(), s"Output already exists: $outDir")
    require(attempt.mkdirs(), s"Cannot create attempt directory: $attempt")

    // Discover all APA expenditure files across all requested years
    val expFiles = years.flatMap { yr =>
      val candidates = Option(rootDir.listFiles()).getOrElse(Array.empty[File])
        .filter(d => d.isDirectory && d.getName.contains(yr.toString) &&
          (d.getName.toLowerCase.contains("expenditure") || d.getName.toLowerCase.contains("expenditures")))
      if (candidates.isEmpty) {
        System.err.println(s"[SyntheticPayrollPrep] No expenditure dir found for $yr under $rootDir")
        Seq.empty[File]
      } else {
        val dir = candidates.sortBy(_.getName).head
        Option(dir.listFiles()).getOrElse(Array.empty[File])
          .filter(f => f.isFile && f.getName.toLowerCase.endsWith(".csv"))
          .toSeq
      }
    }

    if (expFiles.isEmpty) {
      System.err.println(s"[SyntheticPayrollPrep] No expenditure files found under $rootDir")
      Files.write(new File(attempt, "PREP_COMPLETE").toPath,
        s"batches=0 employees=0 source_rows=0\n".getBytes("UTF-8"))
      Files.move(attempt.toPath, outDir.toPath, StandardCopyOption.ATOMIC_MOVE)
      return
    }

    val rows      = streamExpFiles(expFiles)
    val batches   = aggregateBatches(rows)
    val employees = batches.flatMap(b => decomposeBatch(b, population)).toVector

    // Control total check
    val failures = checkControlTotals(batches, employees)
    require(failures.isEmpty, s"[SyntheticPayrollPrep] Control total failures:\n${failures.mkString("\n")}")

    // Write truth sidecar
    writeEmployeeTruth(employees, new File(attempt, "employee_truth.csv"))

    // Write synthetic source files
    val rowsWritten = writeSources(employees, attempt, years)

    // Write metrics
    val metricsFile = new File(attempt, "payroll_metrics.csv")
    val mp = new PrintWriter(metricsFile, "UTF-8")
    try {
      mp.println("metric,value")
      mp.println(s"total_batches,${batches.size}")
      mp.println(s"total_employees,${employees.size}")
      mp.println(s"source_rows_written,$rowsWritten")
      mp.println(s"control_failures,${failures.size}")
      Seq(SEASONALITY, FRICTION, NO_LOSS, COMMITMENT_MISLEADS).foreach { a =>
        mp.println(s"archetype_${a.toLowerCase}_count,${employees.count(_.archetype == a)}")
      }
    } finally mp.close()

    // Gate marker
    Files.write(new File(attempt, "PREP_COMPLETE").toPath,
      s"batches=${batches.size} employees=${employees.size} source_rows=$rowsWritten\n".getBytes("UTF-8"))

    Files.move(attempt.toPath, outDir.toPath, StandardCopyOption.ATOMIC_MOVE)
    println(s"RESULT synthetic_payroll_prep batches=${batches.size} employees=${employees.size} source_rows=$rowsWritten output=$outDir")
  }
}
