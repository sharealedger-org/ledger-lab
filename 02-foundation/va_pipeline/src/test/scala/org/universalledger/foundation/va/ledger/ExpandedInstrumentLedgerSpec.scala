package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite
import scala.collection.JavaConverters._

class ExpandedInstrumentLedgerSpec extends AnyFunSuite {
  // Predictions written before the run (MILM Feasibility Study step 6 slice controls):
  //   journal: instrument V1 has agency A1 pairs (D 5/O -5, D 7/O -7) and agency A2 pair (D 3/O -3);
  //            instrument V2 has agency A1 pair (D 2/O -2).
  //   agencyFilter=A1 -> rows read 8, kept 6, skipped 2; ledger rows 2 (V1, V2); net 0; slice file has 6 rows, all A1.
  //   agencyFilter=ZZ -> fails with "kept no rows" and writes no ledger (the case that must fail).
  test("agency slice keeps both legs of the chosen agency, balances, and fails on an empty slice") {
    val dir = Files.createTempDirectory("agency-slice-")
    try {
      def row(inst: String, agency: String, amount: String, direction: String): String = {
        val columns = Array.fill(39)("")
        Seq(0 -> inst, 1 -> "0", 2 -> "0", 5 -> "PAY", 12 -> agency, 16 -> "EXP1",
          18 -> "USD", 20 -> "USD", 22 -> "2031/07", 24 -> "2030-07-03", 25 -> amount,
          31 -> direction).foreach { case (index, value) => columns(index) = value }
        columns.mkString(",")
      }
      val rows = Vector(
        row("V1", "A1", "5", "D"), row("V1", "A1", "-5", "O"),
        row("V1", "A1", "7", "D"), row("V1", "A1", "-7", "O"),
        row("V1", "A2", "3", "D"), row("V1", "A2", "-3", "O"),
        row("V2", "A1", "2", "D"), row("V2", "A1", "-2", "O"))
      val path = dir.toString + "/"
      val journal = dir.resolve("SortedJEFY31merged.csv")
      val ledger = dir.resolve("LDGR2031.csv")
      val slice = dir.resolve("slice.csv")
      val spec = ExpandedInstrumentLedger.sortSpec(SortEngine.loadSpec("../sort_specs/SortedJE.sortspec"),
        Map("ilLayout" -> "expanded"))
      Files.write(journal, (SortEngine.sortChunk(rows, spec).mkString("\n") + "\n").getBytes(UTF_8))

      val empty = intercept[IllegalArgumentException](
        post(path, path, "31", params = Map("ilLayout" -> "expanded", "agencyFilter" -> "ZZ")))
      assert(empty.getMessage.contains("kept no rows"))
      assert(!Files.exists(ledger))

      post(path, path, "31", params = Map("ilLayout" -> "expanded", "agencyFilter" -> "A1",
        "sliceJournalOut" -> slice.toString))
      val records = Files.readAllLines(ledger, UTF_8).asScala.toVector.map(_.split(",", -1).toVector)
      assert(records.tail.map(_.head) == Vector("V1", "V2"))
      val header = records.head
      val movementColumn = header.indexOf("ldgrMovementAmount")
      assert(movementColumn >= 0 && records.tail.forall(r => BigDecimal(r(movementColumn)) == 0))
      val kept = Files.readAllLines(slice, UTF_8).asScala.toVector
      assert(kept.size == 6 && kept.forall(_.split(",", -1)(12) == "A1"))
    } finally {
      val paths = Files.walk(dir)
      try paths.iterator().asScala.toVector.reverse.foreach(Files.delete) finally paths.close()
    }
  }

  test("posting stores complete contract keys and exact signed movement measures") {
    val dir = Files.createTempDirectory("expanded-il-")
    try {
      val instrument = "v" + "1" * 36
      def movement(contract: String, commitment: String, event: String, amount: String,
                   direction: String, date: String): String = {
        val columns = Array.fill(39)("")
        Seq(0 -> instrument, 1 -> contract, 2 -> commitment, 5 -> event, 16 -> "EXP1",
          18 -> "USD", 20 -> "USD", 22 -> "2031/07", 24 -> date, 25 -> amount,
          31 -> direction).foreach { case (index, value) => columns(index) = value }
        columns.mkString(",")
      }
      val rows = Vector(
        movement("C1", "K1", "PAY", "5", "D", "2030-07-19"),
        movement("C1", "K1", "PAY", "-2", "D", "2030-07-03"),
        movement("C1", "K1", "PAY", "0", "D", "2030-07-10"),
        movement("C1", "K1", "PAY", "-2", "O", "2030-07-03"),
        movement("C1", "K1", "ORDER", "4", "D", "2030-07-03"),
        movement("C1", "K2", "PAY", "2", "D", "2030-07-03"),
        movement("C2", "K1", "PAY", "3", "D", "2030-07-03"))
      val path = dir.toString + "/"
      val journal = dir.resolve("SortedJEFY31merged.csv")
      val ledger = dir.resolve("LDGR2031.csv")
      val params = Map("ilLayout" -> "expanded")
      val spec = ExpandedInstrumentLedger.sortSpec(SortEngine.loadSpec("../sort_specs/SortedJE.sortspec"), params)
      assert(spec.map(_.colIndex) == Vector(0, 1, 2, 5) ++ (9 to 22))
      Files.write(journal, (rows.mkString("\n") + "\n").getBytes(UTF_8))
      intercept[IllegalArgumentException](post(path, path, "31", params = params))
      assert(!Files.exists(ledger))

      val sorted = SortEngine.sortChunk(rows, spec)
      Files.write(journal, (sorted.mkString("\n") + "\n").getBytes(UTF_8))
      Files.write(PartitionChecksum.sidecar(journal), ("0" * 64 + "\n").getBytes(UTF_8))
      val rejectedJournal = intercept[IllegalArgumentException](post(path, path, "31", params = params))
      assert(rejectedJournal.getMessage.contains("Committed journal checksum mismatch"))
      assert(!Files.exists(ledger))
      val journalDigest = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(journal))
        .map(byte => f"${byte & 255}%02x").mkString
      Files.write(PartitionChecksum.sidecar(journal), (journalDigest + "\n").getBytes(UTF_8))
      post(path, path, "31", params = params)
      val records = Files.readAllLines(ledger, UTF_8).asScala.toVector.map(_.split(",", -1).toVector)
      assert(records.tail.map(_.take(4)) == Vector(
        Vector(instrument, "C1", "K1", "ORDER"), Vector(instrument, "C1", "K1", "PAY"),
        Vector(instrument, "C1", "K2", "PAY"), Vector(instrument, "C2", "K1", "PAY")))
      val aggregate = records.head.zip(records(2)).toMap
      assert(aggregate("ldgrDN") == "3" && aggregate("ldgrON") == "1")
      assert(aggregate("ldgrDNPos") == "1" && aggregate("ldgrDNNeg") == "1" && aggregate("ldgrDNZero") == "1")
      assert(BigDecimal(aggregate("ldgrDSum")) == 3 && BigDecimal(aggregate("ldgrDSumSq")) == 29)
      assert(BigDecimal(aggregate("ldgrDMin")) == -2 && BigDecimal(aggregate("ldgrDMax")) == 5)
      assert(aggregate("ldgrDFirstDate") == "2030-07-03" && aggregate("ldgrDLastDate") == "2030-07-19")
      assert(BigDecimal(aggregate("ldgrOpeningAmount")) == 0)
      assert(BigDecimal(aggregate("ldgrMovementAmount")) == 1 && BigDecimal(aggregate("ldgrClosingAmount")) == 1)

      val published = PartitionChecksum.expected(ledger)
      val bytes = Files.readAllBytes(ledger)
      val expected = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        .map(byte => f"${byte & 255}%02x").mkString
      assert(published == expected)
      def report(input: String, output: String): Unit =
        LedgerApp.dispatch("5v", "", output, "", "", "31",
          Map("reportProfile" -> "expanded-il-controls", "inPaths" -> input))
      val views = dir.resolve("views")
      report(dir.toString, views.toString)
      assert(Files.exists(views.resolve("REPORT_COMPLETE")))
      val good = Files.readAllLines(views.resolve("ledger_checksum_controls.csv"), UTF_8).get(1).split(",")
      assert(good(2) == published && good(3) == published && good.last == "PASS")

      val bad = Files.createDirectory(dir.resolve("corrupted"))
      val badLedger = bad.resolve(ledger.getFileName)
      val changed = new String(bytes, UTF_8).replaceFirst(",C1,", ",CX,").getBytes(UTF_8)
      assert(changed.length == bytes.length && !changed.sameElements(bytes))
      Files.write(badLedger, changed)
      Files.copy(PartitionChecksum.sidecar(ledger), PartitionChecksum.sidecar(badLedger))
      val refused = dir.resolve("refused")
      intercept[IllegalArgumentException](report(bad.toString, refused.toString))
      assert(!Files.exists(refused))
      val failedAttempt = dir.resolve("refused.attempt")
      assert(!Files.exists(failedAttempt.resolve("REPORT_COMPLETE")))
      val failure = Files.readAllLines(failedAttempt.resolve("ledger_checksum_controls.csv"), UTF_8).get(1).split(",")
      assert(failure(2) == published && failure(3) != published && failure.last == "FAIL")
    } finally {
      val paths = Files.walk(dir)
      try paths.iterator().asScala.toVector.reverse.foreach(Files.delete) finally paths.close()
    }
  }
}
