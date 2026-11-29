package org.universalledger.foundation.va.ledger

import java.io.{BufferedReader, ByteArrayInputStream, InputStreamReader, StringReader}
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths}

import org.apache.commons.csv.CSVFormat

import scala.collection.JavaConverters._
import scala.collection.mutable
import scala.io.StdIn
import scala.util.control.NonFatal

/** Bounded post-report research evidence, not a financial execution graph. */
object AggregateEvidenceGraph {
  val nodeHeader = Vector("node_id", "source_id", "grain", "scope", "measure", "unit", "period", "availability", "value")
  val linkHeader = Vector("parent_id", "child_id", "relation")
  val maxNodes = 64
  val maxLinks = 128
  val maxBytes = 32768L

  private def boundedText(parts: Iterator[String]): String = {
    val text = new StringBuilder
    var bytes = 0L
    parts.foreach { part =>
      bytes += part.getBytes(UTF_8).length
      require(bytes <= maxBytes, s"Evidence encoding exceeds $maxBytes bytes")
      text.append(part)
    }
    text.toString
  }

  case class Quantity(measure: String, unit: String, period: String, value: Option[BigDecimal]) {
    def availability: String = if (value.isDefined) "observed" else "unavailable"
    def key: (String, String, String) = (measure, unit, period)
  }
  case class Node(id: String, source: String, grain: String,
                  scope: Vector[(String, String)], quantities: Vector[Quantity])
  case class Link(parent: String, child: String, relation: String = "refines_scope")
  case class NativeQuantity(node: String, quantity: Quantity)
  case class Encoding(name: String, text: String, quantities: Vector[NativeQuantity]) {
    def payload: String = if (quantities.isEmpty) "" else {
      boundedText(Iterator.single("node_id,measure,unit,period,availability,value\n") ++ quantities.iterator.map { q =>
        ReportingSupport.csv(Vector(q.node, q.quantity.measure, q.quantity.unit, q.quantity.period,
          q.quantity.availability, q.quantity.value.map(_.bigDecimal.toPlainString).getOrElse(""))) + "\n"
      })
    }
    def bytes: Long = text.getBytes(UTF_8).length.toLong + payload.getBytes(UTF_8).length
  }

  def scopeCsv(scope: Vector[(String, String)]): String =
    ReportingSupport.csv(scope.sortBy(_._1).flatMap { case (dimension, value) => Vector(dimension, value) })

  private def parseScope(raw: String): Vector[(String, String)] = {
    if (raw.isEmpty) Vector.empty
    else {
      val parser = CSVFormat.DEFAULT.parse(new StringReader(raw))
      try {
        val rows = parser.iterator().asScala
        require(rows.hasNext, "Missing scope record")
        val fields = rows.next().iterator().asScala.toVector
        require(!rows.hasNext && fields.size % 2 == 0, "Scope requires dimension/value pairs")
        fields.grouped(2).map(p => p(0) -> p(1)).toVector.sortBy(_._1)
      } finally parser.close()
    }
  }

  final class Graph private[AggregateEvidenceGraph](val nodes: Vector[Node], val links: Vector[Link]) {
    private val byId = nodes.map(n => n.id -> n).toMap
    def node(id: String): Node = byId.getOrElse(id,
      throw new IllegalArgumentException(s"Unsupported node '$id'; no evidence for that scope"))
    def children(id: String): Vector[Node] = {
      node(id)
      links.filter(_.parent == id).map(l => node(l.child)).sortBy(_.id)
    }
    def parents(id: String): Vector[Node] = {
      node(id)
      links.filter(_.child == id).map(l => node(l.parent)).sortBy(_.id)
    }

    def encodings: Vector[Encoding] = {
      val ordered = nodes.sortBy(_.id)
      def edges: Iterator[String] = links.sortBy(l => (l.parent, l.child)).iterator.map(l =>
        ReportingSupport.csv(Vector("link", l.parent, l.child, l.relation)) + "\n")
      val prefix = "Links refine scopes; overlapping parents are not additive partitions.\n"
      def context(n: Node): String =
        ReportingSupport.csv(Vector("node", n.id, n.source, n.grain, scopeCsv(n.scope))) + "\n"
      def records(native: Boolean, prose: Boolean): Iterator[String] = ordered.iterator.flatMap { n =>
        Iterator.single(context(n)) ++ n.quantities.sortBy(_.key).iterator.map { q =>
          val value = q.value.map(v => if (native) "<NUM>" else v.bigDecimal.toPlainString).getOrElse("<UNAVAILABLE>")
          if (prose) s"${n.id} reports ${q.measure} in ${q.unit} for ${q.period}: $value (${q.availability}).\n"
          else ReportingSupport.csv(Vector("quantity", n.id, q.measure, q.unit, q.period, q.availability, value)) + "\n"
        }
      }
      val payload = ordered.flatMap(n => n.quantities.sortBy(_.key).map(q => NativeQuantity(n.id, q)))
      val result = Vector(
        Encoding("prose", boundedText(Iterator.single(prefix) ++ records(native = false, prose = true) ++ edges), Vector.empty),
        Encoding("text_tuples", boundedText(Iterator.single(prefix) ++ records(native = false, prose = false) ++ edges), Vector.empty),
        Encoding("native_tuples", boundedText(Iterator.single(prefix) ++ records(native = true, prose = false) ++ edges), payload))
      require(result.forall(_.bytes <= maxBytes),
        s"Evidence encoding exceeds $maxBytes bytes: ${result.map(e => s"${e.name}=${e.bytes}").mkString(",")}")
      result
    }

    def export(out: Path): Unit = {
      require(!Files.exists(out), s"Export directory already exists: $out")
      val encoded = encodings
      Files.createDirectories(out)
      encoded.foreach(e => Files.write(out.resolve(e.name + ".txt"), e.text.getBytes(UTF_8)))
      Files.write(out.resolve("native_quantities.csv"), encoded.last.payload.getBytes(UTF_8))
      val metrics = "encoding,nodes,links,evidence_bytes\n" + encoded.map(e =>
        ReportingSupport.csv(Vector(e.name, nodes.size, links.size, e.bytes))).mkString("", "\n", "\n")
      Files.write(out.resolve("encoding_metrics.csv"), metrics.getBytes(UTF_8))
      Files.write(out.resolve("GRAPH_COMPLETE"), "Bounded matched aggregate evidence; no learned-model result\n".getBytes(UTF_8))
    }
  }

  def checked(nodes: Vector[Node], links: Vector[Link]): Graph = {
    require(nodes.nonEmpty && nodes.size <= maxNodes, s"Graph node budget exceeded or empty: ${nodes.size}/$maxNodes")
    require(links.size <= maxLinks, s"Graph link budget exceeded: ${links.size}/$maxLinks")
    require(nodes.map(_.id).distinct.size == nodes.size, "Duplicate node identity")
    require(links.distinct.size == links.size, "Duplicate graph link")
    nodes.foreach { n =>
      require(Vector(n.id, n.source, n.grain).forall(_.nonEmpty), "Empty node identity/source/grain")
      require(n.scope.map(_._1).distinct.size == n.scope.size &&
        n.scope.forall { case (dimension, value) => dimension.nonEmpty && value.nonEmpty }, s"Invalid scope: ${n.id}")
      require(n.quantities.nonEmpty && n.quantities.map(_.key).distinct.size == n.quantities.size,
        s"Missing or duplicate quantity identity: ${n.id}")
      require(n.quantities.forall(q => Vector(q.measure, q.unit, q.period).forall(_.nonEmpty)),
        s"Missing quantity measure/unit/period: ${n.id}")
      n.quantities.flatMap(_.value).foreach { value =>
        val decimal = value.bigDecimal
        val precision = decimal.precision().toLong
        val scale = decimal.scale().toLong
        val sign = if (decimal.signum() < 0) 1L else 0L
        val plainBytes = if (scale <= 0) {
          if (decimal.signum() == 0) 1L else precision - scale + sign
        } else math.max(precision, scale + 1) + 1 + sign
        require(plainBytes <= maxBytes, s"Quantity plain representation exceeds $maxBytes bytes: ${n.id}")
      }
    }
    val byId = nodes.map(n => n.id -> n).toMap
    links.foreach(l => require(byId.contains(l.parent) && byId.contains(l.child), s"Dangling link: $l"))
    val incoming = mutable.Map(nodes.map(n => n.id -> links.count(_.child == n.id)): _*)
    val ready = mutable.Queue(nodes.map(_.id).filter(incoming(_) == 0): _*)
    var visited = 0
    while (ready.nonEmpty) {
      val id = ready.dequeue()
      visited += 1
      links.filter(_.parent == id).foreach { l =>
        incoming(l.child) -= 1
        if (incoming(l.child) == 0) ready.enqueue(l.child)
      }
    }
    require(visited == nodes.size, "Cyclic aggregate evidence graph")
    links.foreach { l =>
      val parent = byId(l.parent); val child = byId(l.child)
      val childScope = child.scope.toMap
      require(l.relation == "refines_scope", s"Unsupported graph relation: ${l.relation}")
      require(parent.source == child.source && parent.grain == child.grain &&
        parent.scope.size < child.scope.size &&
        parent.scope.forall { case (dimension, value) => childScope.get(dimension).contains(value) },
        s"Link does not refine the same source/grain/scope: $l")
      require(parent.quantities.map(_.key).toSet == child.quantities.map(_.key).toSet,
        s"Incompatible measure/unit/period on link: $l")
    }
    val graph = new Graph(nodes, links)
    graph.encodings
    graph
  }

  private def readBounded(path: Path): Array[Byte] = {
      val input = Files.newInputStream(path)
      try {
        val buffer = new Array[Byte](maxBytes.toInt + 1)
        var size = 0
        var eof = false
        while (!eof && size < buffer.length) {
          val read = input.read(buffer, size, buffer.length - size)
          if (read < 0) eof = true else size += read
        }
        require(size <= maxBytes, s"Graph input exceeds $maxBytes bytes: $path")
        java.util.Arrays.copyOf(buffer, size)
      } finally input.close()
  }

  def load(nodePath: Path, linkPath: Path): Graph = {
    val inputBytes = Files.size(nodePath) + Files.size(linkPath)
    require(inputBytes <= maxBytes, s"Graph input exceeds $maxBytes bytes: $inputBytes")
    val nodeBytes = readBounded(nodePath)
    val linkBytes = readBounded(linkPath)
    require(nodeBytes.length.toLong + linkBytes.length <= maxBytes, s"Graph input exceeds $maxBytes bytes")
    fromBytes(nodePath, nodeBytes, linkPath, linkBytes)
  }

  /** Streams one vendor's subgraph out of the engine-emitted vendor-prefixed
    * view, enforcing the same selected-byte and structural budgets. */
  def loadEngine(nodePath: Path, linkPath: Path, vendor: String): Graph = {
    require(vendor.nonEmpty && !vendor.exists(c => c == ',' || c == '"' || c == '\n' || c == '\r'),
      "Plain vendor key required")
    def selectVendor(path: Path, header: Vector[String]): Array[Byte] = {
      val decoder = UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
      val reader = new BufferedReader(new InputStreamReader(Files.newInputStream(path), decoder), 65536)
      try {
        val expected = ReportingSupport.csv(Vector("vendor_id") ++ header)
        require(reader.readLine() == expected, s"Unexpected engine view header: $path")
        val selected = new StringBuilder(ReportingSupport.csv(header)).append('\n')
        var bytes = selected.toString.getBytes(UTF_8).length.toLong
        var found = false
        var line = reader.readLine()
        while (line != null) {
          require(line.length <= 16384, s"Engine view record bound exceeded: $path")
          if (line.startsWith(vendor + ",")) {
            found = true
            val record = line.substring(vendor.length + 1)
            bytes += record.getBytes(UTF_8).length + 1L
            require(bytes <= maxBytes, s"Selected vendor subgraph exceeds $maxBytes bytes: $vendor")
            selected.append(record).append('\n')
          }
          line = reader.readLine()
        }
        require(found || header == linkHeader, s"No evidence for vendor '$vendor' in $path")
        selected.toString.getBytes(UTF_8)
      } finally reader.close()
    }
    val nodeBytes = selectVendor(nodePath, nodeHeader)
    val linkBytes = selectVendor(linkPath, linkHeader)
    require(nodeBytes.length.toLong + linkBytes.length <= maxBytes, s"Selected vendor subgraph exceeds $maxBytes bytes")
    fromBytes(nodePath, nodeBytes, linkPath, linkBytes)
  }

  private def fromBytes(nodePath: Path, nodeBytes: Array[Byte], linkPath: Path, linkBytes: Array[Byte]): Graph = {
    val nodes = mutable.LinkedHashMap.empty[String, Node]
    def scan(path: Path, bytes: Array[Byte], header: Vector[String])(consume: org.apache.commons.csv.CSVRecord => Unit): Unit = {
      val decoder = UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
      val reader = new InputStreamReader(new ByteArrayInputStream(bytes), decoder)
      try {
        val parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get().parse(reader)
        try {
          require(parser.getHeaderNames.asScala.toVector == header, s"Unexpected graph header: $path")
          parser.iterator().asScala.foreach { record =>
            require(record.size() == header.size, s"Graph record width mismatch: $path")
            consume(record)
          }
        } finally parser.close()
      } finally reader.close()
    }
    scan(nodePath, nodeBytes, nodeHeader) { r =>
      val raw = r.get("value")
      val value = r.get("availability") match {
        case "observed" => require(raw.nonEmpty, "Observed quantity requires a value"); Some(BigDecimal(raw))
        case "unavailable" => require(raw.isEmpty, "Unavailable quantity must not contain a value"); None
        case other => throw new IllegalArgumentException(s"Unsupported availability: $other")
      }
      val n = Node(r.get("node_id"), r.get("source_id"), r.get("grain"), parseScope(r.get("scope")),
        Vector(Quantity(r.get("measure"), r.get("unit"), r.get("period"), value)))
      nodes.get(n.id) match {
        case Some(previous) =>
          require(previous.copy(quantities = n.quantities) == n, s"Conflicting node metadata: ${n.id}")
          nodes(n.id) = previous.copy(quantities = previous.quantities ++ n.quantities)
        case None =>
          require(nodes.size < maxNodes, s"Graph node budget exceeded: $maxNodes")
          nodes(n.id) = n
      }
    }
    val links = mutable.ArrayBuffer.empty[Link]
    scan(linkPath, linkBytes, linkHeader) { r =>
      require(links.size < maxLinks, s"Graph link budget exceeded: $maxLinks")
      links += Link(r.get("parent_id"), r.get("child_id"), r.get("relation"))
    }
    checked(nodes.values.toVector, links.toVector)
  }

  def main(args: Array[String]): Unit = {
    try {
      val usage = "Usage: AggregateEvidenceGraph [--engine] NODES_CSV LINKS_CSV [VENDOR] [COMMANDS_FILE]"
      val engine = args.nonEmpty && args(0) == "--engine"
      val rest = if (engine) args.drop(1) else args
      val required = if (engine) 3 else 2
      require(rest.length == required || rest.length == required + 1, usage)
      val graph =
        if (engine) loadEngine(Paths.get(rest(0)), Paths.get(rest(1)), rest(2))
        else load(Paths.get(rest(0)), Paths.get(rest(1)))
      println(s"AGGREGATE_EVIDENCE nodes=${graph.nodes.size} links=${graph.links.size} input_bytes=${Files.size(Paths.get(rest(0))) + Files.size(Paths.get(rest(1)))}")
      graph.encodings.foreach(e => println(s"EVIDENCE_ENCODING name=${e.name} bytes=${e.bytes}"))
      println("Commands: show NODE, next NODE, parents NODE, export NEW_DIRECTORY, quit")
      val commands = if (rest.length == required + 1) Some(new BufferedReader(new InputStreamReader(
        new ByteArrayInputStream(readBounded(Paths.get(rest(required)))),
        UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT))))
      else None
      try {
      def nextLine(): String = commands.map(_.readLine()).getOrElse(StdIn.readLine())
      var line = nextLine()
      while (line != null && line.trim != "quit") {
        try {
          val command = line.trim.split("\\s+", 2)
          require(command.length == 2, "Expected a command and argument")
          command(0) match {
            case "show" =>
              val n = graph.node(command(1))
              println(s"Node ${n.id} source=${n.source} grain=${n.grain} scope=${scopeCsv(n.scope)}")
              n.quantities.foreach(q => println(ReportingSupport.csv(Vector(q.measure, q.unit, q.period,
                q.availability, q.value.map(_.bigDecimal.toPlainString).getOrElse("<UNAVAILABLE>")))))
            case "next" => println(s"Supported children: ${graph.children(command(1)).map(_.id).mkString(",")}; links are not additive partitions")
            case "parents" => println(s"Supported parents: ${graph.parents(command(1)).map(_.id).mkString(",")}")
            case "export" => graph.export(Paths.get(command(1))); println(s"Exported matched evidence to ${command(1)}")
            case other => throw new IllegalArgumentException(s"Unknown command: $other")
          }
        } catch {
          case error: IllegalArgumentException => println(s"Error: ${error.getMessage}")
        }
        line = nextLine()
      }
      } finally commands.foreach(_.close())
    } catch {
      case NonFatal(error) => Console.err.println(error.getMessage); sys.exit(1)
    }
  }
}
