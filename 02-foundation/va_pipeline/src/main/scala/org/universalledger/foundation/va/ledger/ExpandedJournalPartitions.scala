package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, File}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, StandardCopyOption}
import org.universalledger.foundation.va.corpus.OpaqueIdRanges
import scala.collection.JavaConverters._
import scala.collection.mutable
import scala.io.Source

/** Routes an expanded-key journal in one pass, preserving order within each emitted partition. */
object ExpandedJournalPartitions {
  private val Domains = Map("Payment Sys" -> "payment", "PO Sys" -> "po", "Revenue Sys" -> "revenue")

  final case class Partition(sourceSystem: String, domain: String, range: Int, lowerInclusive: String,
                             upperExclusive: String, rows: Long, relativeJournal: Path)

  private final class Active(val range: Int, val path: Path, val writer: BufferedWriter) {
    var rows = 0L
  }

  def route(journal: File, output: File, partitionsBySource: Map[String, Int]): Vector[Partition] = {
    require(journal.getName.matches("SortedJEFY[0-9]{2}merged[.]csv"),
      s"Expected a canonical annual merged journal: $journal")
    require(partitionsBySource.nonEmpty && partitionsBySource.keySet.subsetOf(Domains.keySet),
      "Configure ranges for Payment Sys, PO Sys, or Revenue Sys")
    val ranges = partitionsBySource.map { case (source, count) => source -> new OpaqueIdRanges(count) }
    val target = output.toPath.toAbsolutePath.normalize()
    require(!Files.exists(target), s"Partition output already exists: $target")
    val staging = Files.createTempDirectory(target.getParent, target.getFileName.toString + ".attempt-")
    val open = mutable.Map.empty[String, Active]
    val completed = Vector.newBuilder[Partition]

    def closePartition(source: String): Unit = open.remove(source).foreach { active =>
      active.writer.close()
      val bounds = ranges(source).lowerBounds
      completed += Partition(source, Domains(source), active.range, bounds(active.range),
        bounds.lift(active.range + 1).getOrElse(""), active.rows, active.path)
    }

    try {
      val input = Source.fromFile(journal, "UTF-8")
      try {
        var previous = Vector.empty[String]
        var row = 0L
        input.getLines().foreach { line =>
          row += 1
          val fields = line.split(",", -1)
          require(fields.length == 39, s"Expected a canonical expanded SJE on row $row")
          val key = ExpandedInstrumentLedger.KeyColumns.map(fields)
          val firstDifference = previous.indices.find(i => previous(i) != key(i))
          require(firstDifference.forall(i => previous(i).compareTo(key(i)) < 0),
            s"Expanded journal is out of key order on row $row")
          previous = key

          val source = fields(6)
          val intervals = ranges.getOrElse(source,
            throw new IllegalArgumentException(s"Unconfigured journal source system on row $row: $source"))
          val range = intervals.partitionOf(fields(0))
          if (!open.get(source).exists(_.range == range)) {
            closePartition(source)
            val dir = staging.getFileSystem.getPath(Domains(source), s"range-$range")
            Files.createDirectories(staging.resolve(dir))
            val path = dir.resolve(journal.getName)
            val writer = Files.newBufferedWriter(staging.resolve(path), UTF_8, java.nio.file.StandardOpenOption.CREATE_NEW,
              java.nio.file.StandardOpenOption.WRITE)
            open(source) = new Active(range, path, writer)
          }
          val active = open(source)
          active.writer.write(line)
          active.writer.newLine()
          active.rows += 1
        }
      } finally input.close()

      open.keys.toVector.foreach(closePartition)
      val result = completed.result().sortBy(p => (p.domain, p.range))
      val manifest = Files.newBufferedWriter(staging.resolve("partitions.csv"), UTF_8)
      try {
        manifest.write("source_system,domain,range,lower_inclusive,upper_exclusive,rows,journal")
        manifest.newLine()
        result.foreach { p =>
          manifest.write(Seq(p.sourceSystem, p.domain, p.range, p.lowerInclusive, p.upperExclusive,
            p.rows, p.relativeJournal).mkString(","))
          manifest.newLine()
        }
      } finally manifest.close()
      Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE)
      result
    } finally {
      try open.keys.toVector.foreach(closePartition)
      finally if (Files.exists(staging)) {
        val paths = Files.walk(staging)
        try paths.iterator().asScala.toVector.reverse.foreach(Files.delete) finally paths.close()
      }
    }
  }

  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val common = params("ranges").toInt
    val ranges = Domains.map { case (source, domain) => source -> params.getOrElse(domain + "Ranges", common.toString).toInt }
    val partitions = route(new File(params("journal")), new File(params("output")), ranges)
    println(s"RESULT step=partition-journal rc=0 partitions=${partitions.size} records_written=${partitions.map(_.rows).sum}")
  }
}
