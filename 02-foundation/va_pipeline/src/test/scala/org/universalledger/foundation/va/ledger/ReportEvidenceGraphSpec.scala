package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files

import org.scalatest.funsuite.AnyFunSuite

import scala.collection.JavaConverters._

class ReportEvidenceGraphSpec extends AnyFunSuite {
  private val header = "vendor_id,fiscal_year,event,currency,agency,fund,commodity,contract_id," +
    "amount,rows,absolute_amount,absolute_share_within_event_currency,contract_status," +
    "agency_description,fund_description"

  private def withReport(rows: Seq[String])(f: java.nio.file.Path => Unit): Unit = {
    val root = Files.createTempDirectory("q2-report-graph")
    try {
      val csv = root.resolve("relationships.csv")
      Files.write(csv, (header +: rows).mkString("", "\n", "\n").getBytes(UTF_8))
      f(root)
    } finally {
      val paths = Files.walk(root)
      try paths.iterator().asScala.toVector.sortBy(-_.getNameCount).foreach(Files.delete(_))
      finally paths.close()
    }
  }

  private val sample = Seq(
    "v1,2031,COMMITMENT,USD,A1,F1,C1,0,6000.00,8,6000.00,1,unattributed,,",
    "v1,2031,EXPENSE_PAYMENT,USD,A1,F1,C2,0,-20000.00,24,20000.00,1,unattributed,,",
    "v2,2031,COMMITMENT,USD,A2,F1,C1,0,0.00,3,0.00,1,unattributed,,",
    "v2,2032,COMMITMENT,USD,A2,F1,C1,0,99.00,1,99.00,1,unattributed,,")

  test("roll-ups reconcile exactly, leaves stay verbatim and intersections carry both parents") {
    withReport(sample) { root =>
      val graph = ReportEvidenceGraph.build(root.resolve("relationships.csv"), "2031")
      // 1 root + 2 vendors + 2 events + 3 intersections + 3 leaves
      assert(graph.nodes.size == 11 && graph.links.size == 13)
      def amount(id: String): BigDecimal =
        graph.node(id).quantities.find(q => q.measure == "amount" && q.period == "FY2031").get.value.get
      assert(amount("root") == BigDecimal("-14000.00"))
      assert(amount("vendor=v1") == BigDecimal("-14000.00"))
      assert(amount("event=COMMITMENT") == BigDecimal("6000.00"))
      assert(amount("event=COMMITMENT|vendor=v2") == BigDecimal("0.00"))
      val leaf = graph.nodes.find(_.scope.exists(_ == ("commodity" -> "C2"))).get
      assert(leaf.quantities.find(_.measure == "amount").get.value.contains(BigDecimal("-20000.00")))
      assert(leaf.quantities.find(_.measure == "rows").get.value.contains(BigDecimal(24)))
      assert(graph.parents("event=COMMITMENT|vendor=v1").map(_.id).toSet ==
        Set("vendor=v1", "event=COMMITMENT"))
      assert(graph.children("event=COMMITMENT|vendor=v2").size == 1)
      // FY2032 cell is excluded from the FY2031 graph.
      assert(!graph.nodes.exists(_.quantities.exists(_.period == "FY2032")))
      val out = root.resolve("graph-out")
      ReportEvidenceGraph.write(graph, out)
      assert(Files.isRegularFile(out.resolve("encodings").resolve("GRAPH_COMPLETE")))
      assert(new String(Files.readAllBytes(out.resolve("GRAPH_SOURCE.txt")), UTF_8)
        .contains("not engine-emitted canonical state"))
    }
  }

  test("mixed currencies, duplicate cells, missing years and oversized scopes fail closed") {
    withReport(sample :+ "v3,2031,COMMITMENT,EUR,A3,F1,C1,0,5.00,1,5.00,1,unattributed,,") { root =>
      assert(intercept[IllegalArgumentException](
        ReportEvidenceGraph.build(root.resolve("relationships.csv"), "2031"))
        .getMessage.contains("Mixed currencies"))
    }
    withReport(sample :+ sample.head) { root =>
      assert(intercept[IllegalArgumentException](
        ReportEvidenceGraph.build(root.resolve("relationships.csv"), "2031"))
        .getMessage.contains("Duplicate report cell scope"))
    }
    withReport(sample) { root =>
      assert(intercept[IllegalArgumentException](
        ReportEvidenceGraph.build(root.resolve("relationships.csv"), "2044"))
        .getMessage.contains("No report cells"))
    }
    val many = (1 to 30).map(i =>
      s"v$i,2031,COMMITMENT,USD,A$i,F1,C1,0,1.00,1,1.00,1,unattributed,,")
    withReport(many) { root =>
      // 1 + 30 + 1 + 30 + 30 = 92 nodes exceeds the approved 64-node budget.
      assert(intercept[IllegalArgumentException](
        ReportEvidenceGraph.build(root.resolve("relationships.csv"), "2031"))
        .getMessage.contains("node budget"))
    }
  }
}
