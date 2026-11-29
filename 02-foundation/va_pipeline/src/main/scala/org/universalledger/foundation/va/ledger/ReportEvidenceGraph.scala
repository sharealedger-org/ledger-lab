package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths}

import org.apache.commons.csv.CSVFormat

import scala.collection.JavaConverters._
import scala.util.control.NonFatal

/** Derives a bounded aggregate-evidence graph from one accepted relationships
  * report. Leaf quantities are the engine's exact values; roll-ups are exact
  * sums of accepted report cells, labeled as derived research evidence. This is
  * a post-report development producer, not posting, CKB work or a perspective.
  */
object ReportEvidenceGraph {
  import AggregateEvidenceGraph._

  private val cellDimensions = Vector("event", "currency", "agency", "fund", "commodity", "contract_id")
  val grainLabel = "relationships_signed_rollup"

  private case class Cell(vendor: String, scope: Vector[(String, String)],
                          currency: String, amount: BigDecimal, rows: Long)

  private def readCells(path: Path, year: String): Vector[Cell] = {
    val reader = Files.newBufferedReader(path, UTF_8)
    try {
      val parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get().parse(reader)
      try {
        val required = Vector("vendor_id", "fiscal_year", "amount", "rows") ++ cellDimensions
        require(required.forall(parser.getHeaderMap.containsKey), "Expected a relationships.csv header")
        parser.iterator().asScala
          .filter(_.get("fiscal_year") == year)
          .map { r =>
            val scope = (Vector("vendor" -> r.get("vendor_id")) ++
              cellDimensions.map(d => d -> r.get(d))).sortBy(_._1)
            Cell(r.get("vendor_id"), scope, r.get("currency"), BigDecimal(r.get("amount")), r.get("rows").toLong)
          }.toVector
      } finally parser.close()
    } finally reader.close()
  }

  private def quantities(currency: String, year: String,
                         amount: BigDecimal, rows: Long): Vector[Quantity] =
    Vector(Quantity("amount", currency, s"FY$year", Some(amount)),
      Quantity("rows", "count", s"FY$year", Some(BigDecimal(rows))))

  /** Exact partition roll-up; requires one currency so the summed unit is real. */
  private def rollup(cells: Vector[Cell]): (String, BigDecimal, Long) = {
    val currencies = cells.map(_.currency).distinct
    require(currencies.size == 1, s"Mixed currencies cannot share one amount roll-up: $currencies")
    (currencies.head, cells.map(_.amount).sum, cells.map(_.rows).sum)
  }

  def build(report: Path, year: String): Graph = {
    require(year.matches("[0-9]{4}"), "Use a four-digit fiscal year")
    val cells = readCells(report, year)
    require(cells.nonEmpty, s"No report cells for fiscal year $year")
    require(cells.map(_.scope).distinct.size == cells.size, "Duplicate report cell scope")
    val source = s"${report.getFileName}:FY$year"
    def id(scope: Vector[(String, String)]): String =
      if (scope.isEmpty) "root" else scope.map { case (d, v) => s"$d=$v" }.mkString("|")
    def node(scope: Vector[(String, String)], selected: Vector[Cell]): Node = {
      val (currency, amount, rows) = rollup(selected)
      Node(id(scope), source, grainLabel, scope, quantities(currency, year, amount, rows))
    }
    def groups(dimensions: String*): Vector[(Vector[(String, String)], Vector[Cell])] =
      cells.groupBy(c => c.scope.filter(p => dimensions.contains(p._1))).toVector.sortBy(g => id(g._1))
    val root = node(Vector.empty, cells)
    val vendors = groups("vendor").map { case (scope, selected) => node(scope, selected) }
    val events = groups("event").map { case (scope, selected) => node(scope, selected) }
    val intersections = groups("vendor", "event").map { case (scope, selected) => node(scope, selected) }
    val leaves = cells.map(c => Node(id(c.scope), source, grainLabel, c.scope,
      quantities(c.currency, year, c.amount, c.rows)))
    // Verify each partition axis reconciles exactly to its parent before writing.
    def total(nodes: Vector[Node], measure: String): BigDecimal =
      nodes.flatMap(_.quantities.filter(_.measure == measure).flatMap(_.value)).sum
    Vector(vendors, events, intersections, leaves).foreach { level =>
      Vector("amount", "rows").foreach { measure =>
        require(total(level, measure) == total(Vector(root), measure),
          s"Partition does not reconcile to the root: $measure")
      }
    }
    val nodes = Vector(root) ++ vendors ++ events ++ intersections ++ leaves
    val byScope = nodes.map(n => n.scope -> n.id).toMap
    def parent(child: Vector[(String, String)], keep: String*): String =
      byScope(child.filter(p => keep.contains(p._1)))
    val links =
      vendors.map(v => Link("root", v.id)) ++
      events.map(e => Link("root", e.id)) ++
      intersections.flatMap(i => Vector(
        Link(parent(i.scope, "vendor"), i.id), Link(parent(i.scope, "event"), i.id))) ++
      leaves.map(l => Link(parent(l.scope, "vendor", "event"), l.id))
    checked(nodes, links)
  }

  def write(graph: Graph, out: Path): Unit = {
    require(!Files.exists(out), s"Graph output already exists: $out")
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
    require(loaded.nodes == graph.nodes && loaded.links == graph.links, "Reload mismatch")
    loaded.export(out.resolve("encodings"))
    Files.write(out.resolve("GRAPH_SOURCE.txt"),
      ("Derived research roll-up of accepted report cells; leaf values verbatim from " +
        graph.nodes.head.source + "; not engine-emitted canonical state\n").getBytes(UTF_8))
  }

  def main(args: Array[String]): Unit = {
    try {
      require(args.length == 3, "Usage: ReportEvidenceGraph RELATIONSHIPS_CSV FISCAL_YEAR NEW_OUTPUT_DIRECTORY")
      val graph = build(Paths.get(args(0)), args(1))
      write(graph, Paths.get(args(2)))
      println(s"REPORT_EVIDENCE_GRAPH nodes=${graph.nodes.size} links=${graph.links.size} year=${args(1)}")
    } catch {
      case NonFatal(error) => Console.err.println(error.getMessage); sys.exit(1)
    }
  }
}
