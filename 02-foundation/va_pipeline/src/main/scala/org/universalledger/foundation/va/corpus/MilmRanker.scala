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
   *
   * @param rows  MetricRows for one program×period (all same programId and period)
   * @return      ranked sequence, rank 1 = largest absolute delta
   */
  def rank(rows: Vector[MilmFixture.MetricRow]): Vector[RankedMetric] = {
    // Sort by delta descending; stable sort preserves input order for ties.
    val sorted = rows.sortWith { (a, b) =>
      val da = a.delta.abs
      val db = b.delta.abs
      da > db || (da == db && rows.indexOf(a) < rows.indexOf(b))
    }
    sorted.zipWithIndex.map { case (r, i) =>
      RankedMetric(r.metricId, r.objectCode, r.delta, i + 1)
    }
  }

  /** Convenience: return only the top-ranked objectCode. */
  def topObjectCode(rows: Vector[MilmFixture.MetricRow]): String =
    rank(rows).head.objectCode

  /** Convenience: return only the top-ranked metricId. */
  def topMetricId(rows: Vector[MilmFixture.MetricRow]): String =
    rank(rows).head.metricId
}
