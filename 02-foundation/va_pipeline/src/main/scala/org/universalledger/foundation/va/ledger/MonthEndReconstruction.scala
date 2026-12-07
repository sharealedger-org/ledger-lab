package org.universalledger.foundation.va.ledger

import java.nio.file.{Files, Paths, StandardCopyOption}
import java.security.DigestInputStream
import java.time.YearMonth
import org.universalledger.foundation.va.corpus.OpaqueIdRanges
import scala.io.Source

/** Reconstruct monthly closes from ordered, checksummed segments without a movement ledger. */
object MonthEndReconstruction {
  def main(args: Array[String]): Unit = {
    val p = LedgerApp.parseArgs(args)
    val range = p("ipidPartition").toInt
    val ranges = new OpaqueIdRanges(p("rangeCount").toInt)
    val from = YearMonth.parse(p("fromMonth"))
    val until = YearMonth.parse(p("untilMonth"))
    require(range >= 0 && range < ranges.count && from.isBefore(until))
    val roots = p("catalogRoots").split(",").toVector.map(path => Paths.get(path).toRealPath())
    require(roots.nonEmpty && roots.distinct.size == roots.size)
    val selected = roots.flatMap(MonthlySegmentPosting.catalog)
      .filter(s => s.range == range && !s.month.isBefore(from) && s.month.isBefore(until))
    require(selected.map(_.month).distinct.size == selected.size, "Duplicate month-end input")
    val byMonth = selected.map(segment => segment.month -> segment).toMap
    val out = Paths.get(p("outPath"))
    val pending = out.resolveSibling(out.getFileName.toString + ".attempt")
    require(!Files.exists(out))
    Files.createDirectory(pending)
    var prior = Option.empty[java.nio.file.Path]
    var rows = 0L
    var bytes = 0L
    var month = from
    while (month.isBefore(until)) {
      val period = Files.createDirectory(pending.resolve(month.toString))
      val target = period.resolve("monthly_close.csv")
      val close = new MonthlyClosingState(target, prior)
      try {
        byMonth.get(month).foreach { segment =>
          val journal = segment.journal
          require(Files.size(journal) == segment.bytes && PartitionChecksum.expected(journal) == segment.digest,
            s"Month-end journal receipt mismatch: $journal")
          val digest = new PartitionChecksum.TimedSha256
          val source = Source.fromInputStream(new DigestInputStream(Files.newInputStream(journal), digest), "UTF-8")
          var previousKey = ""
          try source.getLines().foreach { row =>
            val fields = row.split(",", -1)
            require(fields.length == 39 && ranges.partitionOf(fields(0)) == range)
            require(MonthlyJournalSegments.month(fields(22), ReportingSupport.fiscalYear(fields(22))) == month)
            require(fields(31) == "D" || fields(31) == "O")
            val key = ExpandedInstrumentLedger.KeyColumns.map(fields)
            val order = key.mkString("\u0000")
            require(order >= previousKey, "Month-end journal key order failed")
            previousKey = order
            close.periodMovement(key, BigDecimal(fields(25), java.math.MathContext.UNLIMITED))
            rows += 1
          } finally source.close()
          require(digest.hex() == segment.digest, s"Month-end journal checksum mismatch: $journal")
          bytes += segment.bytes
        }
        close.finish()
      } finally close.close()
      prior = Some(target)
      month = month.plusMonths(1)
    }
    Files.move(pending, out, StandardCopyOption.ATOMIC_MOVE)
    println(s"MONTH_END range=$range journal_opens=${selected.size} journal_rows=$rows journal_bytes=$bytes")
  }
}
