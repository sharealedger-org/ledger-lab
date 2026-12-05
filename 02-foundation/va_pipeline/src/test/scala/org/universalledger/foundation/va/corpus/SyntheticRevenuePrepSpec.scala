package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite
import scala.io.Source

/**
 * Tests for SyntheticRevenuePrep (Populations B + C — synthetic tax remitters
 * and deed transactors).
 *
 * Contract being tested:
 *   1. aggregateRevenueBatches parses APA revenue CSV rows filtered by SOURCE_TYPE
 *      and high-signal SOURCE values; each batch key is (AGENCY × SOURCE × YYYY-MM).
 *   2. decomposeBatch splits a batch total into N synthetic remitters whose
 *      amounts sum to the batch total (tolerance 0.01).
 *   3. assignArchetype assigns SEASONALITY / FRICTION / NO_LOSS / COMMITMENT_MISLEADS
 *      based on deposit-date month signals.
 *   4. writeSources emits one APA revenue CSV per year with correct column count.
 *   5. writeTruth emits one row per synthetic remitter.
 *   6. Control: sum(remitter amounts per SOURCE × MONTH) = real aggregate (tolerance 0.01).
 */
class SyntheticRevenuePrepSpec extends AnyFunSuite {

  private def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("rev-prep-test-").toFile
    def remove(x: File): Unit = {
      if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove)
      Files.delete(x.toPath)
    }
    try f(d) finally remove(d)
  }

  // ── Revenue row filtering ─────────────────────────────────────────────────

  test("isHighSignalSource returns true for target tax instruments") {
    assert(SyntheticRevenuePrep.isHighSignalSource("EMPLOYER WITHHOLDING TAXES"))
    assert(SyntheticRevenuePrep.isHighSignalSource("ESTIMATED INCOME TAX"))
    assert(SyntheticRevenuePrep.isHighSignalSource("MOTOR VEHICLE RENTAL TAX"))
    assert(SyntheticRevenuePrep.isHighSignalSource("DEEDS OF CONVEYANCE"))
    assert(SyntheticRevenuePrep.isHighSignalSource("RECORDING DEEDS & CONTRACTS"))
    assert(SyntheticRevenuePrep.isHighSignalSource("DEEDS OF TRUST"))
  }

  test("isHighSignalSource returns false for non-target sources") {
    assert(!SyntheticRevenuePrep.isHighSignalSource("SALES TAX"))
    assert(!SyntheticRevenuePrep.isHighSignalSource("FEES"))
    assert(!SyntheticRevenuePrep.isHighSignalSource(""))
  }

  test("downloaded tax labels map to classes while deposit batches retain the original labels") {
    val expected = Vector(
      "INDIVIDUAL INCOME TAX" -> "individual_income",
      "ESTIMATED INCOME TAX - 2006" -> "individual_estimated_income",
      "ESTIMATED INCOME TAX - 2007" -> "individual_estimated_income",
      "ESTIMATED CORPORATE INCOME TAX PAYMENTS" -> "corporate_income",
      "GENERAL STATE SALES AND USE TAX" -> "sales_and_use",
      "INDIVIDUAL INCOME TAX WITHHELD-STATE EMPLOYEES" -> "employer_withholding")
    val rows = expected.zipWithIndex.map { case ((label, kind), index) =>
      assert(SyntheticRevenuePrep.remitterClass(label).contains(kind))
      SyntheticRevenuePrep.RevenueRow("A", (index + 1).toString, "GF", "TAXES", label, "03-01-07")
    }
    val batches = SyntheticRevenuePrep.aggregateRevenueBatches(rows)
    assert(batches.map(b => b.source -> b.total) ==
      rows.map(r => r.source -> BigDecimal(r.amount)))
    val remitters = batches.flatMap(SyntheticRevenuePrep.decomposeBatch(_, "class-fixture"))
    assert(SyntheticRevenuePrep.checkControlTotals(batches, remitters).isEmpty)
  }

  // ── Batch aggregation ─────────────────────────────────────────────────────

  test("aggregateRevenueBatches groups by agency × source × month") {
    val rows = Vector(
      SyntheticRevenuePrep.RevenueRow("DEPT OF TAX", "1000.00", "GENERAL FUND", "TAXES", "EMPLOYER WITHHOLDING TAXES", "07-15-03"),
      SyntheticRevenuePrep.RevenueRow("DEPT OF TAX", "2000.00", "GENERAL FUND", "TAXES", "EMPLOYER WITHHOLDING TAXES", "07-30-03"),
      SyntheticRevenuePrep.RevenueRow("DEPT OF TAX", "3000.00", "GENERAL FUND", "TAXES", "EMPLOYER WITHHOLDING TAXES", "08-15-03"),
      SyntheticRevenuePrep.RevenueRow("OTHER AGENCY", "500.00", "GENERAL FUND", "TAXES", "EMPLOYER WITHHOLDING TAXES", "07-15-03")
    )
    val batches = SyntheticRevenuePrep.aggregateRevenueBatches(rows)
    // 3 distinct batch keys: (TAX/EWT/Jul), (TAX/EWT/Aug), (OTHER/EWT/Jul)
    assert(batches.size == 3, s"Expected 3 batches, got ${batches.size}")
    val julTax = batches.find(b => b.agencyName == "DEPT OF TAX" && b.month == 7).get
    assert(julTax.total == BigDecimal("3000.00"))
  }

  test("aggregateRevenueBatches skips rows with non-high-signal SOURCE") {
    val rows = Vector(
      SyntheticRevenuePrep.RevenueRow("AGENCY", "1000.00", "GF", "TAXES", "EMPLOYER WITHHOLDING TAXES", "07-01-03"),
      SyntheticRevenuePrep.RevenueRow("AGENCY", "2000.00", "GF", "FEES",  "TUITION",                   "07-01-03"),
      SyntheticRevenuePrep.RevenueRow("AGENCY", "3000.00", "GF", "TAXES", "SALES TAX",                 "07-01-03")
    )
    val batches = SyntheticRevenuePrep.aggregateRevenueBatches(rows)
    assert(batches.size == 1, s"Expected 1 high-signal batch, got ${batches.size}")
    assert(batches.head.total == BigDecimal("1000.00"))
  }

  // ── Batch decomposition ───────────────────────────────────────────────────

  test("decomposeBatch produces remitters whose amounts sum to batch total") {
    val batch = SyntheticRevenuePrep.RevenueBatch(
      "DEPT OF TAX", "GENERAL FUND", "EMPLOYER WITHHOLDING TAXES", 2003, 7,
      BigDecimal("150000.00")
    )
    val remitters = SyntheticRevenuePrep.decomposeBatch(batch, population = "test-pop")
    assert(remitters.nonEmpty)
    val sumAmts = remitters.map(_.amount).sum
    assert((sumAmts - BigDecimal("150000.00")).abs <= BigDecimal("0.01"),
      s"Remitter amounts $sumAmts do not sum to batch total 150000.00")
  }

  test("decomposeBatch produces at least 1 remitter for any positive total") {
    val batch = SyntheticRevenuePrep.RevenueBatch("A", "GF", "DEEDS OF CONVEYANCE", 2003, 7, BigDecimal("1.00"))
    assert(SyntheticRevenuePrep.decomposeBatch(batch, "pop").nonEmpty)
  }

  test("decomposeBatch remitter IDs are deterministic") {
    val batch = SyntheticRevenuePrep.RevenueBatch("A", "GF", "EMPLOYER WITHHOLDING TAXES", 2003, 8, BigDecimal("5000.00"))
    val a = SyntheticRevenuePrep.decomposeBatch(batch, "pop-a").map(_.remitterId)
    val b = SyntheticRevenuePrep.decomposeBatch(batch, "pop-a").map(_.remitterId)
    assert(a == b)
  }

  // ── Archetype assignment ──────────────────────────────────────────────────

  test("assignArchetype returns SEASONALITY for summer deed transactions") {
    val remitter = SyntheticRevenuePrep.SyntheticRemitter(
      remitterId = "R001", archetype = "",
      amount = BigDecimal("5000.00"),
      agencyName = "DEPT", fundName = "GF",
      source = "DEEDS OF CONVEYANCE",
      depositDate = "07-15-03",
      depositMonth = 7,   // July = fiscal Q1 = summer = SEASONALITY for deeds
      isAmendment = false
    )
    assert(SyntheticRevenuePrep.assignArchetype(remitter) == SyntheticRevenuePrep.SEASONALITY)
  }

  test("assignArchetype returns FRICTION for amendment rows") {
    val remitter = SyntheticRevenuePrep.SyntheticRemitter(
      remitterId = "R002", archetype = "",
      amount = BigDecimal("100.00"),
      agencyName = "DEPT", fundName = "GF",
      source = "EMPLOYER WITHHOLDING TAXES",
      depositDate = "03-15-03",
      depositMonth = 3,
      isAmendment = true
    )
    assert(SyntheticRevenuePrep.assignArchetype(remitter) == SyntheticRevenuePrep.FRICTION)
  }

  test("assignArchetype returns NO_LOSS for steady withholding remitters") {
    val remitter = SyntheticRevenuePrep.SyntheticRemitter(
      remitterId = "R003", archetype = "",
      amount = BigDecimal("5000.00"),
      agencyName = "DEPT", fundName = "GF",
      source = "EMPLOYER WITHHOLDING TAXES",
      depositDate = "11-15-03",
      depositMonth = 11,
      isAmendment = false
    )
    assert(SyntheticRevenuePrep.assignArchetype(remitter) == SyntheticRevenuePrep.NO_LOSS)
  }

  // ── writeSources ──────────────────────────────────────────────────────────

  test("writeSources emits APA revenue CSV with 7-column header and data rows") {
    temp { outDir =>
      val remitter = SyntheticRevenuePrep.SyntheticRemitter(
        remitterId = "RS0001", archetype = SyntheticRevenuePrep.NO_LOSS,
        amount = BigDecimal("1200.00"),
        agencyName = "DEPT OF TAXATION",
        fundName = "GENERAL FUND",
        source = "EMPLOYER WITHHOLDING TAXES",
        depositDate = "07-15-03",
        depositMonth = 7,
        isAmendment = false
      )
      val rowsWritten = SyntheticRevenuePrep.writeSources(Vector(remitter), outDir, Seq(2003))
      assert(rowsWritten == 1L)
      val file = new File(outDir, "VA_APA_REV_SYNTHETIC_FY2003.csv")
      assert(file.exists())
      val src = Source.fromFile(file, "UTF-8")
      val lines = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(lines.head.toUpperCase.contains("AGENCY_NAME"))
      val headerCols = lines.head.split(",", -1)
      assert(headerCols.length == 7, s"Expected 7 header columns, got ${headerCols.length}")
      val dataRow = lines.tail.head.split(",", -1)
      assert(dataRow.length == 7, s"Expected 7 data columns, got ${dataRow.length}")
    }
  }

  // ── writeTruth ────────────────────────────────────────────────────────────

  test("writeTruth emits header and one row per remitter") {
    temp { outDir =>
      val remitter = SyntheticRevenuePrep.SyntheticRemitter(
        remitterId = "RS0001", archetype = SyntheticRevenuePrep.SEASONALITY,
        amount = BigDecimal("1200.00"), agencyName = "A", fundName = "GF",
        source = "DEEDS OF CONVEYANCE", depositDate = "07-15-03", depositMonth = 7,
        isAmendment = false
      )
      val f = new File(outDir, "remitter_truth.csv")
      SyntheticRevenuePrep.writeTruth(Vector(remitter), f)
      val src = Source.fromFile(f, "UTF-8")
      val lines = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(lines.head.startsWith("remitter_id,"))
      assert(lines.size == 2)
      assert(lines(1).contains("RS0001"))
      assert(lines(1).contains(SyntheticRevenuePrep.SEASONALITY))
    }
  }

  // ── prepare integration smoke ─────────────────────────────────────────────

  test("prepare produces PREP_COMPLETE gate marker and control files") {
    temp { root =>
      val revDir = new File(root, "FY 2003 Revenue")
      revDir.mkdirs()
      val header = "AGENCY_NAME,AMOUNT,FUND_NAME,LOCALITY,SOURCE_TYPE,SOURCE,DEPOSIT_DATE\n"
      val row1 = "DEPT OF TAXATION,500000.00,GENERAL FUND,VIRGINIA,TAXES,EMPLOYER WITHHOLDING TAXES,07-15-03\n"
      val row2 = "DEPT OF TAXATION,300000.00,GENERAL FUND,VIRGINIA,TAXES,EMPLOYER WITHHOLDING TAXES,08-15-03\n"
      val row3 = "DEPT OF TAXATION,200000.00,GENERAL FUND,VIRGINIA,TAXES,DEEDS OF CONVEYANCE,07-01-03\n"
      locally {
        val w = new java.io.FileWriter(new File(revDir, "Revenues Jul 2003.csv"))
        try w.write(header + row1 + row3) finally w.close()
      }
      locally {
        val w = new java.io.FileWriter(new File(revDir, "Revenues Aug 2003.csv"))
        try w.write(header + row2) finally w.close()
      }
      val outDir = new File(root, "rev_prep_out")
      SyntheticRevenuePrep.prepare(root, outDir, years = Seq(2003), population = "test")
      assert(new File(outDir, "PREP_COMPLETE").exists(), "PREP_COMPLETE must be written")
      assert(new File(outDir, "tax_metrics.csv").exists(), "tax_metrics.csv must be written")
      assert(new File(outDir, "remitter_truth.csv").exists(), "remitter_truth.csv must be written")
      assert(new File(outDir, "VA_APA_REV_SYNTHETIC_FY2003.csv").exists(), "synthetic CSV must be written")
    }
  }
}
