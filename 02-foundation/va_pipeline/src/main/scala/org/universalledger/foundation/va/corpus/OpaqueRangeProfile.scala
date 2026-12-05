package org.universalledger.foundation.va.corpus

import java.io.File
import org.universalledger.foundation.va.ledger.LedgerApp
import scala.collection.mutable
import scala.io.Source

/** Fixed, contiguous intervals in the common opaque instrument ID space. */
final class OpaqueIdRanges(val count: Int) {
  require(count > 0, "Range count must be positive")

  private val width = 36
  private val space = BigInt(10).pow(width)
  val lowerBounds: Vector[String] = Vector.tabulate(count) { index =>
    val digits = ((BigInt(index) * space + count - 1) / count).toString
    "v" + ("0" * (width - digits.length)) + digits
  }

  def partitionOf(id: String): Int = {
    require(id.length == width + 1 && id.head == 'v' &&
      id.iterator.drop(1).forall(c => c >= '0' && c <= '9'), s"Expected common opaque instrument ID: $id")
    var lower = 0
    var upper = count
    while (lower + 1 < upper) {
      val middle = lower + (upper - lower) / 2
      if (id.compareTo(lowerBounds(middle)) >= 0) lower = middle
      else upper = middle
    }
    lower
  }
}

/** Pre-partition sizing diagnostic over a committed instrument-ordered journal. */
object OpaqueRangeProfile {
  final case class Result(sourceSystem: String, range: Int, rows: Long, ids: Long, largestIdRows: Long)

  private final class Counts {
    var rows = 0L
    var ids = 0L
    var largestIdRows = 0L

    def add(groupRows: Long): Unit = {
      rows += groupRows
      ids += 1
      largestIdRows = largestIdRows.max(groupRows)
    }
  }

  def scan(lines: Iterator[String], ranges: OpaqueIdRanges): Vector[Result] = {
    val totals = mutable.Map.empty[(String, Int), Counts]
    val sources = mutable.Set.empty[String]
    val group = mutable.Map.empty[String, Long]
    var currentId = ""
    var currentRange = 0

    def finishGroup(): Unit = {
      group.foreach { case (source, rows) =>
        totals.getOrElseUpdate((source, currentRange), new Counts).add(rows)
      }
      group.clear()
    }

    lines.zipWithIndex.foreach { case (line, index) =>
      val fields = line.split(",", 8)
      require(fields.length == 8 && fields(6).nonEmpty, s"Missing SJE source system on row ${index + 1}")
      val id = fields(0)
      if (id != currentId || group.isEmpty) {
        require(currentId.compareTo(id) <= 0, s"Journal instrument order decreased on row ${index + 1}")
        finishGroup()
        currentRange = ranges.partitionOf(id)
        currentId = id
      }
      val source = fields(6)
      sources += source
      group(source) = group.getOrElse(source, 0L) + 1
    }
    finishGroup()

    sources.toVector.sorted.flatMap { source =>
      ranges.lowerBounds.indices.map { index =>
        totals.get((source, index)) match {
          case Some(counts) => Result(source, index, counts.rows, counts.ids, counts.largestIdRows)
          case None => Result(source, index, 0, 0, 0)
        }
      }
    }
  }

  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val ranges = new OpaqueIdRanges(params("ranges").toInt)
    val file = new File(params("journal"))
    val input = Source.fromFile(file, "UTF-8")
    val results = try scan(input.getLines(), ranges) finally input.close()
    println("source_system,range,lower_inclusive,upper_exclusive,rows,distinct_ids,largest_id_rows")
    results.foreach { result =>
      val upper = ranges.lowerBounds.lift(result.range + 1).getOrElse("")
      println(Seq(result.sourceSystem, result.range, ranges.lowerBounds(result.range), upper,
        result.rows, result.ids, result.largestIdRows).mkString(","))
    }
  }
}
