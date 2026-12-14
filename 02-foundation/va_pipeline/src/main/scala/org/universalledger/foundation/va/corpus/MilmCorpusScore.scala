package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import scala.collection.mutable
import scala.collection.mutable.ArrayBuffer
import scala.io.Source

/**
 * MilmCorpusScore: corpus-wide Resolution scoring over the Instrument Ledger (design record §8.7, plan v1).
 *
 * Analytical/interpretation code (layer 99 / Track D). Reads `LDGR<yyyy>.csv`, `GL<yyyy>.csv` and `PERM_TBL<yyyy>.csv`
 * that the engine already wrote. It adds no pass over the merged SJE and does not touch the CKB path.
 *
 * Cell     = (agency, nominal account, fund, object, period) taken from the `D` rows of the ledger.
 * Groups   = source system: Payment Sys, PO Sys (and ALL). Revenue Sys rows are dropped (owner decision 2026-12-14).
 * Resolution = MilmInsight.resolutionStructure with coarse key = cell, fine key = instrument, amount = signed ledger net.
 * Baseline = |net| of the cell. Trajectory (second year only) = |net(this year) - net(prior year)| per
 *            (agency, nominal, fund, object, month-of-period), both years aggregated at that key.
 *
 * Order of work: controls first (a failure stops the run before any ranking is computed), then statistics.
 * The permutation null uses a fast Double replica of the formula; it is checked against MilmInsight on the real
 * labels before any permutation runs. Money stays BigDecimal in the controls and in MilmInsight; the null and the
 * rank statistics are dimensionless and use Double.
 */
object MilmCorpusScore {

  val GroupNames: Vector[String] = Vector("Payment Sys", "PO Sys")
  /** Dropped from scoring by owner decision 2026-12-14 (synthetic revenue carries one instrument per cell). */
  val ExcludedSource = "Revenue Sys"

  // Frozen bounds (design record §8.5 and §8.5.1)
  val MaxMultiInstrumentShare = 0.40
  val MinCancelledZeroShare   = 0.279
  val MinCoverage             = 0.01

  case class Row(cell: String, group: Int, ipid: String, amount: BigDecimal)

  /** Rows are stored contiguously per cell; cellStart(c) until cellStart(c+1) are cell c's rows (one row per instrument). */
  final class Year(
    val cellKeys:  Array[String],
    val cellGroup: Array[Int],
    val cellStart: Array[Int],
    val label:     Array[Int],
    val amt:       Array[BigDecimal],
    val amtD:      Array[Double]
  ) {
    def nCells: Int = cellKeys.length
    def nRows: Int = label.length
    def maxCellRows: Int = (0 until nCells).foldLeft(0)((m, c) => math.max(m, cellStart(c + 1) - cellStart(c)))
  }

  def build(rows: Iterator[Row]): Year = {
    val cellId = mutable.HashMap[String, Int]()
    val keys   = ArrayBuffer[String]()
    val grp    = ArrayBuffer[Int]()
    val inst   = mutable.HashMap[String, Int]()
    val rowCell = ArrayBuffer[Int]()
    val rowLab  = ArrayBuffer[Int]()
    val rowAmt  = ArrayBuffer[BigDecimal]()
    rows.foreach { r =>
      val c = cellId.getOrElseUpdate(r.cell, { keys += r.cell; grp += r.group; keys.length - 1 })
      require(grp(c) == r.group, s"cell ${r.cell} appears under two source groups")
      rowCell += c
      rowLab  += inst.getOrElseUpdate(r.ipid, inst.size)
      rowAmt  += r.amount
    }
    val nc = keys.length
    val start = new Array[Int](nc + 1)
    rowCell.foreach(c => start(c + 1) += 1)
    var i = 0
    while (i < nc) { start(i + 1) += start(i); i += 1 }
    val pos = start.clone()
    val label = new Array[Int](rowCell.length)
    val amt   = new Array[BigDecimal](rowCell.length)
    val amtD  = new Array[Double](rowCell.length)
    i = 0
    while (i < rowCell.length) {
      val c = rowCell(i); val p = pos(c); pos(c) += 1
      label(p) = rowLab(i); amt(p) = rowAmt(i); amtD(p) = rowAmt(i).toDouble
      i += 1
    }
    new Year(keys.toArray, grp.toArray, start, label, amt, amtD)
  }

  /** Fast Double replica of MilmInsight.resolutionStructure(...).fineStructure for the given labels. */
  def fineStructureFast(y: Year, label: Array[Int], out: Array[Double], scratch: Array[Long]): Unit = {
    var c = 0
    while (c < y.nCells) {
      val s = y.cellStart(c); val k = y.cellStart(c + 1) - s
      if (k <= 1) out(c) = 0.0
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
        out(c) = if (tot == 0.0) 0.0 else 1.0 - sumSq / (tot * tot)
      }
      c += 1
    }
  }

  case class RealScores(fineStructure: Array[Double], cancelledActivity: Array[Double], instruments: Array[Int])

  /** The study's pointer, through MilmInsight itself (BigDecimal), per cell. */
  def realScores(y: Year): RealScores = {
    val events = (0 until y.nCells).iterator.flatMap { c =>
      (y.cellStart(c) until y.cellStart(c + 1)).iterator.map(r => MilmInsight.KeyedEvent[Int, Int](c, y.label(r), y.amt(r)))
    }.toVector
    val rs = MilmInsight.resolutionStructure(events)
    val fs = new Array[Double](y.nCells); val ca = new Array[Double](y.nCells); val ni = new Array[Int](y.nCells)
    rs.foreach { case (c, s) => fs(c) = s.fineStructure; ca(c) = s.cancelledActivity; ni(c) = s.fineKeyCount }
    RealScores(fs, ca, ni)
  }

  private val Q = (1L << 38).toDouble
  private val IdxBits = 24
  private val IdxMask = (1L << IdxBits) - 1

  /** Rank-agreement evaluator for a fixed set of cells against a fixed magnitude vector. */
  final class RankSet(val name: String, val members: Array[Int], mag: Array[Double]) {
    val m: Int = members.length
    require(m < (1 << IdxBits), s"set $name too large for the packed sort")
    private val topN = math.min(100, m)
    private val rM = new Array[Double](m)
    private val topM = new Array[Boolean](m)
    private val mean = (m + 1) / 2.0
    private val varM: Double = {
      val order = (0 until m).sortBy(i => (mag(members(i)), i)).toArray
      var a = 0
      while (a < m) {
        var b = a + 1
        while (b < m && mag(members(order(b))) == mag(members(order(a)))) b += 1
        val avg = (a + 1 + b) / 2.0
        var t = a; while (t < b) { rM(order(t)) = avg; t += 1 }
        a = b
      }
      var t = m - topN; while (t < m) { topM(order(t)) = true; t += 1 }
      rM.map(r => r * r).sum - m * mean * mean
    }

    /** (Spearman rho, top-100 overlap) of `fs` against the magnitude vector over this set. buf needs m slots. */
    def evaluate(fs: Array[Double], buf: Array[Long]): (Double, Int) = {
      var i = 0
      while (i < m) { buf(i) = ((fs(members(i)) * Q).toLong << IdxBits) | i.toLong; i += 1 }
      java.util.Arrays.sort(buf, 0, m)
      var sumRR = 0.0; var sumR2 = 0.0
      var a = 0
      while (a < m) {
        val qa = buf(a) >>> IdxBits
        var b = a + 1
        while (b < m && (buf(b) >>> IdxBits) == qa) b += 1
        val avg = (a + 1 + b) / 2.0
        var t = a
        while (t < b) { sumRR += avg * rM((buf(t) & IdxMask).toInt); sumR2 += avg * avg; t += 1 }
        a = b
      }
      var top = 0
      var t = m - topN
      while (t < m) { if (topM((buf(t) & IdxMask).toInt)) top += 1; t += 1 }
      val denom = math.sqrt((sumR2 - m * mean * mean) * varM)
      val rho = if (!(denom > 0.0)) 0.0 else (sumRR - m * mean * mean) / denom
      (rho, top)
    }

    /** Exact (no quantisation) Spearman rho of `fs` against magnitude, for a cross-check of `evaluate`. */
    def exactRho(fs: Array[Double]): Double = {
      val order = (0 until m).sortBy(i => (fs(members(i)), i)).toArray
      val rF = new Array[Double](m)
      var a = 0
      while (a < m) {
        var b = a + 1
        while (b < m && fs(members(order(b))) == fs(members(order(a)))) b += 1
        val avg = (a + 1 + b) / 2.0
        var t = a; while (t < b) { rF(order(t)) = avg; t += 1 }
        a = b
      }
      var sumRR = 0.0; var sumR2 = 0.0
      var i = 0; while (i < m) { sumRR += rF(i) * rM(i); sumR2 += rF(i) * rF(i); i += 1 }
      val denom = math.sqrt((sumR2 - m * mean * mean) * varM)
      if (!(denom > 0.0)) 0.0 else (sumRR - m * mean * mean) / denom
    }
  }

  case class NullResult(rho: Array[Double], top: Array[Int])

  /** Permutation null: instrument labels are shuffled across the rows of each source group; cells and amounts stay fixed. */
  def permutationNull(y: Year, sets: Vector[RankSet], perms: Int, seed: Long): Vector[NullResult] = {
    val groupRows = GroupNames.indices.map { g =>
      (0 until y.nCells).filter(y.cellGroup(_) == g).flatMap(c => y.cellStart(c) until y.cellStart(c + 1)).toArray
    }
    val rho = sets.map(_ => new Array[Double](perms))
    val top = sets.map(_ => new Array[Int](perms))
    val maxSet = sets.map(_.m).max
    val maxRows = y.maxCellRows
    final class Work {
      val lab = new Array[Int](y.nRows); val fs = new Array[Double](y.nCells)
      val buf = new Array[Long](maxSet); val scratch = new Array[Long](maxRows)
    }
    val tl = new ThreadLocal[Work] { override def initialValue(): Work = new Work }
    (0 until perms).par.foreach { p =>
      val w = tl.get()
      System.arraycopy(y.label, 0, w.lab, 0, y.nRows)
      val rnd = new java.util.Random(seed + p)
      groupRows.foreach { rows =>
        var i = rows.length - 1
        while (i > 0) {
          val j = rnd.nextInt(i + 1)
          val t = w.lab(rows(i)); w.lab(rows(i)) = w.lab(rows(j)); w.lab(rows(j)) = t
          i -= 1
        }
      }
      fineStructureFast(y, w.lab, w.fs, w.scratch)
      sets.indices.foreach { s => val (r, t) = sets(s).evaluate(w.fs, w.buf); rho(s)(p) = r; top(s)(p) = t }
    }
    sets.indices.map(s => NullResult(rho(s), top(s))).toVector
  }

  def percentile(sorted: Array[Double], q: Double): Double = sorted(math.min(sorted.length - 1, math.max(0, math.round(q * (sorted.length - 1)).toInt)))

  // ── Input readers ───────────────────────────────────────────────────────────────────────────────────────
  def cellKey(f: Array[String], o: Int): String = s"${f(o)}|${f(o + 1)}|${f(o + 2)}|${f(o + 3)}|${f(o + 4)}"

  /** Ledger lines (header first) to scored rows: `D` rows of Payment Sys and PO Sys only. */
  def parseRows(lines: Iterator[String], name: String): Iterator[Row] =
    lines.drop(1).map(_.split(",", -1)).filter { f =>
      require(f.length == 31, s"$name: expected 31 fields, found ${f.length}")
      f(22) == "D" && f(4) != ExcludedSource
    }.map { f =>
      val g = GroupNames.indexOf(f(4))
      require(g >= 0, s"unknown source system '${f(4)}'")
      // ledger order: agency f(8), fund f(9), object f(10), nominal f(12), period f(18)
      Row(s"${f(8)}|${f(12)}|${f(9)}|${f(10)}|${f(18)}", g, f(0), BigDecimal(f(19)))
    }

  def readLedger(file: File): Year = {
    val src = Source.fromFile(file, "UTF-8")
    try build(parseRows(src.getLines(), file.getName))
    finally src.close()
  }

  /** PERM_TBL `D` row count per group by nominal-account prefix: EXP -> Payment, COMMIT -> PO. REV rows are dropped. */
  def permCellCounts(file: File): Array[Int] = {
    val counts = new Array[Int](GroupNames.length)
    val src = Source.fromFile(file, "UTF-8")
    try src.getLines().drop(1).foreach { line =>
      val f = line.split(",", -1)
      if (f(5) == "D" && !f(1).startsWith("REV")) {
        val g = if (f(1).startsWith("EXP")) 0 else if (f(1) == "COMMIT") 1 else -1
        require(g >= 0, s"unclassified nominal account ${f(1)}")
        counts(g) += 1
      }
    } finally src.close()
    counts
  }

  /** GL `D` totals keyed by cell. */
  def readGl(file: File): Map[String, BigDecimal] = {
    val src = Source.fromFile(file, "UTF-8")
    try src.getLines().drop(1).map(_.split(",", -1)).filter(f => f(5) == "D" && !f(1).startsWith("REV"))
      .map(f => cellKey(f, 0) -> BigDecimal(f(6))).toMap
    finally src.close()
  }

  case class Check(name: String, ok: Boolean, detail: String)

  def controls(y: Year, perm: Array[Int], gl: Map[String, BigDecimal], rs: RealScores): Vector[Check] = {
    val cellsPerGroup = GroupNames.indices.map(g => (0 until y.nCells).count(y.cellGroup(_) == g))
    val c1 = Check("1 cell count per group equals PERM_TBL D rows", cellsPerGroup.sameElements(perm),
      GroupNames.indices.map(g => s"${GroupNames(g)} ${cellsPerGroup(g)} vs ${perm(g)}").mkString("; "))
    val mism = (0 until y.nCells).count { c =>
      val net = (y.cellStart(c) until y.cellStart(c + 1)).map(i => y.amt(i)).sum
      gl.get(y.cellKeys(c)).forall(v => (v - net).abs > BigDecimal("0.01"))
    }
    val c2 = Check("2 every cell net ties to GL D total within 0.01", mism == 0 && gl.size == y.nCells,
      s"mismatched or missing cells $mism; GL D rows ${gl.size}; ledger cells ${y.nCells}")
    val multi = rs.instruments.count(_ > 1).toDouble / y.nCells
    val c3 = Check("3 instrument bound v2: multi-instrument cells <= 40% (§8.5.1)", multi <= MaxMultiInstrumentShare, f"${multi * 100}%.2f%%")
    val caZero = rs.cancelledActivity.count(_ == 0.0).toDouble / y.nCells
    val c4 = Check("4 cancelled activity zero for >= 27.9% of cells (§8.5, between-instrument grain)", caZero >= MinCancelledZeroShare, f"${caZero * 100}%.2f%%")
    Vector(c1, c2, c3, c4)
  }

  def monthKey(cell: String): String = {
    val f = cell.split("\\|", -1)
    s"${f(0)}|${f(1)}|${f(2)}|${f(3)}|${f(4).substring(f(4).indexOf('/') + 1)}"
  }

  def netByMonthKey(y: Year): Map[String, Double] =
    (0 until y.nCells).groupBy(c => monthKey(y.cellKeys(c))).map { case (k, cs) =>
      k -> cs.map(c => (y.cellStart(c) until y.cellStart(c + 1)).map(i => y.amtD(i)).sum).sum
    }

  def main(args: Array[String]): Unit = {
    // usage: MilmCorpusScore <outDir> <perms> <seed> <year>=<LDGR>,<GL>,<PERM_TBL> [<year>=...]   (years in ascending order)
    require(args.length >= 4, "usage: MilmCorpusScore <outDir> <perms> <seed> <year>=<LDGR>,<GL>,<PERM_TBL> ...")
    val out = new File(args(0)); out.mkdirs()
    val perms = args(1).toInt; val seed = args(2).toLong
    val inputs = args.drop(3).map { a => val Array(yr, rest) = a.split("=", 2); val Array(l, g, p) = rest.split(","); (yr.toInt, new File(l), new File(g), new File(p)) }
    val md = new StringBuilder
    def say(s: String): Unit = { println(s); md.append(s).append('\n') }
    say(s"# MilmCorpusScore results (design record §8.7), perms=$perms seed=$seed")
    var prior: Option[(Int, Year)] = None
    inputs.foreach { case (yr, ldgr, glF, permF) =>
      say(s"\n## FY$yr")
      val y = readLedger(ldgr)
      val rs = realScores(y)
      val chk = controls(y, permCellCounts(permF), readGl(glF), rs)
      chk.foreach(c => say(s"- ${if (c.ok) "PASS" else "FAIL"}: ${c.name} — ${c.detail}"))
      if (!chk.forall(_.ok)) { say("\nControls failed. Stopping before any ranking."); write(out, md); sys.exit(2) }

      val mag = (0 until y.nCells).map(c => math.abs((y.cellStart(c) until y.cellStart(c + 1)).map(i => y.amtD(i)).sum)).toArray
      val memberSets = GroupNames.indices.map(g => (GroupNames(g), (0 until y.nCells).filter(y.cellGroup(_) == g).toArray)) :+ ("ALL", (0 until y.nCells).toArray)
      val sets = memberSets.map { case (n, m) => new RankSet(n, m, mag) }.toVector

      // replica check before any permutation
      val fast = new Array[Double](y.nCells)
      fineStructureFast(y, y.label, fast, new Array[Long](y.maxCellRows))
      val replicaErr = (0 until y.nCells).map(c => math.abs(fast(c) - rs.fineStructure(c))).max
      say(f"- Replica check: max |fast - MilmInsight| = $replicaErr%.3e ${if (replicaErr < 1e-9) "PASS" else "FAIL"}")
      if (replicaErr >= 1e-9) { write(out, md); sys.exit(3) }

      val buf = new Array[Long](sets.map(_.m).max)
      val real = sets.map(s => s.evaluate(rs.fineStructure, buf))
      val exact = sets.map(_.exactRho(rs.fineStructure))
      say(f"- Quantised vs exact rho (ALL): ${real.last._1}%.6f vs ${exact.last}%.6f")
      val t0 = System.nanoTime()
      val nulls = permutationNull(y, sets, perms, seed)
      say(f"- Null: $perms permutations in ${(System.nanoTime() - t0) / 1e9}%.0f s")

      say("\n| Set | Cells | >1 instrument | CA zero | Coverage (fine>0) | Rho (Resolution vs |net|) | Null rho 2.5%-97.5% | Outside | Top-100 overlap | Null overlap 2.5%-97.5% |")
      say("|---|---|---|---|---|---|---|---|---|---|")
      sets.indices.foreach { i =>
        val s = sets(i); val mem = s.members
        val multi = mem.count(c => rs.instruments(c) > 1).toDouble / s.m
        val caZ = mem.count(c => rs.cancelledActivity(c) == 0.0).toDouble / s.m
        val cov = mem.count(c => rs.fineStructure(c) > 0.0).toDouble / s.m
        val r = nulls(i).rho.sorted; val t = nulls(i).top.map(_.toDouble).sorted
        val lo = percentile(r, 0.025); val hi = percentile(r, 0.975)
        val outside = real(i)._1 < lo || real(i)._1 > hi
        say(f"| ${s.name} | ${s.m}%,d | ${multi * 100}%.2f%% | ${caZ * 100}%.2f%% | ${cov * 100}%.2f%%${if (cov >= MinCoverage) "" else " BELOW FLOOR"} | ${real(i)._1}%.4f | $lo%.4f to $hi%.4f | ${if (outside) "yes" else "NO"} | ${real(i)._2} | ${percentile(t, 0.025).toInt} to ${percentile(t, 0.975).toInt} |")
      }

      prior.foreach { case (py, pyear) =>
        val before = netByMonthKey(pyear); val now = netByMonthKey(y)
        val traj = (0 until y.nCells).map { c => val k = monthKey(y.cellKeys(c)); math.abs(now.getOrElse(k, 0.0) - before.getOrElse(k, 0.0)) }.toArray
        say(s"\nTrajectory (|net FY$yr - net FY$py| at agency, nominal, fund, object, month) against Resolution:")
        sets.foreach { s =>
          val ts = new RankSet(s.name, s.members, traj)
          val (rho, top) = ts.evaluate(rs.fineStructure, buf)
          say(f"- ${s.name}: rho $rho%.4f, top-100 overlap $top")
        }
      }
      prior = Some((yr, y))
    }
    write(out, md)
  }

  private def write(dir: File, md: StringBuilder): Unit = {
    val w = new PrintWriter(new File(dir, "MILM_CORPUS_SCORE.md"), "UTF-8")
    try w.print(md.toString) finally w.close()
  }
}
