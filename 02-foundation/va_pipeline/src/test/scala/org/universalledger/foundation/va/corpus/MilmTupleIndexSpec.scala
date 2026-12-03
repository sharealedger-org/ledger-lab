package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

/**
 * MilmTupleIndexSpec — mechanism check for the cross-hierarchy joint distribution.
 *
 * Tests 1–10 use an in-memory relationships.csv fixture with planted cross-hierarchy
 * patterns.  The fixture encodes a scenario analogous to the inventory/loss case:
 *
 *   VendorMedical  — NIGP class 94 (Medical/Health), appears only under Agency=Health Dept
 *   VendorConstruct — NIGP class 91 (Construction), appears only under Agency=VDOT
 *   VendorAnomaly  — NIGP class 94 (Medical/Health), appears under Agency=VDOT
 *                    with amount far above the medical×VDOT cell median (which is near-zero
 *                    because that combination has never appeared before)
 *
 * The claim: VendorAnomaly's (medical, COMMITMENT, VDOT) cell is structurally rare
 * (observationCount=0 in the training half) and anomaly-scores far above VendorMedical
 * and VendorConstruct, even though VendorAnomaly's raw amount may be smaller.
 *
 * Tests 11–12 are live gates against the saved corpus REPORT/ (skipped when absent).
 *
 * Live probe: Kaveh Ofogh M.D. (809173805), NIGP class 94, FY2014.
 * Expected: anomaly score >> the medical×COMMITMENT×(any transportation agency) cell
 * median — because a physician with $341M in commitments to an unattributed agency
 * is anomalous in the cross-hierarchy joint distribution.
 */
class MilmTupleIndexSpec extends AnyFunSuite {

  private val REPORT_PATH =
    sys.env.getOrElse("VA_REPORT_PATH",
      s"${System.getProperty("user.home")}/workspace/va_fresh_root/output_full/REPORT")
  private val RELATIONSHIPS = s"$REPORT_PATH/relationships.csv"

  // ── Fixture ──────────────────────────────────────────────────────────────────

  private val csvHeader =
    "vendor_id,fiscal_year,event,currency,agency,fund,commodity,contract_id," +
    "amount,rows,absolute_amount,absolute_share_within_event_currency," +
    "contract_status,agency_description,fund_description"

  /** relationships.csv fixture row: (vendorId, year, event, agencyName, commodity, absAmount) */
  private def row(vid: String, fy: Int, ev: String, ag: String, comm: String, amt: String): String =
    s"$vid,$fy,$ev,USD,,0000,$comm,0,$amt,1,$amt,0.5,attributed,$ag,"

  private def withTempDir(f: File => Unit): Unit = {
    val dir = Files.createTempDirectory("milm-tuple-test-").toFile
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

  //
  // Training partition: Medical vendor → Health Dept, Construction vendor → VDOT
  // These establish the typical cross-hierarchy combinations.
  // VendorAnomaly is in the held-out / scoring partition only.
  //
  private val trainingRows = Seq(
    // VendorMedical: class 94, Health Dept, years 2010-2013, typical ~$500K
    row("VM", 2010, "COMMITMENT", "Health Dept", "94101", "500000"),
    row("VM", 2011, "COMMITMENT", "Health Dept", "94101", "520000"),
    row("VM", 2012, "COMMITMENT", "Health Dept", "94101", "480000"),
    row("VM", 2013, "COMMITMENT", "Health Dept", "94101", "510000"),
    // VendorConstruct: class 91, VDOT, years 2010-2013, typical ~$50M
    row("VC", 2010, "COMMITMENT", "Virginia Dept of Transportation", "91327", "45000000"),
    row("VC", 2011, "COMMITMENT", "Virginia Dept of Transportation", "91327", "52000000"),
    row("VC", 2012, "COMMITMENT", "Virginia Dept of Transportation", "91327", "48000000"),
    row("VC", 2013, "COMMITMENT", "Virginia Dept of Transportation", "91327", "55000000")
  )

  // VendorAnomaly: Medical class 94 but under VDOT — structurally rare combination
  // Amount $200K — smaller than any VendorConstruct row, but cell is structurally absent
  private val anomalyRow =
    row("VA_VENDOR", 2014, "COMMITMENT", "Virginia Dept of Transportation", "94874", "200000")

  // ── 1. Build from fixture produces non-empty index ───────────────────────────
  test("build: non-empty index from fixture") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      assert(idx.cells.nonEmpty, "index must have at least one cell")
    }
  }

  // ── 2. Known cells are present ───────────────────────────────────────────────
  test("build: medical×COMMITMENT×HealthDept cell present") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val c = idx.cell("94", "COMMITMENT", "Health Dept")
      assert(c.isDefined, "94×COMMITMENT×Health Dept cell must exist")
    }
  }

  test("build: construction×COMMITMENT×VDOT cell present") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val c = idx.cell("91", "COMMITMENT", "Virginia Dept of Transportation")
      assert(c.isDefined, "91×COMMITMENT×VDOT cell must exist")
    }
  }

  // ── 3. Unknown combination is absent ─────────────────────────────────────────
  test("build: medical×COMMITMENT×VDOT cell absent (never trained)") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val c = idx.cell("94", "COMMITMENT", "Virginia Dept of Transportation")
      assert(c.isEmpty, "94×COMMITMENT×VDOT must be absent from training index")
    }
  }

  // ── 4. Observation counts are correct ────────────────────────────────────────
  test("build: medical cell has 4 observations") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val c = idx.cell("94", "COMMITMENT", "Health Dept").get
      assert(c.observationCount == 4, s"expected 4, got ${c.observationCount}")
    }
  }

  // ── 5. Median is correct ──────────────────────────────────────────────────────
  test("build: medical cell median is between min and max training amounts") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val c = idx.cell("94", "COMMITMENT", "Health Dept").get
      // training amounts: 480000, 500000, 510000, 520000
      // median of 4 sorted values = (500000 + 510000) / 2 = 505000
      assert(c.median == BigDecimal("505000"), s"expected 505000, got ${c.median}")
    }
  }

  // ── 6. Anomaly score for a cell-absent observation is high (rarity=5) ─────────
  test("score: observation in absent cell gets rarityPenalty=5") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val obs = MilmTupleIndex.TupleObservation(
        vendorId = "VA_VENDOR", fiscalYear = 2014, event = "COMMITMENT",
        agencyName = "Virginia Dept of Transportation",
        nigpCode = "94874", nigpClass = "94", amount = BigDecimal("200000")
      )
      val s = idx.score(obs)
      assert(s.rarityPenalty == BigDecimal(5),
        s"new cell must have rarityPenalty=5, got ${s.rarityPenalty}")
    }
  }

  // ── 7. Anomaly score for absent cell = amount * 6 ────────────────────────────
  test("score: absent cell anomalyScore = amount * 6 (median=0, rarity=5, factor=6)") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val obs = MilmTupleIndex.TupleObservation(
        vendorId = "VA_VENDOR", fiscalYear = 2014, event = "COMMITMENT",
        agencyName = "Virginia Dept of Transportation",
        nigpCode = "94874", nigpClass = "94", amount = BigDecimal("200000")
      )
      val s = idx.score(obs)
      assert(s.anomalyScore == BigDecimal("1200000"),
        s"expected 200000 * 6 = 1200000, got ${s.anomalyScore}")
    }
  }

  // ── 8. VendorAnomaly ranks #1 when scored with VendorMedical in same pass ─────
  //  VendorMedical FY2014: same cell as trained, amount ~median → low anomaly
  //  VendorAnomaly FY2014: absent cell, medical under VDOT → maximum anomaly
  //  Even though VendorAnomaly's raw amount ($200K) < construction amounts ($50M),
  //  the structural rarity of the cross-hierarchy combination scores it higher.
  test("rank: VendorAnomaly ranks #1 over same-class vendor in a known cell") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val medicalKnown = MilmTupleIndex.TupleObservation(
        vendorId = "VM2", fiscalYear = 2014, event = "COMMITMENT",
        agencyName = "Health Dept",
        nigpCode = "94101", nigpClass = "94", amount = BigDecimal("490000")  // near median 505K
      )
      val anomaly = MilmTupleIndex.TupleObservation(
        vendorId = "VA_VENDOR", fiscalYear = 2014, event = "COMMITMENT",
        agencyName = "Virginia Dept of Transportation",
        nigpCode = "94874", nigpClass = "94", amount = BigDecimal("200000")
      )
      val ranked = idx.rank(Vector(medicalKnown, anomaly))
      assert(ranked.head.obs.vendorId == "VA_VENDOR",
        s"VendorAnomaly must rank #1; ranked head is ${ranked.head.obs.vendorId}")
    }
  }

  // ── 9. completeAgency returns cells for the given (class, event) ──────────────
  test("completeAgency: returns all agencies for 91×COMMITMENT") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val completions = idx.completeAgency("91", "COMMITMENT")
      assert(completions.nonEmpty, "must return at least one agency for 91×COMMITMENT")
      assert(completions.exists(_._1.contains("Transportation")),
        s"VDOT must appear in completions; got: ${completions.map(_._1)}")
    }
  }

  // ── 10. completeCommodityClass returns cells for the given (agency, event) ─────
  test("completeCommodityClass: returns NIGP classes for Health Dept COMMITMENT") {
    withTempDir { dir =>
      val f = writeCsv(dir, trainingRows)
      val idx = MilmTupleIndex.build(f.getPath)
      val completions = idx.completeCommodityClass("Health Dept", "COMMITMENT")
      assert(completions.nonEmpty, "must return at least one class for Health Dept COMMITMENT")
      assert(completions.exists(_._1 == "94"),
        s"class 94 must appear for Health Dept; got: ${completions.map(_._1)}")
    }
  }

  // ── 11. LIVE GATE: index builds over full corpus without error ────────────────
  test("LIVE GATE: build full corpus index from relationships.csv") {
    assume(new java.io.File(RELATIONSHIPS).isFile,
      s"Skipping: $RELATIONSHIPS not found — run full corpus first")

    val idx = MilmTupleIndex.build(RELATIONSHIPS)
    assert(idx.cells.nonEmpty, "corpus index must be non-empty")

    val cellCount = idx.cells.size
    // The corpus has hundreds of agencies × ~50 NIGP classes × 2 event types
    // A conservative lower bound: at least 100 distinct observed cells
    assert(cellCount >= 100,
      s"expected >= 100 distinct (class, event, agency) cells, got $cellCount")

    // The construction×COMMITMENT×VDOT cell must exist and have many observations
    val vdotConstruct = idx.cell("91", "COMMITMENT", "Virginia Department of Transportation")
    assert(vdotConstruct.isDefined,
      "91×COMMITMENT×Virginia Department of Transportation must exist in corpus")
    assert(vdotConstruct.get.observationCount > 10,
      s"VDOT construction cell must have >10 obs, got ${vdotConstruct.get.observationCount}")

    info(s"Corpus index: $cellCount distinct (nigpClass, event, agencyName) cells")
    info(s"VDOT construction cell: ${vdotConstruct.get.observationCount} observations, " +
      s"median=${vdotConstruct.get.median.setScale(0, BigDecimal.RoundingMode.HALF_UP)}, " +
      s"p95=${vdotConstruct.get.p95.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")
  }

  // ── 12. LIVE GATE: Kaveh Ofogh M.D. anomaly score ───────────────────────────
  // Kaveh Ofogh (809173805): NIGP 94874 (class 94), agency=0 (unattributed),
  // FY2014 amount ~$341M.  The (94, COMMITMENT, unattributed) cell should either:
  //  a) be absent (never seen before) → rarityPenalty=5 → anomalyScore = amount*6
  //  b) have very few observations → high rarityPenalty → anomalyScore >> typical
  //
  // Compare against Lane Construction (006917504): NIGP 91327 (class 91), VDOT, FY2014,
  // amount ~$139M.  VDOT construction is a well-populated cell → low rarityPenalty.
  // Expected: Kaveh Ofogh anomalyScore > Lane Construction anomalyScore,
  //   despite Lane Construction's raw amount being smaller but in a known cell.
  test("LIVE GATE: Kaveh Ofogh anomaly score exceeds Lane Construction anomaly score") {
    assume(new java.io.File(RELATIONSHIPS).isFile,
      s"Skipping: $RELATIONSHIPS not found — run full corpus first")

    val idx = MilmTupleIndex.build(RELATIONSHIPS)

    // Build observations from relationships.csv for the two target vendors
    // We read a targeted slice rather than re-streaming the whole file
    val ofoghObs   = readVendorObservations(RELATIONSHIPS, "809173805", 2014)
    val laneObs    = readVendorObservations(RELATIONSHIPS, "006917504", 2014)

    assume(ofoghObs.nonEmpty,  "No FY2014 rows found for 809173805")
    assume(laneObs.nonEmpty,   "No FY2014 rows found for 006917504")

    // Score the highest-amount observation for each vendor
    val ofoghTop = idx.rank(ofoghObs).head
    val laneTop  = idx.rank(laneObs).head

    info(s"Kaveh Ofogh (809173805) FY2014 — top anomaly:")
    info(s"  cell=(${ofoghTop.cellKey}), cellObs=${ofoghTop.cellObs}, " +
      s"amount=${ofoghTop.obs.amount.setScale(0, BigDecimal.RoundingMode.HALF_UP)}, " +
      s"anomalyScore=${ofoghTop.anomalyScore.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")
    info(s"Lane Construction (006917504) FY2014 — top anomaly:")
    info(s"  cell=(${laneTop.cellKey}), cellObs=${laneTop.cellObs}, " +
      s"amount=${laneTop.obs.amount.setScale(0, BigDecimal.RoundingMode.HALF_UP)}, " +
      s"anomalyScore=${laneTop.anomalyScore.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")

    assert(ofoghTop.anomalyScore > laneTop.anomalyScore,
      s"Kaveh Ofogh anomalyScore (${ofoghTop.anomalyScore}) must exceed " +
      s"Lane Construction anomalyScore (${laneTop.anomalyScore})")
  }

  // ── Helpers ───────────────────────────────────────────────────────────────────

  /** Read all TupleObservations for a given vendor×year from relationships.csv. */
  private def readVendorObservations(
    path:     String,
    vendorId: String,
    year:     Int
  ): Vector[MilmTupleIndex.TupleObservation] = {
    import java.io.{BufferedReader, FileReader}
    val br = new BufferedReader(new FileReader(path))
    try {
      val header = br.readLine()
      if (header == null) return Vector.empty
      val cols = header.split(",", -1).map(_.trim).zipWithIndex.toMap

      val viCol  = cols.getOrElse("vendor_id",          0)
      val fyCol  = cols.getOrElse("fiscal_year",         1)
      val evCol  = cols.getOrElse("event",               2)
      val agCol  = cols.getOrElse("agency_description", 13)
      val agRaw  = cols.getOrElse("agency",              4)
      val cmCol  = cols.getOrElse("commodity",           6)
      val abCol  = cols.getOrElse("absolute_amount",    10)

      val buf = scala.collection.mutable.ArrayBuffer.empty[MilmTupleIndex.TupleObservation]
      var line = br.readLine()
      while (line != null) {
        val f = line.split(",", -1)
        if (f.length > math.max(abCol, cmCol) &&
            f(viCol).trim == vendorId &&
            (try f(fyCol).trim.toInt catch { case _: Exception => 0 }) == year) {
          val ev   = f(evCol).trim
          val ag   = { val d = f(agCol).trim; if (d.nonEmpty) d else f(agRaw).trim }
          val comm = f(cmCol).trim
          val ab   = try BigDecimal(f(abCol).trim) catch { case _: Exception => BigDecimal(0) }
          val cls  = if (comm.length >= 2 && comm.take(2).forall(_.isDigit)) comm.take(2) else comm
          buf += MilmTupleIndex.TupleObservation(vendorId, year, ev, ag, comm, cls, ab)
        }
        line = br.readLine()
      }
      buf.toVector
    } finally br.close()
  }
}
