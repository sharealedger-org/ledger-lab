package org.universalledger.foundation.va.corpus

import java.io.File
import java.time.LocalDate
import org.universalledger.foundation.va.ledger.ReportingSupport.{row => plainRow, _}
import scala.collection.mutable

/** Source-preparation structure for `component-variability-v3`: vendor lifecycle, a numeric pre-exit signal and wording.
  * Every value is a deterministic function of (seed, vendor, year). Declared assumptions, not estimates of real behavior.
  * v2 behavior is unchanged: nothing here is reached unless `Config.structure` is true. Truth is written to `private/` only. */
object AimStructureV3 {
  val Version = "component-variability-v3"
  // Declared parameters (all written to private/aim_truth_v3/structure_manifest.csv).
  val StartShare = 0.5            // share of vendors active in the first year; the rest enter uniformly
  val HazardPositive = 0.06       // annual exit hazard, positive-sounding wording, before the switch year
  val HazardNeutral = 0.14        // annual exit hazard, neutral wording, before the switch year
  val HazardAfterSwitch = 0.10    // annual exit hazard for every wording group from the switch year on
  val SignalledShare = 0.4        // share of exits that show the numeric pre-exit signal
  val SignalFactor = 0.4          // event-count factor in the final two active years of a signalled exiter
  val MinObservedTail = 2         // entrants enter no later than last - MinObservedTail
  val PositiveTokens = Vector("Heritage", "Premier", "Summit", "Pinnacle", "Landmark", "Sterling")
  val NeutralTokens = Vector("Atlas", "Beacon", "Cobalt", "Delta", "Ember", "Fulcrum")
  val Suffixes = Vector("Supply", "Services", "Partners", "Works")

  final case class Vendor(index: Int, token: String, positive: Boolean, entry: Int, exit: Option[Int], signalled: Boolean) {
    def exitClass: String = if (exit.isEmpty) "censored" else if (signalled) "signalled" else "abrupt"
  }

  private def u(c: PhaseTwoCorpus.Config, vendor: Int, purpose: String): Double =
    ComponentVariability.u(c.seed, "vendor|" + vendor, "aim3-" + purpose)

  def vendorCount(c: PhaseTwoCorpus.Config): Int = (c.components + 1) / 2

  /** The exit hazard applies to the outcome year (year + 1); the wording link exists only before the switch year. */
  def hazard(c: PhaseTwoCorpus.Config, positive: Boolean, outcomeYear: Int): Double =
    if (outcomeYear < c.wordingSwitch) (if (positive) HazardPositive else HazardNeutral) else HazardAfterSwitch

  private def build(c: PhaseTwoCorpus.Config, v: Int): Vendor = {
    val t = math.min(11, (u(c, v, "token") * 12).toInt)
    val positive = t < 6
    val token = if (positive) PositiveTokens(t) else NeutralTokens(t - 6)
    val span = c.last - c.first - MinObservedTail
    val entry = if (span <= 0 || u(c, v, "start") < StartShare) c.first else c.first + 1 + math.min(span - 1, (u(c, v, "entry") * span).toInt)
    var exit: Option[Int] = None
    var y = entry
    while (exit.isEmpty && y < c.last) {
      if (u(c, v, "exit-" + y) < hazard(c, positive, y + 1)) exit = Some(y)
      y += 1
    }
    Vendor(v, token, positive, entry, exit, exit.nonEmpty && u(c, v, "class") < SignalledShare)
  }

  private val cache = mutable.Map.empty[PhaseTwoCorpus.Config, Vector[Vendor]]
  def lifecycle(c: PhaseTwoCorpus.Config): Vector[Vendor] = cache.synchronized {
    cache.getOrElseUpdate(c, (1 to vendorCount(c)).map(build(c, _)).toVector)
  }

  def active(c: PhaseTwoCorpus.Config, component: Int, year: Int): Boolean =
    !c.structure || { val v = lifecycle(c)((component + 1) / 2 - 1); v.entry <= year && year <= v.exit.getOrElse(c.last) }

  private val ranks = mutable.Map.empty[(PhaseTwoCorpus.Config, Int), Array[Int]]
  /** Number of active components with index <= `component`. Inactive components receive no remainder cent. */
  def activeRank(c: PhaseTwoCorpus.Config, component: Int, year: Int): Int = {
    val a = ranks.synchronized {
      ranks.getOrElseUpdate((c, year), {
        val r = new Array[Int](c.components + 1)
        (1 to c.components).foreach(i => r(i) = r(i - 1) + (if (active(c, i, year)) 1 else 0))
        r
      })
    }
    a(component)
  }

  def inSignalWindow(c: PhaseTwoCorpus.Config, component: Int, year: Int): Boolean = {
    val v = lifecycle(c)((component + 1) / 2 - 1)
    v.signalled && v.exit.exists(e => year >= e - 1 && year <= e)
  }

  /** Called from `ComponentVariability.count` when structure is on. Totals are fixed by the envelope, so a lower count
    * means fewer, larger lines with an unchanged annual balance. */
  def adjustCount(c: PhaseTwoCorpus.Config, component: Int, year: Int, family: String, n: Int): Int =
    if ((family == "EXP" || family == "PO") && inSignalWindow(c, component, year)) math.max(1, StrictMath.round(n * SignalFactor).toInt) else n

  def vendorName(c: PhaseTwoCorpus.Config, v: Int): String = {
    val x = lifecycle(c)(v - 1)
    val suffix = Suffixes(math.min(Suffixes.size - 1, (u(c, v, "suffix") * Suffixes.size).toInt))
    "Fictional " + x.token + " " + suffix + " " + PhaseTwoCorpus.vendor(c, v)
  }

  private def priv(out: File): File = { val d = new File(out, "private/aim_truth_v3"); d.mkdirs(); d }

  /** Truth sidecars. Read only by an evaluation step after predictions are frozen. */
  def writeTruth(out: File, c: PhaseTwoCorpus.Config): Unit = {
    val d = priv(out); val lc = lifecycle(c)
    val t = writer(d, "vendor_truth.csv", Seq("vendor_id", "vendor_index", "token", "wording_group", "entry_year", "exit_year", "exit_class"))
    try lc.foreach(v => plainRow(t, PhaseTwoCorpus.vendor(c, v.index), v.index, v.token, if (v.positive) "positive" else "neutral", v.entry, v.exit.fold("")(_.toString), v.exitClass))
    finally PhaseTwoCorpus.close(t)
    val churn = writer(d, "churn_by_year.csv", Seq("fiscal_year", "active_vendors", "entrants", "exiters", "signalled_exiters", "censored"))
    try { (c.first to c.last).foreach { y =>
      val act = lc.count(v => v.entry <= y && y <= v.exit.getOrElse(c.last))
      plainRow(churn, y, act, lc.count(_.entry == y), lc.count(_.exit.contains(y)), lc.count(v => v.exit.contains(y) && v.signalled), if (y == c.last) lc.count(_.exit.isEmpty) else 0)
    } } finally PhaseTwoCorpus.close(churn)
    val m = writer(d, "structure_manifest.csv", Seq("key", "value"))
    try Vector("version" -> Version, "seed" -> c.seed, "components" -> c.components, "vendors" -> vendorCount(c), "first_year" -> c.first, "last_year" -> c.last,
      "wording_switch_year" -> c.wordingSwitch, "start_share" -> StartShare, "hazard_positive_before_switch" -> HazardPositive,
      "hazard_neutral_before_switch" -> HazardNeutral, "hazard_after_switch" -> HazardAfterSwitch, "signalled_share_of_exits" -> SignalledShare,
      "signal_count_factor" -> SignalFactor, "signal_window" -> "final two active years (exit year and the year before)", "min_observed_tail" -> MinObservedTail,
      "hazard_outcome_year_rule" -> "hazard for exit after year t uses wording link iff t+1 < wording_switch_year")
      .foreach { case (k, x) => plainRow(m, k, x) }
    finally PhaseTwoCorpus.close(m)
  }

  /** Control: the (vendor, fiscal year) pairs that carry EXP or PO source rows equal the lifecycle's active pairs, both ways. */
  def verifyActivity(lineage: File, c: PhaseTwoCorpus.Config): Unit = {
    val ids = (1 to vendorCount(c)).map(v => PhaseTwoCorpus.vendor(c, v) -> v).toMap
    val seen = mutable.Set.empty[(Int, Int)]
    ConnectedViewsCheck.scan(lineage) { r =>
      if (r("family") == "EXP" || r("family") == "PO") ids.get(r("entity_id")).foreach { v =>
        val d = LocalDate.parse(r("effective_date"))
        val y = d.getYear + (if (d.getMonthValue >= 7) 1 else 0)
        require(active(c, 2 * v - 1, y), s"Source row for inactive vendor-year vendor=$v year=$y")
        seen += ((v, y))
      }
    }
    val lc = lifecycle(c)
    lc.foreach { x => (c.first to c.last).foreach { y =>
      val on = x.entry <= y && y <= x.exit.getOrElse(c.last)
      require(on == seen.contains((x.index, y)), s"Lifecycle and source rows disagree vendor=${x.index} year=$y active=$on")
    } }
  }
}
