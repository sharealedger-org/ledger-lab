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
}
