package org.universalledger.foundation.va.ledger

import java.io.{BufferedInputStream, File, InputStreamReader}
import java.math.MathContext
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, StandardCopyOption}
import java.security.DigestInputStream
import org.apache.commons.csv.{CSVFormat, CSVParser}
import scala.collection.JavaConverters._
import scala.collection.mutable

/** Read committed expanded IL rows once for the movement control view and integrity check. */
private[ledger] object ExpandedLedgerControlView {
  private final class Totals {
    var ledgerRows = 0L
    var movementRows = 0L
    var opening = BigDecimal(0, MathContext.UNLIMITED)
    var movement = BigDecimal(0, MathContext.UNLIMITED)
    var closing = BigDecimal(0, MathContext.UNLIMITED)

    def add(fields: Vector[String]): Unit = {
      ledgerRows += 1
      movementRows += fields(21).toLong + fields(33).toLong
      opening += BigDecimal(fields(18), MathContext.UNLIMITED)
      movement += BigDecimal(fields(19), MathContext.UNLIMITED)
      closing += BigDecimal(fields(20), MathContext.UNLIMITED)
    }
  }

  final class PeriodTotals {
    private val totals = mutable.Map.empty[(String, String), Totals]

    def add(fields: Vector[String]): Unit =
      totals.getOrElseUpdate((fields(17), fields(15)), new Totals).add(fields)

    def write(out: File): Unit = {
      import ReportingSupport._
      val view = writer(out, "ledger_period_controls.csv",
        Seq("posting_period", "target_currency", "ledger_rows", "movement_rows", "opening", "movement", "closing", "delta", "status"))
      try totals.toVector.sortBy(_._1).foreach { case ((period, currency), t) =>
        val delta = t.closing - t.opening - t.movement
        row(view, period, currency, t.ledgerRows, t.movementRows, t.opening, t.movement, t.closing,
          delta, if (delta == 0) "PASS" else "FAIL")
      } finally {
        view.flush()
        val failedWrite = view.checkError()
        view.close()
        require(!failedWrite, "Could not write ledger period controls")
      }
      require(totals.values.forall(t => t.closing == t.opening + t.movement),
        s"Expanded ledger period totals failed reconciliation. See $out/ledger_period_controls.csv")
    }
  }

  def apply(params: Map[String, String]): Unit = {
    import ReportingSupport._
    val inputDirs = params("inPaths").split(",", -1).map(path => new File(path).getCanonicalFile)
    require(inputDirs.nonEmpty && inputDirs.forall(_.isDirectory), "Expected committed ledger input directories")
    val ledgers = inputDirs.toVector.flatMap(_.listFiles().filter(f => f.isFile && f.getName.matches("LDGR[0-9]{4}\\.csv")))
      .map(_.getCanonicalFile).sortBy(_.getPath)
    require(ledgers.nonEmpty && ledgers.distinct == ledgers, "Expected distinct expanded IL partitions")
    val target = new File(params("outPath")).getCanonicalFile
    val attempt = new File(target.getPath + ".attempt")
    require(!target.exists() && !attempt.exists() && attempt.mkdirs(), "Expected a fresh expanded IL control output")

    val totals = new PeriodTotals
    val checks = writer(attempt, "ledger_checksum_controls.csv",
      Seq("partition", "rows", "expected_sha256", "observed_sha256", "read_hash_nanos", "status"))
    var failures = 0
    try ledgers.foreach { ledger =>
      val expected = PartitionChecksum.expected(ledger.toPath)
      val digest = new PartitionChecksum.TimedSha256
      val reader = new InputStreamReader(new DigestInputStream(
        new BufferedInputStream(Files.newInputStream(ledger.toPath), 65536), digest), UTF_8)
      val parser = new CSVParser(reader, CSVFormat.RFC4180)
      var rows = 0L
      try {
        val records = parser.iterator()
        require(records.hasNext && records.next().iterator().asScala.toVector == ExpandedInstrumentLedger.Header,
          s"Unexpected expanded ledger schema: $ledger")
        while (records.hasNext) {
          val fields = records.next().iterator().asScala.toVector
          require(fields.size == ExpandedInstrumentLedger.Header.size, s"Expanded ledger width changed: $ledger")
          totals.add(fields)
          rows += 1
        }
      } finally parser.close()
      val observed = digest.hex()
      val matches = expected == observed
      row(checks, ledger.getPath, rows, expected, observed, digest.nanos, if (matches) "PASS" else "FAIL")
      if (!matches) failures += 1
    } finally {
      checks.flush()
      val failedWrite = checks.checkError()
      checks.close()
      require(!failedWrite, "Could not write ledger checksum controls")
    }
    require(failures == 0, s"$failures ledger checksum mismatches. See $attempt/ledger_checksum_controls.csv")

    totals.write(attempt)
    Files.write(attempt.toPath.resolve("REPORT_COMPLETE"), "expanded_il_controls_passed\n".getBytes(UTF_8))
    Files.move(attempt.toPath, target.toPath, StandardCopyOption.ATOMIC_MOVE)
    println(s"RESULT step=5v profile=expanded-il-controls rc=0 partitions=${ledgers.size}")
  }
}
