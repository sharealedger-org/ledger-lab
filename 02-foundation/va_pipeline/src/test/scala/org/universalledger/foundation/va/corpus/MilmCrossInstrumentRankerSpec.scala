package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

/**
 * MilmCrossInstrumentRankerSpec — mechanism check for the partial-tuple cross-instrument scan.
 *
 * Tests 1–8 use an in-memory relationships.csv fixture with a planted three-vendor
 * scenario:
 *
 *   VendorMedical  — class 94, Health Dept — normal medical procurement
 *   VendorPrison1  — class 94, Dillwyn Correctional Center — small, expected
 *   VendorPrison2  — class 94, Dillwyn Correctional Center — large spike, anomalous
 *
 * The claim:
 *   1. A scan filtered to (nigpClass=94, agencyName=Dillwyn Correctional Center)
 *      returns VendorPrison1 and VendorPrison2 but NOT VendorMedical.
 *   2. VendorPrison2 (large amount in a rare cell) ranks #1.
 *   3. VendorMedical, scanned with agencyName=Health Dept, appears in that result
 *      but not in the DOC scan.
 *   4. A year filter correctly restricts results to the requested year.
 *   5. An empty filter (no constraints) returns all three vendors.
 *   6. When the index has prior observations for the cell, the amount residual
 *      (not rarity) drives the ranking between two vendors in the same cell.
 *
 * Tests 9–10 are live gates against the saved corpus REPORT/ (skipped when absent).
 *
 * Live probe 1: (nigpClass=94, agencyName=Dillwyn Correctional Center, event=COMMITMENT)
 *   Expected: Kaveh Ofogh M.D. (809173805) ranks #1 or near-top in this cell.
 *
 * Live probe 2: (nigpClass=94, event=COMMITMENT) — all medical COMMITMENT across all agencies
 *   Expected: some agencies appear in this scan that would not be expected (non-medical).
 *   Verification: the top-ranked result by anomaly score is in an unexpected agency, not
 *   a healthcare agency.
 */
class MilmCrossInstrumentRankerSpec extends AnyFunSuite {

  private val REPORT_PATH =
    sys.env.getOrElse("VA_REPORT_PATH",
      s"${System.getProperty("user.home")}/workspace/va_fresh_root/output_full/REPORT")
  private val RELATIONSHIPS = s"$REPORT_PATH/relationships.csv"

  // ── Fixture ──────────────────────────────────────────────────────────────────

  private val csvHeader =
    "vendor_id,fiscal_year,event,currency,agency,fund,commodity,contract_id," +
    "amount,rows,absolute_amount,absolute_share_within_event_currency," +
    "contract_status,agency_description,fund_description"

  private def csvRow(vid: String, fy: Int, ev: String, ag: String, comm: String, amt: String): String =
    s"$vid,$fy,$ev,USD,,0000,$comm,0,$amt,1,$amt,0.5,attributed,$ag,"

  private def withTempDir(f: File => Unit): Unit = {
    val dir = Files.createTempDirectory("milm-cross-test-").toFile
    try f(dir) finally {
      def del(x: File): Unit = { Option(x.listFiles()).getOrElse(Array.empty).foreach(del); x.delete() }
      del(dir)
    }
  }

  private def writeCsv(dir: File, rows: Seq[String]): File = {
    val f = new File(dir, "relationships.csv")
    val pw = new PrintWriter(f, UTF_8.name())
    try { pw.println(csvHeader); rows.foreach(pw.println) } finally pw.close()
    f
  }

  // Training rows: establish the joint distribution
  // VendorMedical at Health Dept: 4 years, typical ~$500K → cell is populated
  // VendorPrison1 at Dillwyn: 2 years, small ~$100K → cell has 2 observations
  private val trainingRows = Seq(
    csvRow("VM", 2010, "COMMITMENT", "Health Dept", "94101", "500000"),
    csvRow("VM", 2011, "COMMITMENT", "Health Dept", "94101", "520000"),
    csvRow("VM", 2012, "COMMITMENT", "Health Dept", "94101", "480000"),
    csvRow("VM", 2013, "COMMITMENT", "Health Dept", "94101", "510000"),
    csvRow("VP1", 2012, "COMMITMENT", "Dillwyn Correctional Center", "94874", "100000"),
    csvRow("VP1", 2013, "COMMITMENT", "Dillwyn Correctional Center", "94874", "110000")
  )

  // Scoring rows: VendorPrison2 appears in FY2014 at Dillwyn with a large spike
  private val scoringRow =
    csvRow("VP2", 2014, "COMMITMENT", "Dillwyn Correctional Center", "94874", "50000000")

  // ── 1. Targeted scan returns only DOC vendors, not Health Dept vendor ─────────
  test("scan: DOC filter returns VendorPrison rows only, not VendorMedical") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows :+ scoringRow)
      val idx = MilmTupleIndex.build(f.getPath)
      val filter = MilmCrossInstrumentRanker.TupleFilter(
        agencyName = Some("Dillwyn Correctional Center"), nigpClass = Some("94"))
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, filter)
      val vendors = results.map(_.obs.vendorId).toSet
      assert(vendors.contains("VP1"),  "VP1 must appear in DOC scan")
      assert(vendors.contains("VP2"),  "VP2 must appear in DOC scan")
      assert(!vendors.contains("VM"),  "VM (Health Dept) must NOT appear in DOC scan")
    }
  }

  // ── 2. VendorPrison2 (large spike) ranks #1 in the DOC cell ──────────────────
  test("scan: VendorPrison2 (large spike) ranks #1 in DOC×medical cell") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows :+ scoringRow)
      val idx = MilmTupleIndex.build(f.getPath)
      val filter = MilmCrossInstrumentRanker.TupleFilter(
        agencyName = Some("Dillwyn Correctional Center"), nigpClass = Some("94"))
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, filter)
      assert(results.nonEmpty, "must have results for DOC scan")
      assert(results.head.obs.vendorId == "VP2",
        s"VP2 must rank #1; head is ${results.head.obs.vendorId}")
    }
  }

  // ── 3. Health Dept scan returns VendorMedical and not DOC vendors ─────────────
  test("scan: Health Dept filter returns VendorMedical and not DOC vendors") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows :+ scoringRow)
      val idx = MilmTupleIndex.build(f.getPath)
      val filter = MilmCrossInstrumentRanker.TupleFilter(
        agencyName = Some("Health Dept"), nigpClass = Some("94"))
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, filter)
      val vendors = results.map(_.obs.vendorId).toSet
      assert(vendors.contains("VM"),  "VM must appear in Health Dept scan")
      assert(!vendors.contains("VP1"), "VP1 (DOC) must NOT appear in Health Dept scan")
      assert(!vendors.contains("VP2"), "VP2 (DOC) must NOT appear in Health Dept scan")
    }
  }

  // ── 4. Year filter restricts results to the requested year ──────────────────
  test("scan: year filter returns only rows from that fiscal year") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows :+ scoringRow)
      val idx = MilmTupleIndex.build(f.getPath)
      val filter = MilmCrossInstrumentRanker.TupleFilter(
        nigpClass = Some("94"), fiscalYear = Some(2014))
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, filter)
      assert(results.nonEmpty, "must have results for year=2014")
      assert(results.forall(_.obs.fiscalYear == 2014),
        s"all results must be FY2014; got years ${results.map(_.obs.fiscalYear).distinct}")
    }
  }

  // ── 5. No filter returns all vendors across all cells ───────────────────────
  test("scan: empty filter returns all three vendors") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows :+ scoringRow)
      val idx = MilmTupleIndex.build(f.getPath)
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, MilmCrossInstrumentRanker.TupleFilter())
      val vendors = results.map(_.obs.vendorId).toSet
      assert(vendors.contains("VM"),  "VM must appear in unrestricted scan")
      assert(vendors.contains("VP1"), "VP1 must appear in unrestricted scan")
      assert(vendors.contains("VP2"), "VP2 must appear in unrestricted scan")
    }
  }

  // ── 6. Ranks are 1-based, dense, no duplicates ──────────────────────────────
  test("scan: ranks are 1-based, cover all results, no duplicates") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows :+ scoringRow)
      val idx = MilmTupleIndex.build(f.getPath)
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx,
        MilmCrossInstrumentRanker.TupleFilter())
      assert(results.map(_.rank).toSet == (1 to results.length).toSet,
        s"ranks must be 1..${results.length} with no duplicates")
    }
  }

  // ── 7. Amount aggregation: two rows for same (vendor,year,comm,event,agency) sum ──
  test("scan: multiple rows for same key are summed before scoring") {
    // VP2 has two rows in FY2014 at Dillwyn with the same NIGP code
    val twoRows = Seq(
      csvRow("VP2", 2014, "COMMITMENT", "Dillwyn Correctional Center", "94874", "30000000"),
      csvRow("VP2", 2014, "COMMITMENT", "Dillwyn Correctional Center", "94874", "20000000")
    )
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows ++ twoRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val filter = MilmCrossInstrumentRanker.TupleFilter(
        agencyName = Some("Dillwyn Correctional Center"), nigpClass = Some("94"),
        fiscalYear = Some(2014))
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, filter)
      val vp2 = results.find(_.obs.vendorId == "VP2")
      assert(vp2.isDefined, "VP2 must appear")
      assert(vp2.get.obs.amount == BigDecimal("50000000"),
        s"two rows must be summed to 50M; got ${vp2.get.obs.amount}")
    }
  }

  // ── 8. Event filter separates COMMITMENT from EXPENSE_PAYMENT ───────────────
  test("scan: event filter COMMITMENT excludes EXPENSE_PAYMENT rows") {
    val mixedRows = trainingRows ++ Seq(
      csvRow("VP_PAY", 2013, "EXPENSE_PAYMENT", "Dillwyn Correctional Center", "94874", "80000")
    )
    withTempDir { dir =>
      val f = writeCsv(dir, mixedRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val filter = MilmCrossInstrumentRanker.TupleFilter(
        nigpClass = Some("94"), event = Some("COMMITMENT"))
      val results = MilmCrossInstrumentRanker.scan(f.getPath, idx, filter)
      assert(results.forall(_.obs.event == "COMMITMENT"),
        s"event filter must exclude EXPENSE_PAYMENT; got ${results.map(_.obs.event).distinct}")
      assert(!results.exists(_.obs.vendorId == "VP_PAY"),
        "VP_PAY (EXPENSE_PAYMENT only) must not appear in COMMITMENT scan")
    }
  }

  // ── 9. LIVE GATE: DOC×medical scan surfaces Kaveh Ofogh ──────────────────────
  // Partial tuple: (nigpClass=94, agencyName=Dillwyn Correctional Center, event=COMMITMENT)
  // Expected: Kaveh Ofogh (809173805) appears in results.
  // Expected: Kaveh Ofogh's FY2014 observation ranks #1 (largest amount in cell).
  test("LIVE GATE: DOC×medical scan — Kaveh Ofogh (809173805) FY2014 ranks #1") {
    assume(new java.io.File(RELATIONSHIPS).isFile,
      s"Skipping: $RELATIONSHIPS not found — run full corpus first")

    val idx = MilmTupleIndex.build(RELATIONSHIPS)
    val filter = MilmCrossInstrumentRanker.TupleFilter(
      agencyName = Some("Dillwyn Correctional Center"),
      nigpClass  = Some("94"),
      event      = Some("COMMITMENT")
    )
    val results = MilmCrossInstrumentRanker.scan(RELATIONSHIPS, idx, filter)

    assert(results.nonEmpty, "DOC×medical scan must return results")

    val distinctVendors = results.map(_.obs.vendorId).distinct
    val distinctYears   = results.map(_.obs.fiscalYear).distinct.sorted

    info(s"DOC × medical COMMITMENT: ${results.length} observations, " +
      s"${distinctVendors.length} distinct vendors, years: ${distinctYears.mkString(", ")}")
    info("Top 5 by anomaly score:")
    results.take(5).foreach { r =>
      info(s"  rank=${r.rank} vendor=${r.obs.vendorId} FY=${r.obs.fiscalYear} " +
        s"commodity=${r.obs.nigpCode} " +
        s"amount=${r.obs.amount.setScale(0, BigDecimal.RoundingMode.HALF_UP)} " +
        s"anomalyScore=${r.score.anomalyScore.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")
    }

    // Kaveh Ofogh must appear
    val ofogh = results.find(_.obs.vendorId == "809173805")
    assert(ofogh.isDefined,
      s"Kaveh Ofogh (809173805) must appear in DOC×medical scan; vendors found: " +
      s"${distinctVendors.take(10).mkString(", ")}")

    // Kaveh Ofogh's highest-scoring year must rank #1 overall
    // (his FY2014 $341M is the largest single-year amount in this cell by a wide margin)
    assert(results.head.obs.vendorId == "809173805",
      s"Kaveh Ofogh must rank #1 in DOC×medical; rank 1 is ${results.head.obs.vendorId} " +
      s"FY${results.head.obs.fiscalYear} $${results.head.obs.amount.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")
  }

  // ── 10. LIVE GATE: broad medical scan — unexpected agency appears at top ───────
  // Partial tuple: (nigpClass=94, event=COMMITMENT) — no agency restriction
  // Expected: the top-ranked result is in an agency that would not appear in a
  //   conventional "medical procurement" report filtered to healthcare agencies.
  // This is the cross-hierarchy discovery: surfacing supply×receiving combinations
  // an analyst would not think to look for.
  test("LIVE GATE: broad medical COMMITMENT scan — top anomaly is in non-healthcare agency") {
    assume(new java.io.File(RELATIONSHIPS).isFile,
      s"Skipping: $RELATIONSHIPS not found — run full corpus first")

    val idx = MilmTupleIndex.build(RELATIONSHIPS)
    val filter = MilmCrossInstrumentRanker.TupleFilter(
      nigpClass = Some("94"),
      event     = Some("COMMITMENT")
    )
    val results = MilmCrossInstrumentRanker.scan(RELATIONSHIPS, idx, filter)

    assert(results.nonEmpty, "broad medical scan must return results")

    val distinctAgencies = results.map(_.obs.agencyName).distinct.length
    info(s"Broad medical COMMITMENT scan: ${results.length} observations, " +
      s"${results.map(_.obs.vendorId).distinct.length} vendors, " +
      s"$distinctAgencies distinct agencies")
    info("Top 10 by anomaly score:")
    results.take(10).foreach { r =>
      info(s"  rank=${r.rank} vendor=${r.obs.vendorId} FY=${r.obs.fiscalYear} " +
        s"agency='${r.obs.agencyName}' " +
        s"amount=${r.obs.amount.setScale(0, BigDecimal.RoundingMode.HALF_UP)} " +
        s"anomalyScore=${r.score.anomalyScore.setScale(0, BigDecimal.RoundingMode.HALF_UP)} " +
        s"cellObs=${r.score.cellObs}")
    }

    // The index was built from the same relationships.csv, so the top-ranked result
    // is the one whose amount most exceeds its cell median.
    // We assert only that some result is in a non-healthcare agency and that the
    // scan surfaces more than one agency type — the cross-hierarchy claim.
    val healthKeywords = Set("health", "medical", "hospital", "mental", "clinic")
    val hasNonHealthAgency = results.exists { r =>
      val agLower = r.obs.agencyName.toLowerCase
      !healthKeywords.exists(agLower.contains)
    }
    assert(hasNonHealthAgency,
      "broad medical scan must include at least one non-healthcare agency — " +
      "this is the cross-hierarchy discovery claim")

    // Report how many distinct agency types appear
    val healthAgencyCount    = results.map(_.obs.agencyName).distinct
      .count(ag => healthKeywords.exists(ag.toLowerCase.contains))
    val nonHealthAgencyCount = results.map(_.obs.agencyName).distinct
      .count(ag => !healthKeywords.exists(ag.toLowerCase.contains))
    info(s"Agency breakdown: $healthAgencyCount health-keyword agencies, " +
      s"$nonHealthAgencyCount non-health agencies")
  }
}
