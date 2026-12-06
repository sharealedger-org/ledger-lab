package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Paths}
import java.security.DigestInputStream
import java.time.YearMonth
import org.apache.commons.csv.{CSVFormat, CSVParser}
import org.universalledger.foundation.va.corpus.OpaqueIdRanges
import scala.collection.JavaConverters._
import scala.io.Source

/** Evaluate a filter-and-sum request over one range, retaining its delivery cost and coverage. */
object CcpRequest {
  private val journalColumns = Map("ipid" -> 0, "contract_id" -> 1, "commitment_id" -> 2,
    "journal_id" -> 3, "journal_line" -> 4, "event" -> 5, "source_system" -> 6,
    "agency" -> 12, "fund" -> 13, "project" -> 14, "account" -> 16, "source_currency" -> 18,
    "posting_period" -> 22, "transaction_date" -> 24, "signed_amount" -> 25,
    "unit_of_measure" -> 26, "unit_price" -> 27, "quantity" -> 28, "rule_set" -> 29, "rule" -> 30, "direction" -> 31,
    "rule_version_ref" -> 34, "source_locator" -> 35)

  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val out = new File(params("outPath"))
    require(out.isDirectory)
    if (params.contains("combineRanges")) {
      combine(out, params("combineRanges").toInt)
      return
    }
    val measure = params("measure")
    val allowedMeasures = Set("signed_amount", "quantity", "count")
    require(allowedMeasures(measure), s"Unknown request measure: $measure")
    val raw = CSVParser.parse(new File(params("filters")), UTF_8, CSVFormat.DEFAULT.withFirstRecordAsHeader())
    val filters = try {
      require(raw.getHeaderNames.asScala.toVector == Vector("column", "value"), "Invalid request filter schema")
      raw.iterator().asScala.map(row => row.get("column") -> row.get("value")).toVector
    } finally raw.close()
    require(filters.forall { case (column, _) => journalColumns.contains(column) }, "Unknown request filter column")
    require(filters.map(_._1).distinct.size == filters.size, "Duplicate request filter column")
    val range = params("ipidPartition").toInt
    val ranges = new OpaqueIdRanges(params("rangeCount").toInt)
    require(range >= 0 && range < ranges.count)
    val pruned = filters.find(_._1 == "ipid").exists { case (_, id) => ranges.partitionOf(id) != range }
    val unit = if (measure == "signed_amount") Seq("source_currency")
      else if (measure == "quantity") Seq("unit_of_measure") else Seq.empty
    val required = filters.map(_._1).toSet ++ (if (measure == "count") Set.empty[String] else Set(measure)) ++ unit
    var opens = 0L
    var scanned = 0L
    var matched = 0L
    var total = BigDecimal(0)
    var resultUnit = ""
    def accept(value: String => String): Unit = {
      scanned += 1
      if (filters.forall { case (column, expected) => value(column) == expected }) {
        unit.foreach { column =>
          val observed = value(column)
          require(matched == 0 || observed == resultUnit, "Request combines unlike units")
          resultUnit = observed
        }
        matched += 1
        total += (if (measure == "count") BigDecimal(1) else BigDecimal(value(measure).trim))
      }
    }
    val started = System.nanoTime()
    val served = !pruned && params.get("retained").exists { path =>
      val input = CSVParser.parse(new File(path), UTF_8, CSVFormat.DEFAULT.withFirstRecordAsHeader())
      opens += 1
      try {
        val available = required.subsetOf(input.getHeaderNames.asScala.toSet)
        if (available) input.iterator().asScala.foreach(row => accept(row.get(_: String)))
        available
      } finally input.close()
    }
    val route = if (pruned) "pruned_range"
    else if (served) {
      "retained_product"
    } else {
      params.get("replayCatalogs") match {
        case None => "requires_replay"
        case Some(catalogs) =>
          val delivery = params.getOrElse("replayRoute", "source_replay")
          require(Set("source_replay", "retained_journal")(delivery), "Invalid journal delivery route")
          val from = YearMonth.parse(params("fromMonth"))
          val until = YearMonth.parse(params("untilMonth"))
          val segments = catalogs.split(",").toVector.flatMap(p => MonthlySegmentPosting.catalog(Paths.get(p)))
            .filter(s => s.range == range && !s.month.isBefore(from) && s.month.isBefore(until))
          require(segments.map(_.month).distinct.size == segments.size, "Duplicate replay month")
          segments.foreach { segment =>
            val path = segment.journal
            require(Files.size(path) == segment.bytes)
            val digest = new PartitionChecksum.TimedSha256
            val stream = new DigestInputStream(Files.newInputStream(path), digest)
            val rows = Source.fromInputStream(stream, "UTF-8")
            opens += 1
            try rows.getLines().foreach { line =>
              val fields = line.split(",", -1)
              require(fields.length == 39)
              accept(column => fields(journalColumns(column)))
            } finally rows.close()
            require(digest.hex() == segment.digest, s"Replay journal checksum failed: $path")
          }
          delivery
      }
    }
    val receipt = ReportingSupport.writer(out, "request_result.csv",
      Seq("route", "measure", "unit", "opens", "rows_read", "rows_matched", "value", "elapsed_nanos"))
    try ReportingSupport.row(receipt, route, measure, resultUnit, opens, scanned, matched,
      if (route == "requires_replay") "" else total.bigDecimal.stripTrailingZeros.toPlainString, System.nanoTime() - started)
    finally org.universalledger.foundation.va.corpus.PhaseTwoCorpus.close(receipt)
  }

  private def combine(out: File, ranges: Int): Unit = {
    require(ranges >= 1 && ranges <= 64)
    val rows = (0 until ranges).map { range =>
      val in = CSVParser.parse(new File(out, s"$range/request_result.csv"), UTF_8,
        CSVFormat.DEFAULT.withFirstRecordAsHeader())
      try {
        val records = in.getRecords
        require(records.size() == 1, s"Missing result for IPID range $range")
        records.get(0).toMap.asScala.toMap
      } finally in.close()
    }
    val active = rows.filter(_("route") != "pruned_range")
    require(active.nonEmpty, "Request has no active IPID range")
    val route = active.head("route")
    val measure = active.head("measure")
    require(active.forall(r => r("route") == route && r("measure") == measure))
    val units = rows.map(_("unit")).filter(_.nonEmpty).distinct
    require(units.size <= 1, "Request combines unlike units across ranges")
    def sum(column: String): BigDecimal = rows.map(r => BigDecimal(r(column))).sum
    val receipt = ReportingSupport.writer(out, "request_result.csv",
      Seq("route", "measure", "unit", "opens", "rows_read", "rows_matched", "value"))
    try ReportingSupport.row(receipt, route, measure, units.headOption.getOrElse(""), sum("opens"),
      sum("rows_read"), sum("rows_matched"),
      if (route == "requires_replay") "" else sum("value").bigDecimal.stripTrailingZeros.toPlainString)
    finally org.universalledger.foundation.va.corpus.PhaseTwoCorpus.close(receipt)
  }
}
