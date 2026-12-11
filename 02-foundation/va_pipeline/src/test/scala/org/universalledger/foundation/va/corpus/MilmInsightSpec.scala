package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite
import MilmInsight.{CellEvent, CellKey}
import MilmTupleIndex.{CellDistribution, Index, TupleObservation}

/**
 * MilmInsightSpec: Level 1 constructed check (docs/MILM_STRUCTURAL_LOSS_DESIGN.md §8 step 1).
 *
 * The author wrote this data and knows where the structure is. It checks the mechanism only.
 * It is not a blind recovery test (Level 3) and says nothing about real Virginia data.
 *
 * Cells (event, agency are held fixed so the cells differ only by structure):
 *   C  one event, +10,000                              GL net 10,000; 1 instrument
 *   B  200 events over 40 instruments, offsetting      GL net 10,000; each instrument nets 250
 *   F  100 events on ONE instrument, offsetting        GL net 10,000; instrument net 10,000 (same as C)
 *   D  50 equal +100 events over 5 instruments         GL net 5,000; equals its cell median
 *   A  one event, +5,000,000, in a never-seen cell     magnitude in a sparse cell
 *
 * Substrates: GL sees net per cell. IL balances see net per instrument per cell. SJE sees every event.
 */
class MilmInsightSpec extends AnyFunSuite {

  private def key(a: String): CellKey = ("94", "COMMITMENT", a)
  private val (kA, kB, kC, kD, kF) = (key("AGY_A"), key("AGY_B"), key("AGY_C"), key("AGY_D"), key("AGY_F"))

  private val events: Vector[CellEvent] =
    Vector(CellEvent(kC, "I_C", BigDecimal(10000))) ++
    Vector(CellEvent(kA, "I_A", BigDecimal(5000000))) ++
    (for (j <- 0 until 40; k <- 0 until 5) yield
      CellEvent(kB, s"I_B$j", if (k < 3) BigDecimal(3350) else BigDecimal(-4900))).toVector ++
    Vector.fill(50)(CellEvent(kF, "I_F", BigDecimal(20100))) ++
    Vector.fill(50)(CellEvent(kF, "I_F", BigDecimal(-19900))) ++
    (for (j <- 0 until 5; _ <- 0 until 10) yield CellEvent(kD, s"I_D$j", BigDecimal(100))).toVector

  private val structure = MilmInsight.structure(events)

  // ── Substrate views ─────────────────────────────────────────────────────────

  private def glNet(k: CellKey): BigDecimal = events.filter(_.cell == k).map(_.amount).sum
  private def ilBalances(k: CellKey): Map[String, BigDecimal] =
    events.filter(_.cell == k).groupBy(_.instrumentId).map { case (i, es) => i -> es.map(_.amount).sum }

  test("1. fixture control totals: B nets 10,000 over 40 instruments; F nets 10,000 on 1; C nets 10,000") {
    assert(glNet(kB) == BigDecimal(10000))
    assert(glNet(kF) == BigDecimal(10000))
    assert(glNet(kC) == BigDecimal(10000))
    assert(structure(kB).events == 200 && structure(kB).instruments == 40)
    assert(structure(kF).events == 100 && structure(kF).instruments == 1)
    assert(glNet(kD) == BigDecimal(5000))
  }

  test("2. GL substrate cannot separate B, C and F (identical posted totals)") {
    assert(Set(glNet(kB), glNet(kC), glNet(kF)).size == 1)
  }

  test("3. IL-balance substrate separates B from C but not F from C") {
    assert(ilBalances(kB) != ilBalances(kC))
    assert(ilBalances(kF).values.toSet == ilBalances(kC).values.toSet) // one instrument, net 10,000, both
  }

  test("4. SJE substrate separates F from C: Event Insight is 0 for C and high for F") {
    assert(structure(kC).eventInsight == 0.0)
    assert(structure(kF).eventInsight > 0.9)
    assert(structure(kB).eventInsight > 0.9)
  }

  test("5. sparse-cell magnitude (A) scores 0: Insight is not a general anomaly score") {
    assert(structure(kA).eventInsight == 0.0)
  }

  test("6. many equal same-sign events (D) score high on spread, with offset 0: a documented weakness") {
    val d = structure(kD)
    assert(d.offset == 0.0)
    assert(d.spread > 0.9)
    info(f"D: spread=${d.spread}%.4f eventInsight=${d.eventInsight}%.4f; B=${structure(kB).eventInsight}%.6f F=${structure(kF).eventInsight}%.6f")
  }

  // ── MILM ranking: residual-failure score alone against seeded ────────────────────────────────

  private def dist(k: CellKey, med: Int): ((String, String, String), CellDistribution) =
    k -> CellDistribution(k._1, k._2, k._3, 6, Vector.fill(6)(BigDecimal(med)))

  private val index = new Index(Map(
    dist(kB, 1000), dist(kC, 1000), dist(kF, 1000), dist(kD, 5000)))   // kA never seen

  private def obs(k: CellKey, amt: BigDecimal) =
    TupleObservation(k._3, 2014, k._2, k._3, "94874", k._1, amt)

  private val observations = Vector(
    obs(kA, glNet(kA)), obs(kB, glNet(kB)), obs(kC, glNet(kC)), obs(kD, glNet(kD)), obs(kF, glNet(kF)))

  private def seeded(w: Double) =
    observations.map { o =>
      val s = index.score(o)
      o.agencyName -> MilmInsight.seededScore(s.residualFailureScore, structure(s.cellKey).eventInsight, w)
    }.sortBy(-_._2)

  test("7. Residual-failure score alone gives B, C and F identical scores (cold-start ranking sees only the posted view)") {
    val k = observations.map(o => o.agencyName -> index.score(o).residualFailureScore).toMap
    assert(k("AGY_B") == k("AGY_C") && k("AGY_C") == k("AGY_F"))
  }

  test("8. seeding (w=1) ranks B and F above C; A stays first; with w=0 it reproduces the residual-failure score") {
    val s = seeded(1.0).map(_._1)
    assert(s.head == "AGY_A")
    assert(s.indexOf("AGY_B") < s.indexOf("AGY_C"))
    assert(s.indexOf("AGY_F") < s.indexOf("AGY_C"))
    val noSeed = seeded(0.0).toMap
    observations.foreach(o => assert(noSeed(o.agencyName) == index.score(o).residualFailureScore))
  }

  test("9. LIMITATION of the multiplier: a zero-residual-failure, high-Insight cell (D) stays at 0") {
    val d = seeded(1.0).toMap.apply("AGY_D")
    assert(d == BigDecimal(0))   // score * (1 + w*I) cannot lift a zero. The cold-start case needs a different form.
  }

  // ── v2: cancelledActivity and instrument structure (predictions written before the run; see design record §3.3) ──

  private val v2 = MilmInsight.structureV2(events)
  private def near(a: Double, b: Double) = math.abs(a - b) < 1e-4

  test("10. v2 predictions: cancelledActivity C=0, A=0, B=0.98741, F=0.995, D=0") {
    assert(near(v2(kC).cancelledActivity, 0.0) && near(v2(kA).cancelledActivity, 0.0) && near(v2(kD).cancelledActivity, 0.0))
    assert(near(v2(kB).cancelledActivity, 1.0 - 10000.0 / 794000.0))
    assert(near(v2(kF).cancelledActivity, 0.995))
  }

  test("11. v2 predictions: instrument structure C=0, A=0, F=0, B=0.975, D=0.8") {
    assert(near(v2(kC).instrumentStructure, 0.0) && near(v2(kA).instrumentStructure, 0.0))
    assert(near(v2(kF).instrumentStructure, 0.0))
    assert(near(v2(kB).instrumentStructure, 0.975))
    assert(near(v2(kD).instrumentStructure, 0.8))
  }

  test("12. the split separates what v1 blended: F is cancelledActivity only, D is instrument structure only") {
    assert(v2(kF).cancelledActivity > 0.9 && v2(kF).instrumentStructure == 0.0)
    assert(v2(kD).cancelledActivity == 0.0 && v2(kD).instrumentStructure > 0.7)
    assert(v2(kB).cancelledActivity > 0.9 && v2(kB).instrumentStructure > 0.9)
  }

  // ── Step 1: Generalized coarse / fine key pairs (no legacy GL needed; design record §8.2 step 1) ──

  test("13. step 1: resolutionStructure over arbitrary coarse/fine key pairs without GL") {
    import MilmInsight.KeyedEvent

    val keyedEvents = Vector(
      // Inst_1: single event
      KeyedEvent("INST_1", "E1", BigDecimal(1000)),
      // Inst_2: 10 offsetting events on 1 instrument across event keys E1..E10
      KeyedEvent("INST_2", "E1", BigDecimal(200)),
      KeyedEvent("INST_2", "E2", BigDecimal(200)),
      KeyedEvent("INST_2", "E3", BigDecimal(200)),
      KeyedEvent("INST_2", "E4", BigDecimal(200)),
      KeyedEvent("INST_2", "E5", BigDecimal(200)),
      KeyedEvent("INST_2", "E6", BigDecimal(-200)),
      KeyedEvent("INST_2", "E7", BigDecimal(-200)),
      KeyedEvent("INST_2", "E8", BigDecimal(-200)),
      KeyedEvent("INST_2", "E9", BigDecimal(-200)),
      KeyedEvent("INST_2", "E10", BigDecimal(-200)),
      // Inst_3: coarse=instrument, fine=commodity (C1 net +600, C2 net +400, gross 1000, net 1000)
      KeyedEvent("INST_3", "COMM_C1", BigDecimal(300)),
      KeyedEvent("INST_3", "COMM_C1", BigDecimal(300)),
      KeyedEvent("INST_3", "COMM_C2", BigDecimal(200)),
      KeyedEvent("INST_3", "COMM_C2", BigDecimal(200))
    )

    val res = MilmInsight.resolutionStructure(keyedEvents)

    // Predictions written before the run:
    // INST_1: gross=1000, net=1000, cancelledActivity=0.0, fineStructure=0.0
    val s1 = res("INST_1")
    assert(s1.events == 1 && s1.fineKeyCount == 1)
    assert(s1.gross == BigDecimal(1000) && s1.net == BigDecimal(1000))
    assert(near(s1.cancelledActivity, 0.0) && near(s1.fineStructure, 0.0))

    // INST_2: gross=2000, net=0, cancelledActivity=1.0, fineStructure=1.0 - 10*(0.1^2) = 0.9
    val s2 = res("INST_2")
    assert(s2.events == 10 && s2.fineKeyCount == 10)
    assert(s2.gross == BigDecimal(2000) && s2.net == BigDecimal(0))
    assert(near(s2.cancelledActivity, 1.0) && near(s2.fineStructure, 0.9))

    // INST_3: gross=1000, net=1000, cancelledActivity=0.0, fineStructure=1.0 - (0.6^2 + 0.4^2) = 0.48
    val s3 = res("INST_3")
    assert(s3.events == 4 && s3.fineKeyCount == 2)
    assert(s3.gross == BigDecimal(1000) && s3.net == BigDecimal(1000))
    assert(near(s3.cancelledActivity, 0.0) && near(s3.fineStructure, 0.48))
  }

  // ── Step 3: Four-class constructed pair separation (§8.2 step 3) ──────────────────────────

  test("14. step 3: constructed pair separates for Prediction-Failure, Resolution, Peer, and Trajectory") {
    // 1. Prediction-Failure pair: same Trajectory (delta=100), same Peer (|1100-1000|=100), same Resolution (0), different residual
    val pfKey = ("CLASS_A", "COMMITMENT", "AGY_PF")
    val pfPeerDist = pfKey -> CellDistribution("CLASS_A", "COMMITMENT", "AGY_PF", 6, Vector.fill(6)(BigDecimal(1000)))
    val pfIndex = new Index(Map(pfPeerDist))
    val pfObsA = TupleObservation("V1", 2014, "COMMITMENT", "AGY_PF", "94001", "CLASS_A", BigDecimal(1100), residual = BigDecimal(0))
    val pfObsB = TupleObservation("V2", 2014, "COMMITMENT", "AGY_PF", "94002", "CLASS_A", BigDecimal(1100), residual = BigDecimal(500))
    val pfScoreA = pfIndex.score(pfObsA)
    val pfScoreB = pfIndex.score(pfObsB)
    // Peer score: both |1100 - 1000| = 100
    assert(pfScoreA.anomalyScore == BigDecimal(100) && pfScoreB.anomalyScore == BigDecimal(100))
    // Prediction-failure score: A is 100 + 0 = 100; B is 100 + 500 = 600 -> Separates!
    assert(pfScoreA.residualFailureScore == BigDecimal(100))
    assert(pfScoreB.residualFailureScore == BigDecimal(600))

    // 2. Resolution pair: same Trajectory (delta=10k), same Peer (|10k-1k|=9k), same Residual (0), different Resolution
    val resKey = ("CLASS_R", "COMMITMENT", "AGY_RES")
    val resPeerDist = resKey -> CellDistribution("CLASS_R", "COMMITMENT", "AGY_RES", 6, Vector.fill(6)(BigDecimal(1000)))
    val resIndex = new Index(Map(resPeerDist))
    val resObs1 = TupleObservation("V1", 2014, "COMMITMENT", "AGY_RES", "94010", "CLASS_R", BigDecimal(10000))
    val resObs2 = TupleObservation("V2", 2014, "COMMITMENT", "AGY_RES", "94020", "CLASS_R", BigDecimal(10000))
    assert(resIndex.score(resObs1).anomalyScore == BigDecimal(9000))
    assert(resIndex.score(resObs2).anomalyScore == BigDecimal(9000))
    assert(resIndex.score(resObs1).residualFailureScore == BigDecimal(9000))
    assert(resIndex.score(resObs2).residualFailureScore == BigDecimal(9000))
    val resEvents = Vector(
      MilmInsight.KeyedEvent("CELL_1", "I_1", BigDecimal(10000)),
      MilmInsight.KeyedEvent("CELL_2", "I_2", BigDecimal(20100)),
      MilmInsight.KeyedEvent("CELL_2", "I_2", BigDecimal(-10100))
    )
    val resStruct = MilmInsight.resolutionStructure(resEvents)
    assert(near(resStruct("CELL_1").cancelledActivity, 0.0))
    assert(resStruct("CELL_2").cancelledActivity > 0.6) // 1 - 10000/30200 = 0.6688 -> Separates!

    // 3. Peer pair: same Trajectory (delta=10k), same Residual (0), same Resolution (0), different Peer medians
    val peerKey1 = ("CLASS_P1", "COMMITMENT", "AGY_P1")
    val peerKey2 = ("CLASS_P2", "COMMITMENT", "AGY_P2")
    val peerDist1 = peerKey1 -> CellDistribution("CLASS_P1", "COMMITMENT", "AGY_P1", 6, Vector.fill(6)(BigDecimal(10000)))
    val peerDist2 = peerKey2 -> CellDistribution("CLASS_P2", "COMMITMENT", "AGY_P2", 6, Vector.fill(6)(BigDecimal(1000)))
    val peerIndex = new Index(Map(peerDist1, peerDist2))
    val pObs1 = TupleObservation("V1", 2014, "COMMITMENT", "AGY_P1", "94031", "CLASS_P1", BigDecimal(10000))
    val pObs2 = TupleObservation("V2", 2014, "COMMITMENT", "AGY_P2", "94032", "CLASS_P2", BigDecimal(10000))
    val pScore1 = peerIndex.score(pObs1)
    val pScore2 = peerIndex.score(pObs2)
    assert(pScore1.anomalyScore == BigDecimal(0))
    assert(pScore2.anomalyScore == BigDecimal(9000)) // Separates!
    assert(pObs1.amount == pObs2.amount)

    // 4. Trajectory pair: same Peer (both against median 5000, amount 10000 -> peer score 5000), same Resolution (0)
    val trajKey = ("CLASS_T", "COMMITMENT", "AGY_T")
    val trajDist = trajKey -> CellDistribution("CLASS_T", "COMMITMENT", "AGY_T", 6, Vector.fill(6)(BigDecimal(5000)))
    val trajIndex = new Index(Map(trajDist))
    val tObs1 = TupleObservation("V1", 2014, "COMMITMENT", "AGY_T", "94041", "CLASS_T", BigDecimal(10000))
    val tObs2 = TupleObservation("V2", 2014, "COMMITMENT", "AGY_T", "94042", "CLASS_T", BigDecimal(10000))
    assert(trajIndex.score(tObs1).anomalyScore == BigDecimal(5000))
    assert(trajIndex.score(tObs2).anomalyScore == BigDecimal(5000))
    val tRow1 = MilmFixture.MetricRow("METRIC_FLAT", "PROG1", "OBJ_FLAT", "2014/12", BigDecimal(10000), BigDecimal(10000), BigDecimal(0))
    val tRow2 = MilmFixture.MetricRow("METRIC_SPIKE", "PROG1", "OBJ_SPIKE", "2014/12", BigDecimal(0), BigDecimal(10000), BigDecimal(0))
    val tRanked = MilmRanker.rank(Vector(tRow1, tRow2))
    assert(tRanked.find(_.metricId == "METRIC_SPIKE").get.delta.abs == BigDecimal(10000))
    assert(tRanked.find(_.metricId == "METRIC_FLAT").get.delta.abs == BigDecimal(0)) // Separates!
  }
}
