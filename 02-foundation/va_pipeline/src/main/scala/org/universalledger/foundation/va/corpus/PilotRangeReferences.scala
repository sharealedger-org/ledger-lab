package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import org.universalledger.foundation.va.ledger.ReportingSupport

/** Additional range-local destinations on the existing reference producers. */
private[corpus] object PilotRangeReferences {
  val RangeCount = 8
  private val names = Vector("VendorMaster.csv", "ContractDimension.csv", "RemitterDimension.csv", "synthetic_assignments.csv")

  def enabled(root: File): Boolean =
    PhaseTwoCorpus.config(new File(root, "config.csv")).pilotFinancialDomains

  final class Writers(root: File, name: String, header: Seq[String], enabled: Boolean) extends AutoCloseable {
    private val ranges = new OpaqueIdRanges(RangeCount)
    private val outputs: Vector[PrintWriter] = if (!enabled) Vector.empty else {
      Vector.tabulate(RangeCount) { index =>
        val dir = new File(root, s"range_references/$index")
        require(dir.isDirectory || dir.mkdirs())
        ReportingSupport.writer(dir, name, header)
      }
    }
    def row(fields: Any*): Unit = if (outputs.nonEmpty)
      ReportingSupport.row(outputs(ranges.partitionOf(fields.head.toString)), fields: _*)
    override def close(): Unit = outputs.foreach(PhaseTwoCorpus.close)
  }

  def writePlan(attempt: File): Unit = {
    val plan = new PrintWriter(new File(attempt, "range_references.tsv"), "UTF-8")
    try {
      (0 until RangeCount).foreach { range =>
        val paths = names.map(name => s"range_references/$range/$name")
        plan.println((Vector(range.toString, "-") ++ paths).mkString("\t"))
      }
    } finally PhaseTwoCorpus.close(plan)
  }
}
