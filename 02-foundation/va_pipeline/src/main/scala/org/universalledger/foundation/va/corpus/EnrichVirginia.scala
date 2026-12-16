package org.universalledger.foundation.va.corpus

import java.io._
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import org.apache.commons.csv.{CSVFormat, CSVParser}
import scala.collection.JavaConverters._
import scala.collection.mutable

/**
 * EnrichVirginia, generation half (work item D, docs/UNATTENDED_RUN_STAGE_CONTRACT_20261215.md section 8).
 *
 * Reads one original APA expenditure or revenue file once, in order. Rows with a real party are copied byte for byte.
 * Rows with no real party (payroll batches; the high-signal tax and deed revenue sources) are replaced in place by
 * generated rows. Only the AMOUNT field changes; the parts sum to the original amount exactly. Each replaced row is
 * recorded in an audit file with its full original text. A parallel `.ids` file has one line per data line: `-` for an
 * original row or the generated party id. Files are read and written as ISO-8859-1 so that unchanged bytes are preserved.
 *
 * Every parameter of rule v1 is INVENTED, not fitted to Virginia (see Params). Mode 1 (generator) content.
 */
object EnrichVirginia {
  val RuleVersion = "enrich-virginia-v1"
  val Latin1 = StandardCharsets.ISO_8859_1
  val Original = "-"

  /** All defaults are invented parameters, recorded as such in the receipt. */
  final case class Params(seed: String, payrollBand: BigDecimal = BigDecimal(5000), revenueBand: BigDecimal = BigDecimal(2000),
                          maxSplit: Int = 200, payrollPool: Int = 400, revenuePool: Int = 2000,
                          firstYear: Int = 2003, spanYears: Int = 14) {
    require(seed.nonEmpty && maxSplit >= 1 && payrollPool >= 1 && revenuePool >= 1 && spanYears >= 1)
    require(payrollBand > 0 && revenueBand > 0)
    def asRows: Seq[(String, String)] = Seq("seed" -> seed, "payrollBand" -> payrollBand.toString,
      "revenueBand" -> revenueBand.toString, "maxSplit" -> maxSplit.toString, "payrollPool" -> payrollPool.toString,
      "revenuePool" -> revenuePool.toString, "firstYear" -> firstYear.toString, "spanYears" -> spanYears.toString)
  }

  final case class FileResult(relName: String, dataLines: Long, replaced: Long, kept: Long, written: Long,
                              originalSha: String, enrichedSha: String, keptSha: String,
                              originalBytes: Long, enrichedBytes: Long, originalTotal: BigDecimal)

  // ── helpers shared with the verifier ─────────────────────────────────────────

  def hex(bytes: Array[Byte]): String = bytes.map(b => f"${b & 0xff}%02x").mkString
  def sha256(): MessageDigest = MessageDigest.getInstance("SHA-256")
  def update(md: MessageDigest, s: String): Unit = md.update(s.getBytes(Latin1))
  def shaOf(s: String): String = hex(sha256().digest(s.getBytes(Latin1)))
  def quote(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

  /** Same line splitting as java.io.BufferedReader.readLine (the engine's getLines), but it keeps the terminator. */
  final class LineReader(in: InputStream) extends AutoCloseable {
    private val r = new BufferedReader(new InputStreamReader(in, Latin1), 1 << 16)
    def next(): (String, String) = {
      var c = r.read()
      if (c < 0) return null
      val sb = new java.lang.StringBuilder
      while (c >= 0 && c != '\n' && c != '\r') { sb.append(c.toChar); c = r.read() }
      val eol =
        if (c < 0) ""
        else if (c == '\n') "\n"
        else { r.mark(1); val d = r.read(); if (d == '\n') "\r\n" else { if (d >= 0) r.reset(); "\r" } }
      (sb.toString, eol)
    }
    override def close(): Unit = r.close()
  }

  /** One CSV record as the engine reads it (RFC 4180, trimmed). None for a blank or malformed line. */
  def parse(line: String): Option[Array[String]] =
    if (line.trim.isEmpty) None
    else try {
      val parser = CSVParser.parse(line.stripPrefix("\uFEFF"), CSVFormat.RFC4180)
      try {
        val records = parser.getRecords.asScala
        if (records.size == 1) Some(records.head.iterator().asScala.map(_.trim).toArray) else None
      } finally parser.close()
    } catch { case scala.util.control.NonFatal(_) => None }

  def amountOf(cols: Array[String]): Option[BigDecimal] =
    if (cols.length < 2) None else try Some(BigDecimal(cols(1).replace(",", ""))) catch { case _: NumberFormatException => None }

  /** The replacement class for a row with no real party, or None when the row keeps its original party. */
  def classify(cols: Array[String], revenue: Boolean): Option[String] =
    if (revenue) { if (cols.length == 7) SyntheticRevenuePrep.remitterClass(cols(5)) else None }
    else if (cols.length == 9 && SyntheticPayrollPrep.isPayrollRow(cols(6))) Some("payroll") else None

  def groupKey(cols: Array[String], revenue: Boolean): String =
    Seq(cols(0), cols(2), if (revenue) cols(5) else cols(4), cols.last).mkString("\u001f")

  /** Replace only the second field (AMOUNT) of a raw line. Returns the line unchanged in every other byte. */
  def replaceAmount(line: String, amount: String): String = {
    var inQuote = false; var first = -1; var second = -1; var i = 0
    while (i < line.length && second < 0) {
      val ch = line.charAt(i)
      if (ch == '"') inQuote = !inQuote
      else if (ch == ',' && !inQuote) { if (first < 0) first = i else second = i }
      i += 1
    }
    require(first >= 0 && second > first, s"Cannot locate the AMOUNT field: $line")
    val old = line.substring(first + 1, second)
    line.substring(0, first + 1) + (if (old.startsWith("\"")) "\"" + amount + "\"" else amount) + line.substring(second)
  }

  /** Parts sum to `total` exactly: equal cents rounded toward zero, the last part takes the remainder. */
  def splitAmounts(total: BigDecimal, n: Int): Vector[BigDecimal] = {
    require(n >= 1)
    val base = (total / BigDecimal(n)).setScale(2, BigDecimal.RoundingMode.DOWN)
    Vector.fill(n - 1)(base) :+ (total - base * BigDecimal(n - 1))
  }

  def partCount(total: BigDecimal, kind: String, p: Params): Int = {
    val band = if (kind == "payroll") p.payrollBand else p.revenueBand
    if (total == 0) 1 else math.max(1, math.min(p.maxSplit, (total.abs / band).setScale(0, BigDecimal.RoundingMode.CEILING).toInt))
  }

  private def hashInt(s: String): Int = (BigInt(1, sha256().digest(s.getBytes(Latin1)).take(8)) % BigInt(1 << 30)).toInt

  /** Stable party id from a pool keyed by (namespace, agency, class); slots enter and leave by fiscal year. */
  def partyId(p: Params, kind: String, agency: String, auditKey: String, part: Int, fiscalYear: Int): String = {
    val namespace = if (kind == "payroll") "enrich-payroll" else "enrich-taxpayer"
    val pool = if (kind == "payroll") p.payrollPool else p.revenuePool
    val start = hashInt(s"${p.seed}|$auditKey|$part") % pool
    def active(slot: Int): Boolean = {
      val h = hashInt(s"${p.seed}|window|$namespace|$agency|$kind|$slot")
      val entry = p.firstYear + h % p.spanYears
      val length = 2 + (h / p.spanYears) % 10
      fiscalYear >= entry && fiscalYear < entry + length
    }
    val slot = Iterator.range(0, pool).map(k => (start + k) % pool).find(active).getOrElse(start)
    StablePartyIdentity.opaque(namespace, s"$agency|$kind|$slot")
  }

  def eolName(eol: String): String = eol match { case "\n" => "LF"; case "\r\n" => "CRLF"; case "\r" => "CR"; case _ => "NONE" }
  def eolValue(name: String): String = name match { case "LF" => "\n"; case "CRLF" => "\r\n"; case "CR" => "\r"; case _ => "" }

  val AuditHeader = Vector("audit_key", "source_file", "source_ordinal", "original_sha256", "original_row", "eol",
    "original_amount", "agency", "group", "date", "rule", "seed", "part_count", "first_output_ordinal",
    "part_amounts", "party_ids")

  /** Enrich one file. `out`, `audit`, `ids` and `totals` must not exist. Returns counts and hashes for the receipt. */
  def enrichFile(in: File, out: File, audit: File, ids: File, totals: File, relName: String, revenue: Boolean,
                 fiscalYear: Int, p: Params): FileResult = {
    Seq(out, audit, ids, totals).foreach { f => require(!f.exists(), s"Output exists: $f"); f.getParentFile.mkdirs() }
    val reader = new LineReader(new FileInputStream(in))
    val w = new BufferedOutputStream(new FileOutputStream(out), 1 << 16)
    val idsW = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(ids), Latin1), 1 << 16)
    val auditW = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(audit), Latin1), 1 << 16)
    val orig = sha256(); val enriched = sha256(); val keptMd = sha256()
    val origTotals = mutable.TreeMap.empty[String, (Long, BigDecimal)]
    var ordinal = 0L; var outOrdinal = 0L; var replaced = 0L; var kept = 0L
    var originalBytes = 0L; var enrichedBytes = 0L; var originalTotal = BigDecimal(0)
    def emit(text: String, eol: String, generated: Boolean): Unit = {
      val s = text + eol
      w.write(s.getBytes(Latin1)); update(enriched, s); enrichedBytes += s.length
      if (!generated) update(keptMd, s)
    }
    try {
      auditW.write(AuditHeader.map(quote).mkString(",") + "\n")
      val header = reader.next()
      if (header != null) {
        update(orig, header._1 + header._2); originalBytes += header._1.length + header._2.length
        emit(header._1, header._2, generated = false)
        var line = reader.next()
        while (line != null) {
          val (text, eol) = line
          ordinal += 1; originalBytes += text.length + eol.length
          update(orig, text + eol)
          val cols = parse(text)
          val amount = cols.flatMap(amountOf)
          for (c <- cols; a <- amount) {
            val key = groupKey(c, revenue); val (n0, s0) = origTotals.getOrElse(key, (0L, BigDecimal(0)))
            origTotals(key) = (n0 + 1, s0 + a); originalTotal += a
          }
          val kind = for (c <- cols; _ <- amount; k <- classify(c, revenue)) yield k
          kind match {
            case None =>
              emit(text, eol, generated = false); idsW.write(Original + "\n"); outOrdinal += 1; kept += 1
            case Some(k) =>
              val c = cols.get; val total = amount.get
              val auditKey = s"$relName#$ordinal"
              val n = partCount(total, k, p)
              val parts = splitAmounts(total, n)
              val partyIds = Vector.tabulate(n)(i => partyId(p, k, c(0), auditKey, i, fiscalYear))
              val firstOutput = outOrdinal + 1
              parts.indices.foreach { i =>
                val last = i == n - 1
                emit(replaceAmount(text, parts(i).bigDecimal.toPlainString), if (last) eol else if (eol.isEmpty) "\n" else eol, generated = true)
                idsW.write(partyIds(i) + "\n"); outOrdinal += 1
              }
              auditW.write(Seq(auditKey, relName, ordinal.toString, shaOf(text + eol), text, eolName(eol), total.bigDecimal.toPlainString,
                c(0), if (revenue) c(5) else c(4), c.last, RuleVersion, p.seed, n.toString, firstOutput.toString,
                parts.map(_.bigDecimal.toPlainString).mkString(";"), partyIds.mkString(";")).map(quote).mkString(",") + "\n")
              replaced += 1
          }
          line = reader.next()
        }
      }
    } finally { reader.close(); w.close(); idsW.close(); auditW.close() }
    val totalsW = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(totals), Latin1))
    try {
      totalsW.write("group_key,rows,sum\n")
      origTotals.foreach { case (k, (n, s)) => totalsW.write(Seq(k, n.toString, s.bigDecimal.toPlainString).map(quote).mkString(",") + "\n") }
    } finally totalsW.close()
    FileResult(relName, ordinal, replaced, kept, outOrdinal, hex(orig.digest()), hex(enriched.digest()), hex(keptMd.digest()),
      originalBytes, enrichedBytes, originalTotal)
  }
}
