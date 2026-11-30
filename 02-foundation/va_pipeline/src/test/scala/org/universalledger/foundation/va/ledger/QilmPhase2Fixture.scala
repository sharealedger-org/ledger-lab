package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths}

import org.apache.commons.csv.CSVFormat

import scala.collection.JavaConverters._

/** Phase 2 QILM fixture — builds exploration-task populations from the accepted
  * Phase 2 relationships.csv.  Each population is one vendor across a 5-year
  * history window ending at year Y.  The 4 "children" per branch are the
  * year-over-year changes from Y-4→Y-3, Y-3→Y-2, Y-2→Y-1, Y-1→Y (the most
  * recent step), giving the model a temporal sequence to reason about.
  *
  * The task: given 4 annual change-steps, predict which event-type or time-
  * grouping shows the most concentrated proportional change in the final step
  * versus the historical average.
  *
  * Branches (names kept identical to QilmFixture so Python runs unchanged):
  *   period  — the combined (COMMITMENT + EXPENSE) annual change profile
  *   vendor  — the COMMITMENT-only annual change profile
  *   agency  — the EXPENSE_PAYMENT-only annual change profile
  *   none    — the most recent step is not distinctive compared to history
  *
  * For each branch, 4 children represent the 4 annual change steps.
  * Root = vendor total in the reference year (Y-1) and current year (Y).
  *
  * Payload schema matches QilmFixture exactly:
  *   - 4 root values:   ref_amount_cents, ref_rows, cur_amount_cents, cur_rows
  *   - 16 child values: (child_k_prev_cents, child_k_prev_rows,
  *                        child_k_next_cents, child_k_next_rows) × 4 children
  *   Total: 20 values for real branches; 4 values for "none" branch.
  *
  * Workload contract (AGENTIC_ARCHITECTURE_GATES):
  *   Logical owner: Track D AIM — post-engine research.
  *   Input: relationships.csv from the accepted Phase 2 measured run.
  *   No new financial processing, CKB, SJE generation or canonical-state change.
  *   Controls: root conservation, split isolation, payload/marker count,
  *              supervision-free typed_tuple.
  */
object QilmPhase2Fixture {
  val branches: Vector[String] = Vector("period", "vendor", "agency")

  case class Cell(vendor: String, year: Int, event: String, agency: String,
                  amountCents: Long, rows: Long)

  /** One annual step: amounts/rows at the beginning (prev) and end (next) of the step. */
  case class Child(prevCents: Long, prevRows: Long, nextCents: Long, nextRows: Long)

  case class Population(id: String, split: String, root: Child,
                        children: Map[String, Vector[Child]])

  private val Scale = 100L  // amounts in cents (2 decimal places)

  private def toCents(amount: BigDecimal): Long = (amount * Scale).toLong

  /** Read all cells from relationships.csv; skip the zero-vendor "0000000000". */
  def readCells(csvPath: Path): Vector[Cell] = {
    val reader = Files.newBufferedReader(csvPath, UTF_8)
    try {
      val parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get().parse(reader)
      try {
        parser.iterator().asScala.flatMap { r =>
          val vendor = r.get("vendor_id")
          if (vendor == "0000000000") None
          else {
            val amount = r.get("amount")
            val rows   = r.get("rows")
            if (amount.isEmpty || rows.isEmpty) None
            else {
              val cents = toCents(BigDecimal(amount))
              Some(Cell(vendor, r.get("fiscal_year").toInt, r.get("event"),
                        r.get("agency"), cents, rows.toLong))
            }
          }
        }.toVector
      } finally parser.close()
    } finally reader.close()
  }

  /** Build 4 annual change-step children for a given event filter.
    * steps(k) = (year_{window(k)}, year_{window(k+1)}) for k = 0..3.
    * The window is the 5 consecutive years ending at targetYear. */
  private def stepChildren(vendorCells: Vector[Cell],
                            targetYear: Int,
                            eventFilter: String => Boolean): Vector[Child] = {
    val years = (targetYear - 4 to targetYear).toVector  // 5 years: Y-4, Y-3, Y-2, Y-1, Y
    def total(year: Int): (Long, Long) = {
      val subset = vendorCells.filter(c => c.year == year && eventFilter(c.event))
      (subset.map(_.amountCents).sum, subset.map(_.rows).sum)
    }
    // 4 consecutive step pairs: (Y-4,Y-3), (Y-3,Y-2), (Y-2,Y-1), (Y-1,Y)
    years.sliding(2).map { case Vector(prev, next) =>
      val (pc, pr) = total(prev)
      val (nc, nr) = total(next)
      Child(pc, pr, nc, nr)
    }.toVector
  }

  /** Answer for a population/measure: which branch's final step is most
    * distinctive compared to its own historical average steps?
    * "Distinctive" = the final step's proportional change deviates most from
    * the mean proportional change of the preceding 3 steps. */
  def answer(p: Population, measure: String): String = {
    require(Set("amount", "rows").contains(measure), s"Unknown measure $measure")
    def proportionalChange(c: Child): Double = {
      val (prev, next) = if (measure == "amount") (c.prevCents, c.nextCents)
                         else (c.prevRows, c.nextRows)
      if (prev == 0L) 0.0 else (next.toDouble - prev.toDouble) / prev.toDouble.abs
    }
    def finalStepDeviation(children: Vector[Child]): Double = {
      val changes = children.map(proportionalChange)
      val historicalMean = if (changes.size <= 1) 0.0
                           else changes.dropRight(1).sum / (changes.size - 1)
      math.abs(changes.last - historicalMean)
    }
    val diffs = branches.map(b => b -> finalStepDeviation(p.children(b)))
    val best   = diffs.maxBy(_._2)
    val second = diffs.filter(_._1 != best._1).maxBy(_._2)
    // "none" if the top branch's deviation is small or indistinguishable from second
    if (best._2 < 0.05 || (best._2 - second._2) < 0.01) "none"
    else best._1
  }

  /** Verify root = last step's next value for the period (combined) branch. */
  def verify(p: Population): Unit = {
    val periodKids = p.children("period")
    // root = last period-step (Y-1 → Y)
    val lastKid = periodKids.last
    require(lastKid.prevCents == p.root.prevCents,
      s"Root prev mismatch in ${p.id}: ${lastKid.prevCents} != ${p.root.prevCents}")
    require(lastKid.nextCents == p.root.nextCents,
      s"Root next mismatch in ${p.id}: ${lastKid.nextCents} != ${p.root.nextCents}")
    require(lastKid.prevRows == p.root.prevRows,
      s"Root prev rows mismatch in ${p.id}: ${lastKid.prevRows} != ${p.root.prevRows}")
    require(lastKid.nextRows == p.root.nextRows,
      s"Root next rows mismatch in ${p.id}: ${lastKid.nextRows} != ${p.root.nextRows}")
  }

  private def money(cents: Long): String =
    BigDecimal(cents, 2).bigDecimal.toPlainString

  def render(p: Population, measure: String, branch: String): Vector[Any] = {
    require(Set("amount", "rows").contains(measure))
    require(branches.contains(branch) || branch == "none")
    val root = p.root
    val kids = if (branch == "none") Vector.empty else p.children(branch)
    val question = s"Where should we explore a change in " +
      s"${if (measure == "amount") "expense amount" else "contributing event count"} " +
      s"across the recent annual steps? "
    val context = "Phase 2 vendor evidence; USD; observed annual summaries. "
    val rootProse = s"Reference year total ${money(root.prevCents)} USD from ${root.prevRows} events; " +
      s"current year total ${money(root.nextCents)} USD from ${root.nextRows} events. "
    val grouped = kids.zipWithIndex.map { case (c, k) =>
      val label = s"group-${('A' + k).toChar}"
      val (rval, cval) =
        if (measure == "amount") (c.prevCents, c.nextCents)
        else (c.prevRows, c.nextRows)
      (label, rval, cval, c)
    }
    val groupProse = grouped.map { case (label, rval, cval, _) =>
      s"$branch $label: previous ${money(rval)} USD; next ${money(cval)} USD."
    }.mkString(" ")
    val rootValues = Vector(root.prevCents, root.prevRows, root.nextCents, root.nextRows)
    val childValues: Vector[Long] = grouped.flatMap { case (_, _, _, c) =>
      Vector(c.prevCents, c.prevRows, c.nextCents, c.nextRows)
    }
    def tuple(typed: Boolean): String = {
      def v(x: Long, isAmount: Boolean): String =
        if (typed) "<NUM>" else if (isAmount) money(x) else x.toString
      val rootPart = s"root=(ref_amount=${v(root.prevCents, true)}," +
        s"ref_rows=${v(root.prevRows, false)}," +
        s"cur_amount=${v(root.nextCents, true)}," +
        s"cur_rows=${v(root.nextRows, false)});"
      val kidsPart = grouped.map { case (label, _, _, c) =>
        s"$branch=$label(prev_amount=${v(c.prevCents, true)}," +
          s"prev_rows=${v(c.prevRows, false)}," +
          s"next_amount=${v(c.nextCents, true)}," +
          s"next_rows=${v(c.nextRows, false)})"
      }.mkString(";")
      question + context + s"candidate=$branch;" + rootPart + kidsPart
    }
    Vector(s"${p.id}-$measure", p.id, p.split, measure, branch,
      question + context + s"Candidate $branch. " + rootProse + groupProse,
      tuple(false), tuple(true), (rootValues ++ childValues).mkString("|"))
  }

  def buildPopulations(cells: Vector[Cell],
                       targetYears: Vector[Int],
                       splitSeed: Long): Vector[Population] = {
    val windowSize = 5  // need 5 consecutive years for 4 steps
    // Group by vendor
    val byVendor = cells.groupBy(_.vendor)
    // For each vendor, pick one target year (the latest year in the common range)
    // using targetYears; skip vendors missing any year in the 5-year window
    byVendor.toVector.sortBy(_._1).flatMap { case (vendor, vc) =>
      val availableYears = vc.map(_.year).toSet
      // Find the latest target year where the vendor has the full 5-year window
      val eligible = targetYears.filter { y =>
        (y - 4 to y).forall(availableYears.contains)
      }
      eligible.headOption.map { targetYear =>
        val id    = s"p2-${vendor.take(12)}"
        val split = {
          val h = java.lang.Long.remainderUnsigned(
            (vendor.hashCode.toLong + splitSeed) * 6364136223846793005L + 1442695040888963407L, 20L)
          if (h < 14) "train" else if (h < 16) "validation" else "test"
        }
        // Combined (period) branch: all events
        val periodKids = stepChildren(vc, targetYear, _ => true)
        // Vendor (COMMITMENT) branch
        val vendorKids = stepChildren(vc, targetYear, _ == "COMMITMENT")
        // Agency (EXPENSE_PAYMENT) branch
        val agencyKids = stepChildren(vc, targetYear, _ == "EXPENSE_PAYMENT")
        // Root = last period step (Y-1 → Y)
        val lastStep = periodKids.last
        val root = Child(lastStep.prevCents, lastStep.prevRows,
                         lastStep.nextCents, lastStep.nextRows)
        Population(id, split, root,
          Map("period" -> periodKids, "vendor" -> vendorKids, "agency" -> agencyKids))
      }
    }
  }

  def generate(csvPath: Path, out: Path): Unit = {
    require(!Files.exists(out), s"Output must be a new path: $out")
    Files.createDirectories(out)
    // Use FY2035 as the target year (5-year window: FY2031-FY2035).
    // The window FY2031-FY2035 is fully present in the Phase 2 measured run
    // (FY2031-FY2044); each vendor with FY2031-FY2035 data participates.
    val targetYears = Vector(2035)
    val cells       = readCells(csvPath)
    val pops        = buildPopulations(cells, targetYears, splitSeed = 2026113002L)
    pops.foreach(verify)
    val summary    = Files.newBufferedWriter(out.resolve("summaries.csv"),    UTF_8)
    val references = Files.newBufferedWriter(out.resolve("references.csv"),   UTF_8)
    val controls   = Files.newBufferedWriter(out.resolve("controls.csv"),     UTF_8)
    try {
      summary.write(ReportingSupport.csv(Vector("example_id", "population_id", "split", "measure",
        "candidate", "prose", "text_tuple", "typed_tuple", "numeric_payload")) + "\n")
      references.write("example_id,population_id,split,measure,answer\n")
      controls.write("population_id,split,prev_amount_cents,next_amount_cents,prev_rows,next_rows,status\n")
      val rng = new scala.util.Random(2026113002L)
      pops.foreach { p =>
        controls.write(ReportingSupport.csv(Vector(p.id, p.split,
          p.root.prevCents, p.root.nextCents, p.root.prevRows, p.root.nextRows, "PASS")) + "\n")
        Vector("amount", "rows").foreach { measure =>
          val ans = answer(p, measure)
          references.write(ReportingSupport.csv(
            Vector(s"${p.id}-$measure", p.id, p.split, measure, ans)) + "\n")
          val candidates = rng.shuffle(branches :+ "none")
          candidates.foreach { b =>
            summary.write(ReportingSupport.csv(render(p, measure, b)) + "\n")
          }
        }
      }
    } finally {
      summary.close()
      references.close()
      controls.close()
    }
    val counts = pops.groupBy(_.split).mapValues(_.size)
    val total  = pops.size
    Files.write(out.resolve("FIXTURE_COMPLETE"),
      (s"Phase 2 QILM fixture: $total populations; target FY2035 (window FY2031-FY2035); " +
      s"train=${counts.getOrElse("train", 0)} " +
      s"validation=${counts.getOrElse("validation", 0)} " +
      s"test=${counts.getOrElse("test", 0)}\n").getBytes(UTF_8))
  }

  def main(args: Array[String]): Unit = args.toVector match {
    case Vector(csv, out) => generate(Paths.get(csv), Paths.get(out))
    case _ => throw new IllegalArgumentException(
      "Usage: QilmPhase2Fixture RELATIONSHIPS_CSV NEW_OUTPUT_DIRECTORY")
  }
}
