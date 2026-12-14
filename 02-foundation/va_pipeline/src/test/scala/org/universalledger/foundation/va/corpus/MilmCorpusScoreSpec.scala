package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite
import java.io.{File, PrintWriter}
import MilmCorpusScore._

/**
 * Predictions written before the first run (design record §8.7):
 *   cell X (Payment): A +10, B +10  -> fineStructure 0.5,  cancelledActivity 0,  net 20
 *   cell Y (Payment): A +10, B -10  -> fineStructure 0.5,  cancelledActivity 1,  net 0
 *   cell Z (PO):      A +5          -> fineStructure 0,    cancelledActivity 0,  net 5
 *   cell W (PO):      A 30, B 10, C 10 -> fineStructure 1 - (0.36 + 0.04 + 0.04) = 0.56, cancelledActivity 0, net 50
 *   Spearman(fineStructure, |net|) over the four cells = 3 / sqrt(22.5) = 0.6325 (tied ranks averaged); top-100 overlap = 4 (all cells).
 *   Revenue Sys rows are dropped by the reader (owner decision 2026-12-14): 2 payment cells + 1 PO cell remain in the reader test.
 */
class MilmCorpusScoreSpec extends AnyFunSuite {

  private def rows: Vector[Row] = Vector(
    Row("X", 0, "A", BigDecimal(10)), Row("X", 0, "B", BigDecimal(10)),
    Row("Y", 0, "A", BigDecimal(10)), Row("Y", 0, "B", BigDecimal(-10)),
    Row("Z", 1, "A", BigDecimal(5)),
    Row("W", 1, "A", BigDecimal(30)), Row("W", 1, "B", BigDecimal(10)), Row("W", 1, "C", BigDecimal(10))
  )

  private def idx(y: Year, k: String): Int = y.cellKeys.indexOf(k)

  test("1. real scores match the predictions, through MilmInsight") {
    val y = build(rows.iterator)
    val rs = realScores(y)
    assert(y.nCells == 4 && y.nRows == 8)
    assert(math.abs(rs.fineStructure(idx(y, "X")) - 0.5) < 1e-12)
    assert(math.abs(rs.fineStructure(idx(y, "Y")) - 0.5) < 1e-12)
    assert(rs.fineStructure(idx(y, "Z")) == 0.0)
    assert(math.abs(rs.fineStructure(idx(y, "W")) - 0.56) < 1e-12)
    assert(rs.cancelledActivity(idx(y, "X")) == 0.0)
    assert(rs.cancelledActivity(idx(y, "Y")) == 1.0)
  }

  test("2. fast replica equals MilmInsight on the real labels") {
    val y = build(rows.iterator)
    val rs = realScores(y)
    val fast = new Array[Double](y.nCells)
    fineStructureFast(y, y.label, fast, new Array[Long](y.maxCellRows))
    (0 until y.nCells).foreach(c => assert(math.abs(fast(c) - rs.fineStructure(c)) < 1e-12))
  }

  test("3. rank statistics: rho 0.6325 and top-100 overlap 4, quantised equals exact") {
    val y = build(rows.iterator)
    val rs = realScores(y)
    val mag = (0 until y.nCells).map(c => math.abs((y.cellStart(c) until y.cellStart(c + 1)).map(i => y.amtD(i)).sum)).toArray
    val set = new RankSet("ALL", (0 until y.nCells).toArray, mag)
    val (rho, top) = set.evaluate(rs.fineStructure, new Array[Long](y.nCells))
    assert(math.abs(rho - 3.0 / math.sqrt(22.5)) < 1e-9)
    assert(top == 4)
    assert(math.abs(set.exactRho(rs.fineStructure) - rho) < 1e-9)
  }

  test("4. permutation keeps labels inside their source group and returns one value per permutation") {
    val y = build(rows.iterator)
    val mag = (0 until y.nCells).map(c => math.abs((y.cellStart(c) until y.cellStart(c + 1)).map(i => y.amtD(i)).sum)).toArray
    val set = new RankSet("ALL", (0 until y.nCells).toArray, mag)
    val res = permutationNull(y, Vector(set), 50, 7L)
    assert(res.head.rho.length == 50 && res.head.top.forall(_ == 4))
    assert(res.head.rho.forall(r => r >= -1.0 - 1e-9 && r <= 1.0 + 1e-9))
    // same seed, same result
    assert(permutationNull(y, Vector(set), 50, 7L).head.rho.sameElements(res.head.rho))
  }

  test("5. ledger reader keeps D rows only, builds the cell key, and rejects a short row") {
    val dir = java.nio.file.Files.createTempDirectory("mcs").toFile
    def line(ipid: String, src: String, nominal: String, period: String, amt: String, dir: String): String = {
      val f = Array.fill(31)(" ")
      f(0) = ipid; f(4) = src; f(8) = "238"; f(9) = "F1"; f(10) = "O1"; f(12) = nominal; f(18) = period; f(19) = amt; f(22) = dir
      f.mkString(",")
    }
    val f = new File(dir, "LDGR2003.csv")
    val w = new PrintWriter(f, "UTF-8")
    try {
      w.println(Array.fill(31)("h").mkString(","))
      w.println(line("I1", "Payment Sys", "EXP1", "0003/01", "10.50", "D"))
      w.println(line("I2", "Payment Sys", "EXP1", "0003/01", "-0.50", "D"))
      w.println(line("I1", "Payment Sys", "0000", "0003/01", "-10.00", "O"))
      w.println(line("I9", "PO Sys", "COMMIT", "2003/01", "4", "D"))
      w.println(line("R1", "Revenue Sys", "REV502", "0003/01", "7480", "D"))
    } finally w.close()
    val y = readLedger(f)
    assert(y.nCells == 2 && y.nRows == 3)
    assert(y.cellKeys.contains("238|EXP1|F1|O1|0003/01"))
    val short = new File(dir, "short.csv")
    val w2 = new PrintWriter(short, "UTF-8")
    try { w2.println("h"); w2.println("a,b,c") } finally w2.close()
    assertThrows[IllegalArgumentException](readLedger(short))
  }

  test("7. a constant score (all zero) gives rho 0, never NaN, even when rounding leaves a negative variance residue") {
    val mag = Array(5.0, 3.0, 9.0, 1.0, 7.0, 2.0, 8.0)
    val set = new RankSet("ALL", mag.indices.toArray, mag)
    val flat = Array.fill(mag.length)(0.0)
    val (rho, _) = set.evaluate(flat, new Array[Long](mag.length))
    assert(!rho.isNaN && rho == 0.0 && !set.exactRho(flat).isNaN)
    val big = Array.tabulate(210180)(i => (i % 977).toDouble)
    val bset = new RankSet("PO", big.indices.toArray, big)
    assert(!bset.evaluate(Array.fill(big.length)(0.0), new Array[Long](big.length))._1.isNaN)
  }

  test("6. trajectory month key drops the year and keeps agency, nominal, fund, object, month") {
    assert(monthKey("238|EXP1|F1|O1|0003/05") == "238|EXP1|F1|O1|05")
    assert(monthKey("238|EXP1|F1|O1|0004/05") == monthKey("238|EXP1|F1|O1|0003/05"))
  }
}
