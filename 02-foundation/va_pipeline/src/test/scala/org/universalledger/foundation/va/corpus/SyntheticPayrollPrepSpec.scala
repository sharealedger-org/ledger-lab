package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite
import scala.io.Source

/**
 * Tests for SyntheticPayrollPrep (Population A — synthetic state employees).
 *
 * Contract being tested:
 *   1. streamPayrollBatches parses APA expenditure CSV rows where VENDOR_NAME
 *      matches a payroll prefix; each batch key is (AGENCY_NAME × OBJ_2DIGIT × MONTH).
 *   2. decomposeBatch splits a batch total into N synthetic employees whose
 *      SJE debit amounts sum to the batch total (tolerance 0.01).
 *   3. assignArchetype assigns SEASONALITY / FRICTION / NO_LOSS / COMMITMENT_MISLEADS
 *      based on hire and correction signals derived from the batch.
 *   4. writeSources emits one APA expenditure CSV per year with correct column count
 *      and all VENDOR_NAME values match the synthetic employee ID pattern.
 *   5. writeEmployeeTruth emits one row per synthetic employee with archetype label.
 *   6. Control: sum(employee debit amounts per AGENCY × OBJ_2DIGIT × MONTH) equals
 *      the real batch total (tolerance 0.01).
 */
class SyntheticPayrollPrepSpec extends AnyFunSuite {

  private def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("payroll-prep-test-").toFile
    def remove(x: File): Unit = {
      if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove)
      Files.delete(x.toPath)
    }
    try f(d) finally remove(d)
  }

  // ── Payroll batch parsing ─────────────────────────────────────────────────

  test("streamPayrollBatches accumulates total for payroll VENDOR_NAME rows") {
    val rows = Vector(
      SyntheticPayrollPrep.PayrollRow("Agency A", "1100.00", "GENERAL FUND", "11",
        "SALARIES", "INSTRUCTION", "Payroll", "F01JUL", "07-15-03"),
      SyntheticPayrollPrep.PayrollRow("Agency A", "500.00", "GENERAL FUND", "11",
        "SALARIES", "INSTRUCTION", "Payroll", "F01JUL", "07-30-03")
    )
    val batches = SyntheticPayrollPrep.aggregateBatches(rows)
    assert(batches.size == 1)
    val batch = batches.head
    assert(batch.total == BigDecimal("1600.00"))
    assert(batch.agencyName == "Agency A")
    assert(batch.obj2Digit == "11")
  }

  test("streamPayrollBatches groups by agency × obj2digit × month") {
    val rows = Vector(
      SyntheticPayrollPrep.PayrollRow("Agency A", "100.00", "GF", "11", "SALARIES",    "P1", "Payroll", "F1", "07-01-03"),
      SyntheticPayrollPrep.PayrollRow("Agency B", "200.00", "GF", "11", "SALARIES",    "P1", "Payroll", "F2", "07-01-03"),
      SyntheticPayrollPrep.PayrollRow("Agency A", "300.00", "GF", "12", "TEMP HELP",   "P1", "Payroll", "F3", "07-01-03"),
      SyntheticPayrollPrep.PayrollRow("Agency A", "400.00", "GF", "11", "SALARIES",    "P1", "Payroll", "F4", "08-01-03")
    )
    val batches = SyntheticPayrollPrep.aggregateBatches(rows)
    assert(batches.size == 4, s"Expected 4 distinct batches, got ${batches.size}")
  }

  test("streamPayrollBatches ignores rows whose VENDOR_NAME is not a payroll prefix") {
    val rows = Vector(
      SyntheticPayrollPrep.PayrollRow("Agency A", "100.00", "GF", "11", "SALARIES", "P1", "Payroll",    "F1", "07-01-03"),
      SyntheticPayrollPrep.PayrollRow("Agency A", "200.00", "GF", "11", "SALARIES", "P1", "ACME CORP",  "F2", "07-01-03"),
      SyntheticPayrollPrep.PayrollRow("Agency A",  "50.00", "GF", "11", "SALARIES", "P1", "PAYROLL SVC","F3", "07-01-03")
    )
    // Only "Payroll" and "PAYROLL SVC" should be treated as payroll rows
    val batches = SyntheticPayrollPrep.aggregateBatches(rows)
    assert(batches.size == 1)   // both payroll rows share same batch key
    assert(batches.head.total == BigDecimal("150.00"))
  }

  // ── Batch decomposition ───────────────────────────────────────────────────

  test("decomposeBatch produces employees whose amounts sum to batch total") {
    val batch = SyntheticPayrollPrep.PayrollBatch("AGENCY_A", "GF", "11", "SALARIES", "P1", 2003, 7,
      BigDecimal("3600.00"), "F0JUL03")
    val employees = SyntheticPayrollPrep.decomposeBatch(batch, population = "test-pop")
    assert(employees.nonEmpty)
    val sumAmts = employees.map(_.amount).sum
    assert((sumAmts - BigDecimal("3600.00")).abs <= BigDecimal("0.01"),
      s"Employee amounts $sumAmts do not sum to batch total 3600.00")
  }

  test("decomposeBatch produces at least 1 employee for any positive total") {
    val batch = SyntheticPayrollPrep.PayrollBatch("A", "GF", "11", "SALARIES", "P", 2003, 7,
      BigDecimal("1.00"), "F1")
    assert(SyntheticPayrollPrep.decomposeBatch(batch, "pop").nonEmpty)
  }

  test("decomposeBatch employee IDs are deterministic across calls") {
    val batch = SyntheticPayrollPrep.PayrollBatch("AGENCY_X", "GF", "11", "SAL", "PROG", 2003, 8,
      BigDecimal("5000.00"), "F02AUG03")
    val a = SyntheticPayrollPrep.decomposeBatch(batch, "pop-a").map(_.employeeId)
    val b = SyntheticPayrollPrep.decomposeBatch(batch, "pop-a").map(_.employeeId)
    assert(a == b)
  }

  test("decomposeBatch employee IDs differ across different populations") {
    val batch = SyntheticPayrollPrep.PayrollBatch("AGENCY_X", "GF", "11", "SAL", "PROG", 2003, 8,
      BigDecimal("5000.00"), "F02AUG03")
    val a = SyntheticPayrollPrep.decomposeBatch(batch, "pop-a").map(_.employeeId)
    val b = SyntheticPayrollPrep.decomposeBatch(batch, "pop-b").map(_.employeeId)
    assert(a != b)
  }

  // ── Archetype assignment ──────────────────────────────────────────────────

  test("assignArchetype returns SEASONALITY for employees with seasonal hire month") {
    val emp = SyntheticPayrollPrep.SyntheticEmployee(
      employeeId = "EMP001", archetype = "", amount = BigDecimal("1000.00"),
      agencyName = "A", fundName = "GF", objCode = "11", programName = "P",
      voucherRef = "F1", voucherDate = "07-01-03",
      hireMonthCalendar = Some(8),    // August = fiscal Q1 start = seasonal signal
      isCorrectionSlot = false
    )
    assert(SyntheticPayrollPrep.assignArchetype(emp) == SyntheticPayrollPrep.SEASONALITY)
  }

  test("assignArchetype returns FRICTION for correction-slot employees") {
    val emp = SyntheticPayrollPrep.SyntheticEmployee(
      employeeId = "EMP002", archetype = "", amount = BigDecimal("1000.00"),
      agencyName = "A", fundName = "GF", objCode = "11", programName = "P",
      voucherRef = "F1", voucherDate = "07-01-03",
      hireMonthCalendar = None,
      isCorrectionSlot = true
    )
    assert(SyntheticPayrollPrep.assignArchetype(emp) == SyntheticPayrollPrep.FRICTION)
  }

  test("assignArchetype returns NO_LOSS for steady employees") {
    val emp = SyntheticPayrollPrep.SyntheticEmployee(
      employeeId = "EMP003", archetype = "", amount = BigDecimal("4000.00"),
      agencyName = "A", fundName = "GF", objCode = "11", programName = "P",
      voucherRef = "F1", voucherDate = "01-15-03",
      hireMonthCalendar = None,
      isCorrectionSlot = false
    )
    assert(SyntheticPayrollPrep.assignArchetype(emp) == SyntheticPayrollPrep.NO_LOSS)
  }

  // ── writeSources format ───────────────────────────────────────────────────

  test("writeSources emits APA expenditure CSV with correct header and 9 columns per row") {
    temp { outDir =>
      val employees = Vector(
        SyntheticPayrollPrep.SyntheticEmployee(
          employeeId = "EMP001", archetype = SyntheticPayrollPrep.NO_LOSS,
          amount = BigDecimal("2500.00"),
          agencyName = "DEPT OF HEALTH",
          fundName = "GENERAL FUND",
          objCode = "1101",
          programName = "ADMINISTRATION",
          voucherRef = "F01JAN",
          voucherDate = "01-15-03",
          hireMonthCalendar = None,
          isCorrectionSlot = false
        ),
        SyntheticPayrollPrep.SyntheticEmployee(
          employeeId = "EMP002", archetype = SyntheticPayrollPrep.SEASONALITY,
          amount = BigDecimal("1500.00"),
          agencyName = "DEPT OF HEALTH",
          fundName = "GENERAL FUND",
          objCode = "1101",
          programName = "ADMINISTRATION",
          voucherRef = "F01AUG",
          voucherDate = "08-15-02",
          hireMonthCalendar = Some(8),
          isCorrectionSlot = false
        )
      )
      val years = Seq(2003)
      val rowsWritten = SyntheticPayrollPrep.writeSources(employees, outDir, years)
      assert(rowsWritten == 2L)
      val file = new File(outDir, "VA_APA_EXP_SYNTHETIC_FY2003.csv")
      assert(file.exists(), s"Expected output file: $file")
      val src = Source.fromFile(file, "UTF-8")
      val lines = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(lines.head.toUpperCase.contains("AGENCY_NAME"), "First line should be header")
      val dataRows = lines.tail
      assert(dataRows.size == 2, s"Expected 2 data rows, got ${dataRows.size}")
      dataRows.foreach { row =>
        val cols = row.split(",", -1)
        assert(cols.length == 9, s"Expected 9 columns in row: $row")
      }
    }
  }

  test("writeSources VENDOR_NAME field holds the synthetic employee ID") {
    temp { outDir =>
      val emp = SyntheticPayrollPrep.SyntheticEmployee(
        employeeId = "PE000000000000000000000000000000000001",
        archetype = SyntheticPayrollPrep.NO_LOSS,
        amount = BigDecimal("1000.00"),
        agencyName = "AGENCY A", fundName = "GF", objCode = "11", programName = "PROG",
        voucherRef = "FV1", voucherDate = "07-01-03",
        hireMonthCalendar = None, isCorrectionSlot = false
      )
      SyntheticPayrollPrep.writeSources(Vector(emp), outDir, Seq(2003))
      val file = new File(outDir, "VA_APA_EXP_SYNTHETIC_FY2003.csv")
      val src = Source.fromFile(file, "UTF-8")
      val rows = try src.getLines().drop(1).filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.nonEmpty)
      val vendorNameCol = rows.head.split(",", -1)(6).trim.stripPrefix("\"").stripSuffix("\"")
      assert(vendorNameCol == "PE000000000000000000000000000000000001")
    }
  }

  // ── writeEmployeeTruth format ─────────────────────────────────────────────

  test("writeEmployeeTruth emits one row per employee with correct columns") {
    temp { outDir =>
      val employees = Vector(
        SyntheticPayrollPrep.SyntheticEmployee(
          employeeId = "EMP001", archetype = SyntheticPayrollPrep.SEASONALITY,
          amount = BigDecimal("1000.00"), agencyName = "A", fundName = "GF",
          objCode = "11", programName = "P", voucherRef = "F1", voucherDate = "07-01-03",
          hireMonthCalendar = Some(8), isCorrectionSlot = false
        )
      )
      val file = new File(outDir, "employee_truth.csv")
      SyntheticPayrollPrep.writeEmployeeTruth(employees, file)
      val src = Source.fromFile(file, "UTF-8")
      val lines = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(lines.head.startsWith("employee_id,"))
      assert(lines.size == 2)
      assert(lines(1).contains("EMP001"))
      assert(lines(1).contains(SyntheticPayrollPrep.SEASONALITY))
    }
  }

  // ── prepare integration smoke ─────────────────────────────────────────────

  test("prepare produces PREP_COMPLETE gate marker and control total file") {
    temp { root =>
      // Build a minimal APA expenditure directory for FY2003
      val expDir = new File(root, "FY 2003 Expenditure")
      expDir.mkdirs()
      // Write a payroll batch CSV with the APA expenditure 9-column format
      val header = "AGENCY_NAME,AMOUNT,FUND_NAME,LOCALITY,OBJECT_NAME,PROGRAM_NAME,VENDOR_NAME,VOUCHER_NUMBER,VOUCHER_DATE\n"
      val row1 = "DEPT OF EDUCATION,120000.00,GENERAL FUND,VIRGINIA,PERSONAL SERVICES,INSTRUCTION,Payroll,F01JUL03,07-15-03\n"
      val row2 = "DEPT OF EDUCATION,80000.00,GENERAL FUND,VIRGINIA,PERSONAL SERVICES,INSTRUCTION,Payroll,F02AUG03,08-15-03\n"
      locally {
        val w = new java.io.FileWriter(new File(expDir, "Expenditures Jul 2003.csv"))
        try w.write(header + row1) finally w.close()
      }
      locally {
        val w = new java.io.FileWriter(new File(expDir, "Expenditures Aug 2003.csv"))
        try w.write(header + row2) finally w.close()
      }
      val outDir = new File(root, "payroll_prep_out")
      SyntheticPayrollPrep.prepare(root, outDir, years = Seq(2003), population = "test")
      assert(new File(outDir, "PREP_COMPLETE").exists(), "PREP_COMPLETE gate marker must be written")
      assert(new File(outDir, "payroll_metrics.csv").exists(), "payroll_metrics.csv must be written")
      assert(new File(outDir, "employee_truth.csv").exists(), "employee_truth.csv must be written")
      assert(new File(outDir, "VA_APA_EXP_SYNTHETIC_FY2003.csv").exists(), "synthetic CSV must be written")
    }
  }
}
