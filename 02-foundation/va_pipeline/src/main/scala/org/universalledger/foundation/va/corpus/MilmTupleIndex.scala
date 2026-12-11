package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, FileReader}
import scala.collection.mutable

/**
 * MilmTupleIndex — joint distribution over the intersection of the two procurement hierarchies.
 *
 * Purpose: build the cross-hierarchy frequency distribution from `relationships.csv` and
 * score individual tuple cells by how anomalous they are relative to the learned joint prior.
 *
 * The two hierarchies in Virginia procurement data:
 *
 *   Government hierarchy (receiving side):
 *     Function → Program → Agency → Fund
 *
 *   Procurement hierarchy (supply side):
 *     Vendor → NIGP class (2-digit) → NIGP commodity (5-digit) → Event type → Fiscal year
 *
 * Each row in relationships.csv is an intersection point:
 *   (vendor_id, fiscal_year, event, currency, agency, fund, commodity, contract_id, amount)
 *
 * The index builds the joint distribution over (nigpClass, event, agencyName) — the
 * cross-hierarchy combination cell — capturing:
 *   - how many distinct (vendor, year) pairs appear in each cell
 *   - the median and p95 amount for each cell
 *
 * A TupleObservation's anomaly score is the gap between its actual amount and the
 * median for its (nigpClass, event, agencyName) cell.  A cell with near-zero historical
 * frequency scores every observation in it as anomalous regardless of amount magnitude.
 *
 * This is the Kepler residual at the intersection level: not "this metric moved most"
 * but "this combination of supply-side and receiving-side dimensions is inconsistent
 * with the learned joint distribution."
 *
 * Design note: the joint distribution deliberately uses the 2-digit NIGP class (not the
 * 5-digit code) as the commodity dimension.  At class resolution, medical services (class 94)
 * and construction (class 91) are distinct categories.  At commodity resolution, the cell
 * count per (class, event, agency) would be too sparse for a meaningful prior.
 */
object MilmTupleIndex {

  // ── Data types ──────────────────────────────────────────────────────────────

  /**
   * One row from relationships.csv, projected to the fields the tuple index needs.
   *
   * @param vendorId    supply-side instrument identity
   * @param fiscalYear  time dimension
   * @param event       COMMITMENT or EXPENSE_PAYMENT (or other event types)
   * @param agencyName  receiving-side identity — name string from agency_description column,
   *                    or the numeric agency code when agency_description is absent
   * @param nigpCode    5-digit NIGP commodity code from the commodity column
   * @param nigpClass   2-digit prefix of nigpCode (the rollup category)
   * @param amount      absolute_amount — always non-negative, used for scoring
   * @param residual    accounting residual for this vendor×year: |committedAmount − postedAmount|.
   *                    Zero when fully reconciled or when no posting data is available.
   *                    Populated by MilmResidualJoin.  Non-zero means the accounting system's
   *                    own records disagree about how much of the commitment was settled —
   *                    the Kepler gap that feeds back into the label completion ranking.
   */
  case class TupleObservation(
    vendorId:   String,
    fiscalYear: Int,
    event:      String,
    agencyName: String,
    nigpCode:   String,
    nigpClass:  String,
    amount:     BigDecimal,
    residual:   BigDecimal = BigDecimal(0)
  )

  /**
   * The joint-distribution cell for one (nigpClass, event, agencyName) combination.
   *
   * @param nigpClass          2-digit NIGP class
   * @param event              transaction event type
   * @param agencyName         receiving agency name
   * @param observationCount   number of distinct (vendor, year) pairs seen in this cell
   * @param sortedAmounts      all observed amounts, sorted ascending (for percentile reads)
   */
  case class CellDistribution(
    nigpClass:        String,
    event:            String,
    agencyName:       String,
    observationCount: Int,
    sortedAmounts:    Vector[BigDecimal]
  ) {
    /** Median amount for this cell.  Zero for empty cells. */
    def median: BigDecimal =
      if (sortedAmounts.isEmpty) BigDecimal(0)
      else {
        val n = sortedAmounts.length
        if (n % 2 == 1) sortedAmounts(n / 2)
        else (sortedAmounts(n / 2 - 1) + sortedAmounts(n / 2)) / 2
      }

    /** 95th percentile amount.  Falls back to max when fewer than 20 observations. */
    def p95: BigDecimal =
      if (sortedAmounts.isEmpty) BigDecimal(0)
      else sortedAmounts(math.min((sortedAmounts.length * 95 / 100), sortedAmounts.length - 1))
  }

  /**
   * Anomaly score for one TupleObservation relative to its cell distribution.
   *
   * @param obs               the observation being scored
   * @param cellKey           the (nigpClass, event, agencyName) cell this observation belongs to
   * @param cellObs           number of distinct (vendor, year) pairs ever seen in this cell
   * @param cellMedian        median amount for this cell across all observations
   * @param amountResidual    |obs.amount - cellMedian|: how far this observation is from typical
   * @param rarityPenalty     extra weight applied when the cell is structurally rare (< 5 observations)
   * @param anomalyScore      amountResidual * (1 + rarityPenalty): combined signal
   * @param residualFailureScore       (amountResidual + |obs.residual|) * (1 + rarityPenalty). "Residual prediction-failure", the first member of the Kepler-type family (docs/MILM_STRUCTURAL_LOSS_DESIGN.md §3.6); formerly keplerScore:
   *                          Kepler-enhanced score that adds the accounting residual.
   *                          Equals anomalyScore when obs.residual == 0.
   *                          A label completion ranked by residualFailureScore surfaces observations
   *                          where the accounting system's own gap amplifies the investigation
   *                          priority — the label leads to the metric leads back to the label.
   */
  case class TupleAnomalyScore(
    obs:            TupleObservation,
    cellKey:        (String, String, String),
    cellObs:        Int,
    cellMedian:     BigDecimal,
    amountResidual: BigDecimal,
    rarityPenalty:  BigDecimal,
    anomalyScore:   BigDecimal,
    residualFailureScore:    BigDecimal
  )

  // ── Index ──────────────────────────────────────────────────────────────────

  /**
   * The built index: a map from (nigpClass, event, agencyName) → CellDistribution.
   * Built by a single streaming pass over relationships.csv.
   */
  class Index(val cells: Map[(String, String, String), CellDistribution]) {

    /** Look up the cell distribution for a given (nigpClass, event, agencyName) triple.
     *  Returns None when the combination has never been observed in the training data. */
    def cell(nigpClass: String, event: String, agencyName: String): Option[CellDistribution] =
      cells.get((nigpClass, event, agencyName))

    /**
     * Score one TupleObservation against the joint distribution.
     *
     * Anomaly score = |amount - cellMedian| * (1 + rarityPenalty)
     *
     * rarityPenalty = max(0, (5 - observationCount)) — a cell with 0 prior observations
     * scores 5× the raw amount residual; a cell with 1 prior observation scores 4×, etc.
     * This encodes the intuition that an observation in a structurally rare cell is more
     * noteworthy than the same amount in a well-populated cell.
     *
     * When the cell has never been observed (new combination), cellMedian = 0 and
     * rarityPenalty = 5, so anomalyScore = amount * 6 — the highest possible multiplier.
     */
    def score(obs: TupleObservation): TupleAnomalyScore = {
      val key = (obs.nigpClass, obs.event, obs.agencyName)
      val (median, obsCount) = cells.get(key) match {
        case Some(c) => (c.median, c.observationCount)
        case None    => (BigDecimal(0), 0)
      }
      val amtResidual = (obs.amount - median).abs
      val rarity      = BigDecimal(math.max(0, 5 - obsCount))
      val factor      = BigDecimal(1) + rarity
      TupleAnomalyScore(
        obs            = obs,
        cellKey        = key,
        cellObs        = obsCount,
        cellMedian     = median,
        amountResidual = amtResidual,
        rarityPenalty  = rarity,
        anomalyScore   = amtResidual * factor,
        residualFailureScore    = (amtResidual + obs.residual.abs) * factor
      )
    }

    /**
     * Rank by anomalyScore (amount residual from cell median × rarity — no accounting residual).
     * This is the structural rarity signal from the cross-hierarchy joint distribution alone.
     */
    def rank(observations: Vector[TupleObservation]): Vector[TupleAnomalyScore] =
      observations.map(score).sortWith { (a, b) =>
        a.anomalyScore > b.anomalyScore ||
          (a.anomalyScore == b.anomalyScore && a.obs.amount > b.obs.amount)
      }

    /**
     * Rank by residualFailureScore: (amountResidual + |accountingResidual|) × (1 + rarityPenalty).
     *
     * This is the full label→metric→label loop:
     *   - The user supplies a partial label (e.g. "medical commitments")
     *   - The scorer finds anomalous cells in the cross-hierarchy distribution
     *   - The accounting residual (committed vs. posted gap) amplifies the score
     *     for observations where the books have an open question about settlement
     *   - The amplified score produces a different label completion ranking —
     *     surfacing observations that are both structurally rare AND accounting-unsettled
     *
     * When all obs.residual fields are zero, rankByResidualFailure == rank (identical results).
     */
    def rankByResidualFailure(observations: Vector[TupleObservation]): Vector[TupleAnomalyScore] =
      observations.map(score).sortWith { (a, b) =>
        a.residualFailureScore > b.residualFailureScore ||
          (a.residualFailureScore == b.residualFailureScore && a.obs.amount > b.obs.amount)
      }

    /**
     * Partial-tuple completion: given a partial context (nigpClass, event), return all
     * observed cells matching that context, ranked by p95 amount descending.
     * Used to answer: "for this category of spending in this event type, which agencies
     * have the largest observed amounts?" — the receiving-side completion.
     */
    def completeAgency(nigpClass: String, event: String): Vector[(String, CellDistribution)] =
      cells.collect {
        case ((nc, ev, ag), dist) if nc == nigpClass && ev == event => ag -> dist
      }.toVector.sortBy(-_._2.p95)

    /**
     * Partial-tuple completion: given a partial context (agencyName, event), return all
     * observed cells matching that context, ranked by p95 amount descending.
     * Used to answer: "for this agency, in this event type, what commodity categories
     * appear?" — the supply-side completion.
     */
    def completeCommodityClass(agencyName: String, event: String): Vector[(String, CellDistribution)] =
      cells.collect {
        case ((nc, ev, ag), dist) if ag == agencyName && ev == event => nc -> dist
      }.toVector.sortBy(-_._2.p95)
  }

  // ── Builder ────────────────────────────────────────────────────────────────

  /**
   * Build the index from aim_tuples.csv (the pre-aggregated corpus-pass output).
   *
   * Preferred over `build(relationships.csv)` for live session use: aim_tuples.csv
   * is pre-aggregated to (vendor, fy, event, nigpClass, nigpCode, agencyName) grain,
   * so this reads far fewer rows than the raw 3.87M-row relationships file.
   *
   * Memory contract: same as build() — one entry per observed (nigpClass, event, agencyName)
   * cell.  The cell count is bounded by the sparse intersection observed in the corpus.
   *
   * @param aimTuplesPath  path to aim_tuples.csv
   * @param maxRows        optional row cap for testing (None = read all rows)
   */
  def buildFromTuples(aimTuplesPath: String, maxRows: Option[Long] = None): Index = {
    val br = new BufferedReader(new FileReader(aimTuplesPath))
    val acc = mutable.HashMap[(String, String, String), mutable.ArrayBuffer[BigDecimal]]()
    try {
      val header = br.readLine()
      if (header == null) return new Index(Map.empty)
      val cols = header.split(",", -1).map(_.trim).zipWithIndex.toMap
      // aim_tuples.csv schema: vendor_id, fiscal_year, event, nigp_class, nigp_code, agency_name, total_amount, row_count
      val evCol  = cols.getOrElse("event",        2)
      val ncCol  = cols.getOrElse("nigp_class",   3)
      val agCol  = cols.getOrElse("agency_name",  5)
      val amCol  = cols.getOrElse("total_amount", 6)
      var read   = 0L
      var line   = br.readLine()
      while (line != null && maxRows.forall(_ > read)) {
        val f = line.split(",", -1)
        if (f.length > math.max(amCol, agCol)) {
          val event  = f(evCol).trim
          val nc     = f(ncCol).trim
          val agency = f(agCol).trim
          val amount = try BigDecimal(f(amCol).trim) catch { case _: Exception => BigDecimal(0) }
          val key    = (nc, event, agency)
          acc.getOrElseUpdate(key, mutable.ArrayBuffer.empty[BigDecimal]) += amount
          read += 1
        }
        line = br.readLine()
      }
    } finally br.close()
    val built = acc.map { case (key @ (cls, ev, ag), amounts) =>
      val sorted = amounts.toVector.sorted
      key -> CellDistribution(cls, ev, ag, sorted.length, sorted)
    }.toMap
    new Index(built)
  }

  /**
   * Build the index from a relationships.csv file in a single streaming pass.
   *
   * Memory contract: accumulates one List[BigDecimal] of amounts per (nigpClass, event,
   * agencyName) cell.  At ~5,000 NIGP classes × 2 event types × 323 agencies = ~3.2M
   * potential cells, but the observed cell count is far smaller (sparse intersection).
   * Actual peak accumulation is bounded by the number of distinct cells observed.
   *
   * @param relationshipsPath  path to relationships.csv
   * @param maxRows            optional row cap for testing (None = read all rows)
   */
  def build(relationshipsPath: String, maxRows: Option[Long] = None): Index = {
    val br = new BufferedReader(new FileReader(relationshipsPath))
    // cell → mutable list of amounts (sorted at build completion)
    val acc = mutable.HashMap[(String, String, String), mutable.ArrayBuffer[BigDecimal]]()
    try {
      val header = br.readLine()
      if (header == null) return new Index(Map.empty)
      val cols = header.split(",", -1).map(_.trim).zipWithIndex.toMap

      val evCol   = cols.getOrElse("event",          2)
      val agCol   = cols.getOrElse("agency_description", 13)
      val agRawCol = cols.getOrElse("agency",         4)   // fallback when description absent
      val cmCol   = cols.getOrElse("commodity",       6)
      val abCol   = cols.getOrElse("absolute_amount", 10)

      var read = 0L
      var line = br.readLine()
      while (line != null && maxRows.forall(_ > read)) {
        val f = line.split(",", -1)
        if (f.length > math.max(abCol, cmCol)) {
          val event  = f(evCol).trim
          val agency = { val d = f(agCol).trim; if (d.nonEmpty) d else f(agRawCol).trim }
          val comm   = f(cmCol).trim
          val ab     = try BigDecimal(f(abCol).trim) catch { case _: Exception => BigDecimal(0) }
          // 2-digit NIGP class: first two characters of commodity code when numeric
          val cls    = if (comm.length >= 2 && comm.take(2).forall(_.isDigit)) comm.take(2) else comm
          val key    = (cls, event, agency)
          acc.getOrElseUpdate(key, mutable.ArrayBuffer.empty[BigDecimal]) += ab
          read += 1
        }
        line = br.readLine()
      }
    } finally br.close()

    val built = acc.map { case (key @ (cls, ev, ag), amounts) =>
      val sorted = amounts.toVector.sorted
      key -> CellDistribution(cls, ev, ag, sorted.length, sorted)
    }.toMap
    new Index(built)
  }
}
