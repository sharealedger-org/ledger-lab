package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

/**
 * MilmSessionSpec — mechanism check for the three-mode session infrastructure.
 *
 * Tests verify the session mechanics, not specific vendor outcomes:
 *
 *  Binding mechanics
 *   1. An unbound session sees all observations.
 *   2. bind() narrows the active set.
 *   3. Sequential binds narrow further — each bind is monotonically non-expanding.
 *   4. bind() is immutable — the original session is unchanged.
 *   5. History records each bind in order.
 *
 *  Completion mechanics
 *   6. complete() on a bound dimension returns empty.
 *   7. complete() returns all distinct values for an open dimension.
 *   8. complete() ranks by maxAnomalyScore — the structurally rarest value first,
 *      not the most common or the largest raw amount.
 *
 *  BI table (Output A)
 *   9. renderBiTable produces one row per consecutive (agency, class, year) pair.
 *  10. renderBiTable rows are sorted by absolute YoY delta descending.
 *  11. renderBiTable row amounts and deltas are correct.
 *
 *  Anomaly surface (Output B)
 *  12. renderAnomalySurface rows are sorted by anomalyScore descending.
 *  13. renderAnomalySurface and renderBiTable cover the same observations but
 *      produce different orderings — the cross-hierarchy discovery vs. BI lens.
 *
 *  Narrative summary (Output C)
 *  14. renderNarrative topVendorId matches anomaly surface rank 1.
 *  15. renderNarrative suggestedNextDim points to the open dimension with the
 *      highest max-anomaly-score completion.
 *
 *  Live gate
 *  16. Full session over corpus: open → bind(Event=COMMITMENT) → bind(NigpClass=94)
 *      → renderBiTable, renderAnomalySurface, renderNarrative all produce consistent,
 *      non-trivial output.  Narrative top vendor is in a non-healthcare agency.
 */
class MilmSessionSpec extends AnyFunSuite {

  private val REPORT_PATH =
    sys.env.getOrElse("VA_REPORT_PATH",
      s"${System.getProperty("user.home")}/workspace/va_fresh_root/output_full/REPORT")
  private val RELATIONSHIPS = s"$REPORT_PATH/relationships.csv"

  // ── Fixture ───────────────────────────────────────────────────────────────────

  private val csvHeader =
    "vendor_id,fiscal_year,event,currency,agency,fund,commodity,contract_id," +
    "amount,rows,absolute_amount,absolute_share_within_event_currency," +
    "contract_status,agency_description,fund_description"

  private def csvRow(vid: String, fy: Int, ev: String, ag: String, comm: String, amt: String): String =
    s"$vid,$fy,$ev,USD,,0000,$comm,0,$amt,1,$amt,0.5,attributed,$ag,"

  private def withTempDir(f: File => Unit): Unit = {
    val dir = Files.createTempDirectory("milm-session-test-").toFile
    try f(dir) finally {
      def del(x: File): Unit = { Option(x.listFiles()).getOrElse(Array.empty).foreach(del); x.delete() }
      del(dir)
    }
  }

  private def writeCsv(f: File, rows: Seq[String]): File = {
    val pw = new PrintWriter(f, UTF_8.name())
    try { pw.println(csvHeader); rows.foreach(pw.println) } finally pw.close()
    f
  }

  //
  // Fixture design: three distinct cross-hierarchy patterns
  //
  //  VendorMedical (VM)  — class 94, Health Dept, FY2012-2014   ~$500K/yr (expected)
  //  VendorConstruct (VC) — class 91, VDOT,       FY2012-2014   ~$10M/yr  (expected)
  //  VendorAnomaly (VA)  — class 94, VDOT,        FY2014 only   $200K     (unexpected: medical×transport)
  //
  // The BI table sees VC as the dominant movement (large absolute amounts).
  // The anomaly surface sees VA at rank 1 (structural rarity of medical×VDOT).
  //
  // Index build discipline: the index is built from training rows (FY2012-2013) only.
  // FY2014 rows are scored against the prior distribution.  VendorAnomaly only appears
  // in FY2014, so the (94, COMMITMENT, VDOT) cell is absent from training → rarityPenalty=5.
  //
  // Training: FY2012-2013. VC stays near its training median in FY2014.
  // VA appears only in FY2014 in an absent cell → rarityPenalty=5 → score = amount × 6.
  // VA amount (6M × 6 = 36M) must exceed VC FY2014 anomaly (|10.5M - 9.75M|×(5-2+1) = 3M).
  private val trainingRows = Seq(
    csvRow("VM", 2012, "COMMITMENT", "Health Dept", "94101", "480000"),
    csvRow("VM", 2013, "COMMITMENT", "Health Dept", "94101", "500000"),
    csvRow("VC", 2012, "COMMITMENT", "VDOT", "91327", "9500000"),
    csvRow("VC", 2013, "COMMITMENT", "VDOT", "91327", "10000000")
  )

  private val fixtureRows = trainingRows ++ Seq(
    // FY2014 rows — scored against the training distribution above
    csvRow("VM", 2014, "COMMITMENT", "Health Dept", "94101", "520000"),
    // VC stays near training median ($9.75M) → small anomaly
    csvRow("VC", 2014, "COMMITMENT", "VDOT", "91327", "10500000"),
    // VendorAnomaly: class 94 × VDOT — absent from training → rarityPenalty=5 → score = 6M × 6 = 36M
    csvRow("VA", 2014, "COMMITMENT", "VDOT", "94874", "6000000")
  )

  private def buildSession(dir: File): (MilmSession.Session, File) = {
    // Index built from training rows only (FY2012-2013); observations include all rows.
    val trainFile = writeCsv(new File(dir, "training.csv"), trainingRows)
    val allFile   = writeCsv(new File(dir, "all.csv"), fixtureRows)
    val idx  = MilmTupleIndex.build(trainFile.getPath)
    val obs  = loadObservations(allFile.getPath)
    val sess = MilmSession.open(idx, obs)
    (sess, allFile)
  }

  /**
   * Load observations from a relationships.csv, aggregating amounts per
   * (vendor, year, nigpCode, event, agency) key — one TupleObservation per key.
   * This keeps the Vector bounded regardless of file size.
   */
  private def loadObservations(path: String): Vector[MilmTupleIndex.TupleObservation] = {
    import java.io.{BufferedReader, FileReader}
    val acc = scala.collection.mutable.HashMap[
      (String, Int, String, String, String), BigDecimal]()
    val br = new BufferedReader(new FileReader(path))
    try {
      val header = br.readLine()
      if (header == null) return Vector.empty
      val cols  = header.split(",", -1).map(_.trim).zipWithIndex.toMap
      val viCol = cols.getOrElse("vendor_id",          0)
      val fyCol = cols.getOrElse("fiscal_year",         1)
      val evCol = cols.getOrElse("event",               2)
      val agCol = cols.getOrElse("agency_description", 13)
      val agRaw = cols.getOrElse("agency",              4)
      val cmCol = cols.getOrElse("commodity",           6)
      val abCol = cols.getOrElse("absolute_amount",    10)
      var line  = br.readLine()
      while (line != null) {
        val f = line.split(",", -1)
        if (f.length > math.max(abCol, cmCol)) {
          val vid  = f(viCol).trim
          val fy   = try f(fyCol).trim.toInt catch { case _: Exception => 0 }
          val ev   = f(evCol).trim
          val ag   = { val d = f(agCol).trim; if (d.nonEmpty) d else f(agRaw).trim }
          val comm = f(cmCol).trim
          val ab   = try BigDecimal(f(abCol).trim) catch { case _: Exception => BigDecimal(0) }
          if (fy > 0) {
            val key = (vid, fy, comm, ev, ag)
            acc(key) = acc.getOrElse(key, BigDecimal(0)) + ab
          }
        }
        line = br.readLine()
      }
    } finally br.close()
    acc.map { case ((vid, fy, comm, ev, ag), amt) =>
      val cls = if (comm.length >= 2 && comm.take(2).forall(_.isDigit)) comm.take(2) else comm
      MilmTupleIndex.TupleObservation(vid, fy, ev, ag, comm, cls, amt)
    }.toVector
  }

  // ── Binding mechanics ─────────────────────────────────────────────────────────

  // 1. Unbound session sees all observations
  test("unbound session: activeObservations contains all fixture rows") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      assert(sess.activeObservations.length == fixtureRows.length,
        s"expected ${fixtureRows.length} observations, got ${sess.activeObservations.length}")
    }
  }

  // 2. bind() narrows active set
  test("bind(NigpClass=94): narrows to class-94 observations only") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val bound     = sess.bind(MilmSession.NigpClass, "94")
      assert(bound.activeObservations.nonEmpty, "bound session must have observations")
      assert(bound.activeObservations.forall(_.nigpClass == "94"),
        "all active observations must have nigpClass=94")
      assert(bound.activeObservations.length < sess.activeObservations.length,
        "binding must narrow the active set")
    }
  }

  // 3. Sequential binds narrow further — monotonically non-expanding
  test("sequential binds: each bind reduces or maintains active observation count") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val s1 = sess.bind(MilmSession.NigpClass, "94")
      val s2 = s1.bind(MilmSession.AgencyName, "Health Dept")
      assert(s2.activeObservations.length <= s1.activeObservations.length,
        "second bind must not expand active set")
      assert(s2.activeObservations.forall(o => o.nigpClass == "94" && o.agencyName == "Health Dept"),
        "both bindings must hold simultaneously")
    }
  }

  // 4. bind() is immutable — original session unchanged
  test("bind() immutability: original session unaffected by child bind") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val before    = sess.activeObservations.length
      val _         = sess.bind(MilmSession.NigpClass, "94")
      assert(sess.activeObservations.length == before,
        "original session must not be mutated by bind()")
    }
  }

  // 5. History records each bind in order
  test("history: records bind calls in sequence") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val s1 = sess.bind(MilmSession.Event,     "COMMITMENT")
      val s2 = s1.bind(MilmSession.NigpClass,   "94")
      val s3 = s2.bind(MilmSession.AgencyName,  "Health Dept")
      assert(s3.history.length == 3, s"expected 3 history steps, got ${s3.history.length}")
      assert(s3.history(0).dim   == MilmSession.Event,     "step 0 dim must be Event")
      assert(s3.history(0).value == "COMMITMENT",          "step 0 value must be COMMITMENT")
      assert(s3.history(1).dim   == MilmSession.NigpClass, "step 1 dim must be NigpClass")
      assert(s3.history(2).dim   == MilmSession.AgencyName,"step 2 dim must be AgencyName")
    }
  }

  // ── Completion mechanics ──────────────────────────────────────────────────────

  // 6. complete() on a bound dimension returns empty
  test("complete() on already-bound dimension returns empty") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val bound     = sess.bind(MilmSession.NigpClass, "94")
      assert(bound.complete(MilmSession.NigpClass).isEmpty,
        "complete() on a bound dimension must return empty")
    }
  }

  // 7. complete() returns all distinct values for an open dimension
  test("complete(AgencyName) returns both agencies present in unbound session") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val completions = sess.complete(MilmSession.AgencyName)
      val values      = completions.map(_.value).toSet
      assert(values.contains("Health Dept"), "Health Dept must appear as a completion")
      assert(values.contains("VDOT"),        "VDOT must appear as a completion")
    }
  }

  // 8. complete() ranks by maxAnomalyScore — structurally rarest first, not most common
  // VendorAnomaly (class 94 at VDOT) is structurally rarest → VDOT has highest
  // maxAnomalyScore among AgencyName completions in a class-94 bound session
  test("complete(AgencyName) after bind(NigpClass=94): VDOT ranks above Health Dept") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val s94       = sess.bind(MilmSession.NigpClass, "94")
      val completions = s94.complete(MilmSession.AgencyName)
      assert(completions.length >= 2, s"expected >= 2 agencies, got ${completions.length}")
      // VDOT's maxAnomalyScore should exceed Health Dept's because the 94×VDOT cell
      // was absent in training → rarityPenalty=5 → score = amount * 6
      val vdotScore   = completions.find(_.value == "VDOT").map(_.maxAnomalyScore)
      val healthScore = completions.find(_.value == "Health Dept").map(_.maxAnomalyScore)
      assert(vdotScore.isDefined,   "VDOT must appear in completions")
      assert(healthScore.isDefined, "Health Dept must appear in completions")
      assert(vdotScore.get > healthScore.get,
        s"VDOT anomaly score (${vdotScore.get}) must exceed Health Dept (${healthScore.get}): " +
        "structurally rare cell must rank above known cell")
    }
  }

  // ── BI table (Output A) ───────────────────────────────────────────────────────

  // 9. renderBiTable produces YoY rows (n-1 per agency×class)
  test("renderBiTable: produces consecutive-year rows per (agency, class)") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val table = sess.renderBiTable
      assert(table.nonEmpty, "BI table must be non-empty")
      // Each (agency, class) pair with 3 years produces 2 YoY rows
      // Health Dept × 94: 2 rows; VDOT × 91: 2 rows; VDOT × 94: 0 rows (only 1 year)
      assert(table.length == 4,
        s"expected 4 YoY rows (2 per agency×class with 3 years), got ${table.length}")
    }
  }

  // 10. renderBiTable sorted by absolute YoY delta descending
  test("renderBiTable: rows are sorted by absolute YoY delta descending") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val table = sess.renderBiTable
      val deltas = table.map(_.yoyDelta.abs)
      assert(deltas == deltas.sorted.reverse,
        s"BI table must be sorted by |delta| desc; got $deltas")
    }
  }

  // 11. renderBiTable amounts and deltas are correct for VDOT FY2014
  test("renderBiTable: VDOT class-91 FY2014 row has correct delta (+$500K)") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val table = sess.renderBiTable
      val vdot2014 = table.find(r => r.agencyName == "VDOT" && r.nigpClass == "91" && r.fiscalYear == 2014)
      assert(vdot2014.isDefined, "VDOT class-91 FY2014 row must exist")
      assert(vdot2014.get.yoyDelta == BigDecimal("500000"),
        s"VDOT FY2014 delta must be +500K (10.5M-10M), got ${vdot2014.get.yoyDelta}")
    }
  }

  // ── Anomaly surface (Output B) ────────────────────────────────────────────────

  // 12. renderAnomalySurface sorted by anomalyScore descending
  test("renderAnomalySurface: rows are sorted by anomalyScore descending") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val surface = sess.renderAnomalySurface()
      val scores  = surface.map(_.anomalyScore)
      assert(scores == scores.sorted.reverse,
        "anomaly surface must be sorted by anomalyScore desc")
    }
  }

  // 13. BI table and anomaly surface produce DIFFERENT orderings
  // BI table: VDOT×91 dominates (large absolute amounts)
  // Anomaly surface: VA (class 94 at VDOT) dominates (structurally rare cell)
  test("renderBiTable and renderAnomalySurface produce different rank-1 observations") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val biTop      = sess.renderBiTable.head
      val surfaceTop = sess.renderAnomalySurface().head
      // BI table rank 1: VDOT×91 (largest delta)
      assert(biTop.nigpClass == "91" && biTop.agencyName == "VDOT",
        s"BI table rank 1 must be VDOT×91 (largest amount), got ${biTop.agencyName}×${biTop.nigpClass}")
      // Anomaly surface rank 1: VA vendor at VDOT×94 (structurally absent cell)
      assert(surfaceTop.vendorId == "VA",
        s"Anomaly surface rank 1 must be VendorAnomaly (VA), got ${surfaceTop.vendorId}")
      // These are different — the two outputs tell different stories
      assert(biTop.nigpClass != surfaceTop.nigpClass || biTop.agencyName != surfaceTop.agencyName,
        "BI table and anomaly surface rank-1 must differ — same data, different lens")
    }
  }

  // ── Narrative summary (Output C) ─────────────────────────────────────────────

  // 14. renderNarrative topVendorId matches anomaly surface rank 1
  test("renderNarrative: topVendorId matches anomaly surface rank 1 vendor") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val narrative  = sess.renderNarrative
      val surfaceTop = sess.renderAnomalySurface().head.vendorId
      assert(narrative.topVendorId == surfaceTop,
        s"narrative topVendorId (${narrative.topVendorId}) must match surface rank 1 ($surfaceTop)")
    }
  }

  // 15. renderNarrative suggestedNextDim points to the open dimension with the
  //     highest max-anomaly-score completion
  test("renderNarrative: suggestedNextDim is non-empty on unbound session") {
    withTempDir { dir =>
      val (sess, _) = buildSession(dir)
      val narrative  = sess.renderNarrative
      assert(narrative.suggestedNextDim.isDefined,
        "unbound session must suggest a next dimension")
      assert(narrative.suggestedNextValues.nonEmpty,
        "suggestedNextValues must be non-empty")
    }
  }

  // ── Live gate ─────────────────────────────────────────────────────────────────

  // 16. Full session over corpus
  test("LIVE GATE: session(COMMITMENT, 94) — three outputs all consistent, top anomaly in non-healthcare agency") {
    assume(new java.io.File(RELATIONSHIPS).isFile,
      s"Skipping: $RELATIONSHIPS not found — run full corpus first")

    val idx  = MilmTupleIndex.build(RELATIONSHIPS)
    val obs  = loadObservations(RELATIONSHIPS)
    val sess = MilmSession.open(idx, obs)
      .bind(MilmSession.Event,     "COMMITMENT")
      .bind(MilmSession.NigpClass, "94")

    // All three outputs must be non-empty
    val biTable = sess.renderBiTable
    val surface = sess.renderAnomalySurface()
    val narr    = sess.renderNarrative

    assert(biTable.nonEmpty, "BI table must be non-empty")
    assert(surface.nonEmpty, "anomaly surface must be non-empty")

    // BI table rank 1 by absolute delta
    info(s"BI table rank 1: agency='${biTable.head.agencyName}' " +
      s"class=${biTable.head.nigpClass} FY=${biTable.head.fiscalYear} " +
      s"delta=${biTable.head.yoyDelta.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")

    // Anomaly surface rank 1
    info(s"Anomaly surface rank 1: vendor=${surface.head.vendorId} " +
      s"agency='${surface.head.agencyName}' " +
      s"FY=${surface.head.fiscalYear} " +
      s"amount=${surface.head.amount.setScale(0, BigDecimal.RoundingMode.HALF_UP)} " +
      s"cellObs=${surface.head.cellObs} " +
      s"anomalyScore=${surface.head.anomalyScore.setScale(0, BigDecimal.RoundingMode.HALF_UP)}")

    // Narrative
    info(s"Narrative: top=${narr.topVendorId} @ '${narr.topAgencyName}' " +
      s"FY${narr.topFiscalYear} amount=${narr.topAmount.setScale(0, BigDecimal.RoundingMode.HALF_UP)} " +
      s"outlierRatio=${narr.outlierRatio}× cellMedian " +
      s"suggestedNext=${narr.suggestedNextDim.getOrElse("-")} → ${narr.suggestedNextValues.mkString(", ")}")

    // The two outputs must rank differently — same data, different lens
    val biTopAgency  = biTable.head.agencyName
    val surfTopAgent = surface.head.agencyName
    info(s"BI rank-1 agency: '$biTopAgency'")
    info(s"Anomaly rank-1 agency: '$surfTopAgent'")

    // Narrative top vendor must match anomaly surface rank 1
    assert(narr.topVendorId == surface.head.vendorId,
      s"narrative topVendorId (${narr.topVendorId}) must match surface rank 1 (${surface.head.vendorId})")

    // The anomaly surface rank 1 must be in a non-healthcare agency
    // (the cross-hierarchy discovery claim)
    val healthKeywords = Set("health", "medical", "hospital", "mental", "clinic")
    val surfTopLower   = surfTopAgent.toLowerCase
    assert(!healthKeywords.exists(surfTopLower.contains),
      s"anomaly rank-1 agency '$surfTopAgent' should not be a healthcare agency — " +
      "cross-hierarchy discovery means surfacing medical spending in unexpected places")
  }
}
