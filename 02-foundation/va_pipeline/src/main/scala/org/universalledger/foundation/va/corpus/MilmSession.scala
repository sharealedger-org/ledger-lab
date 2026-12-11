package org.universalledger.foundation.va.corpus

/**
 * MilmSession — stateful exploration session over the cross-hierarchy tuple index.
 *
 * A session holds a partial tuple context (some dimensions bound, others open) and
 * exposes three views of the data consistent with that context:
 *
 *   renderBiTable    — standard BI variance report: agency × class × year, sorted by
 *                      YoY delta descending.  What every BI tool produces.  The
 *                      on-ramp: proves the data is real, familiar to any analyst.
 *
 *   renderAnomalySurface — same observations, sorted by cross-hierarchy anomaly score
 *                      instead of raw amount.  Surfaces what the BI table buries.
 *                      Kaveh Ofogh at rank 1, not at rank 10 behind the express lanes
 *                      contract.
 *
 *   renderNarrative  — structured summary for LLM narration: the most anomalous cell,
 *                      its observation count, the outlier vendor, and the proposed next
 *                      dimension to bind.  The language model wraps this in prose; the
 *                      session produces the typed facts.
 *
 * Sessions are immutable: bind() returns a new session.  The history records every
 * dimension binding in order so the session can be replayed or inspected.
 *
 * Design principle: the session never pre-knows what it will find.  complete() asks
 * the index "given what is bound, what values for this dimension produce the highest
 * anomaly signal?"  The answer comes from the joint distribution, not from the caller.
 */
object MilmSession {

  // ── Dimension enumeration ────────────────────────────────────────────────────

  sealed trait Dimension
  case object NigpClass  extends Dimension  // 2-digit NIGP class
  case object NigpCode   extends Dimension  // 5-digit NIGP commodity
  case object Event      extends Dimension  // COMMITMENT / EXPENSE_PAYMENT / ...
  case object AgencyName extends Dimension  // receiving agency name
  case object VendorId   extends Dimension  // supply-side instrument ID
  case object FiscalYear extends Dimension  // year (Int as String)

  val allDimensions: Vector[Dimension] =
    Vector(NigpClass, NigpCode, Event, AgencyName, VendorId, FiscalYear)

  // ── Bound context ────────────────────────────────────────────────────────────

  /**
   * The set of currently bound dimension values.
   * Unbound dimensions are absent from the map.
   */
  case class BoundContext(bindings: Map[Dimension, String] = Map.empty) {
    def bind(dim: Dimension, value: String): BoundContext =
      copy(bindings = bindings + (dim -> value))
    def get(dim: Dimension): Option[String] = bindings.get(dim)
    def isBound(dim: Dimension): Boolean = bindings.contains(dim)
    def openDimensions: Vector[Dimension] = allDimensions.filterNot(isBound)

    /** True when obs matches all bound dimensions. */
    def matches(obs: MilmTupleIndex.TupleObservation): Boolean =
      bindings.forall {
        case (NigpClass,  v) => obs.nigpClass  == v
        case (NigpCode,   v) => obs.nigpCode   == v
        case (Event,      v) => obs.event      == v
        case (AgencyName, v) => obs.agencyName == v
        case (VendorId,   v) => obs.vendorId   == v
        case (FiscalYear, v) => obs.fiscalYear.toString == v
      }

    /** Extract the value of a dimension from an observation. */
    def valueOf(dim: Dimension, obs: MilmTupleIndex.TupleObservation): String = dim match {
      case NigpClass  => obs.nigpClass
      case NigpCode   => obs.nigpCode
      case Event      => obs.event
      case AgencyName => obs.agencyName
      case VendorId   => obs.vendorId
      case FiscalYear => obs.fiscalYear.toString
    }
  }

  // ── Session history ──────────────────────────────────────────────────────────

  case class SessionStep(
    dim:              Dimension,
    value:            String,
    candidatesBefore: Int   // how many candidates were visible before this binding
  )

  // ── Completion candidates ────────────────────────────────────────────────────

  /**
   * One candidate value for an open dimension, with the aggregate anomaly signal
   * that would result from binding it.
   *
   * @param value          the candidate dimension value
   * @param observationCount  distinct (vendor, year) pairs seen with this value
   *                          in the current context
   * @param maxAnomalyScore   the highest single-observation anomaly score in this slice
   * @param totalAmount       sum of amounts across all observations in this slice
   * @param yoyDeltaAbs       absolute YoY delta for the most recent year visible
   *                          (zero when FiscalYear is unbound — requires year context)
   */
  case class Completion(
    value:            String,
    observationCount: Int,
    maxAnomalyScore:  BigDecimal,
    totalAmount:      BigDecimal
  )

  // ── BI table row ─────────────────────────────────────────────────────────────

  /**
   * One row of the BI variance table.
   * Sorted by yoyDelta descending — the standard financial report order.
   */
  case class BiTableRow(
    agencyName:  String,
    nigpClass:   String,
    fiscalYear:  Int,
    vendorCount: Int,
    totalAmount: BigDecimal,
    priorAmount: BigDecimal,
    yoyDelta:    BigDecimal,
    yoyPct:      Option[BigDecimal]  // None when prior=0
  )

  // ── Anomaly surface row ───────────────────────────────────────────────────────

  /**
   * One row of the anomaly surface.
   * Sorted by anomalyScore descending — the discovery order.
   */
  case class AnomalySurfaceRow(
    rank:         Int,
    vendorId:     String,
    agencyName:   String,
    nigpClass:    String,
    nigpCode:     String,
    event:        String,
    fiscalYear:   Int,
    amount:       BigDecimal,
    cellObs:      Int,
    cellMedian:   BigDecimal,
    anomalyScore: BigDecimal
  )

  // ── Narrative summary ─────────────────────────────────────────────────────────

  /**
   * Structured summary of the current session state for LLM narration.
   * The language model wraps these typed facts in prose; it does not compute them.
   */
  case class NarrativeSummary(
    boundDimensions:    Map[String, String],  // human-readable dimension names → values
    candidateCount:     Int,                  // total observations consistent with context
    distinctVendors:    Int,
    distinctAgencies:   Int,
    topAnomalyScore:    BigDecimal,
    topVendorId:        String,
    topAgencyName:      String,
    topFiscalYear:      Int,
    topAmount:          BigDecimal,
    topCellObs:         Int,
    topCellMedian:      BigDecimal,
    outlierRatio:       BigDecimal,           // topAmount / topCellMedian, or topAmount if median=0
    suggestedNextDim:   Option[String],       // name of the most informative next dimension to bind
    suggestedNextValues: Vector[String]       // top 3 candidate values for that dimension
  )

  // ── Session ───────────────────────────────────────────────────────────────────

  /**
   * An immutable exploration session.
   *
   * @param index        the pre-built MilmTupleIndex (built once, shared across sessions)
   * @param observations all TupleObservations loaded for scoring (the full corpus slice
   *                     consistent with the initial unbound context, or a pre-filtered set)
   * @param context      currently bound dimensions
   * @param history      sequence of bind() calls that produced this session
   */
  class Session private[MilmSession](
    val index:        MilmTupleIndex.Index,
    val observations: Vector[MilmTupleIndex.TupleObservation],
    val context:      BoundContext,
    val history:      Vector[SessionStep]
  ) {

    /** All observations consistent with the current bound context. */
    lazy val activeObservations: Vector[MilmTupleIndex.TupleObservation] =
      observations.filter(context.matches)

    /** All active observations scored and ranked by anomaly score (no accounting residual). */
    lazy val rankedCandidates: Vector[MilmTupleIndex.TupleAnomalyScore] =
      index.rank(activeObservations)

    /** All active observations scored and ranked by Kepler score (includes accounting residual). */
    lazy val rankedCandidatesResidualFailure: Vector[MilmTupleIndex.TupleAnomalyScore] =
      index.rankByResidualFailure(activeObservations)

    /** Total number of active observations. */
    def candidateCount: Int = activeObservations.length

    /**
     * Bind a dimension value and return a new session with that dimension fixed.
     * The history records how many candidates were visible before the binding.
     */
    def bind(dim: Dimension, value: String): Session =
      new Session(
        index        = index,
        observations = observations,
        context      = context.bind(dim, value),
        history      = history :+ SessionStep(dim, value, candidateCount)
      )

    /**
     * For an open dimension, return candidate values ranked by the maximum anomaly
     * score visible in that value's slice — the most informative next step.
     *
     * "Informative" means: binding this value would expose the highest anomaly signal.
     * This steers exploration toward the unexpected, not toward the most common or
     * the largest in absolute terms.
     *
     * Uses structural rarity + amount residual only (no accounting residual).
     * Use completeWithResidual for the full label→metric→label loop.
     */
    def complete(dim: Dimension): Vector[Completion] =
      completeBy(dim, useResidualFailure = false)

    /**
     * For an open dimension, return candidate values ranked by the maximum Kepler score —
     * the full label→metric→label loop.
     *
     * Kepler score = (amountResidual + |accountingResidual|) × (1 + rarityPenalty).
     *
     * When a vendor×year has an unresolved gap between its committed amount and what was
     * posted to the ledger, that gap amplifies the investigation priority of that dimension
     * value.  The label completion the user sees is different from what complete() returns:
     * observations that are both cross-hierarchy anomalous AND accounting-unsettled surface
     * higher, even if their raw committed amount is smaller than a fully-reconciled peer.
     *
     * When all obs.residual == 0, returns the same ranking as complete().
     */
    def completeWithResidual(dim: Dimension): Vector[Completion] =
      completeBy(dim, useResidualFailure = true)

    private def completeBy(dim: Dimension, useResidualFailure: Boolean): Vector[Completion] = {
      if (context.isBound(dim)) return Vector.empty
      val grouped = activeObservations.groupBy(obs => context.valueOf(dim, obs))
      grouped.map { case (value, obs) =>
        val scores    = obs.map(index.score)
        val topScore  = if (useResidualFailure) scores.map(_.residualFailureScore).max
                        else           scores.map(_.anomalyScore).max
        Completion(
          value            = value,
          observationCount = obs.length,
          maxAnomalyScore  = topScore,
          totalAmount      = obs.map(_.amount).sum
        )
      }.toVector.sortWith { (a, b) =>
        a.maxAnomalyScore > b.maxAnomalyScore ||
          (a.maxAnomalyScore == b.maxAnomalyScore && a.totalAmount > b.totalAmount)
      }
    }

    /**
     * Render the BI variance table: agency × class × year, sorted by absolute YoY delta.
     * This is the standard financial report — what every BI tool produces.
     * When FiscalYear is unbound, computes YoY deltas across all consecutive year pairs.
     */
    def renderBiTable: Vector[BiTableRow] = {
      // Group by (agency, nigpClass, fiscalYear) → sum amounts
      val byCell = activeObservations
        .groupBy(o => (o.agencyName, o.nigpClass, o.fiscalYear))
        .map { case ((ag, cls, fy), obs) =>
          (ag, cls, fy) -> (obs.map(_.amount).sum, obs.map(_.vendorId).toSet.size)
        }

      // Build YoY deltas: for each (agency, class), pair consecutive years
      val byAgCls = byCell.keys.map(k => (k._1, k._2)).toSet
      byAgCls.toVector.flatMap { case (ag, cls) =>
        val years = byCell.keys.collect { case (`ag`, `cls`, fy) => fy }.toVector.sorted
        years.sliding(2).collect { case Vector(priorFy, currFy) =>
          val (currAmt, vendorCount) = byCell((ag, cls, currFy))
          val (priorAmt, _)          = byCell.getOrElse((ag, cls, priorFy), (BigDecimal(0), 0))
          val delta = currAmt - priorAmt
          val pct   = if (priorAmt == 0) None
                      else Some(((delta / priorAmt) * 100).setScale(1, BigDecimal.RoundingMode.HALF_UP))
          BiTableRow(ag, cls, currFy, vendorCount, currAmt, priorAmt, delta, pct)
        }.toVector
      }.sortWith { (a, b) =>
        a.yoyDelta.abs > b.yoyDelta.abs ||
          (a.yoyDelta.abs == b.yoyDelta.abs && a.totalAmount > b.totalAmount)
      }
    }

    /**
     * Render the anomaly surface: same observations, sorted by cross-hierarchy anomaly
     * score instead of raw YoY delta.  This is what the BI table buries.
     *
     * @param useResidual  when true, sort by residualFailureScore (includes accounting residual);
     *                     when false (default), sort by anomalyScore (structural rarity only).
     *                     Use true for the full label→metric→label loop.
     */
    def renderAnomalySurface(useResidual: Boolean = false): Vector[AnomalySurfaceRow] = {
      val ranked = if (useResidual) rankedCandidatesResidualFailure else rankedCandidates
      ranked.zipWithIndex.map { case (s, i) =>
        AnomalySurfaceRow(
          rank         = i + 1,
          vendorId     = s.obs.vendorId,
          agencyName   = s.obs.agencyName,
          nigpClass    = s.obs.nigpClass,
          nigpCode     = s.obs.nigpCode,
          event        = s.obs.event,
          fiscalYear   = s.obs.fiscalYear,
          amount       = s.obs.amount,
          cellObs      = s.cellObs,
          cellMedian   = s.cellMedian,
          anomalyScore = if (useResidual) s.residualFailureScore else s.anomalyScore
        )
      }
    }

    /**
     * Render the narrative summary: typed facts for the LLM to wrap in prose.
     * Includes the most anomalous observation, its cell context, and the most
     * informative next dimension to bind with its top candidate values.
     */
    def renderNarrative: NarrativeSummary = {
      val top = rankedCandidates.headOption
      val dimNames = Map[Dimension, String](
        NigpClass  -> "commodity_class",
        NigpCode   -> "commodity_code",
        Event      -> "event_type",
        AgencyName -> "agency",
        VendorId   -> "vendor_id",
        FiscalYear -> "fiscal_year"
      )
      val boundReadable = context.bindings.map { case (d, v) => dimNames(d) -> v }

      // Most informative next dimension: the open dimension with the highest
      // max-anomaly-score completion candidate
      val openDims = context.openDimensions
      val (suggestedDim, suggestedVals) = if (openDims.isEmpty || rankedCandidates.isEmpty) {
        (None, Vector.empty[String])
      } else {
        val candidates = openDims
          .map(d => (d, complete(d)))
          .filter(_._2.nonEmpty)
        if (candidates.isEmpty) {
          (None, Vector.empty[String])
        } else {
          val (bestDim, bestCompletions) = candidates.maxBy(_._2.head.maxAnomalyScore)
          (Some(dimNames(bestDim)), bestCompletions.take(3).map(_.value))
        }
      }

      val outlierRatio = top match {
        case None    => BigDecimal(0)
        case Some(s) =>
          if (s.cellMedian == 0) s.obs.amount
          else (s.obs.amount / s.cellMedian).setScale(0, BigDecimal.RoundingMode.HALF_UP)
      }

      NarrativeSummary(
        boundDimensions     = boundReadable,
        candidateCount      = candidateCount,
        distinctVendors     = activeObservations.map(_.vendorId).toSet.size,
        distinctAgencies    = activeObservations.map(_.agencyName).toSet.size,
        topAnomalyScore     = top.map(_.anomalyScore).getOrElse(BigDecimal(0)),
        topVendorId         = top.map(_.obs.vendorId).getOrElse(""),
        topAgencyName       = top.map(_.obs.agencyName).getOrElse(""),
        topFiscalYear       = top.map(_.obs.fiscalYear).getOrElse(0),
        topAmount           = top.map(_.obs.amount).getOrElse(BigDecimal(0)),
        topCellObs          = top.map(_.cellObs).getOrElse(0),
        topCellMedian       = top.map(_.cellMedian).getOrElse(BigDecimal(0)),
        outlierRatio        = outlierRatio,
        suggestedNextDim    = suggestedDim,
        suggestedNextValues = suggestedVals
      )
    }
  }

  // ── Factory ───────────────────────────────────────────────────────────────────

  /**
   * Open a new session with no bound dimensions.
   * The caller supplies the full set of TupleObservations to explore.
   * Typically produced by MilmCrossInstrumentRanker.loadAll or a full
   * relationships.csv read.
   */
  def open(
    index:        MilmTupleIndex.Index,
    observations: Vector[MilmTupleIndex.TupleObservation]
  ): Session =
    new Session(index, observations, BoundContext(), Vector.empty)

  /**
   * Open a session directly from a ReportingPass REPORT/ directory.
   *
   * Reads aim_tuples.csv (pre-aggregated observations), aim_residuals.csv
   * (committed vs. posted gap per vendor×year), builds the tuple index from the
   * pre-aggregated file, annotates observations with residuals, and returns a
   * fully-initialised session with no bound dimensions.
   *
   * This is the standard entry point for live session use.  It replaces the previous
   * pattern of streaming 3.87M rows from relationships.csv at session-open time.
   *
   * @param reportPath  path to the REPORT/ directory (e.g. ".../output_full/REPORT/")
   * @return            an open session ready for dimension binding and rendering
   */
  def loadFromReport(reportPath: String): Session = {
    import java.io.{BufferedReader, FileReader}

    val base = reportPath.stripSuffix("/")

    // ── 1. Read aim_tuples.csv → TupleObservation (residual = 0 initially) ──
    val tuplesCsv = base + "/aim_tuples.csv"
    val observations: Vector[MilmTupleIndex.TupleObservation] = {
      val buf = scala.collection.mutable.ArrayBuffer[MilmTupleIndex.TupleObservation]()
      val br  = new BufferedReader(new FileReader(tuplesCsv))
      try {
        val header = br.readLine()
        if (header != null) {
          val cols   = header.split(",", -1).map(_.trim).zipWithIndex.toMap
          // aim_tuples.csv: vendor_id, fiscal_year, event, nigp_class, nigp_code, agency_name, total_amount, row_count
          val viCol  = cols.getOrElse("vendor_id",    0)
          val fyCol  = cols.getOrElse("fiscal_year",  1)
          val evCol  = cols.getOrElse("event",        2)
          val ncCol  = cols.getOrElse("nigp_class",   3)
          val nkCol  = cols.getOrElse("nigp_code",    4)
          val agCol  = cols.getOrElse("agency_name",  5)
          val amCol  = cols.getOrElse("total_amount", 6)
          var line   = br.readLine()
          while (line != null) {
            val f = line.split(",", -1)
            if (f.length > math.max(amCol, agCol)) {
              val fy = try f(fyCol).trim.toInt catch { case _: Exception => 0 }
              val am = try BigDecimal(f(amCol).trim) catch { case _: Exception => BigDecimal(0) }
              if (fy > 0 && am >= 0)
                buf += MilmTupleIndex.TupleObservation(
                  vendorId   = f(viCol).trim,
                  fiscalYear = fy,
                  event      = f(evCol).trim,
                  agencyName = f(agCol).trim,
                  nigpCode   = f(nkCol).trim,
                  nigpClass  = f(ncCol).trim,
                  amount     = am
                )
            }
            line = br.readLine()
          }
        }
      } finally br.close()
      buf.toVector
    }

    // ── 2. Read aim_residuals.csv → (vendorId, fiscalYear) → residual ──────
    val residualsCsv = base + "/aim_residuals.csv"
    val residuals: Map[(String, Int), BigDecimal] = {
      val m  = scala.collection.mutable.HashMap[(String, Int), BigDecimal]()
      val br = new BufferedReader(new FileReader(residualsCsv))
      try {
        val header = br.readLine()
        if (header != null) {
          val cols  = header.split(",", -1).map(_.trim).zipWithIndex.toMap
          val viCol = cols.getOrElse("vendor_id",    0)
          val fyCol = cols.getOrElse("fiscal_year",  1)
          val reCol = cols.getOrElse("residual",     4)
          var line  = br.readLine()
          while (line != null) {
            val f = line.split(",", -1)
            if (f.length > math.max(reCol, fyCol)) {
              val fy  = try f(fyCol).trim.toInt catch { case _: Exception => 0 }
              val res = try BigDecimal(f(reCol).trim) catch { case _: Exception => BigDecimal(0) }
              if (fy > 0) m((f(viCol).trim, fy)) = res
            }
            line = br.readLine()
          }
        }
      } finally br.close()
      m.toMap
    }

    // ── 3. Annotate observations with residuals ──────────────────────────────
    val annotated = MilmResidualJoin.annotate(observations, residuals)

    // ── 4. Build index from aim_tuples.csv (the same pre-aggregated data) ───
    val index = MilmTupleIndex.buildFromTuples(tuplesCsv)

    // ── 5. Open session ──────────────────────────────────────────────────────
    open(index, annotated)
  }
}
