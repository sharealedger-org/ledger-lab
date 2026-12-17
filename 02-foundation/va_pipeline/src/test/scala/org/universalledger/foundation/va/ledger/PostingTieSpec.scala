package org.universalledger.foundation.va.ledger

import java.io.{ByteArrayOutputStream, PrintStream}
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite

/** SJE-to-IL tie in posting (owner decision 2026-12-16): the tie lives in posting, not in extract. */
class PostingTieSpec extends AnyFunSuite {
  private val spec = SortEngine.loadSpec("../sort_specs/SortedJE.sortspec")
  private def row(amount: String, direction: String, event: String = "PAYMENT"): String = {
    val a = Array.fill(39)("0")
    a(0) = "0000000001"; a(1) = "C1"; a(3) = s"t-$amount"; a(4) = "1"; a(5) = event; a(6) = "fixture"
    a(9) = "ACTUALS"; a(10) = "FIN"; a(11) = "BOOK"; a(12) = "A1"; a(13) = "F1"; a(14) = "060"; a(16) = "EXP1"
    a(18) = "USD"; a(19) = "TXN"; a(20) = "USD"; a(21) = "BASE"; a(22) = "0014/07"
    a(23) = "2013-07-31"; a(24) = "2013-07-31"; a(25) = amount; a(29) = "r"; a(30) = "rule-1"; a(31) = direction
    a.mkString(",")
  }
  private def balancedPair(amount: BigDecimal): Seq[String] = {
    val offset = row((-amount).toString, "O"); val fields = offset.split(",", -1)
    fields(4) = "2"; fields(13) = "0000"; fields(14) = "0000"; fields(16) = "0000"
    Seq(row(amount.toString, "D"), fields.mkString(","))
  }
  private def captured[A](body: => A): String = {
    val buffer = new ByteArrayOutputStream
    Console.withOut(new PrintStream(buffer, true, "UTF-8"))(body)
    new String(buffer.toByteArray, StandardCharsets.UTF_8)
  }
  private def withDir(f: Path => Unit): Unit = {
    val dir = Files.createTempDirectory(Paths.get("../../session-run.tmp"), "posting-tie-")
    try f(dir) finally {
      def remove(file: java.io.File): Unit = { if (file.isDirectory) file.listFiles().foreach(remove); Files.delete(file.toPath) }
      remove(dir.toFile)
    }
  }

  test("monthly posting without an observer ties SJE rows and amounts to the ledger measures") {
    withDir { dir =>
      val params = Map("ilLayout" -> "expanded", "periodGranularity" -> "monthly")
      val rows = balancedPair(100) ++ balancedPair(-30) ++ balancedPair(7)
      val journal = dir.resolve("SortedJEFY14merged.csv")
      Files.write(journal, (SortEngine.sortChunk(rows, ExpandedInstrumentLedger.sortSpec(spec, params)).mkString("\n") + "\n")
        .getBytes(StandardCharsets.UTF_8))
      val out = captured(ExpandedInstrumentLedger.postFresh(Seq(journal.toFile), dir.toFile, dir.toFile, params, None))
      val tie = out.linesIterator.find(_.startsWith("SJE_IL_TIE")).get
      assert(tie.contains("sje_direct_rows=3 il_direct_rows=3 sje_offset_rows=3 il_offset_rows=3"))
      assert(tie.contains("sje_direct_amount=77 il_direct_amount=77 sje_offset_amount=-77 il_offset_amount=-77"))
      assert(tie.endsWith("status=PASS"))
      assert(Files.isRegularFile(dir.resolve("LDGR2014.csv")))
    }
  }

  test("tie must fail when the ledger measures differ from the SJE totals") {
    val sje = ExpandedInstrumentLedger.TieTotals(3, 3, BigDecimal(77), BigDecimal(-77))
    assert(ExpandedInstrumentLedger.tieLine("2014", sje, sje).endsWith("status=PASS"))
    Seq(sje.copy(directRows = 2), sje.copy(offsetRows = 4), sje.copy(directAmount = BigDecimal("76.99")),
      sje.copy(offsetAmount = BigDecimal(-78))).foreach { broken =>
      val error = intercept[IllegalArgumentException](ExpandedInstrumentLedger.tieLine("2014", sje, broken))
      assert(error.getMessage.contains("status=FAIL"))
    }
  }
}
