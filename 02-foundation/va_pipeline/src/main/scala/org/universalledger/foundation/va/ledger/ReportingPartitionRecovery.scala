package org.universalledger.foundation.va.ledger

import java.io.{BufferedReader, BufferedWriter, InputStreamReader, OutputStreamWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths, StandardCopyOption}
import java.security.{DigestInputStream, DigestOutputStream}
import java.util.concurrent.{Callable, ExecutionException, Executors, TimeUnit}
import org.apache.commons.csv.{CSVFormat, CSVParser}
import org.universalledger.foundation.va.corpus.OpaqueIdRanges
import scala.collection.JavaConverters._

/** One-time ordered migration of a retained synthetic run. The normal report path never invokes it. */
object ReportingPartitionRecovery {
  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val corpus = Paths.get(params("corpus")).toRealPath()
    val references = Paths.get(params("references")).toRealPath()
    val catalog = Paths.get(params("catalog")).toRealPath()
    val target = Paths.get(params("outPath")).toAbsolutePath.normalize()
    val pending = target.resolveSibling(target.getFileName.toString + ".attempt")
    val years = params("years").split(",").toVector
    require(years.nonEmpty && years.distinct.size == years.size && years.forall(_.matches("[0-9]{2}")))
    val count = params("partitions").toInt
    val lanes = params("lanes").toInt
    require(count > 0 && lanes > 0 && lanes <= 16)
    val ranges = new OpaqueIdRanges(count)
    require(!Files.exists(target) && !Files.exists(pending), s"Recovery output already exists: $target")
    val parser = CSVParser.parse(catalog.toFile, UTF_8, CSVFormat.DEFAULT.withFirstRecordAsHeader())
    val parents = try parser.iterator().asScala.filter { record =>
      val kind = record.get("partition_type")
      kind == "sje" || kind == "ledger_master"
    }.map(record => Paths.get(record.get("path")).toRealPath() ->
      (record.get("partition_id"), record.get("row_count").toLong, record.get("checksum"))).toMap
    finally parser.close()
    def parentOf(file: Path): Option[(String, Long, String)] = {
      val path = file.toRealPath()
      parents.get(path).orElse {
        parents.collectFirst {
          case (original, receipt) if original.getFileName == path.getFileName &&
            Files.isSameFile(original, path) => receipt
        }
      }
    }

    case class Input(file: Path, relative: Path, header: Option[String], literal: Boolean)
    val referenceSpecs = Vector(
      "VendorMaster.csv" -> "instID", "ContractDimension.csv" -> "ipid",
      "RemitterDimension.csv" -> "remitter_id", "synthetic_assignments.csv" -> "vendor_id")
    val referenceNames = referenceSpecs.map(_._1).toSet
    val manifestParser = CSVParser.parse(references.resolve("manifest.csv").toFile, UTF_8,
      CSVFormat.DEFAULT.withFirstRecordAsHeader())
    val referenceHashes = try manifestParser.iterator().asScala
      .filter(row => referenceNames(row.get("path")))
      .map(row => row.get("path") -> (row.get("bytes").toLong, row.get("sha256"))).toMap
    finally manifestParser.close()
    require(referenceHashes.keySet == referenceNames, "Missing reference identities in generation manifest")
    val inputs = years.flatMap { year =>
      val dir = corpus.resolve(s"FY$year")
      require(Files.isRegularFile(dir.resolve("metrics/run_manifest.csv")), s"Missing commit: $dir")
      Vector(
        Input(dir.resolve(s"SortedJEFY${year}merged.csv"), Paths.get(s"FY$year", s"SortedJEFY${year}merged.csv"), None, true),
        Input(dir.resolve(s"LDGR20$year.csv"), Paths.get(s"FY$year", s"LDGR20$year.csv"), Some("ldgrIPID"), false))
    } ++ referenceSpecs.map { case (name, key) => Input(references.resolve(name), Paths.get(name), Some(key), false) }
    require(inputs.forall(in => Files.isRegularFile(in.file)), "Missing recovery input")
    require(inputs.filter(_.relative.getNameCount == 2).forall(in => parentOf(in.file).nonEmpty),
      "Financial recovery input is absent from the original catalog")

    Files.createDirectory(pending)
    (0 until count).foreach { index =>
      years.foreach(year => Files.createDirectories(pending.resolve(s"$index/FY$year/metrics")))
    }
    case class Entry(index: Int, relative: Path, source: Path, parent: String, rows: Long, first: String,
                     last: String, bytes: Long, checksum: String, sourceRows: Long, sourceDigest: String)

    def route(input: Input): Vector[Entry] = {
      val sourceDigest = new PartitionChecksum.TimedSha256
      val stream = new DigestInputStream(Files.newInputStream(input.file), sourceDigest)
      val entries = Vector.newBuilder[(Int, Long, String, String, Long, String)]
      var index = -1
      var rows = 0L
      var first = ""
      var last = ""
      var previous = ""
      var total = 0L
      var targetDigest: PartitionChecksum.TimedSha256 = null
      var writer: BufferedWriter = null
      var header: Option[String] = None
      def path(partition: Int): Path = pending.resolve(partition.toString).resolve(input.relative)
      def close(): Unit = if (writer != null) {
        writer.close()
        writer = null
        val hash = targetDigest.hex()
        val file = path(index)
        if (input.relative.getFileName.toString.startsWith("LDGR"))
          Files.write(PartitionChecksum.sidecar(file), (hash + "\n").getBytes(UTF_8))
        entries += ((index, rows, first, last, Files.size(file), hash))
      }
      def open(partition: Int): Unit = {
        close()
        index = partition
        rows = 0
        first = ""
        last = ""
        targetDigest = new PartitionChecksum.TimedSha256
        writer = new BufferedWriter(new OutputStreamWriter(
          new DigestOutputStream(Files.newOutputStream(path(index)), targetDigest), UTF_8), 65536)
        header.foreach { line => writer.write(line); writer.write('\n') }
      }
      def emit(id: String, line: String): Unit = {
        require(id >= previous, s"Out-of-order IPID in ${input.file} at row ${total + 1}")
        val next = ranges.partitionOf(id)
        while (index < next) open(index + 1)
        writer.write(line)
        writer.write('\n')
        if (rows == 0) first = id
        last = id
        rows += 1
        total += 1
        previous = id
      }
      try {
        if (input.literal) {
          val reader = new BufferedReader(new InputStreamReader(stream, UTF_8), 65536)
          var line = reader.readLine()
          while (line != null) {
            val split = line.indexOf(',')
            require(split > 0, s"Malformed SJE in ${input.file}")
            emit(line.substring(0, split), line)
            line = reader.readLine()
          }
        } else {
          val csv = new CSVParser(new InputStreamReader(stream, UTF_8), CSVFormat.DEFAULT)
          val records = csv.iterator()
          require(records.hasNext, s"Missing header in ${input.file}")
          val fields = records.next().iterator().asScala.toVector
          require(fields.headOption == input.header, s"Unexpected IPID header in ${input.file}")
          header = Some(ReportingSupport.csv(fields))
          val rows = records.asScala.map { record =>
            val values = record.iterator().asScala.toVector
            require(values.size == fields.size, s"Invalid record width in ${input.file}")
            values
          }
          val ordered = if (input.header.contains("remitter_id")) {
            require(Files.size(input.file) <= 32L * 1024 * 1024, s"Recovery remitter reference exceeds memory contract: ${input.file}")
            rows.toVector.sortBy(_.head).iterator
          } else rows
          ordered.foreach(values => emit(values.head, ReportingSupport.csv(values)))
        }
        while (index < count - 1) open(index + 1)
        close()
      } finally {
        try close() finally stream.close()
      }
      val originalHash = sourceDigest.hex()
      val parent = parentOf(input.file)
      parent.foreach { case (_, expectedRows, expectedHash) =>
        require(expectedRows == total && expectedHash == originalHash, s"Original catalog mismatch: ${input.file}")
      }
      if (input.relative.getNameCount == 1) {
        val (expectedBytes, expectedHash) = referenceHashes(input.relative.toString)
        require(Files.size(input.file) == expectedBytes && expectedHash == originalHash,
          s"Original reference manifest mismatch: ${input.file}")
      }
      entries.result().map { case (i, n, lo, hi, bytes, hash) =>
        Entry(i, input.relative, input.file, parent.map(_._1).getOrElse(""), n, lo, hi, bytes, hash, total, originalHash)
      }
    }

    val pool = Executors.newFixedThreadPool(lanes.min(inputs.size))
    val entries = try {
      inputs.map { in =>
        pool.submit(new Callable[Vector[Entry]] { override def call(): Vector[Entry] = route(in) })
      }.flatMap { task =>
        try task.get() catch { case error: ExecutionException => throw error.getCause }
      }
    } finally {
      pool.shutdownNow()
      require(pool.awaitTermination(60, TimeUnit.SECONDS), "Recovery workers did not stop")
    }
    val manifest = ReportingSupport.writer(pending.toFile, "partition_catalog.csv",
      Seq("ipid_partition", "lower_inclusive", "upper_exclusive", "path", "source_path", "parent_partition",
        "posted_from", "rows", "first_ipid", "last_ipid", "bytes", "sha256", "source_rows", "source_sha256"))
    try entries.foreach { entry =>
      val name = entry.relative.getFileName.toString
      val postedFrom = if (name.startsWith("LDGR")) target.resolve(entry.index.toString)
        .resolve(entry.relative.getParent).resolve(s"SortedJEFY${name.substring(6, 8)}merged.csv").toString else ""
      ReportingSupport.row(manifest, entry.index, ranges.lowerBounds(entry.index),
        ranges.lowerBounds.lift(entry.index + 1).getOrElse(""),
        target.resolve(entry.index.toString).resolve(entry.relative), entry.source, entry.parent, postedFrom, entry.rows,
        entry.first, entry.last, entry.bytes, entry.checksum, entry.sourceRows, entry.sourceDigest)
    } finally { manifest.flush(); val error = manifest.checkError(); manifest.close(); require(!error) }
    val plan = (0 until count).map { index =>
      val root = target.resolve(index.toString)
      years.foreach { year =>
        val dir = pending.resolve(s"$index/FY$year/metrics")
        Files.write(dir.resolve("run_manifest.csv"), "status\ncomplete\n".getBytes(UTF_8))
      }
      (Vector(index.toString, years.map(y => root.resolve(s"FY$y")).mkString(",")) ++
        referenceSpecs.map { case (name, _) => root.resolve(name).toString }).mkString("\t")
    }
    Files.write(pending.resolve("reporting_plan.tsv"), (plan.mkString("\n") + "\n").getBytes(UTF_8))
    Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE)
  }
}
