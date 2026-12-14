package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, File, FileInputStream, InputStreamReader, PrintWriter}
import java.nio.charset.{CodingErrorAction, StandardCharsets}
import scala.collection.mutable
import scala.collection.mutable.ArrayBuffer
import MilmCorpusScore.{Check, ExcludedSource, GroupNames, MaxMultiInstrumentShare, MinCancelledZeroShare, MinCoverage, NullResult, RankSet, Year, percentile}

/**
 * MilmEventScore: event-grain Resolution scoring from the merged SJE (design record §8.8, plan written before this code).
 *
 * Analytical/interpretation code (layer 99 / Track D). One sequential read of `SortedJEFY<yy>merged.csv` (owner-approved
 * pass, exploration only). No sort, no spill, no journal rewrite. The year's kept events (D rows of Payment Sys and PO Sys)
 * are held in memory as primitive arrays and grouped by cell with a counting sort.
 *
 * Cell     = (agency f12, nominal f16, fund f13, object f14, period f22); instrument = f0; amount = f25; source = f6; dir = f31.
 * Scores   = instrument structure (1 - sum t_i^2 over instrument nets, i.e. MilmInsight fineStructure, here from event amounts) and
 *            event-grain cancelled activity (1 - |net| / gross over event amounts).
 * Null     = instrument labels shuffled WITHIN each cell (§8.5 as written). A cell keeps its events, amounts and label multiset.
 *
 * Order of work: controls first. A failed control stops the run before any ranking is computed.
 */
object MilmEventScore {

  val JournalFields = 39

  // ── input ──────────────────────────────────────────────────────────────────────────────────────────────
  def open(file: File): BufferedReader = {
    val dec = StandardCharsets.UTF_8.newDecoder()
      .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE)
    new BufferedReader(new InputStreamReader(new FileInputStream(file), dec), 1 << 20)
  }

  def foreachLine(file: File)(fn: String => Unit): Unit = {
    val br = open(file)
    try { var l = br.readLine(); while (l != null) { fn(l); l = br.readLine() } } finally br.close()
  }

  final case class Loaded(year: Year, cellNet: Array[BigDecimal], keptEvents: Long, droppedRevenue: Long, totalLines: Long)

  def cellKey(agency: String, nominal: String, fund: String, obj: String, period: String): String =
    s"$agency|$nominal|$fund|$obj|$period"

  def readJournal(file: File): Loaded = {
    val cellId = new mutable.HashMap[String, Int]()
    val instId = new mutable.HashMap[String, Int]()
    val keys = ArrayBuffer[String](); val grp = ArrayBuffer[Int](); val net = ArrayBuffer[BigDecimal]()
    val evCell = new mutable.ArrayBuilder.ofInt; val evLab = new mutable.ArrayBuilder.ofInt; val evAmt = new mutable.ArrayBuilder.ofDouble
    var total = 0L; var droppedRev = 0L; var kept = 0L
    foreachLine(file) { line =>
      total += 1
      val f = line.split(",", -1)
      require(f.length == JournalFields, s"${file.getName} line $total: expected $JournalFields fields, found ${f.length}")
      if (f(31) == "D") {
        if (f(6) == ExcludedSource) droppedRev += 1
        else {
          val g = GroupNames.indexOf(f(6))
          require(g >= 0, s"${file.getName} line $total: unknown source system '${f(6)}'")
          val key = cellKey(f(12), f(16), f(13), f(14), f(22))
          val c = cellId.getOrElseUpdate(key, { keys += key; grp += g; net += BigDecimal(0); keys.length - 1 })
          require(grp(c) == g, s"cell $key appears under two source groups")
          val a = BigDecimal(f(25))
          net(c) = net(c) + a
          evCell += c; evLab += instId.getOrElseUpdate(f(0), instId.size); evAmt += a.toDouble
          kept += 1
        }
      }
    }
    val ec = evCell.result(); val el = evLab.result(); val ea = evAmt.result()
    val nc = keys.length; val n = ec.length
    val start = new Array[Int](nc + 1)
    var i = 0
    while (i < n) { start(ec(i) + 1) += 1; i += 1 }
    i = 0
    while (i < nc) { start(i + 1) += start(i); i += 1 }
    val pos = start.clone()
    val label = new Array[Int](n); val amtD = new Array[Double](n)
    i = 0
    while (i < n) { val c = ec(i); val p = pos(c); pos(c) += 1; label(p) = el(i); amtD(p) = ea(i); i += 1 }
    Loaded(new Year(keys.toArray, grp.toArray, start, label, new Array[BigDecimal](0), amtD), net.toArray, kept, droppedRev, total)
  }

  final case class PermCell(rows: Int, ipids: Int)

  /** PERM_TBL `D` rows, revenue excluded: cell -> (row_count, d_transIPID), and the cell count per group. */
  def readPerm(file: File): (Map[String, PermCell], Array[Int]) = {
    val m = new mutable.HashMap[String, PermCell]()
    val counts = new Array[Int](GroupNames.length)
    var first = true
    foreachLine(file) { line =>
      if (first) first = false
      else {
        val f = line.split(",", -1)
        if (f(5) == "D" && !f(1).startsWith("REV")) {
          val g = if (f(1).startsWith("EXP")) 0 else if (f(1) == "COMMIT") 1 else -1
          require(g >= 0, s"unclassified nominal account ${f(1)}")
          counts(g) += 1
          m(cellKey(f(0), f(1), f(2), f(3), f(4))) = PermCell(f(6).toInt, f(7).toInt)
        }
      }
    }
    (m.toMap, counts)
  }

  def readGl(file: File): Map[String, BigDecimal] = {
    val m = new mutable.HashMap[String, BigDecimal]()
    var first = true
    foreachLine(file) { line =>
      if (first) first = false
      else {
        val f = line.split(",", -1)
        if (f(5) == "D" && !f(1).startsWith("REV")) m(cellKey(f(0), f(1), f(2), f(3), f(4))) = BigDecimal(f(6))
      }
    }
    m.toMap
  }

  // ── per-cell scores ────────────────────────────────────────────────────────────────────────────────────
  /** 1 - sum t_i^2 over the cell's instrument nets (t_i = |net_i| / sum |net|); 0 for a cell with fewer than 2 events. */
  def fineCell(y: Year, label: Array[Int], c: Int, scratch: Array[Long]): Double = {
    val s = y.cellStart(c); val k = y.cellStart(c + 1) - s
    if (k <= 1) 0.0
    else {
      var i = 0
      while (i < k) { scratch(i) = (label(s + i).toLong << 32) | i.toLong; i += 1 }
      java.util.Arrays.sort(scratch, 0, k)
      var tot = 0.0; var sumSq = 0.0
      var a = 0
      while (a < k) {
        val lab = scratch(a) >>> 32
        var net = 0.0
        var b = a
        while (b < k && (scratch(b) >>> 32) == lab) { net += y.amtD(s + (scratch(b) & 0xFFFFFFFFL).toInt); b += 1 }
        val an = math.abs(net); tot += an; sumSq += an * an
        a = b
      }
      if (tot == 0.0) 0.0 else 1.0 - sumSq / (tot * tot)
    }
  }

  final case class CellStats(events: Array[Int], instruments: Array[Int], cancelled: Array[Double], magnitude: Array[Double])

  def cellStats(y: Year): CellStats = {
    val nc = y.nCells
    val ev = new Array[Int](nc); val ins = new Array[Int](nc); val ca = new Array[Double](nc); val mag = new Array[Double](nc)
    val scratch = new Array[Int](math.max(1, y.maxCellRows))
    var c = 0
    while (c < nc) {
      val s = y.cellStart(c); val k = y.cellStart(c + 1) - s
      ev(c) = k
      var gross = 0.0; var net = 0.0
      var i = 0
      while (i < k) { val a = y.amtD(s + i); gross += math.abs(a); net += a; scratch(i) = y.label(s + i); i += 1 }
      ca(c) = if (gross == 0.0) 0.0 else 1.0 - math.abs(net) / gross
      mag(c) = math.abs(net)
      java.util.Arrays.sort(scratch, 0, k)
      var d = 0; i = 0
      while (i < k) { if (i == 0 || scratch(i) != scratch(i - 1)) d += 1; i += 1 }
      ins(c) = d
      c += 1
    }
    CellStats(ev, ins, ca, mag)
  }

  def realFine(y: Year): Array[Double] = {
    val out = new Array[Double](y.nCells); val scratch = new Array[Long](math.max(1, y.maxCellRows))
    var c = 0
    while (c < y.nCells) { out(c) = fineCell(y, y.label, c, scratch); c += 1 }
    out
  }

  // ── controls ───────────────────────────────────────────────────────────────────────────────────────────
  def controls(l: Loaded, st: CellStats, fine: Array[Double], perm: Map[String, PermCell], permCounts: Array[Int],
               gl: Map[String, BigDecimal]): Vector[Check] = {
    val y = l.year
    val perGroup = GroupNames.indices.map(g => (0 until y.nCells).count(y.cellGroup(_) == g))
    var missing = 0; var badEv = 0; var badIns = 0
    var c = 0
    while (c < y.nCells) {
      perm.get(y.cellKeys(c)) match {
        case None => missing += 1
        case Some(p) => if (p.rows != st.events(c)) badEv += 1; if (p.ipids != st.instruments(c)) badIns += 1
      }
      c += 1
    }
    val c1 = Check("1 cells, events and instruments per cell equal PERM_TBL (D rows, revenue excluded)",
      perGroup.sameElements(permCounts) && missing == 0 && badEv == 0 && badIns == 0,
      GroupNames.indices.map(g => s"${GroupNames(g)} ${perGroup(g)} vs ${permCounts(g)}").mkString("; ") +
        s"; cells missing from PERM_TBL $missing; row_count mismatches $badEv; distinct-instrument mismatches $badIns")
    val tol = BigDecimal("0.01")
    val glBad = (0 until y.nCells).count(i => gl.get(y.cellKeys(i)).forall(v => (v - l.cellNet(i)).abs > tol))
    val c2 = Check("2 every cell net ties to GL D total within 0.01", glBad == 0 && gl.size == y.nCells,
      s"mismatched or missing cells $glBad; GL D rows ${gl.size}; journal cells ${y.nCells}")
    val multi = st.instruments.count(_ > 1).toDouble / y.nCells
    val c3 = Check("3 instrument bound v2: multi-instrument cells <= 40% (§8.5.1)", multi <= MaxMultiInstrumentShare, f"${multi * 100}%.2f%%")
    val caZero = st.cancelled.count(_ == 0.0).toDouble / y.nCells
    val c4 = Check("4 cancelled activity zero for >= 27.9% of cells (§8.5, event grain)", caZero >= MinCancelledZeroShare, f"${caZero * 100}%.2f%%")
    var worst = 0.0; var sampled = 0
    c = 0
    while (c < y.nCells) {
      val s = y.cellStart(c); val e = y.cellStart(c + 1)
      val events = (s until e).map(i => MilmInsight.KeyedEvent[Int, Int](c, y.label(i), BigDecimal(y.amtD(i)))).toVector
      val r = MilmInsight.resolutionStructure(events)(c)
      worst = math.max(worst, math.max(math.abs(r.fineStructure - fine(c)), math.abs(r.cancelledActivity - st.cancelled(c))))
      sampled += 1
      c += 100
    }
    val c5 = Check("5 every 100th cell: fast replica equals MilmInsight to 1e-9", worst < 1e-9, f"$sampled%,d cells, max difference $worst%.3e")
    Vector(c1, c2, c3, c4, c5)
  }

  // ── within-cell permutation null ───────────────────────────────────────────────────────────────────────
  def withinCellNull(y: Year, st: CellStats, realFs: Array[Double], sets: Vector[RankSet], perms: Int, seed: Long): Vector[NullResult] = {
    val active = (0 until y.nCells).filter(c => st.events(c) >= 2 && st.instruments(c) >= 2).toArray
    val rho = sets.map(_ => new Array[Double](perms)); val top = sets.map(_ => new Array[Int](perms))
    val maxSet = sets.map(_.m).max; val maxRows = math.max(1, y.maxCellRows)
    final class Work {
      val lab = new Array[Int](y.nRows); val fs = realFs.clone()
      val buf = new Array[Long](maxSet); val scratch = new Array[Long](maxRows)
    }
    val tl = new ThreadLocal[Work] { override def initialValue(): Work = new Work }
    (0 until perms).par.foreach { p =>
      val w = tl.get(); val rnd = new java.util.Random(seed + p)
      var a = 0
      while (a < active.length) {
        val c = active(a); val s = y.cellStart(c); val k = y.cellStart(c + 1) - s
        System.arraycopy(y.label, s, w.lab, s, k)
        var i = k - 1
        while (i > 0) { val j = rnd.nextInt(i + 1); val t = w.lab(s + i); w.lab(s + i) = w.lab(s + j); w.lab(s + j) = t; i -= 1 }
        w.fs(c) = fineCell(y, w.lab, c, w.scratch)
        a += 1
      }
      sets.indices.foreach { s => val (r, t) = sets(s).evaluate(w.fs, w.buf); rho(s)(p) = r; top(s)(p) = t }
    }
    sets.indices.map(s => NullResult(rho(s), top(s))).toVector
  }

  // ── scoring ────────────────────────────────────────────────────────────────────────────────────────────
  final case class SetResult(
    name: String, cells: Int, multiEvent: Double, multiInst: Double, covInstr: Double,
    rho: Double, nullLo: Double, nullHi: Double, nullMean: Double, outside: Boolean, top: Int, topLo: Int, topHi: Int,
    caZero: Double, covCancelled: Double, rhoCancelled: Double, topCancelled: Int)

  def score(y: Year, st: CellStats, realFs: Array[Double], perms: Int, seed: Long): Vector[SetResult] = {
    val memberSets = GroupNames.indices.map(g => (GroupNames(g), (0 until y.nCells).filter(y.cellGroup(_) == g).toArray)) :+ ("ALL", (0 until y.nCells).toArray)
    val sets = memberSets.map { case (n, m) => new RankSet(n, m, st.magnitude) }.toVector
    val buf = new Array[Long](sets.map(_.m).max)
    val real = sets.map(_.evaluate(realFs, buf))
    val realCa = sets.map(_.evaluate(st.cancelled, buf))
    val nulls = withinCellNull(y, st, realFs, sets, perms, seed)
    sets.indices.map { i =>
      val mem = sets(i).members
      val r = nulls(i).rho.sorted; val t = nulls(i).top.map(_.toDouble).sorted
      val lo = percentile(r, 0.025); val hi = percentile(r, 0.975)
      SetResult(sets(i).name, mem.length,
        mem.count(c => st.events(c) > 1).toDouble / mem.length, mem.count(c => st.instruments(c) > 1).toDouble / mem.length,
        mem.count(c => realFs(c) > 0.0).toDouble / mem.length,
        real(i)._1, lo, hi, r.sum / r.length, real(i)._1 < lo || real(i)._1 > hi, real(i)._2, percentile(t, 0.025).toInt, percentile(t, 0.975).toInt,
        mem.count(c => st.cancelled(c) == 0.0).toDouble / mem.length, mem.count(c => st.cancelled(c) > 0.0).toDouble / mem.length,
        realCa(i)._1, realCa(i)._2)
    }.toVector
  }

  def report(label: String, perms: Int, seed: Long, l: Loaded, chk: Vector[Check], res: Option[Vector[SetResult]]): String = {
    val sb = new StringBuilder
    sb.append(s"# MilmEventScore $label (design record §8.8), perms=$perms seed=$seed\n\n")
    sb.append(f"Journal lines read ${l.totalLines}%,d; kept D events (payments and PO) ${l.keptEvents}%,d; revenue D rows dropped ${l.droppedRevenue}%,d; cells ${l.year.nCells}%,d.\n\n")
    chk.foreach(c => sb.append(s"- ${if (c.ok) "PASS" else "FAIL"}: ${c.name} — ${c.detail}\n"))
    res match {
      case None => sb.append("\nControls failed. Stopped before any ranking.\n")
      case Some(rs) =>
        sb.append("\n## Instrument structure vs |net| (within-cell shuffle null)\n\n")
        sb.append("| Set | Cells | >1 event | >1 instrument | Coverage (IS>0) | Rho | Null 2.5%-97.5% | Null mean | Outside | Top-100 overlap | Null overlap 2.5%-97.5% |\n|---|---|---|---|---|---|---|---|---|---|---|\n")
        rs.foreach { r =>
          sb.append(f"| ${r.name} | ${r.cells}%,d | ${r.multiEvent * 100}%.2f%% | ${r.multiInst * 100}%.2f%% | ${r.covInstr * 100}%.2f%%${if (r.covInstr >= MinCoverage) "" else " BELOW FLOOR"} | ${r.rho}%.4f | ${r.nullLo}%.4f to ${r.nullHi}%.4f | ${r.nullMean}%.4f | ${if (r.outside) "yes" else "NO"} | ${r.top} | ${r.topLo} to ${r.topHi} |\n")
        }
        sb.append("\n## Event-grain cancelled activity vs |net|\n\n| Set | Cells | CA zero | Coverage (CA>0) | Rho | Top-100 overlap |\n|---|---|---|---|---|---|\n")
        rs.foreach { r => sb.append(f"| ${r.name} | ${r.cells}%,d | ${r.caZero * 100}%.2f%% | ${r.covCancelled * 100}%.2f%% | ${r.rhoCancelled}%.4f | ${r.topCancelled} |\n") }
    }
    sb.toString
  }

  def main(args: Array[String]): Unit = {
    // usage: MilmEventScore <outDir> <perms> <seed> <label> <SortedJE..merged.csv> <GL.csv> <PERM_TBL.csv>
    require(args.length == 7, "usage: MilmEventScore <outDir> <perms> <seed> <label> <journal> <GL> <PERM_TBL>")
    val out = new File(args(0)); out.mkdirs()
    val perms = args(1).toInt; val seed = args(2).toLong; val label = args(3)
    def write(s: String): Unit = { val w = new PrintWriter(new File(out, s"MILM_EVENT_SCORE_$label.md"), "UTF-8"); try w.print(s) finally w.close() }
    val t0 = System.nanoTime()
    def secs: Long = (System.nanoTime() - t0) / 1000000000L
    val l = readJournal(new File(args(4)))
    println(f"[${secs}s] journal read: ${l.keptEvents}%,d events, ${l.year.nCells}%,d cells")
    val (perm, permCounts) = readPerm(new File(args(6)))
    val gl = readGl(new File(args(5)))
    val st = cellStats(l.year); val fs = realFine(l.year)
    val chk = controls(l, st, fs, perm, permCounts, gl)
    chk.foreach(c => println(s"${if (c.ok) "PASS" else "FAIL"}: ${c.name} — ${c.detail}"))
    if (!chk.forall(_.ok)) { write(report(label, perms, seed, l, chk, None)); println("Controls failed; stopping."); sys.exit(2) }
    val res = score(l.year, st, fs, perms, seed)
    val md = report(label, perms, seed, l, chk, Some(res)) + f"\nElapsed ${secs}s (read, controls and null).\n"
    write(md); println(md)
  }
}
