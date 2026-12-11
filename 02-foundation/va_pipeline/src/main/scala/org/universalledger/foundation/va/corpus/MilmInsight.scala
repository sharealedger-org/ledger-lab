package org.universalledger.foundation.va.corpus

/**
 * MilmInsight: first-draft Event Insight for the Insight Score (docs/MILM_STRUCTURAL_LOSS_DESIGN.md §3.1).
 *
 * Analytical/interpretation code (layer 99 / Track D). It is a pure in-memory function over a
 * bounded set of events. It does not read the SJE stream, add a physical pass, or touch the CKB path.
 *
 * Definition (written before the first run; any change after a run is a new version, recorded in the design record):
 *   gross   = sum |amount| over the cell's events
 *   net     = sum amount            (what the posted cell keeps)
 *   spread  = 1 - sum(share_i^2),   share_i = |amount_i| / gross   (0 for a one-event cell)
 *   offset  = 1 - |net| / gross                                    (high when events cancel inside the net)
 *   eventInsight = 1 - (1 - spread) * (1 - offset)                 (dimensionless, 0 to 1)
 *
 * The score is dimensionless, so it is a Double. Money amounts stay BigDecimal.
 * It measures what is recoverable inside a cell. A large amount in a sparse cell scores 0.
 */
object MilmInsight {

  type CellKey = (String, String, String)

  /** One event in a cell. instrumentId is the join key into the CAR, not a dimension. */
  case class CellEvent(cell: CellKey, instrumentId: String, amount: BigDecimal)

  case class CellStructure(
    cell:        CellKey,
    events:      Int,
    instruments: Int,
    gross:       BigDecimal,
    net:         BigDecimal,
    spread:      Double,
    offset:      Double
  ) {
    def eventInsight: Double = 1.0 - (1.0 - spread) * (1.0 - offset)
  }

  def structure(events: Iterable[CellEvent]): Map[CellKey, CellStructure] =
    events.groupBy(_.cell).map { case (cell, es) =>
      val gross = es.map(_.amount.abs).sum
      val net   = es.map(_.amount).sum
      val (spread, offset) =
        if (gross == 0) (0.0, 0.0)
        else {
          val hhi = es.map { e => val s = (e.amount.abs / gross).toDouble; s * s }.sum
          (1.0 - hhi, 1.0 - (net.abs / gross).toDouble)
        }
      cell -> CellStructure(cell, es.size, es.map(_.instrumentId).toSet.size, gross, net, spread, offset)
    }

  /** Proposed combination (design record §3.1), untested beyond the fixture: residualFailure * (1 + w * insight). */
  def seededScore(residualFailure: BigDecimal, insight: Double, w: Double): BigDecimal =
    residualFailure * BigDecimal(1.0 + w * insight)

  // ── v2: cancelledActivity and instrument structure kept separate (design record §3.3) ──────────────────────
  // v1 above is unchanged so its recorded results stay reproducible.
  //   cancelledActivity               = 1 - |net| / gross                      recovered only by the event sequence
  //   instrumentStructure = 1 - sum(t_i^2), t_i = |instrumentNet_i| / sum|instrumentNet|
  //                                                                 recovered by IL balances; carries the pivot join
  // Both are dimensionless, 0 to 1. A cell with one instrument scores 0 on instrumentStructure.

  case class CellStructureV2(cell: CellKey, events: Int, instruments: Int, cancelledActivity: Double, instrumentStructure: Double)

  def structureV2(events: Iterable[CellEvent]): Map[CellKey, CellStructureV2] =
    events.groupBy(_.cell).map { case (cell, es) =>
      val gross = es.map(_.amount.abs).sum
      val net   = es.map(_.amount).sum
      val cancelledActivity = if (gross == 0) 0.0 else 1.0 - (net.abs / gross).toDouble
      val instNets = es.groupBy(_.instrumentId).values.map(_.map(_.amount).sum.abs).toVector
      val instTotal = instNets.sum
      val instStruct =
        if (instTotal == 0) 0.0 else 1.0 - instNets.map { n => val t = (n / instTotal).toDouble; t * t }.sum
      cell -> CellStructureV2(cell, es.size, instNets.size, cancelledActivity, instStruct)
    }

  // ── Generalized Resolution Scoring over any Coarse and Fine Key Pair (design record §3.5 & §8.2 step 1) ──
  // Enables structural scoring at any resolution boundary (e.g. Coarse=Instrument, Fine=Event;
  // Coarse=Instrument, Fine=Commodity/NIGP; Coarse=Agency, Fine=Instrument) with NO legacy GL present.
  //
  //   gross             = sum |amount|
  //   net               = sum amount
  //   cancelledActivity = 1 - |net| / gross
  //   fineStructure     = 1 - sum(t_i^2), where t_i = |fineNet_i| / sum|fineNet|

  case class KeyedEvent[C, F](coarseKey: C, fineKey: F, amount: BigDecimal)

  case class ResolutionStructure[C](
    coarseKey:         C,
    events:            Int,
    fineKeyCount:      Int,
    gross:             BigDecimal,
    net:               BigDecimal,
    cancelledActivity: Double,
    fineStructure:     Double
  )

  def resolutionStructure[C, F](events: Iterable[KeyedEvent[C, F]]): Map[C, ResolutionStructure[C]] =
    events.groupBy(_.coarseKey).map { case (coarse, es) =>
      val gross = es.map(_.amount.abs).sum
      val net   = es.map(_.amount).sum
      val cancelledActivity = if (gross == 0) 0.0 else 1.0 - (net.abs / gross).toDouble
      val fineNets = es.groupBy(_.fineKey).values.map(_.map(_.amount).sum.abs).toVector
      val fineTotal = fineNets.sum
      val fineStruct =
        if (fineTotal == 0) 0.0 else 1.0 - fineNets.map { n => val t = (n / fineTotal).toDouble; t * t }.sum
      coarse -> ResolutionStructure(coarse, es.size, fineNets.size, gross, net, cancelledActivity, fineStruct)
    }
}
