package org.universalledger.foundation.va.ledger

import java.io._
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.{DigestInputStream, MessageDigest}
import java.time.LocalDate
import java.util.Base64
import org.apache.commons.csv.{CSVFormat, CSVParser}
import scala.collection.JavaConverters._
import scala.collection.mutable

/** Reporting adapters only; no accounting or source transformation. */
object ReportingSupport {
  val ledgerHeader: Vector[String] = Vector("IPID", "ContractID", "CommitmentID", "LdgrlID",
    "SourceSystemID", "LedgerID", "JrnlType", "BookCodeID", "LegalEntityID", "CenterID",
    "ProjectID", "ProductID", "NominalAccountID", "AltAccountID", "CurrencyCodeSourceID",
    "CurrencyTypeCodeSourceID", "CurrencyCodeTargetID", "CurrencyTypeCodeTargetID", "LedgerPeriod",
    "TransAmount", "UnitOfMeasure", "StatisticAmount", "DirVsOffsetFlg", "ReconcileFlg", "AdjustFlg",
    "ExtensionIDAuditTrail", "ExtensionIDSource", "ExtensionIDClass", "ExtensionIDDates", "ExtensionIDCustom").map("ldgr" + _)
  val dimensionNames: Vector[String] = Vector("ledger", "journal_type", "book", "agency", "fund",
    "project", "product", "account", "alt_account", "source_currency", "source_currency_type",
    "target_currency", "target_currency_type", "period")
  def csv(values: Seq[Any]): String = values.map { v =>
    val s = v.toString
    if (s.exists(c => c == ',' || c == '"' || c == '\n' || c == '\r')) "\"" + s.replace("\"", "\"\"") + "\"" else s
  }.mkString(",")
  def writer(dir: File, name: String, header: Seq[String]): PrintWriter = {
    val compressed=new File(dir,"COMPRESSED_WORKER_VIEWS").isFile && Set("movement_history.csv","balance_history.csv","reconciliation.csv","relationships.csv","vendor_temporal_cuts.csv","vendor_attribute_totals.csv")(name)
    val p = if(compressed)new PrintWriter(new OutputStreamWriter(new java.util.zip.GZIPOutputStream(new FileOutputStream(new File(dir,name+".gz")),65536){this.`def`.setLevel(1)},StandardCharsets.UTF_8)) else new PrintWriter(new File(dir, name), "UTF-8")
    p.println(csv(header)); p
  }
  def row(p: PrintWriter, values: Any*): Unit = p.println(csv(values))
  def key(values: Seq[String]): String = values.map(v => Base64.getUrlEncoder.withoutPadding.encodeToString(v.getBytes(StandardCharsets.UTF_8))).mkString(".")
  def unkey(s: String): Vector[String] = s.split("\\.", -1).toVector.map(v => new String(Base64.getUrlDecoder.decode(v), StandardCharsets.UTF_8))
  private val fiscalPeriodPattern = java.util.regex.Pattern.compile("[0-9]{4}(/[0-9]{2})?")
  def fiscalYear(s: String): Int = {
    require(fiscalPeriodPattern.matcher(s).matches(), s"Invalid fiscal period: $s")
    val p = s.split("/"); val y = p(0).toInt
    if (p.length == 2) require(p(1).toInt >= 1 && p(1).toInt <= 12, s"Invalid month: $s")
    if (p(0).startsWith("00")) 2000 + y else y + (if (p.length == 2 && p(1).toInt >= 7) 1 else 0)
  }
  def date(s: String): LocalDate = LocalDate.parse(s.replace('/', '-'))
  def attributed(v: String): Boolean = v.nonEmpty && !v.forall(_ == '0') && v != "999999999999" && !v.startsWith("UNMATCHED_")

  def reportingKey(r: Vector[String], kind: String): String = {
    val fields = Vector(r(0)) ++ (if(kind == "movement") r.slice(9,23) else r.slice(5,19))
    require(fields.size == 15 && fields.forall(!_.contains('\u0000')), "Invalid reporting sort key")
    fields.mkString("\u0000") + "\u0000"
  }
  class Input(val file: File, val kind: String, headerRequired: Boolean,
      literalCanonical: Boolean = false, maxRecordBytes: Int = 0) extends AutoCloseable {
    protected def newDigest(): MessageDigest = MessageDigest.getInstance("SHA-256")
    val sha = newDigest()
    private val raw = new BufferedInputStream(new FileInputStream(file),1048576)
    private val decoded = if(file.getName.endsWith(".gz"))new java.util.zip.GZIPInputStream(raw,65536)else raw
    private val stream = new DigestInputStream(if(maxRecordBytes>0) ReportingRecordBytes.bounded(decoded,maxRecordBytes,file) else decoded, sha)
    private val literalReader = if(literalCanonical) new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8),1048576) else null
    private val parser = if(literalCanonical) null else new CSVParser(new InputStreamReader(stream, StandardCharsets.UTF_8), CSVFormat.DEFAULT)
    private val records = if(parser == null) null else parser.iterator()
    private def readLiteral(): Option[Vector[String]] = {
      var line=literalReader.readLine()
      while(line != null && line.isEmpty) line=literalReader.readLine()
      if(line == null) None else { require(maxRecordBytes>0 || line.length <= 1048576,"Canonical record allowance exceeded"); Some(line.split(",",-1).toVector) }
    }
    val header: Vector[String] = if (headerRequired) {
      val first = if(literalCanonical) readLiteral() else if(records.hasNext) Some(records.next().iterator().asScala.toVector) else None
      if(first.isEmpty) { stream.close(); throw new IllegalArgumentException(s"Empty header file: $file") }
      first.get.reverse.dropWhile(_.isEmpty).reverse.map(_.stripPrefix("\uFEFF"))
    } else Vector.empty
    var count = 0L
    def ordinal: Long = count
    def sourcePath: String = file.getPath
    def manifestBytes: Long = file.length()
    var previous = ""
    var previousReportingKey = ""
    def next(): Option[Vector[String]] = {
      val result=if(literalCanonical) readLiteral() else if(records.hasNext) Some(records.next().iterator().asScala.toVector) else None
      if(result.nonEmpty) count += 1
      result
    }
    def checkVendor(v: String): Unit = {
      require(v >= previous, s"Unsorted vendor stream $file record $count: $v follows $previous")
      previous = v
    }
    def hash: String = sha.digest().map(b => f"${b & 255}%02x").mkString
    def close(): Unit = if(literalReader != null) literalReader.close() else parser.close()
  }

  final class OrderedInput(file: File, kind: String, index: File, maxBlocks: Int, maxRecordBytes: Int)
      extends Input(file, kind, kind != "movement") {
    private val ordered = try new ReportingOrder(file, kind, header, index, maxBlocks, maxRecordBytes)
      catch { case scala.util.control.NonFatal(e) => super.close(); throw e }
    val indexedBlocks: Int = ordered.indexedBlocks
    override def ordinal: Long = ordered.ordinal
    override def next(): Option[Vector[String]] = {
      val r = ordered.next(); if (r.nonEmpty) count += 1; r
    }
    override def hash: String = ordered.hash
    override def close(): Unit = { ordered.close(); super.close() }
  }

  case class Sum(var amount: BigDecimal = 0, var rows: Long = 0, var contributors: Long = 0) {
    def add(a: BigDecimal, n: Long, c: Long): Unit = { amount += a; rows += n; contributors += c }
  }
  /** GERS-003 prototype: bounded key buffer, one append-only partial file, then a separate reducer JVM.
    * LRU eviction: on a new-key capacity hit, evict only the least-recently-used entry. Hot keys
    * (frequently updated across many vendors) stay resident; cold keys leave immediately. Every
    * evicted row, and the resident remainder at flush(), is APPENDED to one open file
    * (`spill_all.csv`). Extract does no sorting and creates no per-key files; the reducer sorts
    * the file. `chunks` is the number of spill files (0 or 1); EXTRACT_COMPLETE records it. */
  final class Spills(dir: File, capacity: Int) {
    require(capacity > 0)
    // accessOrder=true: get/put moves the entry to the most-recently-used position.
    private val lru = new java.util.LinkedHashMap[String, Sum](capacity + 1, 0.75f, true)
    val buffer: java.util.LinkedHashMap[String, Sum] = lru   // kept for test visibility
    var chunks = 0; var peak = 0; var partials = 0L; var bytes = 0L
    private val file = new File(dir, "spill_all.csv")
    private var out: PrintWriter = null
    private def append(k: String, v: Sum): Unit = {
      if (out == null) { out = new PrintWriter(new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8), 1 << 20)); chunks = 1 }
      out.println(s"$k,${v.amount},${v.rows},${v.contributors}"); partials += 1
    }
    private def evictOne(): Unit = {
      val eldest = lru.entrySet().iterator().next()
      append(eldest.getKey, eldest.getValue); lru.remove(eldest.getKey)
    }
    def add(k: String, a: BigDecimal, n: Long, c: Long): Unit = {
      if (!lru.containsKey(k) && lru.size() >= capacity) evictOne()
      val s = lru.get(k); if (s != null) s.add(a, n, c) else { val s2 = Sum(); s2.add(a, n, c); lru.put(k, s2) }
      peak = peak.max(lru.size())
    }
    def flush(): Unit = {
      import scala.collection.JavaConverters._
      lru.entrySet().iterator().asScala.foreach(e => append(e.getKey, e.getValue)); lru.clear()
      if (out != null) {
        out.flush(); val error = out.checkError(); out.close(); out = null
        require(!error, s"Spill write failed: $file"); bytes = file.length()
      }
    }
  }
}


/** Global cross-vendor reduction (GERS-003 reducer exit). The extract appended every partial row to
  * ONE file, `spill_all.csv`, unsorted. This process sorts that file with the SortEngine contract
  * (bounded chunks -> sorted temp runs in `reduce_work`, then one k-way merge) and streams the
  * sorted rows straight into the combiner, which sums equal keys and writes cross_vendor_totals.csv.
  * No merged file is materialized or reread. Memory is bounded by `reduceChunkRows` (default 200000
  * rows) plus one row per run; the run count is rows / reduceChunkRows and all runs are merged at
  * once, so there is a single merge pass. `spillPath` reads spill_all.csv from another directory. */
object ReportingReduce {
  import ReportingSupport._
  def apply(params: Map[String, String]): Unit = {
    val started = System.nanoTime()
    val dir = new File(params("outPath"))
    require(new File(dir, "EXTRACT_COMPLETE").isFile, "Extraction did not complete/reconcile")
    require(!new File(dir, "REPORT_COMPLETE").exists(), "Report already reduced")
    val chunkRows = params.getOrElse("reduceChunkRows", "200000").toInt
    require(chunkRows >= 1)
    val spillDir = new File(params.getOrElse("spillPath", dir.getPath))
    val files = new String(Files.readAllBytes(new File(dir, "EXTRACT_COMPLETE").toPath), StandardCharsets.UTF_8).trim.toInt
    require(files == 0 || files == 1, s"EXTRACT_COMPLETE must record 0 or 1 spill file, found $files")
    val spill = new File(spillDir, "spill_all.csv")
    require(files == 0 || spill.isFile, s"Missing spill file $spill")
    val work = new File(dir, "reduce_work")
    if (work.isDirectory) work.listFiles().foreach(f => require(f.delete(), s"Cannot clear stale $f"))
    require(work.isDirectory || work.mkdirs(), s"Cannot create $work")
    val sortSpec = Seq(SortEngine.SortField("report_key", 0, "CH", "A"))
    var inputRows = 0L; var intermediateBytes = 0L; var finalRows = 0L
    val runs = scala.collection.mutable.ArrayBuffer[String]()
    // Sort phase: bounded chunks of the single appended file become sorted runs.
    if (files == 1) {
      val src = new BufferedReader(new InputStreamReader(new FileInputStream(spill), StandardCharsets.UTF_8), 1 << 16)
      try {
        val chunk = scala.collection.mutable.ArrayBuffer[String]()
        def sortRun(): Unit = if (chunk.nonEmpty) {
          val path = SortEngine.spillChunk(SortEngine.sortChunk(chunk.toSeq, sortSpec), work.getPath, runs.size)
          runs += path; intermediateBytes += new File(path).length(); chunk.clear()
        }
        var line = src.readLine()
        while (line != null) {
          if (line.nonEmpty) { chunk += line; inputRows += 1; if (chunk.size >= chunkRows) sortRun() }
          line = src.readLine()
        }
        sortRun()
      } finally src.close()
    }
    // Exit: the sorted stream is combined and written; nothing is materialized between them.
    val out = writer(dir, "cross_vendor_totals.csv", Seq("side", "fiscal_year", "agency", "fund", "account", "currency", "amount", "rows", "contributors"))
    try if (runs.nonEmpty) {
      val cursor = SortEngine.openMerge(runs.toSeq, sortSpec)
      try {
        var cur: String = null; var acc: Sum = null
        def emit(): Unit = if (cur != null) { out.println(csv(unkey(cur) ++ Seq(acc.amount, acc.rows, acc.contributors))); finalRows += 1 }
        while (cursor.hasNext) {
          val r = cursor.next().split(",", -1); require(r.length == 4, s"Malformed partial in $spill")
          if (cur != r(0)) { emit(); cur = r(0); acc = Sum() }
          acc.add(BigDecimal(r(1)), r(2).toLong, r(3).toLong)
        }
        emit()
      } finally cursor.close()
    } finally { out.flush(); val error = out.checkError(); out.close(); require(!error, "Final reduction output write failed") }
    runs.foreach(p => require(new File(p).delete(), s"Cannot remove consumed run $p"))
    require(work.delete(), s"Unconsumed reduce intermediates: $work")
    val metrics = writer(dir, "reduce_metrics.csv", Seq("metric", "value"))
    Seq("merge_passes" -> (if (runs.nonEmpty) 1 else 0), "sort_runs" -> runs.size, "chunk_rows" -> chunkRows,
      "merged_rows" -> inputRows, "intermediate_bytes" -> intermediateBytes, "output_rows" -> finalRows,
      "elapsed_seconds" -> ((System.nanoTime() - started) / 1e9)).foreach { case (k, v) => row(metrics, k, v) }
    metrics.flush(); val metricsError = metrics.checkError(); metrics.close(); require(!metricsError, "Metrics write failed")
    Files.write(new File(dir, "REPORT_COMPLETE").toPath, "PASS\n".getBytes(StandardCharsets.UTF_8))
    println(s"RESULT step=5r rc=0 records_written=$finalRows merge_passes=${if (runs.nonEmpty) 1 else 0} sort_runs=${runs.size}")
  }
}
