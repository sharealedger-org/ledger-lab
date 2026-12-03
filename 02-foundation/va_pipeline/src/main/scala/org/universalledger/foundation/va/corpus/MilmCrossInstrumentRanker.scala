package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, FileReader}
import scala.collection.mutable

/**
 * MilmCrossInstrumentRanker — partial-tuple scan across all instruments in a cell.
 *
 * Purpose: given a partial tuple context (agencyName, nigpClass, event), scan
 * `relationships.csv` for every distinct (vendor_id, fiscal_year) combination that
 * appears in that cross-hierarchy cell, score each one against the joint distribution
 * from a MilmTupleIndex, and return them ranked by anomaly score descending.
 *
 * This is the "inventory/loss" operation: once an unusual intersection position is
 * identified (e.g. medical services at a prison facility), find every instrument
 * that has ever occupied that position, across all years, and surface the most
 * anomalous ones.  An analyst does not need to know which vendor to look at — the
 * ranker produces the candidate list from the structural position alone.
 *
 * The partial tuple may omit dimensions to broaden the scan:
 *   - agencyName only: find all vendors that have ever supplied this agency,
 *     ranked by cross-hierarchy anomaly.
 *   - nigpClass only: find all agencies that have ever received this commodity class,
 *     and all vendors who served them, ranked by anomaly.
 *   - Both: the targeted case — all vendors in the specific (class, event, agency) cell.
 *
 * Memory contract: accumulates one ScoredCell per distinct (vendor, year, commodity,
 * event, agency) combination matching the partial tuple.  The number of matching rows
 * is bounded by the number of rows in relationships.csv that satisfy the filter.
 * For a narrow cell (specific agency × class) this is typically hundreds to thousands
 * of rows.  For a broad scan (class only) it may be millions — in that case callers
 * should restrict by year or use maxRows.
 */
object MilmCrossInstrumentRanker {

  /**
   * One scored result: a (vendor, year) position in the scanned cell.
   *
   * @param obs          the full TupleObservation for this row
   * @param score        anomaly score from the MilmTupleIndex
   * @param rank         1-based rank in the result set (1 = most anomalous)
   */
  case class ScoredCell(
    obs:   MilmTupleIndex.TupleObservation,
    score: MilmTupleIndex.TupleAnomalyScore,
    rank:  Int
  )

  /**
   * Partial tuple filter.  Any field set to None matches all values.
   *
   * @param agencyName   optional agency name filter (exact match on agency_description)
   * @param nigpClass    optional 2-digit NIGP class filter
   * @param event        optional event type filter (COMMITMENT / EXPENSE_PAYMENT)
   * @param fiscalYear   optional fiscal year filter
   */
  case class TupleFilter(
    agencyName: Option[String] = None,
    nigpClass:  Option[String] = None,
    event:      Option[String] = None,
    fiscalYear: Option[Int]    = None
  )

  /**
   * Scan relationships.csv for all rows matching the partial tuple filter, score each
   * against the provided index, aggregate amounts per (vendor, year, nigpCode, event,
   * agency), and return the ranked list of ScoredCells.
   *
   * Aggregation: when multiple rows match the same (vendor, year, commodity, event,
   * agency) key — e.g. because the same NIGP code appears under multiple contract IDs —
   * their absolute_amounts are summed before scoring.  This matches the semantics of
   * MilmCommodityRanker, which also sums across contracts.
   *
   * @param relationshipsPath  path to relationships.csv
   * @param index              pre-built MilmTupleIndex (built from same or prior file)
   * @param filter             partial tuple — at least one field should be set for a
   *                           meaningful bounded scan
   * @param maxRows            optional streaming cap (None = read all matching rows)
   * @return                   ranked ScoredCell results, most anomalous first
   */
  def scan(
    relationshipsPath: String,
    index:             MilmTupleIndex.Index,
    filter:            TupleFilter,
    maxRows:           Option[Long] = None
  ): Vector[ScoredCell] = {

    // Accumulate (vendor, year, nigpCode, event, agency) → summed absolute_amount
    val acc = mutable.HashMap[
      (String, Int, String, String, String), BigDecimal]()

    val br = new BufferedReader(new FileReader(relationshipsPath))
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

      var read = 0L
      var line = br.readLine()
      while (line != null && maxRows.forall(_ > read)) {
        val f = line.split(",", -1)
        if (f.length > math.max(abCol, cmCol)) {
          val vid  = f(viCol).trim
          val fy   = try f(fyCol).trim.toInt catch { case _: Exception => 0 }
          val ev   = f(evCol).trim
          val ag   = { val d = f(agCol).trim; if (d.nonEmpty) d else f(agRaw).trim }
          val comm = f(cmCol).trim
          val ab   = try BigDecimal(f(abCol).trim) catch { case _: Exception => BigDecimal(0) }
          val cls  = if (comm.length >= 2 && comm.take(2).forall(_.isDigit)) comm.take(2) else comm

          val matchesAgency    = filter.agencyName.forall(_ == ag)
          val matchesClass     = filter.nigpClass.forall(_ == cls)
          val matchesEvent     = filter.event.forall(_ == ev)
          val matchesYear      = filter.fiscalYear.forall(_ == fy)

          if (fy > 0 && matchesAgency && matchesClass && matchesEvent && matchesYear) {
            val key = (vid, fy, comm, ev, ag)
            acc(key) = acc.getOrElse(key, BigDecimal(0)) + ab
            read += 1
          }
        }
        line = br.readLine()
      }
    } finally br.close()

    // Build TupleObservations from the aggregated cells and score them
    val observations = acc.map { case ((vid, fy, comm, ev, ag), totalAmt) =>
      val cls = if (comm.length >= 2 && comm.take(2).forall(_.isDigit)) comm.take(2) else comm
      MilmTupleIndex.TupleObservation(vid, fy, ev, ag, comm, cls, totalAmt)
    }.toVector

    val ranked = index.rank(observations)
    ranked.zipWithIndex.map { case (scored, i) =>
      ScoredCell(obs = scored.obs, score = scored, rank = i + 1)
    }
  }
}
