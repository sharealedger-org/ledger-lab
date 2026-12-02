package org.universalledger.foundation.va.corpus

/**
 * MilmFixture — constructed-ledger fixture for the MILM (Metric-Informed Language Model)
 * mechanism check.
 *
 * Purpose: verify that a purely typed, quantity-aware ranking function distinguishes the two
 * held-out program versions defined in docs/MILM_DESIGN.md §"First constructed iteration".
 *
 * This is analytical/interpretation evidence (layer 99 / Track D AIM).  It does not generate
 * SJEs, touch the CKB financial path, or add a materialization profile.  It is a pure
 * in-memory fixture — no file I/O.
 *
 * Fixture structure
 * -----------------
 * A MetricRow represents one typed metric value: (metricId, programId, objectCode, period,
 * value).  MetricId is a qualified ID like "PROG1.OBJ_SALARY.2016/10"; programId and
 * objectCode are the two independent Virginia dimensions from VA_ACCOUNTING_CLASSIFICATION.md.
 *
 * The two held-out versions (versionA, versionB) differ only in how the $100 total increase
 * is split between overtime and retirement contributions — the ranked objectCode must switch.
 *
 * A training corpus of additional constructed examples (varying contributions, scales,
 * row order) supports the scorer's calibration path.
 */
object MilmFixture {

  /** One typed metric observation.
   *  @param metricId   qualified metric ID: "<programId>.<objectCode>.<period>"
   *  @param programId  Virginia program dimension (independent of objectCode)
   *  @param objectCode Virginia expenditure-object classification code
   *  @param period     fiscal period (YYYY/MM)
   *  @param prior      amount in the prior period
   *  @param current    amount in the current period
   */
  case class MetricRow(
    metricId:   String,
    programId:  String,
    objectCode: String,
    period:     String,
    prior:      BigDecimal,
    current:    BigDecimal
  ) {
    def delta: BigDecimal = current - prior
  }

  /** A detail record for drill-down: individual source event that contributes to a MetricRow. */
  case class DetailRecord(
    metricId:   String,
    sourceId:   String,
    objectCode: String,
    period:     String,
    amount:     BigDecimal
  )

  // ── Object codes (from VA_ACCOUNTING_CLASSIFICATION.md / EXP codes) ─────────
  val OBJ_SALARY   = "EXP6"     // SALARIES
  val OBJ_OVERTIME = "EXP270"   // SALARIES, OVERTIME
  val OBJ_RETIRE   = "EXP243"   // EMPLOYER RETIRE CONTRIBUTIONS-DEFINED BENEFITS PRG

  val PROG1 = "PGM2701"   // Program A — arbitrary but fixed
  val PERIOD_PRIOR   = "2015/09"
  val PERIOD_CURRENT = "2016/09"

  private def row(prog: String, obj: String, prior: BigDecimal, current: BigDecimal): MetricRow =
    MetricRow(s"$prog.$obj.$PERIOD_CURRENT", prog, obj, PERIOD_CURRENT, prior, current)

  // ── Held-out Version A ───────────────────────────────────────────────────────
  // Total: $1,000 → $1,100 (+$100)
  // Salary: $800 → $820 (+$20)
  // Overtime: $100 → $170 (+$70)   ← largest contributor
  // Retirement: $100 → $110 (+$10)
  val versionA: Vector[MetricRow] = Vector(
    row(PROG1, OBJ_SALARY,   BigDecimal("800.00"), BigDecimal("820.00")),
    row(PROG1, OBJ_OVERTIME, BigDecimal("100.00"), BigDecimal("170.00")),
    row(PROG1, OBJ_RETIRE,   BigDecimal("100.00"), BigDecimal("110.00"))
  )

  // ── Held-out Version B ───────────────────────────────────────────────────────
  // Total: $1,000 → $1,100 (+$100)
  // Salary: $800 → $820 (+$20)
  // Overtime: $100 → $110 (+$10)
  // Retirement: $100 → $170 (+$70)  ← largest contributor
  val versionB: Vector[MetricRow] = Vector(
    row(PROG1, OBJ_SALARY,   BigDecimal("800.00"), BigDecimal("820.00")),
    row(PROG1, OBJ_OVERTIME, BigDecimal("100.00"), BigDecimal("110.00")),
    row(PROG1, OBJ_RETIRE,   BigDecimal("100.00"), BigDecimal("170.00"))
  )

  // ── Training examples ────────────────────────────────────────────────────────
  // Varying object contributions, scales, and row order to support scorer calibration.
  // Each entry is (rows, expected top objectCode).
  val trainingExamples: Vector[(Vector[MetricRow], String)] = Vector(
    // Case 1: retirement dominates
    (Vector(
      row(PROG1, OBJ_SALARY,   BigDecimal("500.00"), BigDecimal("510.00")),
      row(PROG1, OBJ_RETIRE,   BigDecimal("200.00"), BigDecimal("350.00")),
      row(PROG1, OBJ_OVERTIME, BigDecimal("200.00"), BigDecimal("210.00"))
    ), OBJ_RETIRE),
    // Case 2: salary dominates (different scale)
    (Vector(
      row(PROG1, OBJ_OVERTIME, BigDecimal("50.00"),  BigDecimal("55.00")),
      row(PROG1, OBJ_SALARY,   BigDecimal("1000.00"),BigDecimal("1200.00")),
      row(PROG1, OBJ_RETIRE,   BigDecimal("100.00"), BigDecimal("105.00"))
    ), OBJ_SALARY),
    // Case 3: overtime dominates (row order reversed from held-out)
    (Vector(
      row(PROG1, OBJ_RETIRE,   BigDecimal("300.00"), BigDecimal("310.00")),
      row(PROG1, OBJ_OVERTIME, BigDecimal("100.00"), BigDecimal("400.00")),
      row(PROG1, OBJ_SALARY,   BigDecimal("600.00"), BigDecimal("620.00"))
    ), OBJ_OVERTIME),
    // Case 4: exact tie between overtime and retirement — first by sort order wins
    (Vector(
      row(PROG1, OBJ_SALARY,   BigDecimal("800.00"), BigDecimal("820.00")),
      row(PROG1, OBJ_OVERTIME, BigDecimal("100.00"), BigDecimal("150.00")),
      row(PROG1, OBJ_RETIRE,   BigDecimal("100.00"), BigDecimal("150.00"))
    ), OBJ_OVERTIME)   // tie resolved by stable sort (first in input wins)
  )

  /** Construct a bounded detail slice for a given metricId.
   *  In this constructed fixture the slice holds the individual sub-event source records
   *  that sum to the MetricRow's current amount.  The sum ties back exactly.
   *  @param row   the selected MetricRow
   *  @param parts number of synthetic source detail records (≥ 1)
   */
  def detailSlice(row: MetricRow, parts: Int = 3): Vector[DetailRecord] = {
    require(parts >= 1, "parts must be >= 1")
    val base  = (row.current / parts).setScale(2, BigDecimal.RoundingMode.DOWN)
    val rem   = row.current - base * parts
    (1 to parts).toVector.map { i =>
      val amt = if (i == parts) base + rem else base
      DetailRecord(row.metricId, s"SRC${row.objectCode}_$i", row.objectCode, row.period, amt)
    }
  }
}
