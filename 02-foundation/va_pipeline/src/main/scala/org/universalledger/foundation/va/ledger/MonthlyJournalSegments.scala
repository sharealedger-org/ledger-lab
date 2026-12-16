package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, File, OutputStreamWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, StandardCopyOption}
import java.security.DigestOutputStream
import java.time.YearMonth
import org.apache.commons.csv.{CSVFormat, CSVParser}
import org.universalledger.foundation.va.corpus.OpaqueIdRanges
import scala.collection.JavaConverters._
import scala.collection.mutable

/** Sink for the existing expanded SJE merge. At most one range's 12 writers are open. */
private[ledger] final class MonthlyJournalSegments(target: Path, fiscalYear: Int, rangeCount: Int) {
  require(fiscalYear >= 2000 && fiscalYear <= 2099)
  require(rangeCount >= 1 && rangeCount <= 64)
  private val ranges = new OpaqueIdRanges(rangeCount)
  private val pending = target.resolveSibling(target.getFileName.toString + ".attempt")
  require(!Files.exists(target))
  Files.createDirectory(pending)

  private final class Segment(val relative: Path) {
    private val path = pending.resolve(relative)
    val digest = new PartitionChecksum.TimedSha256
    Files.createDirectories(path.getParent)
    val writer = new BufferedWriter(new OutputStreamWriter(
      new DigestOutputStream(Files.newOutputStream(path), digest), UTF_8))
    var rows = 0L
  }

  private val open = mutable.Map.empty[YearMonth, Segment]
  private val receipts = Vector.newBuilder[Vector[Any]]
  private var range = -1
  private var rows = 0L
  private var previous = ""

  def append(line: String): Unit = {
    val fields = line.split(",", -1)
    require(fields.length == 39, "Monthly segments require canonical expanded SJE")
    val id = fields(0)
    require(id.compareTo(previous) >= 0, "Monthly segment producer is out of IPID order")
    previous = id
    val next = ranges.partitionOf(id)
    if (next != range) {
      closeRange()
      range = next
    }
    val month = MonthlyJournalSegments.month(fields(22), fiscalYear)
    val segment = open.getOrElseUpdate(month, new Segment(new File(
      f"$range/$month/FY${fiscalYear % 100}%02d/SortedJEFY${fiscalYear % 100}%02dmerged.csv").toPath))
    segment.writer.write(line)
    segment.writer.write('\n')
    segment.rows += 1
    rows += 1
  }

  private def closeRange(): Unit = {
    open.toVector.sortBy(_._1.toString).foreach { case (month, segment) =>
      segment.writer.close()
      val path = pending.resolve(segment.relative)
      val hash = segment.digest.hex()
      Files.write(PartitionChecksum.sidecar(path), (hash + "\n").getBytes(UTF_8))
      receipts += Vector(range, ranges.lowerBounds(range), ranges.lowerBounds.lift(range + 1).getOrElse(""),
        fiscalYear, month, segment.rows, Files.size(path), hash, segment.relative)
      open.remove(month)
    }
  }

  def publish(expectedRows: Long): Unit = {
    require(rows == expectedRows, "Monthly segment row conservation failed")
    closeRange()
    val manifest = ReportingSupport.writer(pending.toFile, "partitions.csv",
      Seq("ipid_partition", "lower_inclusive", "upper_exclusive", "fiscal_year", "calendar_month",
        "rows", "bytes", "sha256", "relative_path"))
    try receipts.result().foreach(values => ReportingSupport.row(manifest, values: _*))
    finally {
      val failed = manifest.checkError()
      manifest.close()
      require(!failed, "Monthly segment catalog write failed")
    }
    Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE)
  }

  def abort(): Unit = open.values.foreach(_.writer.close())
}

private[ledger] object MonthlyJournalSegments {
  def totalBytes(root: Path): Long = {
    val catalog = CSVParser.parse(root.resolve("partitions.csv").toFile, UTF_8,
      CSVFormat.DEFAULT.withFirstRecordAsHeader())
    try catalog.iterator().asScala.map(_.get("bytes").toLong).sum
    finally catalog.close()
  }

  /** Flag written to transExtensionIDDates when a PO source date before the fiscal year is posted in its first month. */
  val BackdatedPreFiscalYearFlag = "BACKDATE_PRE_FY_MOVED"

  /**
   * Interim PO rule until Phase 3 (docs/PHASE_3_BACKDATING_DESIGN.md section 4, option 2).
   * A PO source month before the fiscal year starts (July of fiscalYear - 1) is posted in that first month.
   * The source date itself stays in transTransDate. Dates inside or after the fiscal year are returned unchanged,
   * so a future-dated row still fails in [[month]] until Phase 3 holds and recycles it.
   * Returns (posting period, true when the period was moved).
   */
  def poPostingPeriod(period: String, fiscalYear: Int): (String, Boolean) =
    if (!period.matches("[0-9]{4}/[0-9]{2}")) (period, false)
    else {
      val source = YearMonth.of(period.take(4).toInt, period.takeRight(2).toInt)
      val start = YearMonth.of(fiscalYear - 1, 7)
      if (source.isBefore(start)) (f"${start.getYear}%04d/${start.getMonthValue}%02d", true) else (period, false)
    }

  def month(period: String, fiscalYear: Int): YearMonth = {
    require(period.matches("[0-9]{4}/[0-9]{2}"), s"Expected monthly posting period: $period")
    val encodedYear = period.take(4).toInt
    val month = period.takeRight(2).toInt
    val calendarYear = fiscalYear - (if (month >= 7) 1 else 0)
    // APA encodes the short fiscal year. PO encodes the calendar year.
    require(encodedYear == fiscalYear % 100 || encodedYear == calendarYear,
      s"Posting period $period is outside FY$fiscalYear")
    YearMonth.of(calendarYear, month)
  }
}
