package org.universalledger.foundation.va.ledger

import java.io.{ByteArrayInputStream, ByteArrayOutputStream, PrintStream}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}

import org.scalatest.funsuite.AnyFunSuite

import scala.collection.JavaConverters._

class AggregateEvidenceGraphSpec extends AnyFunSuite {
  private def withGraph(f: (Path, AggregateEvidenceGraph.Graph) => Unit): Unit = {
    val root = Files.createTempDirectory("q2-graph")
    val fixture = root.resolve("fixture")
    try {
      QilmFixture.generateGraph(fixture)
      f(fixture, AggregateEvidenceGraph.load(fixture.resolve("nodes.csv"), fixture.resolve("links.csv")))
    } finally {
      val paths = Files.walk(root)
      try paths.iterator().asScala.toVector.sortBy(-_.getNameCount).foreach(Files.delete(_))
      finally paths.close()
    }
  }

  test("linked evidence preserves shared intersections, signed amounts, zero and unavailable facts") {
    withGraph { (_, graph) =>
      val intersection = graph.nodes.find(_.scope == Vector("agency" -> "group-0", "period" -> "group-0")).get
      assert(graph.parents(intersection.id).map(_.scope).toSet ==
        Set(Vector("agency" -> "group-0"), Vector("period" -> "group-0")))
      assert(graph.children("period-group-0").exists(_.id == intersection.id))
      val p = QilmFixture.population("graph-development", 5, 701)
      val reference = QilmFixture.total(p.events.filter(_.current))
      val current = graph.node("root").quantities.find(q => q.measure == "amount" && q.period == "current").get
      assert(current.value.contains(BigDecimal(reference.cents, 2)))
      assert(current.value.exists(_ < 0))
      val direct = p.events.filter(e => e.current && e.keys(0) == 0 && e.keys(2) == 1)
      val scoped = graph.node("agency-1__period-0").quantities.filter(_.period == "current")
      assert(scoped.find(_.measure == "amount").get.value.contains(BigDecimal(direct.map(_.cents).sum, 2)))
      assert(scoped.find(_.measure == "rows").get.value.contains(BigDecimal(direct.size)))
      assert(graph.node("observed-empty").quantities.forall(_.value.contains(BigDecimal(0))))
      assert(graph.node("unavailable-detail").quantities.forall(_.value.isEmpty))
      assert(intercept[IllegalArgumentException](graph.node("unseen-event-detail")).getMessage.contains("Unsupported node"))
      val encoded = graph.encodings
      val native = encoded.find(_.name == "native_tuples").get
      assert(native.quantities.map(q => q.node -> q.quantity).toSet ==
        graph.nodes.flatMap(n => n.quantities.map(n.id -> _)).toSet)
      assert(native.text.contains("<NUM>") && !native.text.contains(current.value.get.bigDecimal.toPlainString))
      assert(encoded.filterNot(_.name == "native_tuples").forall(_.text.contains(current.value.get.bigDecimal.toPlainString)))
      assert(encoded.forall(e => graph.links.forall(l =>
        e.text.contains(ReportingSupport.csv(Vector("link", l.parent, l.child, l.relation))))))
      assert(encoded.forall(_.text.contains("unavailable-detail")))
    }
  }

  test("graph navigation consumes exported fixture files and rejects unsupported requests explicitly") {
    withGraph { (fixture, _) =>
      val commands = "next root\nnext period-group-0\nparents agency-0__period-0\nshow observed-empty\nshow unavailable-detail\nshow unknown\nquit\n"
      val bytes = new ByteArrayOutputStream()
      val output = new PrintStream(bytes, true, UTF_8.name())
      try {
        Console.withIn(new ByteArrayInputStream(commands.getBytes(UTF_8))) {
          Console.withOut(output) {
            AggregateEvidenceGraph.main(Array(fixture.resolve("nodes.csv").toString, fixture.resolve("links.csv").toString))
            val commandFile = fixture.resolve("commands.txt")
            Files.write(commandFile, s"parents agency-0__period-0\nexport ${fixture.resolve("command-export")}\nquit\n".getBytes(UTF_8))
            AggregateEvidenceGraph.main(Array(fixture.resolve("nodes.csv").toString,
              fixture.resolve("links.csv").toString, commandFile.toString))
          }
        }
      } finally output.close()
      val text = new String(bytes.toByteArray, UTF_8)
      assert(text.contains("Supported parents: agency-group-0,period-group-0"))
      assert(text.contains("observed,0"))
      assert(text.contains("unavailable,<UNAVAILABLE>"))
      assert(text.contains("Error: Unsupported node 'unknown'"))
      assert(Files.isRegularFile(fixture.resolve("encodings").resolve("GRAPH_COMPLETE")))
      assert(Files.isRegularFile(fixture.resolve("command-export").resolve("GRAPH_COMPLETE")))
    }
  }

  test("cycles, dangling links, conflicting scopes and incompatible units fail closed") {
    withGraph { (_, graph) =>
      import AggregateEvidenceGraph._
      assert(intercept[IllegalArgumentException](checked(graph.nodes,
        graph.links :+ Link("period-group-0", "root"))).getMessage.contains("Cyclic"))
      assert(intercept[IllegalArgumentException](checked(graph.nodes,
        graph.links :+ Link("root", "missing"))).getMessage.contains("Dangling"))
      assert(intercept[IllegalArgumentException](checked(graph.nodes,
        graph.links :+ Link("period-group-0", "agency-group-0"))).getMessage.contains("does not refine"))
      val mixed = graph.nodes.map(n => if (n.id == "period-group-0")
        n.copy(quantities = n.quantities.map(q => if (q.unit == "USD") q.copy(unit = "EUR") else q)) else n)
      assert(intercept[IllegalArgumentException](checked(mixed, graph.links)).getMessage.contains("Incompatible"))
    }
  }

  test("duplicate quantities and unavailable values masquerading as observed zero are rejected at ingestion") {
    withGraph { (fixture, _) =>
      val nodes = fixture.resolve("nodes.csv")
      val original = new String(Files.readAllBytes(nodes), UTF_8)
      val first = original.split("\n")(1)
      Files.write(nodes, (original + first + "\n").getBytes(UTF_8))
      assert(intercept[IllegalArgumentException](AggregateEvidenceGraph.load(nodes, fixture.resolve("links.csv")))
        .getMessage.contains("duplicate quantity"))
      Files.write(nodes, original.replace(",unavailable,", ",observed,").getBytes(UTF_8))
      assert(intercept[IllegalArgumentException](AggregateEvidenceGraph.load(nodes, fixture.resolve("links.csv")))
        .getMessage.contains("Observed quantity requires a value"))
    }
  }

  test("input, node and encoded-packet limits reject oversized evidence without variant-specific truncation") {
    withGraph { (fixture, graph) =>
      import AggregateEvidenceGraph._
      val oversized = fixture.resolve("oversized.csv")
      Files.write(oversized, Array.fill[Byte](32769)('x'.toByte))
      assert(intercept[IllegalArgumentException](load(oversized, fixture.resolve("links.csv")))
        .getMessage.contains("Graph input exceeds 32768"))
      val many = (0 until 65).map(i => Node(s"node-$i", "source", "grain", Vector.empty,
        Vector(Quantity("amount", "USD", "current", Some(BigDecimal(1)))))).toVector
      assert(intercept[IllegalArgumentException](checked(many, Vector.empty)).getMessage.contains("node budget"))
      assert(intercept[IllegalArgumentException](checked(graph.nodes,
        graph.links ++ Vector.fill(129 - graph.links.size)(Link("root", "observed-empty"))))
        .getMessage.contains("link budget"))
      val longMeasure = graph.node("root").copy(quantities =
        Vector(Quantity("m" * 17000, "USD", "current", Some(BigDecimal(1)))))
      assert(intercept[IllegalArgumentException](checked(Vector(longMeasure), Vector.empty))
        .getMessage.contains("Evidence encoding exceeds 32768"))
      Vector("1e+2147483647", "1e-2147483647").foreach { raw =>
        val expanded = graph.node("root").copy(quantities =
          Vector(Quantity("amount", "USD", "current", Some(BigDecimal(raw)))))
        assert(intercept[IllegalArgumentException](checked(Vector(expanded), Vector.empty))
          .getMessage.contains("Quantity plain representation exceeds 32768"))
      }
    }
  }

  test("nested CSV scope preserves literal categorical identities and quoted source metadata") {
    withGraph { (fixture, _) =>
      import AggregateEvidenceGraph._
      val scope = Vector("agency" -> "Agency, \"East\"")
      val row = ReportingSupport.csv(Vector("001", "source,\"quoted\"", "report_cell", scopeCsv(scope),
        "amount", "USD", "current", "observed", "-1.50"))
      val nodes = fixture.resolve("quoted-nodes.csv")
      val links = fixture.resolve("quoted-links.csv")
      Files.write(nodes, (ReportingSupport.csv(nodeHeader) + "\n" + row + "\n").getBytes(UTF_8))
      Files.write(links, (ReportingSupport.csv(linkHeader) + "\n").getBytes(UTF_8))
      val graph = load(nodes, links)
      assert(graph.node("001").scope == scope)
      assert(graph.node("001").source == "source,\"quoted\"")
      assert(graph.node("001").quantities.head.value.contains(BigDecimal("-1.50")))
      intercept[IllegalArgumentException](graph.node("1"))
    }
  }
}
