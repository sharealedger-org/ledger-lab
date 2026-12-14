package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import scala.io.Source
import MilmCorpusScore.{Year, RealScores}

/**
 * MilmRankingRead: builds the two top-10 lists of design record §8.9 for one year and one source group, and writes a
 * blinded, shuffled card list for the owner to judge, plus a separate key file.
 *
 * Analytical/interpretation code (layer 99 / Track D). Reads `LDGR<yyyy>.csv`, `GL<yyyy>.csv` and `PERM_TBL<yyyy>.csv`
 * that the engine already wrote, through the same reader and controls as `MilmCorpusScore`. No pass over the merged SJE.
 *
 * List R = highest instrument-structure score; ties by larger |net|, then cell key ascending.
 * List S = largest |net|; ties by cell key ascending.
 * List R2 (declared in §8.9, shown only on request) = highest Resolution among cells with |net| at or above the group median.
 * Controls run first; a failure stops the run before any list is written.
 */
object MilmRankingRead {

  /** Cells of `group` ordered by descending key `primary`, then the declared tie-breaks. */
  def topCells(y: Year, group: Int, n: Int, primary: Array[Double], tieMag: Option[Array[Double]], eligible: Int => Boolean = _ => true): Vector[Int] = {
    val cells = (0 until y.nCells).filter(c => y.cellGroup(c) == group && eligible(c))
    cells.sortWith { (a, b) =>
      if (primary(a) != primary(b)) primary(a) > primary(b)
      else {
        val tm = tieMag.map(m => if (m(a) != m(b)) Some(m(a) > m(b)) else None).flatten
        tm.getOrElse(y.cellKeys(a) < y.cellKeys(b))
      }
    }.take(n).toVector
  }

  def netAbs(y: Year): Array[Double] =
    Array.tabulate(y.nCells)(c => math.abs((y.cellStart(c) until y.cellStart(c + 1)).map(i => y.amtD(i)).sum))

  /** Median of |net| over the cells of `group` (mean of the two middle values for an even count). */
  def groupMedian(y: Year, group: Int, mag: Array[Double]): Double = {
    val v = (0 until y.nCells).filter(y.cellGroup(_) == group).map(mag(_)).sorted
    if (v.isEmpty) 0.0 else if (v.length % 2 == 1) v(v.length / 2) else (v(v.length / 2 - 1) + v(v.length / 2)) / 2.0
  }

  /** Distinct instrument ids in the order `MilmCorpusScore.build` first meets them: label k is `ids(k)`. */
  def labelIds(rows: Vector[MilmCorpusScore.Row]): Vector[String] = rows.map(_.ipid).distinct

  case class VendorShare(ipid: String, net: BigDecimal, share: Double)

  /** Per instrument in cell c: signed net and its share |net| / sum |net| (the t_i of the score), largest first. */
  def vendors(y: Year, c: Int, ids: Vector[String]): Vector[VendorShare] = {
    val byLabel = (y.cellStart(c) until y.cellStart(c + 1)).groupBy(y.label(_)).map { case (l, idx) => l -> idx.map(y.amt(_)).sum }
    val tot = byLabel.values.map(_.abs).sum
    byLabel.toVector.map { case (l, net) => VendorShare(ids(l), net, if (tot == 0) 0.0 else (net.abs / tot).toDouble) }
      .sortBy(v => (-v.net.abs, v.ipid))
  }

  // ── Reference lookups ─────────────────────────────────────────────────────────────────────────────────────
  /** Split one CSV line honouring double quotes (a doubled quote inside a quoted field is one quote). */
  def csvSplit(line: String): Vector[String] = {
    val out = Vector.newBuilder[String]; val sb = new StringBuilder
    var inQ = false; var i = 0
    while (i < line.length) {
      val ch = line.charAt(i)
      if (inQ) { if (ch == '"') { if (i + 1 < line.length && line.charAt(i + 1) == '"') { sb.append('"'); i += 1 } else inQ = false } else sb.append(ch) }
      else if (ch == '"') inQ = true
      else if (ch == ',') { out += sb.toString; sb.clear() }
      else sb.append(ch)
      i += 1
    }
    out += sb.toString
    out.result()
  }

  def stripZeros(s: String): String = { val t = s.dropWhile(_ == '0'); if (t.isEmpty) "0" else t }

  /** Vendor master: id (zeros stripped) -> holder name. */
  def readVendorNames(file: File): Map[String, String] = {
    val src = Source.fromFile(file, "UTF-8")
    try src.getLines().drop(1).map(csvSplit).filter(_.length > 3).map(f => stripZeros(f(0)) -> f(3)).toMap
    finally src.close()
  }

  /**
   * Agency reference: AGY_AGENCY_KEY (column 1, zeros stripped) -> name. Header AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME.
   * The ledger's agency field is the KEY (standardizeAndSort loads `AGY_AGENCY_KEY`), not the code. The first version of this
   * reader joined on the code and showed wrong names (audit register, FY2011 card review).
   */
  def readAgencyNames(file: File): Map[String, String] = {
    val src = Source.fromFile(file, "UTF-8")
    try src.getLines().drop(1).map(_.split(",", 3)).filter(_.length == 3).map(f => stripZeros(f(1).trim) -> f(2).trim).toMap
    finally src.close()
  }

  def money(b: BigDecimal): String = f"${b.setScale(2, BigDecimal.RoundingMode.HALF_UP).toDouble}%,.2f"

  /** One plain-terms card for the blinded list. */
  def card(n: Int, y: Year, c: Int, ids: Vector[String], agency: Map[String, String], names: Map[String, String]): String = {
    val f = y.cellKeys(c).split("\\|", -1) // agency | nominal | fund | object | period
    val vs = vendors(y, c, ids)
    val net = (y.cellStart(c) until y.cellStart(c + 1)).map(y.amt(_)).sum
    val top = vs.head
    val vname = names.get(stripZeros(top.ipid)).map(n => s"$n (id ${top.ipid})").getOrElse(s"not in vendor master (id ${top.ipid})")
    val aname = agency.getOrElse(stripZeros(f(0)), "agency name not found")
    s"""### Card $n
- Agency: ${f(0)} ${aname}
- Account ${f(1)}, fund ${f(2)}, object ${f(3)}, month ${f(4)}
- Net amount: ${money(net)}
- Vendors in this cell: ${vs.length}
- Largest instrument (vendor name where the id is in the master): $vname, ${money(top.net)}, ${f"${top.share * 100}%.1f"}% of the total of absolute instrument nets in this cell (the net amount above is signed)
- Your mark: worth a look / routine / can't tell
"""
  }

  def main(args: Array[String]): Unit = {
    // usage: MilmRankingRead <outDir> <year> <LDGR> <GL> <PERM_TBL> <VendorMaster> <AgencyRef> <seed>
    require(args.length == 8, "usage: MilmRankingRead <outDir> <year> <LDGR> <GL> <PERM_TBL> <VendorMaster> <AgencyRef> <seed>")
    val out = new File(args(0)); out.mkdirs()
    val yr = args(1); val ldgr = new File(args(2)); val glF = new File(args(3)); val permF = new File(args(4))
    val seed = args(7).toLong
    val sm = new StringBuilder
    def say(s: String): Unit = { println(s); sm.append(s).append('\n') }
    def write(name: String, text: String): Unit = { val w = new PrintWriter(new File(out, name), "UTF-8"); try w.print(text) finally w.close() }

    say(s"# MilmRankingRead summary FY$yr (design record §8.9), seed=$seed")
    val src = Source.fromFile(ldgr, "UTF-8")
    val rows = try MilmCorpusScore.parseRows(src.getLines(), ldgr.getName).toVector finally src.close()
    val ids = labelIds(rows)
    val y = MilmCorpusScore.build(rows.iterator)
    val rs: RealScores = MilmCorpusScore.realScores(y)
    val chk = MilmCorpusScore.controls(y, MilmCorpusScore.permCellCounts(permF), MilmCorpusScore.readGl(glF), rs)
    chk.foreach(c => say(s"- ${if (c.ok) "PASS" else "FAIL"}: ${c.name} — ${c.detail}"))
    if (!chk.forall(_.ok)) { say("\nControls failed. Stopping before any list is written."); write("RANKING_READ_SUMMARY.md", sm.toString); sys.exit(2) }

    val g = 0 // Payment Sys
    val mag = netAbs(y)
    val rList = topCells(y, g, 10, rs.fineStructure, Some(mag))
    val sList = topCells(y, g, 10, mag, None)
    val med = groupMedian(y, g, mag)
    val r2List = topCells(y, g, 10, rs.fineStructure, Some(mag), c => mag(c) >= med)
    val overlap = rList.toSet.intersect(sList.toSet)

    val names = readVendorNames(new File(args(5)))
    val agency = readAgencyNames(new File(args(6)))
    val matched = (l: Vector[Int]) => l.map(c => names.contains(stripZeros(vendors(y, c, ids).head.ipid))).count(identity)

    // Aggregates only (prediction a, b, e), with no cell-level membership.
    say(s"\n## Aggregates for the predictions (no cell-level detail)")
    say(s"- Payment Sys cells: ${(0 until y.nCells).count(y.cellGroup(_) == g)}; median |net| ${money(BigDecimal(med))}")
    say(s"- (a) R and S share ${overlap.size} cell(s)")
    val rv = rList.map(c => vendors(y, c, ids))
    say(s"- (b) R: fewest vendors in any R cell ${rv.map(_.length).min}; largest single-vendor share in any R cell ${f"${rv.map(_.head.share).max * 100}%.1f"}%")
    val sv = sList.map(c => vendors(y, c, ids))
    say(s"- (d) S: cells where one vendor holds over 50%: ${sv.count(_.head.share > 0.5)} of 10; distinct agencies in S: ${sList.map(c => y.cellKeys(c).split("\\|", -1)(0)).distinct.size}")
    say(s"- (e) Largest vendor found in the vendor master: R ${matched(rList)} of 10; S ${matched(sList)} of 10")
    say(s"- R2 shares ${r2List.toSet.intersect(rList.toSet).size} cell(s) with R; R2 is written to the key file only")

    // Blinded list: R and S with the overlap counted once, shuffled with the declared seed over key-sorted cells.
    val cards = (rList ++ sList).distinct.sortBy(y.cellKeys(_))
    val order = { val a = cards.toArray; val rnd = new java.util.Random(seed); var i = a.length - 1; while (i > 0) { val j = rnd.nextInt(i + 1); val t = a(i); a(i) = a(j); a(j) = t; i -= 1 }; a.toVector }
    write(s"RANKING_READ_FY${yr}_BLIND.md",
      s"# Ranking read, FY$yr Payment Sys: ${order.length} cards, order shuffled, source list hidden\n\nMark each card: worth a look, routine, or can't tell.\n\n" +
        order.zipWithIndex.map { case (c, i) => card(i + 1, y, c, ids, agency, names) }.mkString("\n"))
    val keyLines = order.zipWithIndex.map { case (c, i) =>
      s"${i + 1},${if (rList.contains(c)) "R" else ""}${if (sList.contains(c)) "S" else ""},${y.cellKeys(c).replace(',', ';')}"
    }
    write(s"RANKING_READ_FY${yr}_KEY.csv", ("card,list,cell\n" + keyLines.mkString("\n") + "\n") +
      "R2 (not shown),," + r2List.map(y.cellKeys(_).replace(',', ';')).mkString(" / ") + "\n")
    say(s"\nWrote ${order.length} cards to RANKING_READ_FY${yr}_BLIND.md and the key to RANKING_READ_FY${yr}_KEY.csv (do not open the key before the marks are given).")
    write("RANKING_READ_SUMMARY.md", sm.toString)
  }
}
