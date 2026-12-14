package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite
import java.io.{File, PrintWriter}
import MilmEventScore._
import MilmCorpusScore.RankSet

/**
 * Predictions written before the first run (design record §8.8). Fixture journal, payments (P) and PO (O) rows, all dir D unless noted:
 *   cell X (Payment, EXP1): events A +10, A +10, B +10   -> events 3, instruments 2, nets A 20, B 10, instrument structure 1 - (4/9 + 1/9) = 4/9,
 *                                                             gross 30, net 30, cancelled 0
 *   cell Y (Payment, EXP2): events A +10, B -10           -> events 2, instruments 2, instrument structure 0.5, cancelled 1
 *   cell Z (PO, COMMIT):    event  A +5                   -> events 1, instruments 1, instrument structure 0, cancelled 0
 *   plus one O row (skipped), and one Revenue Sys D row (skipped, counted as dropped).
 */
class MilmEventScoreSpec extends AnyFunSuite {

  private def jline(ipid: String, src: String, nominal: String, period: String, amt: String, dir: String): String = {
    val f = Array.fill(MilmEventScore.JournalFields)(" ")
    f(0) = ipid; f(6) = src; f(12) = "238"; f(13) = "F1"; f(14) = "O1"; f(16) = nominal; f(22) = period; f(25) = amt; f(31) = dir
    f.mkString(",")
  }

  private def writeJournal(dir: File, extra: Seq[String] = Nil): File = {
    val f = new File(dir, "SortedJEFY10merged.csv")
    val w = new PrintWriter(f, "UTF-8")
    try {
      Seq(
        jline("A", "Payment Sys", "EXP1", "0010/01", "10", "D"),
        jline("A", "Payment Sys", "EXP1", "0010/01", "10", "D"),
        jline("B", "Payment Sys", "EXP1", "0010/01", "10", "D"),
        jline("A", "Payment Sys", "EXP2", "0010/01", "10", "D"),
        jline("B", "Payment Sys", "EXP2", "0010/01", "-10", "D"),
        jline("A", "PO Sys", "COMMIT", "2009/08", "5", "D"),
        jline("A", "Payment Sys", "0000", "0010/01", "-50", "O"),
        jline("R", "Revenue Sys", "REV1", "0010/01", "99", "D")
      ).foreach(w.println)
      extra.foreach(w.println)
    } finally w.close()
    f
  }

  private def tmp(): File = java.nio.file.Files.createTempDirectory("mes").toFile

  test("1. reader keeps D payments and PO, drops revenue, builds cells and counts") {
    val l = readJournal(writeJournal(tmp()))
    assert(l.totalLines == 8 && l.keptEvents == 6 && l.droppedRevenue == 1 && l.year.nCells == 3)
    val st = cellStats(l.year)
    def i(k: String) = l.year.cellKeys.indexOf(k)
    assert(st.events(i("238|EXP1|F1|O1|0010/01")) == 3 && st.instruments(i("238|EXP1|F1|O1|0010/01")) == 2)
    assert(st.events(i("238|EXP2|F1|O1|0010/01")) == 2)
    assert(st.events(i("238|COMMIT|F1|O1|2009/08")) == 1 && st.instruments(i("238|COMMIT|F1|O1|2009/08")) == 1)
  }

  test("2. scores match the predictions") {
    val l = readJournal(writeJournal(tmp()))
    val st = cellStats(l.year); val fs = realFine(l.year)
    def i(k: String) = l.year.cellKeys.indexOf(k)
    val x = i("238|EXP1|F1|O1|0010/01"); val y = i("238|EXP2|F1|O1|0010/01"); val z = i("238|COMMIT|F1|O1|2009/08")
    assert(math.abs(fs(x) - 4.0 / 9.0) < 1e-12 && st.cancelled(x) == 0.0 && st.magnitude(x) == 30.0)
    assert(math.abs(fs(y) - 0.5) < 1e-12 && st.cancelled(y) == 1.0 && st.magnitude(y) == 0.0)
    assert(fs(z) == 0.0 && st.cancelled(z) == 0.0)
  }

  test("3. within-cell shuffle keeps each cell's label set, so a one-instrument cell and an all-distinct cell cannot change; the mixed cell can") {
    val l = readJournal(writeJournal(tmp()))
    val st = cellStats(l.year); val fs = realFine(l.year)
    val mag = st.magnitude
    val set = new RankSet("ALL", (0 until l.year.nCells).toArray, mag)
    val res = withinCellNull(l.year, st, fs, Vector(set), 200, 11L)
    assert(res.head.rho.length == 200)
    // cell X has labels A,A,B: shuffled structure is either 4/9 (A,A | B) or still 4/9 (one B among three events), so it never changes; cell Y has A,B with signs fixed.
    // Instrument structure of Y depends on which label gets +10 and which -10, but nets are +-10 either way: structure stays 0.5. The null therefore equals the real rho.
    assert(res.head.rho.forall(r => math.abs(r - res.head.rho.head) < 1e-12))
    assert(withinCellNull(l.year, st, fs, Vector(set), 200, 11L).head.rho.sameElements(res.head.rho))
  }

  test("4. shuffle changes a score when labels pair with unequal amounts: A+30, A+10, B+5, B+5 (real nets 40 and 10) vs A+30, B+10, A+5, B+5 (35 and 15)") {
    val dir = tmp()
    val f = new File(dir, "SortedJEFY10merged.csv")
    val w = new PrintWriter(f, "UTF-8")
    try Seq(
      jline("A", "Payment Sys", "EXP1", "0010/01", "30", "D"), jline("A", "Payment Sys", "EXP1", "0010/01", "10", "D"),
      jline("B", "Payment Sys", "EXP1", "0010/01", "5", "D"), jline("B", "Payment Sys", "EXP1", "0010/01", "5", "D"),
      jline("A", "Payment Sys", "EXP2", "0010/01", "1", "D"), jline("B", "Payment Sys", "EXP2", "0010/01", "1", "D"),
      // third cell: nets 1 and 3 -> 1 - (1/16 + 9/16) = 0.375, |net| 4. Between the real (0.32) and swapped (0.42) scores of EXP1, so a flip changes the ranking.
      jline("A", "Payment Sys", "EXP3", "0010/01", "1", "D"), jline("B", "Payment Sys", "EXP3", "0010/01", "3", "D")
    ).foreach(w.println) finally w.close()
    val l = readJournal(f)
    val st = cellStats(l.year); val fs = realFine(l.year)
    val x = l.year.cellKeys.indexOf("238|EXP1|F1|O1|0010/01")
    // predictions: real 1 - (0.8^2 + 0.2^2) = 0.32 ; swapped labels (35, 15): 1 - (0.7^2 + 0.3^2) = 0.42
    assert(math.abs(fs(x) - 0.32) < 1e-12)
    val lab = l.year.label.clone(); val s = l.year.cellStart(x)
    val t = lab(s + 1); lab(s + 1) = lab(s + 2); lab(s + 2) = t       // events 2 and 3 swap labels
    assert(math.abs(fineCell(l.year, lab, x, new Array[Long](10)) - 0.42) < 1e-12)
    val set = new RankSet("ALL", (0 until l.year.nCells).toArray, st.magnitude)
    val res = withinCellNull(l.year, st, fs, Vector(set), 300, 5L)
    assert(res.head.rho.distinct.length > 1)   // the null varies, so the shuffle is doing something
  }

  test("5. controls pass on a matching PERM_TBL and GL, and fail when row_count differs for one cell") {
    val dir = tmp()
    val l = readJournal(writeJournal(dir))
    val st = cellStats(l.year); val fs = realFine(l.year)
    def key(k: String) = k
    val perm = Map(
      "238|EXP1|F1|O1|0010/01" -> PermCell(3, 2), "238|EXP2|F1|O1|0010/01" -> PermCell(2, 2), "238|COMMIT|F1|O1|2009/08" -> PermCell(1, 1))
    val gl = Map("238|EXP1|F1|O1|0010/01" -> BigDecimal(30), "238|EXP2|F1|O1|0010/01" -> BigDecimal(0), "238|COMMIT|F1|O1|2009/08" -> BigDecimal(5))
    val ok = controls(l, st, fs, perm, Array(2, 1), gl)
    assert(ok.take(2).forall(_.ok) && ok(4).ok)
    val bad = controls(l, st, fs, perm.updated("238|EXP2|F1|O1|0010/01", PermCell(3, 2)), Array(2, 1), gl)
    assert(!bad.head.ok && bad.head.detail.contains("row_count mismatches 1"))
    val badGl = controls(l, st, fs, perm, Array(2, 1), gl.updated("238|EXP1|F1|O1|0010/01", BigDecimal(31)))
    assert(!badGl(1).ok)
  }

  test("6. reader rejects a short line and an unknown source system") {
    val dir = tmp()
    assertThrows[IllegalArgumentException](readJournal(writeJournal(dir, Seq("a,b,c"))))
    assertThrows[IllegalArgumentException](readJournal(writeJournal(tmp(), Seq(jline("A", "Mystery Sys", "EXP1", "0010/01", "1", "D")))))
  }
}
