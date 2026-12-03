package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

/**
 * MilmCommodityRankerSpec — tests for the two-level linked drill-down.
 *
 * Tests 1–7 use an in-memory relationships.csv fixture.
 * Test 8 is a live gate against the saved corpus REPORT/ (skipped when absent).
 *
 * Live probe: Lane Construction Corp (006917504), VDOT, FY2013 → FY2014.
 * Expected: NIGP 91327 (Highway Construction) is the top ranked commodity —
 * it was absent in FY2013 ($0) and contributed $139,685,112.57 in FY2014.
 * This is the second-level explanation of the FY2014 spike that MilmReportProbe
 * surfaced at level 1.
 */
class MilmCommodityRankerSpec extends AnyFunSuite {

  private val REPORT_PATH =
    sys.env.getOrElse("VA_REPORT_PATH",
      s"${System.getProperty("user.home")}/workspace/va_fresh_root/output_full/REPORT")

  private val RELATIONSHIPS = s"$REPORT_PATH/relationships.csv"

  // ── Fixture builder ──────────────────────────────────────────────────────────

  private val csvHeader =
    "vendor_id,fiscal_year,event,currency,agency,fund,commodity,contract_id," +
    "amount,rows,absolute_amount,absolute_share_within_event_currency," +
    "contract_status,agency_description,fund_description"

  /** Build a relationships.csv fixture with explicit rows. */
  private def makeCsv(dir: File, rows: Seq[(String,Int,String,BigDecimal)]): File = {
    val f = new File(dir, "relationships.csv")
    val pw = new PrintWriter(f, UTF_8.name())
    try {
      pw.println(csvHeader)
      rows.foreach { case (vid, fy, comm, amt) =>
        pw.println(s"$vid,$fy,COMMITMENT,USD,TestAgency,0000,$comm,0,$amt,1,$amt,1.0,attributed,Test Agency,")
      }
    } finally pw.close()
    f
  }

  private def withTempDir(f: File => Unit): Unit = {
    val dir = Files.createTempDirectory("milm-comm-test-").toFile
    try f(dir)
    finally {
      def del(x: File): Unit = {
        Option(x.listFiles()).getOrElse(Array.empty[File]).foreach(del)
        x.delete()
      }
      del(dir)
    }
  }

  // Fixture: vendor VTEST, FY2013 and FY2014
  // FY2013: NIGP_A=$100, NIGP_B=$200
  // FY2014: NIGP_A=$110 (+$10), NIGP_B=$500 (+$300), NIGP_C=$150 (new, +$150)
  // Expected top commodity by YoY absolute delta: NIGP_B (+$300)
  private val fixtureRows = Seq(
    ("VTEST", 2013, "NIGP_A", BigDecimal("100.00")),
    ("VTEST", 2013, "NIGP_B", BigDecimal("200.00")),
    ("VTEST", 2014, "NIGP_A", BigDecimal("110.00")),
    ("VTEST", 2014, "NIGP_B", BigDecimal("500.00")),
    ("VTEST", 2014, "NIGP_C", BigDecimal("150.00")),
    ("OTHER", 2014, "NIGP_A", BigDecimal("999.00"))   // different vendor — must be excluded
  )

  // ── 1. readVendorYears filters to target vendor and two years only ──────────
  test("readVendorYears returns only rows for the target vendor and two years") {
    withTempDir { dir =>
      val f = makeCsv(dir, fixtureRows)
      val rows = MilmCommodityRanker.readVendorYears(f.getPath, "VTEST", 2014, 2013)
      assert(rows.forall(_.vendorId == "VTEST"))
      assert(rows.forall(r => r.fiscalYear == 2013 || r.fiscalYear == 2014))
      assert(!rows.exists(_.vendorId == "OTHER"))
    }
  }

  // ── 2. toCommodityMetricRows produces one row per commodity code ─────────────
  test("toCommodityMetricRows produces one MetricRow per unique commodity code") {
    withTempDir { dir =>
      val f = makeCsv(dir, fixtureRows)
      val commodityRows = MilmCommodityRanker.readVendorYears(f.getPath, "VTEST", 2014, 2013)
      val metricRows    = MilmCommodityRanker.toCommodityMetricRows(commodityRows, "VTEST", 2014, 2013)
      // 3 unique commodity codes: NIGP_A, NIGP_B, NIGP_C
      assert(metricRows.length == 3, s"expected 3 MetricRows, got ${metricRows.length}")
    }
  }

  // ── 3. Prior-only commodity gets current=0 ───────────────────────────────────
  test("toCommodityMetricRows: commodity absent in selected year has current=0") {
    // Add a commodity present only in 2013
    val rows = fixtureRows :+ ("VTEST", 2013, "NIGP_D", BigDecimal("50.00"))
    withTempDir { dir =>
      val f = makeCsv(dir, rows)
      val commodityRows = MilmCommodityRanker.readVendorYears(f.getPath, "VTEST", 2014, 2013)
      val metricRows    = MilmCommodityRanker.toCommodityMetricRows(commodityRows, "VTEST", 2014, 2013)
      val nigpD = metricRows.find(_.objectCode == "NIGNIGP_D").orElse(
                  metricRows.find(_.objectCode.endsWith("NIGP_D")))
      assert(nigpD.isDefined, s"NIGP_D row must exist; codes: ${metricRows.map(_.objectCode)}")
      assert(nigpD.get.current == BigDecimal(0), "current must be 0 for prior-only commodity")
      assert(nigpD.get.prior == BigDecimal("50.00"))
    }
  }

  // ── 4. New commodity (selected year only) gets prior=0 ──────────────────────
  test("toCommodityMetricRows: commodity new in selected year has prior=0") {
    withTempDir { dir =>
      val f = makeCsv(dir, fixtureRows)
      val commodityRows = MilmCommodityRanker.readVendorYears(f.getPath, "VTEST", 2014, 2013)
      val metricRows    = MilmCommodityRanker.toCommodityMetricRows(commodityRows, "VTEST", 2014, 2013)
      val nigpC = metricRows.find(_.objectCode.endsWith("NIGP_C")).get
      assert(nigpC.prior   == BigDecimal(0),      "new commodity prior must be 0")
      assert(nigpC.current == BigDecimal("150.00"))
    }
  }

  // ── 5. NIGP_B is the top ranked commodity (+$300 delta) ──────────────────────
  test("NIGP_B ranks #1 (delta +$300, largest YoY movement)") {
    withTempDir { dir =>
      val f = makeCsv(dir, fixtureRows)
      val commodityRows = MilmCommodityRanker.readVendorYears(f.getPath, "VTEST", 2014, 2013)
      val metricRows    = MilmCommodityRanker.toCommodityMetricRows(commodityRows, "VTEST", 2014, 2013)
      val top = MilmRanker.rank(metricRows).head
      assert(top.objectCode.endsWith("NIGP_B"),
        s"expected NIGP_B at rank 1, got ${top.objectCode}")
      assert(top.delta == BigDecimal("300.00"))
    }
  }

  // ── 6. probe returns Right for valid vendor+years ────────────────────────────
  test("probe returns Right for a valid vendor with two years of data") {
    withTempDir { dir =>
      val f = makeCsv(dir, fixtureRows)
      val result = MilmCommodityRanker.probe(f.getPath, "VTEST", 2014, 2013)
      assert(result.isRight, s"expected Right, got $result")
    }
  }

  // ── 7. probe drill-down ties back exactly ────────────────────────────────────
  test("probe drill-down: slice sum equals parent MetricRow current amount (exact)") {
    withTempDir { dir =>
      val f = makeCsv(dir, fixtureRows)
      val (_, dd) = MilmCommodityRanker.probe(f.getPath, "VTEST", 2014, 2013)
        .getOrElse(fail("probe failed"))
      assert(dd.tieback,
        s"tie-back failed: sliceSum=${dd.sliceSum} parentAmount=${dd.parentAmount}")
    }
  }

  // ── 8. LIVE GATE: two-level drill-down on Lane Construction FY2013→FY2014 ────
  // Level 1 (MilmReportProbe): FY2014 is top ranked year (delta +$159.8M) ✓ (prior test)
  // Level 2 (this test): NIGP 91327 (Highway Construction) is top ranked commodity
  //   — it was $0 in FY2013 and $139,685,112.57 in FY2014
  test("LIVE GATE: Lane Construction FY2014 — NIGP 91327 (Highway Construction) top commodity") {
    assume(new java.io.File(RELATIONSHIPS).isFile,
      s"Skipping: $RELATIONSHIPS not found — run full corpus first")

    val (ranked, dd) = MilmCommodityRanker.probe(RELATIONSHIPS, "006917504", 2014, 2013)
      .getOrElse(fail("commodity probe failed for 006917504 FY2013/2014"))

    // NIGP 91327 (Highway Construction) was absent in FY2013 and contributed $139.7M in FY2014
    assert(ranked.head.objectCode == "NIGP91327",
      s"Expected NIGP91327 at rank 1, got: ${ranked.head.objectCode}")
    assert(ranked.head.delta > BigDecimal(100000000),
      s"Expected delta > 100M for NIGP91327, got: ${ranked.head.delta}")
    assert(dd.tieback,
      s"Tie-back failed: sliceSum=${dd.sliceSum} parentAmount=${dd.parentAmount}")

    // Report the full two-level ranking for evidence
    info("Two-level MILM drill-down: Lane Construction Corp (006917504), VDOT")
    info("Level 1: FY2013→FY2014 committed_amount delta = +$159,784,820 (rank 1 from MilmReportProbe)")
    info("Level 2: commodity breakdown FY2013→FY2014:")
    ranked.take(5).foreach { r =>
      info(s"  rank=${r.rank} ${r.objectCode}  delta=${r.delta.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")
    }
    if (ranked.length > 5)
      info(s"  ... (${ranked.length - 5} more commodity codes)")
  }
}
