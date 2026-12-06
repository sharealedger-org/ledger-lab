package org.universalledger.foundation.va.ledger

import java.io.{BufferedReader, BufferedWriter, File, FileReader, FileWriter, PrintWriter}
import scala.collection.mutable
import scala.io.Source

//***************************************************************************************************************
//
//  Object:  SortEngine — Parameterized External Merge-Sort Engine
//
//  GenevaERS / DFSORT analog for the JVM / CSV pipeline.
//
//  On z/OS, DFSORT is a first-class architectural component invoked between every pipeline step
//  that requires sorted input.  Its behaviour is fully controlled by a parameter file — no sort
//  logic is embedded in application code.  This object restores that discipline for the CSV
//  pipeline:
//
//    1. Sort specifications live in .sortspec files (one per logical sort order).
//    2. Application code (standardizeAndSort, arrangementReclass, etc.) calls SortEngine with
//       a spec path — it never encodes sort keys directly.
//    3. Adding, changing, or reversing a sort dimension is a spec-file edit, not a code change.
//
//  SPEC FILE FORMAT  (../sort_specs/{name}.sortspec)
//  -----------------------------------------------
//  Lines beginning with # are comments.  Blank lines are ignored.
//  Each data line defines one sort field:
//
//    field_name, col_index, type, order
//
//  where:
//    field_name  — human-readable label (for documentation; not used at runtime)
//    col_index   — 0-based column index in the CSV row
//    type        — CH  character / lexicographic string comparison
//                  NU  numeric    / BigDecimal comparison (handles negatives and decimals)
//    order       — A   ascending
//                  D   descending
//
//  Fields are compared left-to-right in declaration order (primary, secondary, tertiary …).
//  This is the direct equivalent of DFSORT SORT FIELDS=(start,len,type,order,...).
//
//  EXAMPLE — SortedJE.sortspec:
//    transIPID,           0, CH, A
//    transLedgerID,       9, CH, A
//    transJrnlType,      10, CH, A
//    transBookCodeID,    11, CH, A
//    transLegalEntityID, 12, CH, A
//    transCenterID,      13, CH, A
//    transProjectID,     14, CH, A
//    transProductID,     15, CH, A
//    transNominalAccountID, 16, CH, A
//    transAltAccountID,  17, CH, A
//    transCurrencyCodeSourceID,     18, CH, A
//    transCurrencyTypeCodeSourceID, 19, CH, A
//    transCurrencyCodeTargetID,     20, CH, A
//    transCurrencyTypeCodeTargetID, 21, CH, A
//    transFiscalPeriod,  22, CH, A
//
//  USAGE
//  -----
//    // Load spec once
//    val spec = SortEngine.loadSpec("../sort_specs/SortedJE.sortspec")
//
//    // Sort a chunk of CSV row strings in memory
//    val sorted = SortEngine.sortChunk(chunk, spec)
//
//    // External merge-sort: chunk → spill → k-way merge → output file
//    SortEngine.externalSort(inputIterator, outputPath, spec, chunkSize, tmpDir)
//
//  *(c) Copyright IBM Corporation. 2018
//  * SPDX-License-Identifier: Apache-2.0
//  * By Kip Twitchell
//  2025 — DFSORT-analog parameterized sort engine (Bob AI, Session 21)
//***************************************************************************************************************

object SortEngine {

  // ── Sort field descriptor ─────────────────────────────────────────────────
  case class SortField(
    fieldName: String,   // documentation only
    colIndex:  Int,      // 0-based column index in CSV row
    typeCode:  String,   // "CH" or "NU"
    order:     String    // "A" or "D"
  )

  // ── Compiled sort spec: list of fields in priority order ──────────────────
  type SortSpec = Seq[SortField]

  // Key extractor for fast in-memory and priority queue sorting
  final class ExtractedKey(val fields: Array[String], val originalRow: String) {
    lazy val keyStr: String = fields.mkString("\u0000")
  }

  // ── Key comparator implementing declared field-by-field order and types ──
  def compareKeys(k1: ExtractedKey, k2: ExtractedKey, spec: SortSpec): Int = {
    var i = 0
    val len = spec.length
    while (i < len) {
      val sf = spec(i)
      val v1 = if (i < k1.fields.length) k1.fields(i) else ""
      val v2 = if (i < k2.fields.length) k2.fields(i) else ""
      val cmp = if (sf.typeCode == "NU") {
        val bd1 = try BigDecimal(v1.trim) catch { case _: Exception => BigDecimal(0) }
        val bd2 = try BigDecimal(v2.trim) catch { case _: Exception => BigDecimal(0) }
        bd1.compareTo(bd2)
      } else {
        v1.compareTo(v2)
      }
      if (cmp != 0) {
        return if (sf.order == "D") -cmp else cmp
      }
      i += 1
    }
    0
  }

  // ── Load a .sortspec file ─────────────────────────────────────────────────
  def loadSpec(specPath: String): SortSpec = {
    val fields = mutable.ArrayBuffer[SortField]()
    val src = Source.fromFile(specPath, "UTF-8")
    try {
      for (rawLine <- src.getLines()) {
        val line = rawLine.trim
        if (line.nonEmpty && !line.startsWith("#")) {
          val parts = line.split(",").map(_.trim)
          if (parts.length >= 4) {
            val colIdx   = parts(1).toInt
            val typeCode = parts(2).toUpperCase
            val order    = parts(3).toUpperCase
            if (typeCode != "CH" && typeCode != "NU")
              throw new IllegalArgumentException(s"SortEngine: unknown type '$typeCode' in $specPath (use CH or NU)")
            if (order != "A" && order != "D")
              throw new IllegalArgumentException(s"SortEngine: unknown order '$order' in $specPath (use A or D)")
            fields += SortField(parts(0), colIdx, typeCode, order)
          }
        }
      }
    } finally {
      src.close()
    }
    if (fields.isEmpty)
      throw new IllegalArgumentException(s"SortEngine: no sort fields found in $specPath")
    fields.toSeq
  }

  // ── Extract sort key string from a CSV row string ─────────────────────────
  // Used for the priority queue in the k-way merge.
  // Returns a string that compares correctly for CH fields; for NU fields the
  // numeric comparison is done field-by-field in the full comparator below.
  // This key is used ONLY when all fields are CH type (fast path).
  def sortKeyString(row: String, spec: SortSpec): String = {
    val maxCol = spec.map(_.colIndex).max
    val cols   = row.split(",", maxCol + 2)
    val sb = new StringBuilder
    for (sf <- spec) {
      val v = if (sf.colIndex < cols.length) cols(sf.colIndex) else ""
      sb.append(v).append('\u0000')  // null separator prevents prefix collisions
    }
    sb.toString()
  }

  // ── Extract key string once per row (field-by-field tuple extraction) ──
  def extractKey(row: String, spec: SortSpec): ExtractedKey = {
    val maxCol = spec.map(_.colIndex).max
    val cols   = row.split(",", maxCol + 2)
    val fields = new Array[String](spec.length)
    var i = 0
    while (i < spec.length) {
      val idx = spec(i).colIndex
      fields(i) = if (idx < cols.length) cols(idx) else ""
      i += 1
    }
    new ExtractedKey(fields, row)
  }

  // ── In-memory chunk sort ──────────────────────────────────────────────────
  def sortChunk(chunk: Seq[String], spec: SortSpec): Seq[String] = {
    val extracted = chunk.map(r => extractKey(r, spec)).toArray
    java.util.Arrays.sort(extracted, new java.util.Comparator[ExtractedKey] {
      override def compare(o1: ExtractedKey, o2: ExtractedKey): Int = {
        compareKeys(o1, o2, spec)
      }
    })
    extracted.map(_.originalRow)
  }

  // ── Spill a sorted chunk to a temp file ───────────────────────────────────
  def spillChunk(chunk: Seq[String], tmpDir: String, spillIndex: Int): String = {
    val path = tmpDir + f"/spill_$spillIndex%04d.tmp"
    val pw = new PrintWriter(new BufferedWriter(new FileWriter(path)))
    try { chunk.foreach(pw.println) } finally { pw.close() }
    path
  }

  final class MergeCursor private[SortEngine](spillPaths: Seq[String], spec: SortSpec,
                                              openReader: String => BufferedReader)
      extends Iterator[String] with AutoCloseable {
    private val readers = mutable.ArrayBuffer[BufferedReader]()
    private var closed = false
    private val pq = new mutable.PriorityQueue[(ExtractedKey, Int)]()(
      Ordering.fromLessThan[(ExtractedKey, Int)] { case ((ka, _), (kb, _)) =>
        compareKeys(ka, kb, spec) > 0
      }
    )

    private def advance(idx: Int): Unit = {
      var line = readers(idx).readLine()
      while (line != null && line.trim.isEmpty) line = readers(idx).readLine()
      if (line != null) pq.enqueue((extractKey(line, spec), idx))
    }

    private var initialized = false
    try {
      spillPaths.foreach(p => readers += openReader(p))
      readers.indices.foreach(advance)
      initialized = true
    } finally {
      if (!initialized) close()
    }

    override def hasNext: Boolean = !closed && pq.nonEmpty
    override def next(): String = {
      if (!hasNext) throw new NoSuchElementException("No more merged sort records")
      val (key, idx) = pq.dequeue()
      advance(idx)
      key.originalRow
    }
    override def close(): Unit = if (!closed) {
      closed = true
      pq.clear()
      var failure: java.io.IOException = null
      readers.foreach { reader =>
        try reader.close() catch {
          case error: java.io.IOException =>
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
      }
      if (failure != null) throw failure
    }
  }

  def openMerge(spillPaths: Seq[String], spec: SortSpec): MergeCursor =
    new MergeCursor(spillPaths, spec, p => new BufferedReader(new FileReader(p)))

  private[ledger] def openCommittedJournalMerge(files: Seq[File], spec: SortSpec): MergeCursor =
    new MergeCursor(files.map(_.getPath), spec, name => {
      val path = new File(name).toPath
      val expected = PartitionChecksum.expected(path)
      val digest = new PartitionChecksum.TimedSha256
      val stream = new java.security.DigestInputStream(java.nio.file.Files.newInputStream(path), digest)
      new BufferedReader(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)) {
        override def readLine(): String = {
          val line = super.readLine()
          if (line == null) require(digest.hex() == expected, s"Committed journal checksum mismatch: $path")
          line
        }
      }
    })

  // One row per spill remains resident; callers bound the number of open runs.
  def mergeSpills(spillPaths: Seq[String], outPath: String, spec: SortSpec): Long =
    mergeSpills(spillPaths, outPath, spec, _ => ())

  private[ledger] def mergeSpills(spillPaths: Seq[String], outPath: String, spec: SortSpec,
                                  validate: String => Unit, digest: Option[PartitionChecksum.TimedSha256] = None): Long = {
    new File(outPath).getParentFile match { case d if d != null => d.mkdirs(); case _ => }
    val writer = digest match {
      case Some(value) => new java.io.OutputStreamWriter(
        new java.security.DigestOutputStream(new java.io.FileOutputStream(outPath), value),
        java.nio.charset.StandardCharsets.UTF_8)
      case None => new FileWriter(outPath)
    }
    val pw = new PrintWriter(new BufferedWriter(writer, 1024 * 1024))
    var rowsWritten = 0L
    try {
      val cursor = openMerge(spillPaths, spec)
      try while (cursor.hasNext) {
          val row = cursor.next()
          validate(row)
          pw.println(row)
          rowsWritten += 1
        } finally cursor.close()
      if (pw.checkError()) throw new java.io.IOException(s"Failed writing merged sort output: $outPath")
    } finally {
      pw.close()
    }
    rowsWritten
  }

  // ── Full external merge-sort pipeline ────────────────────────────────────
  // Consumes an iterator of CSV row strings.
  // Chunk → sort → spill → k-way merge → outPath.
  // Cleans up all temp files on completion.
  //
  // Returns (rowsWritten, spillCount)
  def externalSort(
    rows:      Iterator[String],
    outPath:   String,
    spec:      SortSpec,
    chunkSize: Int = 200000,
    tmpDir:    String = ""
  ): (Long, Int) = {

    val workDir = if (tmpDir.nonEmpty) tmpDir
                  else System.getProperty("java.io.tmpdir") + "/sortengine_" + System.currentTimeMillis()
    new File(workDir).mkdirs()

    val spillPaths = mutable.ArrayBuffer[String]()
    val chunk      = mutable.ArrayBuffer[String]()

    def flush(): Unit = if (chunk.nonEmpty) {
      val sorted = sortChunk(chunk.toSeq, spec)
      spillPaths += spillChunk(sorted, workDir, spillPaths.size)
      chunk.clear()
    }

    for (row <- rows) {
      if (row.trim.nonEmpty) {
        chunk += row
        if (chunk.size >= chunkSize) flush()
      }
    }
    flush()  // final partial chunk

    val rowsWritten = mergeSpills(spillPaths.toSeq, outPath, spec)

    // Clean up
    spillPaths.foreach(p => new File(p).delete())
    new File(workDir).delete()

    (rowsWritten, spillPaths.size)
  }
}
