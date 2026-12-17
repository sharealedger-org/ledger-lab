package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths, StandardCopyOption}
import java.time.YearMonth
import org.apache.commons.csv.{CSVFormat, CSVParser}
import scala.collection.JavaConverters._

/** Posts newly selected month movements in one lane. Closed movement segments stay immutable. */
object MonthlySegmentPosting {
  private[ledger] case class Segment(range: Int, month: YearMonth, journal: Path, bytes: Long, digest: String)

  private[ledger] def catalog(root: Path): Vector[Segment] = {
    val parser = CSVParser.parse(root.resolve("partitions.csv").toFile, UTF_8,
      CSVFormat.DEFAULT.withFirstRecordAsHeader())
    try parser.iterator().asScala.map { row =>
      val range = row.get("ipid_partition").toInt
      val month = YearMonth.parse(row.get("calendar_month"))
      val fiscalYear = row.get("fiscal_year").toInt
      require(fiscalYear == month.getYear + (if (month.getMonthValue >= 7) 1 else 0))
      val short = f"${fiscalYear % 100}%02d"
      val expected = s"$range/$month/FY$short/SortedJEFY${short}merged.csv"
      require(range >= 0 && row.get("relative_path") == expected, "Invalid monthly journal location")
      Segment(range, month, root.resolve(expected), row.get("bytes").toLong, row.get("sha256"))
    }.toVector
    finally parser.close()
  }

  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val range = params("ipidPartition").toInt
    val granularity = params.getOrElse("periodGranularity", "monthly")
    require(Set("monthly", "annual")(granularity))
    val rightWall = params.get("rightWallProducts").contains("true")
    require(!rightWall || granularity == "annual")
    val from = YearMonth.parse(params("fromMonth"))
    val until = YearMonth.parse(params("untilMonth"))
    require(range >= 0 && from.isBefore(until))
    val out = Paths.get(params("outPath")).toAbsolutePath.normalize()
    val pending = out.resolveSibling(out.getFileName.toString + ".attempt")
    require(!Files.exists(out))
    val roots = params("catalogRoots").split(",").map(p => Paths.get(p).toRealPath())
    require(roots.nonEmpty && roots.distinct.length == roots.length)
    val selected = roots.toVector.flatMap(catalog).filter(s =>
      s.range == range && !s.month.isBefore(from) && s.month.isBefore(until)).sortBy(_.month.toString)
    require(selected.map(_.month).distinct.size == selected.size, "Duplicate IPID/month input")
    Files.createDirectory(pending)
    def validate(segment: Segment): Unit = {
      val journal = segment.journal
      require(Files.size(journal) == segment.bytes && PartitionChecksum.expected(journal) == segment.digest,
        s"Monthly journal receipt mismatch: $journal")
    }
    def commitManifest(period: Path): Unit = {
      val metrics = Files.createDirectory(period.resolve("metrics"))
      Files.write(metrics.resolve("run_manifest.csv"), "status\ncomplete\n".getBytes(UTF_8))
    }
    selected.foreach(validate)
    if (granularity == "annual" && selected.nonEmpty) {
      val combined = Files.createDirectory(pending.resolve("annual"))
      val options = Map("periodGranularity" -> "annual", "annualSegmentInputs" -> "true")
      if (rightWall) {
        selected.map(_.journal.toFile).groupBy(f => SortedJEInputs.yearOf(f.getName)).toVector.sortBy(_._1)
          .foreach { case (year, journals) =>
            RightWallPosting.withProducts(combined.toFile, year) { observer =>
              ExpandedInstrumentLedger.postFresh(journals, combined.toFile, combined.toFile, options, Some(observer))
            }
          }
      } else ExpandedInstrumentLedger.postFresh(
        selected.map(_.journal.toFile), combined.toFile, combined.toFile, options, None)
      commitManifest(combined)
    }
    // closingState=false (corpus day-one flow): post the IL only. No monthly_close.csv or latest_close.csv is
    // written, because nothing in that flow reads carry-forward state. CCP keeps the default (true).
    val closingState = params.getOrElse("closingState", "true") match {
      case "true" => true
      case "false" => false
      case other => throw new IllegalArgumentException(s"closingState must be true or false: $other")
    }
    var prior = params.get("priorClose").map(Paths.get(_))
    require(prior.isEmpty || (granularity == "monthly" && closingState))
    selected.foreach { segment =>
      val journal = segment.journal
      val period = Files.createDirectory(pending.resolve(segment.month.toString))
      if (granularity == "monthly" && !closingState) {
        ExpandedInstrumentLedger.postFresh(Seq(journal.toFile), journal.getParent.toFile, period.toFile,
          Map("periodGranularity" -> "monthly"), None)
      } else if (granularity == "monthly") {
        val close = period.resolve("monthly_close.csv")
        val roll = new MonthlyClosingState(close, prior)
        try {
          ExpandedInstrumentLedger.postFresh(Seq(journal.toFile), journal.getParent.toFile, period.toFile,
            Map("periodGranularity" -> "monthly"), Some(roll))
          roll.finish()
        } finally roll.close()
        prior = Some(close)
      }
      Files.createLink(period.resolve(journal.getFileName), journal)
      Files.createLink(PartitionChecksum.sidecar(period.resolve(journal.getFileName)), PartitionChecksum.sidecar(journal))
      commitManifest(period)
    }
    if (granularity == "monthly" && closingState) {
      val lastClose = pending.resolve("latest_close.csv")
      prior match {
        case Some(path) =>
          Files.createLink(lastClose, path)
          Files.createLink(PartitionChecksum.sidecar(lastClose), PartitionChecksum.sidecar(path))
        case None =>
          val empty = new MonthlyClosingState(lastClose, None)
          try empty.finish() finally empty.close()
      }
    }
    val summary = ReportingSupport.writer(pending.toFile, "posted_months.csv",
      Seq("ipid_partition", "calendar_month", "journal_sha256"))
    try selected.foreach(s => ReportingSupport.row(summary, s.range, s.month, s.digest))
    finally {
      val failed = summary.checkError()
      summary.close()
      require(!failed, "Monthly posting receipt write failed")
    }
    Files.move(pending, out, StandardCopyOption.ATOMIC_MOVE)
  }
}
