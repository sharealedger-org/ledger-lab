package org.universalledger.foundation.va.corpus

import java.io._
import java.nio.file.Files
import org.universalledger.foundation.va.ledger.LedgerApp
import scala.collection.mutable

/**
 * EnrichVirginia, driver and verifier (work item D, stage contract section 8).
 *
 * generate: for one fiscal year, enrich every expenditure and revenue file under `--source` into `--out`.
 * verify:   re-read the enriched and audit files of that year and apply the three controls.
 * Both are one JVM per fiscal year (parallel across years under the shared admission budget).
 * Controls run in Scala; a failure writes no ENRICH_VERIFIED and exits non-zero.
 */
object EnrichVirginiaRun {
  import EnrichVirginia._

  private def fileKinds(source: File, year: Int): Seq[(File, String, Boolean)] = {
    val dirs = Option(source.listFiles()).getOrElse(Array.empty[File]).filter(_.isDirectory)
      .filter { d => val n = d.getName.toLowerCase; n.contains(year.toString) && (n.contains("expenditure") || n.contains("revenue")) }
      .sortBy(_.getName)
    dirs.toSeq.flatMap { d =>
      val revenue = d.getName.toLowerCase.contains("revenue")
      Option(d.listFiles()).getOrElse(Array.empty[File]).filter(f => f.isFile && f.getName.toLowerCase.endsWith(".csv"))
        .sortBy(_.getName).map(f => (f, d.getName + "/" + f.getName, revenue))
    }
  }

  private def csvRow(fields: Seq[String]): String = fields.map(quote).mkString(",") + "\n"

  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val mode = params.getOrElse("mode", "")
    val year = params.getOrElse("year", "").toInt
    require(year >= 2000 && year <= 2100, "--year must be four digits")
    val out = new File(params("out"))
    val p = Params(params.getOrElse("seed", "enrich-virginia-v1"))
    mode match {
      case "generate" => generate(new File(params("source")), out, year, p)
      case "verify" => if (!verify(out, year, p)) sys.exit(1)
      case other => throw new IllegalArgumentException(s"--mode must be generate or verify, not '$other'")
    }
  }

  /** Writes under out/ for one year. Everything is renamed into place only after the receipt is complete. */
  def generate(source: File, out: File, year: Int, p: Params): Seq[FileResult] = {
    val done = new File(out, s"ENRICH_GENERATED_$year")
    require(!done.exists(), s"Year already generated: $done")
    val files = fileKinds(source, year)
    require(files.nonEmpty, s"No expenditure or revenue files for $year under $source")
    val results = files.map { case (in, rel, revenue) =>
      val name = rel
      enrichFile(in, new File(out, "VARawFiles/" + rel), new File(out, "audit/" + rel + ".audit.csv"),
        new File(out, "party_inputs/VARawFiles/" + rel + ".ids"), new File(out, "totals/" + rel + ".totals.csv"),
        name, revenue, year, p)
    }
    val receipt = new File(out, s"enrich_receipt_$year.csv")
    val w = new BufferedWriter(new FileWriter(receipt))
    try {
      w.write(csvRow(Seq("kind", "name", "value", "provenance")))
      w.write(csvRow(Seq("rule", "version", RuleVersion, "declared")))
      p.asRows.foreach { case (k, v) => w.write(csvRow(Seq("parameter", k, v, "invented"))) }
      results.foreach { r =>
        Seq("data_lines" -> r.dataLines, "replaced" -> r.replaced, "kept" -> r.kept, "written" -> r.written,
          "original_bytes" -> r.originalBytes, "enriched_bytes" -> r.enrichedBytes).foreach { case (k, v) =>
          w.write(csvRow(Seq("file", r.relName + "|" + k, v.toString, "observed"))) }
        Seq("original_sha256" -> r.originalSha, "enriched_sha256" -> r.enrichedSha, "kept_rows_sha256" -> r.keptSha,
          "original_total" -> r.originalTotal.bigDecimal.toPlainString).foreach { case (k, v) =>
          w.write(csvRow(Seq("file", r.relName + "|" + k, v, "observed"))) }
      }
      w.write(csvRow(Seq("year", year.toString + "|replaced_rows", results.map(_.replaced).sum.toString, "observed")))
      w.write(csvRow(Seq("year", year.toString + "|kept_rows", results.map(_.kept).sum.toString, "observed")))
    } finally w.close()
    Files.write(done.toPath, s"files=${results.size} replaced=${results.map(_.replaced).sum}\n".getBytes("UTF-8"))
    println(s"RESULT enrich_generate year=$year files=${results.size} replaced=${results.map(_.replaced).sum} kept=${results.map(_.kept).sum}")
    results
  }

  private def receiptMap(receipt: File): Map[(String, String), String] = {
    val src = scala.io.Source.fromFile(receipt, "UTF-8")
    try src.getLines().drop(1).flatMap { l => parse(l).filter(_.length == 4).map(c => (c(0), c(1)) -> c(2)) }.toMap
    finally src.close()
  }

  /** Returns true when every control passes. Writes enrich_controls_<year>.csv and ENRICH_VERIFIED_<year> on success. */
  def verify(out: File, year: Int, p: Params): Boolean = {
    val receipt = receiptMap(new File(out, s"enrich_receipt_$year.csv"))
    val names = receipt.keys.collect { case ("file", n) if n.endsWith("|original_sha256") => n.stripSuffix("|original_sha256") }.toVector.sorted
    val results = mutable.ArrayBuffer.empty[(String, String, Boolean, String)]
    def record(control: String, file: String, ok: Boolean, detail: String): Unit = results += ((control, file, ok, detail))
    names.foreach { rel =>
      val enriched = new File(out, "VARawFiles/" + rel); val audit = new File(out, "audit/" + rel + ".audit.csv")
      val ids = new File(out, "party_inputs/VARawFiles/" + rel + ".ids"); val totals = new File(out, "totals/" + rel + ".totals.csv")
      val revenue = rel.toLowerCase.contains("revenue")
      def rv(k: String) = receipt.getOrElse(("file", rel + "|" + k), "")
      // Read the audit file into memory by first output ordinal: it holds only the replaced originals.
      val auditRows = {
        val src = scala.io.Source.fromFile(audit, "ISO-8859-1")
        try src.getLines().drop(1).toVector.map(l => parse(l).getOrElse(Array.empty[String])) finally src.close()
      }
      val byFirst = auditRows.map(r => r(13).toLong -> r).toMap
      val sumOk = mutable.ArrayBuffer.empty[String]; val keptMd = sha256(); val ids2 = new BufferedReader(new FileReader(ids))
      val enrichedTotals = mutable.TreeMap.empty[String, (Long, BigDecimal)]
      val reader = new LineReader(new FileInputStream(enriched))
      var header = true; var ordinal = 0L; var generatedOk = true; var idsOk = true; var auditMismatch = 0
      var pendingAudit: Array[String] = null; var pendingSum = BigDecimal(0); var pendingParts = 0
      def closeGroup(): Unit = if (pendingAudit != null) {
        if (pendingSum != BigDecimal(pendingAudit(6)) || pendingParts != pendingAudit(12).toInt) {
          auditMismatch += 1; if (sumOk.size < 5) sumOk += s"${pendingAudit(0)}: parts=$pendingParts sum=$pendingSum original=${pendingAudit(6)}"
        }
        pendingAudit = null
      }
      var line = reader.next()
      while (line != null) {
        val (text, eol) = line
        if (header) { update(keptMd, text + eol); header = false }
        else {
          ordinal += 1
          val id = ids2.readLine()
          if (id == null) idsOk = false
          else if (id == Original) {
            closeGroup(); update(keptMd, text + eol)
          } else {
            val auditRow = byFirst.get(ordinal)
            if (auditRow.isDefined) { closeGroup(); pendingAudit = auditRow.get; pendingSum = BigDecimal(0); pendingParts = 0 }
            if (pendingAudit == null) generatedOk = false
            else {
              pendingParts += 1
              parse(text).flatMap(amountOf).foreach(a => pendingSum += a)
              if (!pendingAudit(15).split(";", -1).contains(id)) idsOk = false
            }
          }
          if (id != null) parse(text).foreach { c => amountOf(c).foreach { a =>
            val key = groupKey(c, revenue); val (n0, s0) = enrichedTotals.getOrElse(key, (0L, BigDecimal(0)))
            enrichedTotals(key) = (n0 + (if (id == Original) 1 else 0), s0 + a) } }
        }
        line = reader.next()
      }
      closeGroup(); reader.close()
      val extraIds = ids2.readLine() != null; ids2.close()
      // Control 1: parts sum to originals, and the totals by group equal the originals' totals.
      val origTotals = {
        val src = scala.io.Source.fromFile(totals, "ISO-8859-1")
        try src.getLines().drop(1).flatMap(l => parse(l).filter(_.length == 3).map(c => c(0) -> BigDecimal(c(2)))).toMap finally src.close()
      }
      val badGroups = (origTotals.keySet ++ enrichedTotals.keySet).filter { k =>
        (origTotals.getOrElse(k, BigDecimal(0)) - enrichedTotals.get(k).map(_._2).getOrElse(BigDecimal(0))).abs > BigDecimal("0.00") }
      record("1_sum_parts", rel, auditMismatch == 0 && generatedOk, if (auditMismatch == 0 && generatedOk) s"${auditRows.size} audit rows" else
        s"$auditMismatch audit rows differ (generatedWithoutAudit=${!generatedOk}); ${sumOk.mkString(" | ")}")
      record("1_sum_groups", rel, badGroups.isEmpty, if (badGroups.isEmpty) s"${origTotals.size} groups tie" else s"${badGroups.size} groups differ, e.g. ${badGroups.take(3).mkString(" | ")}")
      // Control 2: the reproduction hash equals the original file's recorded hash.
      val reproHex = reconstruct(enriched, audit, ids, rel)
      record("2_reproduction", rel, reproHex == rv("original_sha256"), s"rebuilt=${reproHex.take(12)} recorded=${rv("original_sha256").take(12)}")
      // Control 3: filtering generated rows leaves exactly the kept rows.
      val keptHex = hex(keptMd.digest())   // digest() resets the MessageDigest: read it once
      record("3_added_rows_only", rel, idsOk && !extraIds && keptHex == rv("kept_rows_sha256"),
        s"kept sha ${keptHex.take(12)} recorded ${rv("kept_rows_sha256").take(12)} idsOk=$idsOk extraIds=$extraIds")
    }
    val ok = results.forall(_._3)
    val w = new BufferedWriter(new FileWriter(new File(out, s"enrich_controls_$year.csv")))
    try { w.write(csvRow(Seq("control", "file", "result", "detail"))); results.foreach(r => w.write(csvRow(Seq(r._1, r._2, if (r._3) "PASS" else "FAIL", r._4)))) } finally w.close()
    if (ok) Files.write(new File(out, s"ENRICH_VERIFIED_$year").toPath, s"files=${names.size}\n".getBytes("UTF-8"))
    println(s"RESULT enrich_verify year=$year files=${names.size} ok=$ok failures=${results.count(!_._3)}")
    ok
  }

  /** Rebuild the original file bytes from the enriched file and its audit rows, and return its SHA-256. */
  def reconstruct(enriched: File, audit: File, ids: File, rel: String): String = {
    val src = scala.io.Source.fromFile(audit, "ISO-8859-1")
    val byFirst = try src.getLines().drop(1).toVector.flatMap(l => parse(l)).map(r => r(13).toLong -> r).toMap finally src.close()
    val md = sha256(); val reader = new LineReader(new FileInputStream(enriched)); val ids2 = new BufferedReader(new FileReader(ids))
    var ordinal = 0L; var header = true
    try {
      var line = reader.next()
      while (line != null) {
        if (header) { update(md, line._1 + line._2); header = false }
        else {
          ordinal += 1
          val id = ids2.readLine()
          if (id == Original) update(md, line._1 + line._2)
          else byFirst.get(ordinal).foreach(r => update(md, r(4) + eolValue(r(5))))
        }
        line = reader.next()
      }
    } finally { reader.close(); ids2.close() }
    hex(md.digest())
  }
}
