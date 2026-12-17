package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, File, FileReader, OutputStreamWriter}
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import org.apache.commons.csv.CSVFormat
import scala.collection.JavaConverters._
import scala.collection.mutable
import scala.io.Source

/** Pivot-theorem test on a bounded fixture (owner decision 2026-12-16 14:44 AZT; no MILM).
  *
  * One SJE read (the posting pass, via post.Observer) emits three arms from the same data:
  *   - IL: the expanded instrument ledger (LDGR), CAR attributes joined at query time by IPID;
  *   - GL: the conventional general ledger (GLPost key: agency, fund, object, nominal, period, direction);
  *   - SUB: a vendor-keyed subledger (IPID, period, direction).
  * CAR attributes are then added in rounds. For each round and question each arm either answers from its key
  * (directly, or by a CAR join when IPID is in the key) or cannot. An arm that cannot answer is given the
  * conventional remedy, a rebuild from the SJEs with the attributes embedded in a wider key, and the rebuild's
  * rows, bytes and seconds are recorded. Every answer is checked against an oracle computed from the SJE rows.
  *
  * Provenance: transactions are synthetic (seeded). IPIDs and CAR values come from data/VendorMaster.csv. A result
  * from this fixture is not a finding about real vendors, agencies or institutions.
  *
  * Controls: SJE-to-IL tie (posting), single journal open, GL/SUB/IL conservation, key refinement (the GL equals
  * the IL projected onto the GL key), and oracle match for every answer. Each has a failing counterpart in the spec.
  */
object PivotTheoremFixture {
  final case class Config(vendors: Int = 200, pairs: Int = 20000, seed: Long = 20261217L)

  /** seconds is None where a per-arm time cannot be separated from the fused read. */
  final case class Line(round: Int, question: String, arm: String, canAnswer: Boolean, verdict: String,
      sjeReadsAdded: Int, rows: Long, bytes: Long, seconds: Option[Double])

  final case class Result(lines: Vector[Line], journalOpens: Int, journalRows: Long, tie: String)

  /** CAR attribute rounds (DATA_ENHANCEMENT_PLAN rounds 1-4, expense instruments). */
  val Rounds: Vector[(Int, Vector[String])] = Vector(
    1 -> Vector("instGeoRegion", "instNIGPClass"),
    2 -> Vector("instSizeTier"),
    3 -> Vector("instContractType", "instPaymentChannel"),
    4 -> Vector("instCounterpartySector", "instExposureType", "instMaturityProxy", "instRiskWeightProxy"))
  private val CarColumns = Rounds.flatMap(_._2)

  private val GlKey = Set("agency", "nominal", "fund", "object", "period", "dir")
  private val SubKey = Set("ipid", "period", "dir")
  private val IlKey = Set("ipid", "contract", "commitment", "event", "agency", "nominal", "fund", "object", "period")
  private val Arms = Vector("GL" -> GlKey, "SUB" -> SubKey, "IL" -> IlKey)

  /** An arm answers when each dimension is in its key, or is a CAR attribute and the key carries IPID (join). */
  def canAnswer(key: Set[String], dims: Seq[String]): Boolean =
    dims.forall(d => key(d) || (key("ipid") && CarColumns.contains(d)))

  type Answer = Map[Vector[String], BigDecimal]

  def sameAnswer(a: Answer, b: Answer): Boolean =
    a.keySet == b.keySet && a.forall { case (k, v) => v.compare(b(k)) == 0 }

  /** Key refinement: each GL cell (key, direction) must equal the sum of the IL cells that project onto it. */
  def refinementCheck(il: Map[(Vector[String], String), BigDecimal], gl: Map[(Vector[String], String), BigDecimal]): Unit = {
    require(il.keySet == gl.keySet, s"Key refinement failed: ${(il.keySet ++ gl.keySet).size - (il.keySet intersect gl.keySet).size} GL/IL cells do not correspond")
    il.foreach { case (k, v) => require(v.compare(gl(k)) == 0, s"Key refinement failed: cell $k IL=$v GL=${gl(k)}") }
  }

  private def readLines(f: File): Iterator[Vector[String]] = {
    val src = Source.fromFile(f, "UTF-8")
    src.getLines().drop(1).map(_.split(",", -1).toVector)
  }

  private def loadCar(path: File, vendors: Int): Vector[(String, Map[String, String])] = {
    val parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build().parse(new FileReader(path))
    try {
      val all = parser.asScala.toVector.filter(r => r.get("instTypeID") == "EXP" && CarColumns.forall(c => r.get(c).nonEmpty))
        .map(r => ("%010d".format(r.get("instID").toLong), CarColumns.map(c => c -> r.get(c)).toMap))
        .sortBy(_._1)
      require(all.size >= vendors, s"VendorMaster has only ${all.size} expense instruments with all CAR rounds populated")
      all.take(vendors)
    } finally parser.close()
  }

  private def sjeRow(ipid: String, line: Int, tx: String, agency: String, fund: String, obj: String, nominal: String,
      period: String, date: String, amount: BigDecimal, direction: String, event: String): String = {
    val a = Array.fill(39)("0")
    a(0) = ipid; a(1) = "C1"; a(3) = tx; a(4) = line.toString; a(5) = event; a(6) = "fixture"
    a(9) = "ACTUALS"; a(10) = "FIN"; a(11) = "BOOK"; a(12) = agency; a(13) = fund; a(14) = obj; a(16) = nominal
    a(18) = "USD"; a(19) = "TXN"; a(20) = "USD"; a(21) = "BASE"; a(22) = period
    a(23) = date; a(24) = date; a(25) = amount.toString; a(29) = "r"; a(30) = "rule-1"; a(31) = direction
    a.mkString(",")
  }

  private def timed[A](body: => A): (A, Double) = {
    val t0 = System.nanoTime(); val v = body; (v, (System.nanoTime() - t0) / 1e9)
  }

  private def sizeOf(f: File): Long = f.length()
  private def lineCount(f: File): Long = { val s = Source.fromFile(f, "UTF-8"); try s.getLines().size.toLong - 1L finally s.close() }

  def run(dir: File, cfg: Config = Config(), sortSpecPath: String = "../sort_specs/SortedJE.sortspec",
      carPath: String = "../../data/VendorMaster.csv"): Result = {
    require(dir.isDirectory)
    val car = loadCar(new File(carPath), cfg.vendors)
    val carByIpid = car.toMap
    val rnd = new java.util.Random(cfg.seed)

    // ── Synthetic balanced SJE pairs and the oracle's raw direct rows (agency, ipid, amount) ──
    val months = (7 to 12).toVector
    val rows = Vector.newBuilder[String]
    val directs = Vector.newBuilder[(String, String, BigDecimal)]
    (1 to cfg.pairs).foreach { i =>
      val ipid = car(rnd.nextInt(car.size))._1
      val agency = "A" + (1 + rnd.nextInt(8)); val fund = "F" + (1 + rnd.nextInt(6))
      val obj = (10 + rnd.nextInt(12)).toString + "0"; val nominal = "EXP" + (1 + rnd.nextInt(3))
      val m = months(rnd.nextInt(months.size)); val period = f"0014/$m%02d"; val date = f"2013-$m%02d-28"
      val cents = rnd.nextInt(2000000) - 500000
      val amount = BigDecimal(if (cents == 0) 1L else cents.toLong, 2)
      val event = if (rnd.nextBoolean()) "PAYMENT" else "ADJUST"
      rows += sjeRow(ipid, 1, s"t-$i", agency, fund, obj, nominal, period, date, amount, "D", event)
      rows += sjeRow(ipid, 2, s"t-$i", agency, "0000", "0000", "0000", period, date, -amount, "O", event)
      directs += ((agency, ipid, amount))
    }
    val sje = rows.result()
    val oracleRows = directs.result()
    def oracle(attrs: Vector[String], byAgency: Boolean): Answer =
      oracleRows.groupBy { case (agency, ipid, _) =>
        (if (byAgency) Vector(agency) else Vector.empty[String]) ++ attrs.map(carByIpid(ipid))
      }.map { case (k, v) => k -> v.map(_._3).sum }

    // ── One posting pass emits IL, GL and SUB ──
    val params = Map("ilLayout" -> "expanded", "periodGranularity" -> "monthly")
    val spec = SortEngine.loadSpec(sortSpecPath)
    val journal = new File(dir, "SortedJEFY14merged.csv")
    Files.write(journal.toPath, (SortEngine.sortChunk(sje, ExpandedInstrumentLedger.sortSpec(spec, params)).mkString("\n") + "\n")
      .getBytes(StandardCharsets.UTF_8))
    val glFile = new File(dir, "GL2014.csv"); val subFile = new File(dir, "SUB2014.csv"); val ldgr = new File(dir, "LDGR2014.csv")
    val gl = new GLPost.Accumulator(glFile)
    val sub = mutable.HashMap[(String, String, String), BigDecimal]()
    var opens = 0; var journals = 0L
    val observer = new post.Observer {
      override def opened(file: File): Unit = opens += 1
      override def journal(c: Array[String]): Unit = {
        gl.accept(c); journals += 1
        val k = (c(0), c(22), c(31)); sub(k) = sub.getOrElse(k, BigDecimal(0)) + BigDecimal(c(25))
      }
      override def balance(): Unit = ()
    }
    var tie = ""
    val (_, fusedSeconds) = timed {
      val out = new java.io.ByteArrayOutputStream
      Console.withOut(new java.io.PrintStream(out, true, "UTF-8"))(
        ExpandedInstrumentLedger.postFresh(Seq(journal), dir, dir, params, Some(observer)))
      tie = new String(out.toByteArray, StandardCharsets.UTF_8).linesIterator.find(_.startsWith("SJE_IL_TIE")).getOrElse("")
      gl.finish()
      val w = ReportingSupport.writer(dir, "SUB2014.csv", Seq("ipid", "period", "dir", "total_amount"))
      try sub.toSeq.sortBy(_._1.toString).foreach { case ((i, p, d), t) => ReportingSupport.row(w, i, p, d, t) } finally w.close()
    }
    require(tie.endsWith("status=PASS"), s"SJE-to-IL tie did not pass: $tie")
    require(opens == 1, s"Expected one journal open, saw $opens")
    require(gl.rows == journals && journals == sje.size, "Observer conservation failed")
    require(gl.net.signum == 0 && sub.values.sum.signum == 0, "GL or subledger does not balance")

    // ── Key refinement and direct-total controls ──
    val glCells = readLines(glFile).map(r => ((r.take(5), r(5)), BigDecimal(r(6)))).toMap
    val ilCells = mutable.HashMap[(Vector[String], String), BigDecimal]()
    readLines(ldgr).foreach { r =>
      val s = ExpandedInstrumentLedger.sides(r)
      val gk = Vector(r(7), r(11), r(8), r(9), r(17))   // agency, nominal, fund, object, period
      Seq("D" -> s.direct, "O" -> s.offset).filter(_._2.n > 0).foreach { case (d, side) =>
        ilCells((gk, d)) = ilCells.getOrElse((gk, d), BigDecimal(0)) + side.sum
      }
    }
    refinementCheck(ilCells.toMap, glCells)
    require(glCells.filter(_._1._2 == "D").values.sum.compare(oracleRows.map(_._3).sum) == 0, "GL direct total differs from oracle")

    // ── Build lines ──
    val out = Vector.newBuilder[Line]
    out += Line(0, "BUILD", "FUSED_ONE_READ", canAnswer = true, "BUILT", 1, journals, sizeOf(journal), Some(fusedSeconds))
    Seq("GL" -> glFile, "SUB" -> subFile, "IL" -> ldgr).foreach { case (arm, f) =>
      out += Line(0, "BUILD", arm, canAnswer = true, "BUILT", 0, lineCount(f), sizeOf(f), None)
    }

    // ── Rounds ──
    var cumulative = Vector.empty[String]
    Rounds.foreach { case (round, added) =>
      cumulative = cumulative ++ added
      val roundBytes = car.map(_._2).map(m => added.map(m).map(_.length + 1).sum).sum.toLong
      Seq(("Qa", false), ("Qb", true)).foreach { case (q, byAgency) =>
        val dims = (if (byAgency) Vector("agency") else Vector.empty[String]) ++ added
        val expected = oracle(added, byAgency)
        var needsRebuild = false
        Arms.foreach { case (arm, key) =>
          if (!canAnswer(key, dims)) {
            needsRebuild = true
            out += Line(round, q, arm, canAnswer = false, "CANNOT_ANSWER_KEY", 0, 0, 0, None)
          } else {
            val (answer, secs) = timed(arm match {
              case "IL" =>
                val g = mutable.HashMap[Vector[String], BigDecimal]()
                readLines(ldgr).foreach { r =>
                  val s = ExpandedInstrumentLedger.sides(r)
                  if (s.direct.n > 0) {
                    val k = (if (byAgency) Vector(r(7)) else Vector.empty[String]) ++ added.map(carByIpid(r(0)))
                    g(k) = g.getOrElse(k, BigDecimal(0)) + s.direct.sum
                  }
                }
                g.toMap
              case _ =>   // SUB: vendor-keyed, CAR join; only the attribute-only question reaches here
                val g = mutable.HashMap[Vector[String], BigDecimal]()
                readLines(subFile).filter(_(2) == "D").foreach { r =>
                  val k = added.map(carByIpid(r(0))); g(k) = g.getOrElse(k, BigDecimal(0)) + BigDecimal(r(3))
                }
                g.toMap
            })
            require(sameAnswer(answer, expected), s"$arm answer for round $round $q differs from the oracle")
            out += Line(round, q, arm, canAnswer = true, s"ANSWERED_MATCHES_ORACLE cells=${answer.size}", 0, 0L,
              if (arm == "IL") roundBytes else 0L, Some(secs))
          }
        }
        if (needsRebuild) {
          // Conventional remedy: rebuild from the SJEs with the CAR attributes embedded in the key (cumulative rounds).
          val (built, secs) = timed {
            val g = mutable.HashMap[Vector[String], BigDecimal]()
            val src = Source.fromFile(journal, "UTF-8")
            try src.getLines().foreach { l =>
              val c = l.split(",", -1)
              val k = Vector(c(12), c(16), c(13), c(14), c(22), c(31)) ++ cumulative.map(carByIpid(c(0)))
              g(k) = g.getOrElse(k, BigDecimal(0)) + BigDecimal(c(25))
            } finally src.close()
            g
          }
          // rows/bytes of the embedded-key balance store, written for size measurement
          val sizeFile = new File(dir, s"GLWIDE_round${round}_$q.csv")
          val w = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(sizeFile.toPath), StandardCharsets.UTF_8))
          try built.toSeq.sortBy(_._1.mkString(",")).foreach { case (k, v) => w.write((k :+ v.toString).mkString(",")); w.newLine() } finally w.close()
          val rebuilt: Answer = built.filter(_._1(5) == "D").groupBy { case (k, _) =>
            (if (byAgency) Vector(k(0)) else Vector.empty[String]) ++ added.map(a => k(6 + cumulative.indexOf(a)))
          }.map { case (k, v) => k -> v.values.sum }
          require(sameAnswer(rebuilt, expected), s"Wide-key rebuild for round $round $q differs from the oracle")
          out += Line(round, q, "GL_EMBEDDED_KEY_REBUILD", canAnswer = true, "REBUILT_MATCHES_ORACLE", 1,
            built.size.toLong, sizeFile.length(), Some(secs))
        }
      }
    }
    val result = Result(out.result(), opens, journals, tie)
    val rw = ReportingSupport.writer(dir, "pivot_report.csv",
      Seq("round", "question", "arm", "can_answer", "verdict", "sje_reads_added", "rows", "bytes", "seconds"))
    try result.lines.foreach(l => ReportingSupport.row(rw, l.round, l.question, l.arm, l.canAnswer, l.verdict,
      l.sjeReadsAdded, l.rows, l.bytes, l.seconds.fold("")(s => f"$s%.4f"))) finally rw.close()
    result
  }

  /** args: outputDir [vendors] [pairs] [seed]. */
  def main(args: Array[String]): Unit = {
    require(args.nonEmpty, "usage: PivotTheoremFixture outputDir [vendors] [pairs] [seed]")
    val d = Config()
    val cfg = Config(args.lift(1).fold(d.vendors)(_.toInt), args.lift(2).fold(d.pairs)(_.toInt), args.lift(3).fold(d.seed)(_.toLong))
    val dir = new File(args(0)); dir.mkdirs()
    val r = run(dir, cfg)
    println(r.tie)
    r.lines.foreach(println)
  }
}
