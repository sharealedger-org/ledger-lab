package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths}

import scala.util.Random

/** Bounded research fixture; not a posting engine or production perspective. */
object QilmFixture {
  val branches: Vector[String] = Vector("period", "vendor", "agency")
  case class Event(id: String, current: Boolean, keys: Vector[Int], cents: Long)
  case class Total(cents: Long, rows: Long)
  case class Population(id: String, split: String, events: Vector[Event])

  def total(events: Vector[Event]): Total =
    Total(events.map(_.cents).sum, events.size.toLong)

  def children(p: Population, branch: String, current: Boolean): Vector[Total] = {
    val axis = branches.indexOf(branch)
    require(axis >= 0, s"Unknown branch $branch")
    (0 until 4).map(k => total(p.events.filter(e => e.current == current && e.keys(axis) == k))).toVector
  }

  def answer(p: Population, measure: String): String = {
    require(Set("amount", "rows").contains(measure), s"Unknown measure $measure")
    def value(t: Total): Long = if (measure == "amount") t.cents else t.rows
    val changed = branches.filter { b =>
      children(p, b, false).map(value) != children(p, b, true).map(value)
    }
    require(changed.size <= 1, s"Ambiguous fixture ${p.id}/$measure: $changed")
    changed.headOption.getOrElse("none")
  }

  def population(split: String, index: Int, seed: Int): Population = {
    val seedBytes = java.security.MessageDigest.getInstance("SHA-256")
      .digest(s"$seed|$index".getBytes(UTF_8))
    val random = new Random(java.nio.ByteBuffer.wrap(seedBytes).getLong)
    val id = s"$split-$index"
    val amountAxis = random.nextInt(4)
    val countAxis = random.nextInt(4)
    val amountHotspot = random.nextInt(4)
    val countHotspot = random.nextInt(4)
    val base = if (index % 11 == 0) 0L else (80 + random.nextInt(300)).toLong * 10
    val signedBase = if (index % 5 == 0) -base else base
    val events = (for {
      current <- Vector(false, true)
      a <- 0 until 4
      b <- 0 until 4
      c <- 0 until 4
      keys = Vector(a, b, c)
      amountWeight = if (!current || amountAxis == 3) 2 else if (keys(amountAxis) == amountHotspot) 5 else 1
      count = if (!current || countAxis == 3) 2 else if (keys(countAxis) == countHotspot) 5 else 1
      cents = signedBase * amountWeight
      _ = require(cents % count == 0, "Fixture requires exact integer-cent events")
      event <- 0 until count
    } yield Event(s"$id-$current-$a-$b-$c-$event", current, keys, cents / count)).toVector
    Population(id, split, events)
  }

  def verify(p: Population): Unit = {
    require(p.events.map(_.id).distinct.size == p.events.size, s"Duplicate events in ${p.id}")
    val reference = total(p.events.filterNot(_.current))
    val current = total(p.events.filter(_.current))
    require(reference == current && reference.rows == 128, s"Root conservation failure in ${p.id}")
    branches.foreach { b =>
      Vector(false, true).foreach { c =>
        val sums = children(p, b, c)
        require(Total(sums.map(_.cents).sum, sums.map(_.rows).sum) == reference,
          s"Child/root reconciliation failure in ${p.id}/$b")
      }
    }
    Vector("amount", "rows").foreach(answer(p, _))
  }

  private def money(cents: Long): String = BigDecimal(cents, 2).bigDecimal.toPlainString

  def render(p: Population, measure: String, branch: String): Vector[Any] = {
    val reference = total(p.events.filterNot(_.current))
    val current = total(p.events.filter(_.current))
    val groups = if (branch == "none") Vector.empty else {
      val order = new Random(p.id.hashCode.toLong + branches.indexOf(branch)).shuffle((0 until 4).toVector)
      val before = children(p, branch, false)
      val after = children(p, branch, true)
      order.map(k => (s"group-${('A' + k).toChar}", before(k), after(k)))
    }
    val question = s"Where should we explore a change in ${if (measure == "amount") "expense amount" else "contributing event count"} composition? "
    val context = "Expense evidence; USD; reference FY2043 and current FY2044; observed summaries. "
    val rootProse = s"Reference total ${money(reference.cents)} USD from ${reference.rows} events; " +
      s"current total ${money(current.cents)} USD from ${current.rows} events. "
    val groupProse = groups.map { case (label, before, after) =>
      s"$branch $label: reference ${money(before.cents)} USD and ${before.rows} events; " +
        s"current ${money(after.cents)} USD and ${after.rows} events."
    }.mkString(" ")
    val rootValues = Vector(reference.cents, reference.rows, current.cents, current.rows)
    val childValues = groups.flatMap { case (_, before, after) =>
      Vector(before.cents, before.rows, after.cents, after.rows)
    }
    def tuple(typed: Boolean): String = {
      def value(v: Long, amount: Boolean): String =
        if (typed) "<NUM>" else if (amount) money(v) else v.toString
      val root = s"root=(ref_amount=${value(reference.cents, true)},ref_rows=${value(reference.rows, false)}," +
        s"cur_amount=${value(current.cents, true)},cur_rows=${value(current.rows, false)});"
      val cells = groups.map { case (label, before, after) =>
        s"$branch=$label(ref_amount=${value(before.cents, true)},ref_rows=${value(before.rows, false)}," +
          s"cur_amount=${value(after.cents, true)},cur_rows=${value(after.rows, false)})"
      }.mkString(";")
      question + context + s"candidate=$branch;" + root + cells
    }
    Vector(s"${p.id}-$measure", p.id, p.split, measure, branch,
      question + context + s"Candidate $branch. " + rootProse + groupProse,
      tuple(false), tuple(true), (rootValues ++ childValues).mkString("|"))
  }

  def generate(out: Path): Unit = {
    require(!Files.exists(out), s"Output must be a new path: $out")
    Files.createDirectories(out)
    val summary = Files.newBufferedWriter(out.resolve("summaries.csv"), UTF_8)
    val references = Files.newBufferedWriter(out.resolve("references.csv"), UTF_8)
    val controls = Files.newBufferedWriter(out.resolve("controls.csv"), UTF_8)
    try {
      summary.write(ReportingSupport.csv(Vector("example_id", "population_id", "split", "measure",
        "candidate", "prose", "text_tuple", "typed_tuple", "numeric_payload")) + "\n")
      references.write("example_id,population_id,split,measure,answer\n")
      controls.write("population_id,split,event_rows,reference_cents,current_cents,root_rows,status\n")
      Vector(("train", 128, 701), ("validation", 32, 809), ("test", 64, 907)).foreach {
        case (split, count, seed) =>
          (0 until count).foreach { i =>
            val p = population(split, i, seed)
            verify(p)
            val root = total(p.events.filterNot(_.current))
            controls.write(ReportingSupport.csv(Vector(p.id, split, p.events.size, root.cents,
              total(p.events.filter(_.current)).cents, root.rows, "PASS")) + "\n")
            Vector("amount", "rows").foreach { measure =>
              references.write(ReportingSupport.csv(Vector(s"${p.id}-$measure", p.id, split,
                measure, answer(p, measure))) + "\n")
              val candidates = new Random(p.id.hashCode.toLong + measure.hashCode).shuffle(branches :+ "none")
              candidates.foreach(b => summary.write(ReportingSupport.csv(render(p, measure, b)) + "\n"))
            }
          }
      }
    } finally {
      summary.close()
      references.close()
      controls.close()
    }
    Files.write(out.resolve("FIXTURE_COMPLETE"), "224 populations; 448 questions; 1792 candidates\n".getBytes(UTF_8))
  }

  def generateGraph(out: Path): Unit = {
    import AggregateEvidenceGraph._
    require(!Files.exists(out), s"Graph fixture output already exists: $out")
    val p = population("graph-development", 5, 701)
    verify(p)
    val scopes = Vector(Vector.empty[(String, String)]) ++ branches.flatMap { dimension =>
      (0 until 4).map(k => Vector(dimension -> s"group-$k"))
    } ++ Vector(Vector("period", "agency"), Vector("vendor", "agency")).flatMap { dimensions =>
      for (a <- 0 until 4; b <- 0 until 4)
        yield Vector(dimensions(0) -> s"group-$a", dimensions(1) -> s"group-$b").sortBy(_._1)
    }
    def id(scope: Vector[(String, String)]): String =
      if (scope.isEmpty) "root" else scope.sortBy(_._1).map { case (dimension, value) =>
        s"$dimension-${if (scope.size > 1) value.stripPrefix("group-") else value}"
      }.mkString("__")
    def quantities(events: Vector[Event]): Vector[Quantity] = {
      Vector(false -> "reference", true -> "current").flatMap { case (current, period) =>
        val t = total(events.filter(_.current == current))
        Vector(Quantity("amount", "USD", period, Some(BigDecimal(t.cents, 2))),
          Quantity("rows", "count", period, Some(BigDecimal(t.rows))))
      }
    }
    val available = scopes.map { scope =>
      val events = p.events.filter(e => scope.forall { case (dimension, value) =>
        s"group-${e.keys(branches.indexOf(dimension))}" == value
      })
      Node(id(scope), p.id, "synthetic_group_intersection", scope, quantities(events))
    }
    val zero = Node("observed-empty", p.id, "synthetic_group_intersection",
      Vector("period" -> "observed-empty-bin"), quantities(Vector.empty))
    val unavailable = Node("unavailable-detail", p.id, "synthetic_group_intersection",
      Vector("contract" -> "unsupported-detail"), quantities(Vector.empty).map(_.copy(value = None)))
    val nodes = available ++ Vector(zero, unavailable)
    val links = available.filter(_.scope.nonEmpty).flatMap { child =>
      child.scope.map { case (dimension, _) => Link(id(child.scope.filterNot(_._1 == dimension)), child.id) }
    } ++ Vector(Link("root", zero.id), Link("root", unavailable.id))
    val graph = checked(nodes, links)
    Files.createDirectories(out)
    val nodeRows = graph.nodes.flatMap(n => n.quantities.map(q =>
      ReportingSupport.csv(Vector(n.id, n.source, n.grain, scopeCsv(n.scope), q.measure,
        q.unit, q.period, q.availability, q.value.map(_.bigDecimal.toPlainString).getOrElse("")))))
    Files.write(out.resolve("nodes.csv"),
      (ReportingSupport.csv(nodeHeader) + "\n" + nodeRows.mkString("", "\n", "\n")).getBytes(UTF_8))
    Files.write(out.resolve("links.csv"),
      (ReportingSupport.csv(linkHeader) + "\n" + graph.links.map(l =>
        ReportingSupport.csv(Vector(l.parent, l.child, l.relation))).mkString("", "\n", "\n")).getBytes(UTF_8))
    val loaded = load(out.resolve("nodes.csv"), out.resolve("links.csv"))
    loaded.export(out.resolve("encodings"))
    Files.write(out.resolve("FIXTURE_COMPLETE"),
      s"Synthetic development graph: ${loaded.nodes.size} nodes, ${loaded.links.size} links; not held-out model evidence\n".getBytes(UTF_8))
  }

  def main(args: Array[String]): Unit = args.toVector match {
    case Vector(out) => generate(Paths.get(out))
    case Vector("--graph", out) => generateGraph(Paths.get(out))
    case _ => throw new IllegalArgumentException("Usage: QilmFixture [--graph] NEW_OUTPUT_DIRECTORY")
  }
}
