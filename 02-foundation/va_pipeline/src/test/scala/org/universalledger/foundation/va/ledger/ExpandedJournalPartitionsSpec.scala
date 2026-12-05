package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import org.scalatest.funsuite.AnyFunSuite
import scala.collection.JavaConverters._

class ExpandedJournalPartitionsSpec extends AnyFunSuite {
  private def row(id: String, source: String, contract: String, account: String,
                  amount: String, side: String): String = {
    val fields = Array.fill(39)("")
    Seq(0 -> ("v" + id * 36), 1 -> contract, 2 -> "commitment", 5 -> "PAY",
      6 -> source, 16 -> account, 18 -> "USD", 20 -> "USD", 22 -> "2031/07",
      24 -> "2030-07-19", 25 -> amount, 31 -> side).foreach { case (index, value) =>
      fields(index) = value
    }
    fields.mkString(",")
  }

  test("bounded domain ranges preserve canonical order and feed unchanged expanded posting") {
    val base = Files.createTempDirectory("expanded-journal-ranges-")
    try {
      val payment = "Payment Sys"
      val po = "PO Sys"
      val revenue = "Revenue Sys"
      val config = Map(payment -> 2, po -> 1, revenue -> 4)
      val journalName = "SortedJEFY31merged.csv"
      val journal = base.resolve(journalName)
      val ranges = base.resolve("ranges")
      val input = Vector(
        row("1", payment, "a", "0000", "-5", "O"),
        row("1", payment, "a", "EXP", "5", "D"),
        row("1", po, "b", "0000", "-3", "O"),
        row("1", po, "b", "COMMIT", "3", "D"),
        row("6", revenue, "a", "0000", "-8", "O"),
        row("6", revenue, "a", "REV", "8", "D"),
        row("8", payment, "b", "0000", "-1", "O"),
        row("8", payment, "b", "EXP", "1", "D"))
      def write(rows: Vector[String]): Unit = Files.write(journal, rows.asJava, UTF_8)
      write(input)
      val partitions = ExpandedJournalPartitions.route(journal.toFile, ranges.toFile, config)
      assert(partitions.map(p => (p.domain, p.range, p.rows)) ==
        Vector(("payment", 0, 2L), ("payment", 1, 2L), ("po", 0, 2L), ("revenue", 2, 2L)))
      assert(Files.readAllLines(ranges.resolve("partitions.csv"), UTF_8).size() == partitions.size + 1)
      val params = Map("ilLayout" -> "expanded")
      def postAt(dir: Path): Vector[String] = {
        val path = dir.toString + "/"
        post(path, path, "31", params = params)
        Files.readAllLines(dir.resolve("LDGR2031.csv"), UTF_8).asScala.tail.toVector
      }
      val posted = partitions.flatMap { partition =>
        val routed = ranges.resolve(partition.relativeJournal)
        val rows = Files.readAllLines(routed, UTF_8).asScala.toVector
        assert(rows.forall(_.split(",", -1)(6) == partition.sourceSystem))
        assert(rows.map(r => BigDecimal(r.split(",", -1)(25))).sum == 0)
        assert(rows == input.filter(rows.toSet))
        postAt(routed.getParent)
      }
      assert(posted.sorted == postAt(base).sorted)
      intercept[IllegalArgumentException] {
        ExpandedJournalPartitions.route(journal.toFile, ranges.toFile, config)
      }
      write(input.reverse)
      val refused = base.resolve("out-of-order")
      intercept[IllegalArgumentException] {
        ExpandedJournalPartitions.route(journal.toFile, refused.toFile, config)
      }
      assert(!Files.exists(refused))
      write(input.updated(6, row("8", "Unknown Sys", "b", "0000", "-1", "O")))
      intercept[IllegalArgumentException] {
        ExpandedJournalPartitions.route(journal.toFile, refused.toFile, config)
      }
      assert(!Files.exists(refused))
      val children = Files.list(base)
      try assert(!children.iterator().asScala.exists(_.getFileName.toString.startsWith("out-of-order.attempt-")))
      finally children.close()
    } finally {
      val paths = Files.walk(base)
      try paths.iterator().asScala.toVector.reverse.foreach(Files.delete) finally paths.close()
    }
  }
}
