package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.security.MessageDigest
import org.universalledger.foundation.va.ledger.ReportingSupport

/** Order-independent conservation evidence between validation at the adapter and posting.
  * Count plus four modular SHA-256 word sums bind the multiset of complete SJE rows.
  */
object SourcePairReceipts {
  val Ready = "SOURCE_PAIR_CONTROL_READY"
  private val families = Vector("EXP", "REV", "PO")
  private def receipt(out: File, family: String): File =
    new File(out, s"source_pair_$family.receipt")

  final class Totals {
    private val digest = MessageDigest.getInstance("SHA-256")
    private val words = new Array[Long](4)
    private var rows = 0L
    def accept(line: String): Unit = {
      val hash = ByteBuffer.wrap(digest.digest(line.getBytes(UTF_8)))
      words.indices.foreach(i => words(i) += hash.getLong())
      rows += 1
    }
    def count: Long = rows
    private def values: Vector[Long] = rows +: words.toVector
    def write(out: File, family: String, sourceRows: Long): Unit = {
      require(rows == 2 * sourceRows, s"Incomplete $family source-pair validation")
      Files.write(receipt(out, family).toPath, (values.mkString(",") + "\n").getBytes(UTF_8))
    }
    def verify(out: File): Unit = {
      val expected = families.map { family =>
        val fields = new String(Files.readAllBytes(receipt(out, family).toPath), UTF_8).trim.split(",", -1).map(_.toLong)
        require(fields.length == 5 && fields.head >= 0 && fields.head % 2 == 0, s"Invalid $family source receipt")
        fields
      }.transpose.map(_.sum)
      require(values == expected, "Posted journal differs from the validated source pairs")
      Files.write(new File(out, "INLINE_FINANCIAL_CHECK_COMPLETE").toPath, (rows.toString + "\n").getBytes(UTF_8))
    }
  }

  def finishCorpus(input: File, output: File, out: File): Unit = {
    val config = PhaseTwoCorpus.config(new File(input, "config.csv"))
    val years = (config.first to config.last).map { year => new File(output, s"FY${year.toString.takeRight(2)}") }
    val rows = years.map { dir =>
      new String(Files.readAllBytes(new File(dir, "INLINE_FINANCIAL_CHECK_COMPLETE").toPath), UTF_8).trim.toLong
    }.sum
    val sources = PhaseTwoCheck.cardinality(input, "financial_sources")
    require(rows == 2 * sources, "Inline validation does not cover the complete source manifest")
    require(!out.exists() && out.mkdirs(), s"Financial controls output already exists: $out")
    val checks = ReportingSupport.writer(out, "financial_checks.csv", Seq("check", "expected", "actual", "status"))
    try {
      ReportingSupport.row(checks, "source_pairs_balanced_lineage_date_rule", sources, rows / 2, "PASS")
      ReportingSupport.row(checks, "sje_rows", sources * 2, rows, "PASS")
    } finally PhaseTwoCorpus.close(checks)
    val envelopes = years.map(dir => Files.readAllLines(new File(dir, "generation_balance_controls.csv").toPath, UTF_8))
    require(envelopes.forall(lines => lines.size() == 4 && lines.get(0) == envelopes.head.get(0)), "Incomplete annual controls")
    val writer = Files.newBufferedWriter(new File(out, "generation_balance_controls.csv").toPath, UTF_8)
    try {
      writer.write(envelopes.head.get(0)); writer.newLine()
      envelopes.foreach { lines => (1 to 3).foreach { i =>
        val line = lines.get(i)
        require(line.endsWith(",PASS") || line.endsWith(",\"PASS\""), "Annual envelope failed")
        writer.write(line); writer.newLine()
      }}
    } finally writer.close()
    val unattributed = years.map(dir => Files.readAllLines(new File(dir, "unattributed_control_totals.csv").toPath, UTF_8))
    require(unattributed.forall(lines => !lines.isEmpty && lines.get(0) == unattributed.head.get(0)),
      "Incomplete unattributed controls")
    val totals = Files.newBufferedWriter(new File(out, "unattributed_control_totals.csv").toPath, UTF_8)
    try {
      totals.write(unattributed.head.get(0)); totals.newLine()
      unattributed.foreach(lines => (1 until lines.size()).foreach { i =>
        totals.write(lines.get(i)); totals.newLine()
      })
    } finally totals.close()
    Files.write(new File(out, "FINANCIAL_CHECK_COMPLETE").toPath, "PASS\n".getBytes(UTF_8))
  }
}
