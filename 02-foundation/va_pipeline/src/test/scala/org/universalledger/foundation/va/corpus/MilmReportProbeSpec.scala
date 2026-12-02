package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

/**
 * MilmReportProbeSpec — tests for MilmReportProbe.
 *
 * Tests 1–8 use a small in-memory CSV fixture (no REPORT/ dependency).
 * Test 9 is a live gate against the saved corpus REPORT/ (skipped when the file
 * is not present — safe to run in CI and in sessions without the full corpus).
 *
 * Live probe vendor: 006917504 (10-year commitment history, FY2006–FY2016,
 * dramatic spike FY2013→FY2014: $48M → $208M).
 */
class MilmReportProbeSpec extends AnyFunSuite {

  private val REPORT_PATH =
    sys.env.getOrElse("VA_REPORT_PATH",
      s"${System.getProperty("user.home")}/workspace/va_fresh_root/output_full/REPORT")

  private val AIM_MOVEMENTS = s"$REPORT_PATH/aim_movements.csv"

  // ── Fixture builder ──────────────────────────────────────────────────────────

  private val csvHeader =
    "vendor_id,fiscal_year,cutoff,feature_version,attributed,currency," +
    "po_count,max_monthly_agencies,max_monthly_classes,committed_amount," +
    "annual_distinct_agencies,annual_distinct_classes,signed_direct_po_count,signed_direct_po_amount"

  private def makeAimCsv(dir: File, rows: Seq[(String,Int,BigDecimal,Int,Int,Boolean)]): File = {
    val f = new File(dir, "aim_movements.csv")
    val pw = new PrintWriter(f, UTF_8.name())
    try {
      pw.println(csvHeader)
      rows.foreach { case (vid, fy, amt, po, ag, att) =>
        pw.println(s"$vid,$fy,${fy}-06-30,legacy_v1,$att,USD,$po,$ag,2,$amt,1,2,$po,$amt")
      }
    } finally pw.close()
    f
  }

  private def withTempDir(f: File => Unit): Unit = {
    val dir = Files.createTempDirectory("milm-probe-test-").toFile
    try f(dir)
    finally {
      def del(x: File): Unit = {
        Option(x.listFiles()).getOrElse(Array.empty[File]).foreach(del)
        x.delete()
      }
      del(dir)
    }
  }

  // ── Fixture rows for vendor "TESTV001" ──────────────────────────────────────
  // FY2010: $100K  FY2011: $110K  FY2012: $500K  FY2013: $520K
  // Year-over-year deltas: 2011→+$10K, 2012→+$390K (top), 2013→+$20K
  private val fixtureRows = Seq(
    ("TESTV001", 2010, BigDecimal("100000.00"), 10, 1, true),
    ("TESTV001", 2011, BigDecimal("110000.00"), 11, 1, true),
    ("TESTV001", 2012, BigDecimal("500000.00"), 50, 1, true),
    ("TESTV001", 2013, BigDecimal("520000.00"), 52, 1, true),
    ("OTHERV",   2010, BigDecimal("999.00"),    1,  1, false)  // other vendor — must be filtered
  )

  // ── 1. readVendor returns only the target vendor's rows ───────────────────
  test("readVendor filters to the requested vendor only") {
    withTempDir { dir =>
      val f = makeAimCsv(dir, fixtureRows)
      val rows = MilmReportProbe.readVendor(f.getPath, "TESTV001")
      assert(rows.length == 4, s"expected 4 rows, got ${rows.length}")
      assert(rows.forall(_.vendorId == "TESTV001"))
    }
  }

  // ── 2. readVendor returns rows sorted by fiscal year ────────────────────────
  test("readVendor returns rows sorted ascending by fiscal year") {
    withTempDir { dir =>
      val shuffled = fixtureRows.reverse
      val f = makeAimCsv(dir, shuffled)
      val rows = MilmReportProbe.readVendor(f.getPath, "TESTV001")
      val years = rows.map(_.fiscalYear)
      assert(years == years.sorted, s"years not sorted: $years")
    }
  }

  // ── 3. toMetricRows produces (n-1) rows for n years ─────────────────────────
  test("toMetricRows produces (years - 1) MetricRows") {
    withTempDir { dir =>
      val f = makeAimCsv(dir, fixtureRows)
      val aimRows    = MilmReportProbe.readVendor(f.getPath, "TESTV001")
      val metricRows = MilmReportProbe.toMetricRows(aimRows)
      assert(metricRows.length == 3, s"expected 3 MetricRows for 4 years, got ${metricRows.length}")
    }
  }

  // ── 4. FY2012 row has the largest delta ─────────────────────────────────────
  test("FY2012 year-over-year step is the top ranked metric (delta +390K)") {
    withTempDir { dir =>
      val f = makeAimCsv(dir, fixtureRows)
      val aimRows    = MilmReportProbe.readVendor(f.getPath, "TESTV001")
      val metricRows = MilmReportProbe.toMetricRows(aimRows)
      val topId      = MilmRanker.topMetricId(metricRows)
      assert(topId.contains("2012"), s"top metricId should reference 2012, got: $topId")
    }
  }

  // ── 5. probe returns Right for a vendor with 2+ years ───────────────────────
  test("probe returns Right for a valid multi-year vendor") {
    withTempDir { dir =>
      val f = makeAimCsv(dir, fixtureRows)
      val result = MilmReportProbe.probe(f.getPath, "TESTV001")
      assert(result.isRight, s"expected Right, got: $result")
    }
  }

  // ── 6. probe drill-down ties back exactly ───────────────────────────────────
  test("probe drill-down: slice sum equals parent MetricRow current amount (exact)") {
    withTempDir { dir =>
      val f = makeAimCsv(dir, fixtureRows)
      val (_, dd) = MilmReportProbe.probe(f.getPath, "TESTV001").getOrElse(fail("probe failed"))
      assert(dd.tieback, s"tie-back failed: sliceSum=${dd.sliceSum} parentAmount=${dd.parentAmount}")
      assert(dd.sliceSum == dd.parentAmount)
    }
  }

  // ── 7. probe returns Left for a vendor with only 1 year ──────────────────────
  test("probe returns Left when vendor has only 1 year of data") {
    withTempDir { dir =>
      val singleYear = Seq(("ONEYR", 2010, BigDecimal("50000.00"), 5, 1, true))
      val f = makeAimCsv(dir, singleYear)
      val result = MilmReportProbe.probe(f.getPath, "ONEYR")
      assert(result.isLeft, "single-year vendor should return Left")
    }
  }

  // ── 8. probe returns Left for an unknown vendor ───────────────────────────────
  test("probe returns Left for an unknown vendor ID") {
    withTempDir { dir =>
      val f = makeAimCsv(dir, fixtureRows)
      val result = MilmReportProbe.probe(f.getPath, "NOBODY")
      assert(result.isLeft, "unknown vendor should return Left")
    }
  }

  // ── 9. Live gate: real corpus REPORT/ probe ─────────────────────────────────
  // Skipped when aim_movements.csv is not present (CI, pre-corpus sessions).
  test("LIVE GATE: vendor 006917504 — FY2014 is the top ranked year (delta +$160M)") {
    assume(new java.io.File(AIM_MOVEMENTS).isFile,
      s"Skipping: $AIM_MOVEMENTS not found — run full corpus first")

    val (ranked, dd) = MilmReportProbe.probe(AIM_MOVEMENTS, "006917504")
      .getOrElse(fail("probe failed for vendor 006917504"))

    // FY2014 commitment jumped from ~$48M to ~$208M (+$160M) — largest year-over-year step
    assert(ranked.head.metricId.contains("2014"),
      s"Expected FY2014 as top ranked year, got: ${ranked.head.metricId}")
    assert(ranked.head.delta > BigDecimal(100000000),
      s"Expected delta > 100M for FY2014, got: ${ranked.head.delta}")
    assert(dd.tieback,
      s"Tie-back failed: sliceSum=${dd.sliceSum} parentAmount=${dd.parentAmount}")

    // Report the full ranking for evidence
    info(s"Vendor 006917504 — ranked year-over-year steps:")
    ranked.foreach { r =>
      info(s"  rank=${r.rank} metricId=${r.metricId} delta=${r.delta.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")
    }
  }
}
