package org.universalledger.foundation.va.corpus

/**
 * MilmRanker — quantity-sensitive contribution ranking for MILM mechanism check.
 *
 * Receives a set of MetricRows for one program×period snapshot and ranks the
 * objectCodes by absolute delta (current − prior), descending.  The result is a
 * ranked list of (metricId, objectCode, delta) tuples.
 *
 * Key design properties (from MILM_DESIGN.md):
 *  - Operates entirely on typed BigDecimal values; no string similarity or label
 *    matching is involved.  This isolates quantity signal from language-prior effects
 *    (the "See Spot Run" failure mode in the monograph).
 *  - Deterministic: ties are broken by the input order (stable sort), so the same
 *    constructed fixture always produces the same ranking.
 *  - Exact arithmetic: comparisons use BigDecimal, not floating-point.
 */
object MilmRanker {

  /** One entry in the ranked result. */
  case class RankedMetric(
    metricId:   String,
    objectCode: String,
    delta:      BigDecimal,
    rank:       Int          // 1 = top contributor
  )

  /**
   * Rank a set of MetricRows by absolute contribution delta, descending.
   * Residuals are ignored; only the raw delta is used.
   *
   * @param rows  MetricRows for one program×period (all same programId and period)
   * @return      ranked sequence, rank 1 = largest absolute delta
   */
  def rank(rows: Vector[MilmFixture.MetricRow]): Vector[RankedMetric] =
    rankBy(rows, _.delta.abs)

  /**
   * Rank a set of MetricRows by effective investigative score (abs delta + abs residual),
   * descending.  A non-zero residual raises a metric's investigation priority even when its
   * raw movement is smaller than a fully-reconciled peer.  This is the Kepler's Mars
   * behaviour: the discrepancy redirects the inquiry.
   *
   * @param rows  MetricRows for one program×period; residual field may be non-zero
   * @return      ranked sequence, rank 1 = highest effective score
   */
  def rankByResidualFailure(rows: Vector[MilmFixture.MetricRow]): Vector[RankedMetric] =
    rankBy(rows, _.effectiveScore)

  /** Shared sort kernel — score function is caller-supplied. */
  private def rankBy(
    rows:  Vector[MilmFixture.MetricRow],
    score: MilmFixture.MetricRow => BigDecimal
  ): Vector[RankedMetric] = {
    val sorted = rows.sortWith { (a, b) =>
      val sa = score(a)
      val sb = score(b)
      sa > sb || (sa == sb && rows.indexOf(a) < rows.indexOf(b))
    }
    sorted.zipWithIndex.map { case (r, i) =>
      RankedMetric(r.metricId, r.objectCode, r.delta, i + 1)
    }
  }

  /** Convenience: return only the top-ranked objectCode (delta only, no residual). */
  def topObjectCode(rows: Vector[MilmFixture.MetricRow]): String =
    rank(rows).head.objectCode

  /** Convenience: return only the top-ranked metricId (delta only, no residual). */
  def topMetricId(rows: Vector[MilmFixture.MetricRow]): String =
    rank(rows).head.metricId
}
