package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite
import MilmCorpusScore.Row
import MilmRankingRead._

/**
 * Predictions written before the first run (design record §8.9). Payment cells (group 0):
 *   A: v1 +10, v2 +10, v3 +10, v4 +10  -> fineStructure 0.75, |net| 40
 *   B: v1 +90, v2 +10                  -> fineStructure 1 - (0.81 + 0.01) = 0.18, |net| 100
 *   C: v1 +5,  v2 +5                   -> fineStructure 0.5, |net| 10
 *   D: v1 +20, v2 +20                  -> fineStructure 0.5, |net| 40      (ties C on score, larger |net| than C)
 *   E: v1 +7                           -> fineStructure 0, |net| 7
 *   P: PO cell, v1 +1000, v2 +1000     -> group 1, never in a Payment list
 * List R (highest score, ties by larger |net| then key):  A (0.75), D (0.5, net 40), C (0.5, net 10), B (0.18), E (0).
 * List S (largest |net|): B (100), then A and D (both 40, key order A before D), C (10), E (7).
 * Median |net| over the five payment cells = 40, so R2 (|net| >= 40): A, D, B.
 * Vendor card for A: 4 vendors, largest share 25% (all tie; the lowest id is shown first).
 */
class MilmRankingReadSpec extends AnyFunSuite {

  private val rows = Vector(
    Row("A", 0, "v1", BigDecimal(10)), Row("A", 0, "v2", BigDecimal(10)), Row("A", 0, "v3", BigDecimal(10)), Row("A", 0, "v4", BigDecimal(10)),
    Row("B", 0, "v1", BigDecimal(90)), Row("B", 0, "v2", BigDecimal(10)),
    Row("C", 0, "v1", BigDecimal(5)),  Row("C", 0, "v2", BigDecimal(5)),
    Row("D", 0, "v1", BigDecimal(20)), Row("D", 0, "v2", BigDecimal(20)),
    Row("E", 0, "v1", BigDecimal(7)),
    Row("P", 1, "v1", BigDecimal(1000)), Row("P", 1, "v2", BigDecimal(1000))
  )

  private def setup() = {
    val y = MilmCorpusScore.build(rows.iterator)
    (y, MilmCorpusScore.realScores(y), labelIds(rows), netAbs(y))
  }
  private def keys(y: MilmCorpusScore.Year, l: Vector[Int]) = l.map(y.cellKeys(_))

  test("1. list R, S and R2 follow the declared rules and keep PO cells out") {
    val (y, rs, _, mag) = setup()
    assert(keys(y, topCells(y, 0, 10, rs.fineStructure, Some(mag))) == Vector("A", "D", "C", "B", "E"))
    assert(keys(y, topCells(y, 0, 10, mag, None)) == Vector("B", "A", "D", "C", "E"))
    assert(groupMedian(y, 0, mag) == 40.0)
    assert(keys(y, topCells(y, 0, 10, rs.fineStructure, Some(mag), c => mag(c) >= 40.0)) == Vector("A", "D", "B"))
    assert(keys(y, topCells(y, 0, 2, mag, None)) == Vector("B", "A"))
  }

  test("2. vendor shares are |net| over the cell total, largest first") {
    val (y, _, ids, _) = setup()
    val b = vendors(y, y.cellKeys.indexOf("B"), ids)
    assert(b.map(_.ipid) == Vector("v1", "v2") && math.abs(b.head.share - 0.9) < 1e-12)
    val a = vendors(y, y.cellKeys.indexOf("A"), ids)
    assert(a.length == 4 && a.forall(v => math.abs(v.share - 0.25) < 1e-12) && a.head.ipid == "v1")
  }

  test("3. csv quotes, zero-stripped ids and the card text") {
    assert(csvSplit("1,2000-01-01,x,\"\"\"A, B\"\" INC\",EXP") == Vector("1", "2000-01-01", "x", "\"A, B\" INC", "EXP"))
    assert(stripZeros("000007") == "7" && stripZeros("0000") == "0")
    val key = "0000238|EXP1|F1|O1|0011/05"
    val cardRows = Vector(Row(key, 0, "v1", BigDecimal(10)), Row(key, 0, "v2", BigDecimal(10)), Row(key, 0, "v3", BigDecimal(10)), Row(key, 0, "v4", BigDecimal(10)))
    val y = MilmCorpusScore.build(cardRows.iterator)
    val ids = labelIds(cardRows)
    val c = card(3, y, 0, ids, Map("238" -> "VA MUSEUM"), Map("1" -> "ONE INC"))
    assert(c.contains("### Card 3") && c.contains("Vendors in this cell: 4") && c.contains("not in vendor master (id v1)"))
    assert(c.contains("25.0% of the total of absolute instrument nets") && c.contains("Net amount: 40.00") && c.contains("Agency: 0000238 VA MUSEUM"))
    assert(c.contains("Account EXP1, fund F1, object O1, month 0011/05"))
    val c2 = card(1, y, 0, Vector("1", "2", "3", "4"), Map.empty, Map("1" -> "ONE INC"))
    assert(c2.contains("ONE INC (id 1)") && c2.contains("agency name not found") && !c2.contains("not in vendor master"))
  }

  test("5. agency names join on the KEY column (1), not the code column (0); the first version joined on the code") {
    val f = java.io.File.createTempFile("agy", ".txt")
    val w = new java.io.PrintWriter(f, "UTF-8")
    try {
      w.println("AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME")
      w.println("207,238,University of Virginia-Academic Division") // key 238
      w.println("238,268,Virginia Museum of Fine Arts")            // code 238, key 268
      w.println("197,0225,Department of Education")               // key with leading zero
    } finally w.close()
    val m = readAgencyNames(f)
    assert(m("238") == "University of Virginia-Academic Division")
    assert(m("268") == "Virginia Museum of Fine Arts")
    assert(m("238") != "Virginia Museum of Fine Arts") // the code-column join would have returned this for 238
    assert(m("225") == "Department of Education" && !m.contains("197") && !m.contains("207"))
  }

  test("4. the scorer's row parser still drops O rows and Revenue Sys (shared with the lister)") {
    def line(src: String, dir: String): String = { val f = Array.fill(31)(" "); f(0) = "I1"; f(4) = src; f(8) = "7"; f(9) = "F"; f(10) = "O"; f(12) = "EXP1"; f(18) = "0011/01"; f(19) = "5"; f(22) = dir; f.mkString(",") }
    val lines = Iterator(Array.fill(31)("h").mkString(","), line("Payment Sys", "D"), line("Payment Sys", "O"), line("Revenue Sys", "D"), line("PO Sys", "D"))
    assert(MilmCorpusScore.parseRows(lines, "t").toVector.map(_.group) == Vector(0, 1))
  }
}
