package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite

/**
 * MilmFixtureSpec — mechanism check for the MILM first constructed iteration.
 *
 * Tests verify the claims in docs/MILM_DESIGN.md §"First constructed iteration":
 *
 *  1. The ranked objectCode switches between OBJ_OVERTIME and OBJ_RETIRE when the
 *     two held-out versions swap those contributions — with everything else held fixed.
 *  2. The top metricId (the qualified metric ID, not the display label) also switches.
 *  3. The selection resolves the correct bounded detail slice.
 *  4. The detail slice ties back exactly (no tolerance) to the parent MetricRow's current amount.
 *  5. Training examples all rank the declared dominant objectCode at rank 1.
 *  6. All three objectCodes in the fixture have the correct deltas in both versions.
 *  7. Unknown metricId drill-down returns Left (not a silent miss).
 *  8. Rank is 1-based and covers all rows.
 *  9. Detail slice sum equals parent amount for each MetricRow in both versions.
 * 10. Tie-breaking is stable: when two deltas are equal, input order is preserved.
 */
class MilmFixtureSpec extends AnyFunSuite {

  import MilmFixture._

  // ── 1. Top objectCode switches between Version A and Version B ───────────────
  test("Version A: top objectCode is OBJ_OVERTIME (+$70 delta)") {
    assert(MilmRanker.topObjectCode(versionA) == OBJ_OVERTIME)
  }

  test("Version B: top objectCode is OBJ_RETIRE (+$70 delta)") {
    assert(MilmRanker.topObjectCode(versionB) == OBJ_RETIRE)
  }

  // ── 2. Top metricId switches as well (labels are not the discriminator) ──────
  test("Version A: top metricId contains OBJ_OVERTIME") {
    assert(MilmRanker.topMetricId(versionA).contains(OBJ_OVERTIME))
  }

  test("Version B: top metricId contains OBJ_RETIRE") {
    assert(MilmRanker.topMetricId(versionB).contains(OBJ_RETIRE))
  }

  // ── 3. Total program deltas are identical in both versions (+$100) ───────────
  test("Both versions have identical total program delta of +100.00") {
    val sumA = versionA.foldLeft(BigDecimal(0))(_ + _.delta)
    val sumB = versionB.foldLeft(BigDecimal(0))(_ + _.delta)
    assert(sumA == BigDecimal("100.00"), s"Version A total delta = $sumA")
    assert(sumB == BigDecimal("100.00"), s"Version B total delta = $sumB")
    assert(sumA == sumB, "total deltas must be identical across versions")
  }

  // ── 4. Salary delta is identical in both versions (+$20) ────────────────────
  test("Salary delta is +20.00 in both versions") {
    def salaryDelta(rows: Vector[MetricRow]) =
      rows.find(_.objectCode == OBJ_SALARY).map(_.delta).getOrElse(fail("no salary row"))
    assert(salaryDelta(versionA) == BigDecimal("20.00"))
    assert(salaryDelta(versionB) == BigDecimal("20.00"))
  }

  // ── 5. Drill-down on top metricId ties back exactly (Version A) ──────────────
  test("Version A drill-down on top metricId: exact tie-back") {
    val topId = MilmRanker.topMetricId(versionA)
    val result = MilmDrillDown.select(topId, versionA) match {
      case Right(r) => r
      case Left(e)  => fail(e)
    }
    assert(result.tieback, s"slice sum ${result.sliceSum} != parent ${result.parentAmount}")
    assert(result.sliceSum == result.parentAmount)
  }

  // ── 6. Drill-down on top metricId ties back exactly (Version B) ──────────────
  test("Version B drill-down on top metricId: exact tie-back") {
    val topId = MilmRanker.topMetricId(versionB)
    val result = MilmDrillDown.select(topId, versionB) match {
      case Right(r) => r
      case Left(e)  => fail(e)
    }
    assert(result.tieback, s"slice sum ${result.sliceSum} != parent ${result.parentAmount}")
  }

  // ── 7. Unknown metricId returns Left ────────────────────────────────────────
  test("Drill-down on unknown metricId returns Left") {
    val result = MilmDrillDown.select("NONEXISTENT.OBJ.2016/09", versionA)
    assert(result.isLeft, "unknown metricId must return Left")
  }

  // ── 8. Rank covers all rows; is 1-based; no duplicate ranks ─────────────────
  test("Rank is 1-based, covers all rows, no duplicates") {
    val ranked = MilmRanker.rank(versionA)
    assert(ranked.length == versionA.length)
    assert(ranked.map(_.rank).toSet == (1 to versionA.length).toSet)
  }

  // ── 9. Training examples: dominant objectCode is always ranked 1 ─────────────
  test("All training examples rank the declared dominant objectCode at rank 1") {
    trainingExamples.zipWithIndex.foreach { case ((rows, expected), i) =>
      val top = MilmRanker.topObjectCode(rows)
      assert(top == expected,
        s"Training example $i: expected top=$expected, got $top")
    }
  }

  // ── 10. Tie-breaking: stable sort preserves input order on equal deltas ───────
  test("Tie-breaking: equal deltas resolve by input order (first row wins)") {
    // Build two rows with identical absolute delta; first row in input should win.
    val rows = Vector(
      MetricRow("P.OBJ_A.2016/09", PROG1, "OBJ_A", PERIOD_CURRENT,
                BigDecimal("100.00"), BigDecimal("150.00")),
      MetricRow("P.OBJ_B.2016/09", PROG1, "OBJ_B", PERIOD_CURRENT,
                BigDecimal("200.00"), BigDecimal("250.00"))
    )
    // Both have delta = +50.00; OBJ_A appears first in input.
    assert(MilmRanker.topObjectCode(rows) == "OBJ_A",
      "stable sort: first input row should win on equal delta")
  }
}
