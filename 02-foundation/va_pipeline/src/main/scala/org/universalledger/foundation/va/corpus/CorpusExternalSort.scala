package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.Files
import org.universalledger.foundation.va.ledger.{ReportingSupport, SortEngine}
import scala.collection.mutable

/** Source-preparation order boundary; fixed fan-in and chunk/state limits. */
object CorpusExternalSort {
  val header=Vector("partition","rows","input_bytes","output_bytes","spills","merge_levels","fan_in","chunk_rows","cumulative_sort_bytes","elapsed_seconds","peak_buffer_bytes","buffer_byte_cap",
    "delivery_mode","final_materialized_bytes","stream_rows","stream_bytes","max_open_runs")
  def key(parts: String*): String = parts.map(_.getBytes("UTF-8").map(b => f"${b & 255}%02x").mkString).mkString("!")

  private val spec = Seq(SortEngine.SortField("encoded_tuple", 0, "CH", "A"))
  private val byteCap = 32L * 1024 * 1024
  private case class Prepared(input: File, target: File, work: File, paths: Vector[String],
      rows: Long, spills: Int, levels: Int, written: Long, peakBytes: Long, chunk: Int, start: Long) {
    def receipt(metrics: PrintWriter, mode: String, outputBytes: Long, streamRows: Long,
        streamBytes: Long, maxRuns: Int): Unit =
      ReportingSupport.row(metrics, target.getName, rows, input.length(), outputBytes, spills,
        levels + (if (mode != "file" && paths.size > 1) 1 else 0),
        16, chunk, written, (System.nanoTime()-start)/1e9, peakBytes, byteCap,
        mode, if (mode == "file") outputBytes else 0, streamRows, streamBytes, maxRuns)
  }

  private def prepare(input: File, target: File, chunk: Int, finalRuns: Int): Prepared = {
    require(chunk > 0 && chunk <= 100000 && !target.exists())
    val start = System.nanoTime()
    val work = new File(target.getPath + ".sort"); require(work.mkdirs())
    val paths = mutable.ArrayBuffer[String](); val buffer = mutable.ArrayBuffer[String]()
    var rows = 0L; var spills = 0; var levels = 0; var written = 0L
    var bufferedBytes=0L;var peakBytes=0L
    def flush(): Unit = if (buffer.nonEmpty) {
      require(paths.size < 100000, "Sort run path bound")
      val p = SortEngine.spillChunk(SortEngine.sortChunk(buffer, spec), work.getPath, spills)
      paths += p; written += new File(p).length(); spills += 1; buffer.clear();bufferedBytes=0
    }
    val in = scala.io.Source.fromFile(input, "UTF-8")
    try in.getLines().foreach { line =>
      val bytes=line.getBytes("UTF-8").length
      require(line.nonEmpty && bytes <= 16384, "Source-preparation record bound")
      if(bufferedBytes+bytes>byteCap)flush()
      bufferedBytes+=bytes;peakBytes=peakBytes.max(bufferedBytes)
      buffer += line; rows += 1; if (buffer.size >= chunk) flush()
    } finally in.close()
    flush(); var current = paths.toVector
    while (current.size > finalRuns) {
      current = current.grouped(16).zipWithIndex.map { case (group, i) =>
        val f = new File(work, s"merge_${levels}_$i.csv")
        SortEngine.mergeSpills(group, f.getPath, spec); written += f.length()
        group.foreach(p => require(new File(p).delete())); f.getPath
      }.toVector
      levels += 1
    }
    Prepared(input, target, work, current, rows, spills, levels, written, peakBytes, chunk, start)
  }

  def apply(input: File, target: File, chunk: Int, metrics: PrintWriter): Long = {
    val prepared = prepare(input, target, chunk, 1)
    if (prepared.paths.isEmpty) Files.createFile(target.toPath)
    else Files.move(new File(prepared.paths.head).toPath, target.toPath)
    require(prepared.work.delete())
    val check=scala.io.Source.fromFile(target,"UTF-8");var actual=0L
    try check.getLines().foreach(_=>actual+=1)finally check.close()
    require(actual==prepared.rows && target.length()==input.length(),"Sort row/byte conservation; internal partitions require LF-terminated records")
    prepared.receipt(metrics, "file", target.length(), 0, 0, math.min(prepared.spills, 16))
    prepared.rows
  }

  final class SortedStream private[corpus](input: File, label: File, chunk: Int, metrics: PrintWriter)
      extends Iterator[Vector[String]] with AutoCloseable {
    private val prepared = prepare(input, label, chunk, 16)
    private var cursor: Option[SortEngine.MergeCursor] = None
    private var deliveredRows = 0L
    private var deliveredBytes = 0L
    private var closed = false
    private var completed = false
    private def merge: SortEngine.MergeCursor = cursor.getOrElse {
      val opened = SortEngine.openMerge(prepared.paths, spec)
      cursor = Some(opened)
      opened
    }

    override def hasNext: Boolean = !closed && merge.hasNext
    override def next(): Vector[String] = {
      if (!hasNext) throw new NoSuchElementException("No more sorted control records")
      val line = merge.next()
      deliveredRows += 1
      deliveredBytes += line.getBytes("UTF-8").length + 1
      IdentityAudit.strict(line).getOrElse(throw new IllegalArgumentException("Bad sorted control CSV"))
    }

    def finish(): Unit = {
      require(!closed && !merge.hasNext, "Final sort stream was not fully consumed")
      require(deliveredRows == prepared.rows && deliveredBytes == input.length(),
        "Sort row/byte conservation; internal partitions require LF-terminated records")
      merge.close()
      prepared.paths.foreach(p => require(new File(p).delete(), s"Unable to remove consumed sort run: $p"))
      require(prepared.work.delete(), s"Unable to remove consumed sort directory: ${prepared.work}")
      prepared.receipt(metrics, "stream", deliveredBytes, deliveredRows, deliveredBytes, prepared.paths.size)
      completed = true
    }

    override def close(): Unit = if (!closed) {
      closed = true
      cursor.foreach(_.close())
      if (!completed)
        prepared.receipt(metrics, "stream_incomplete", deliveredBytes, deliveredRows, deliveredBytes, prepared.paths.size)
    }
  }

  def openStream(input: File, label: File, chunk: Int, metrics: PrintWriter): SortedStream =
    new SortedStream(input, label, chunk, metrics)
}
