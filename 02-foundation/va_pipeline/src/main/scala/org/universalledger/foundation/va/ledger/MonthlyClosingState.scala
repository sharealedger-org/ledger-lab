package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, OutputStreamWriter}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import java.security.{DigestInputStream, DigestOutputStream}
import scala.io.Source

/** Merge the ordered posting exit with the preceding close, within one IPID lane. */
private[ledger] final class MonthlyClosingState(target: Path, previous: Option[Path])
    extends post.Observer with AutoCloseable {
  private val header = "encoded_ledger_key,opening_amount,movement_amount,closing_amount"
  private val readDigest = new PartitionChecksum.TimedSha256
  private val expected = previous.map(PartitionChecksum.expected)
  private val input = previous.map(path =>
    Source.fromInputStream(new DigestInputStream(Files.newInputStream(path), readDigest), "UTF-8"))
  private val old = input.map { source =>
    val lines = source.getLines()
    require(lines.hasNext && lines.next() == header, "Invalid opening-state schema")
    lines.map { line =>
      val fields = line.split(",", -1)
      require(fields.length == 4, "Invalid opening-state record")
      val (opening, movement, closing) = (BigDecimal(fields(1)), BigDecimal(fields(2)), BigDecimal(fields(3)))
      require(opening + movement == closing, "Opening-state control failed")
      ReportingSupport.unkey(fields(0)) -> closing
    }.buffered
  }.getOrElse(Iterator.empty.buffered: BufferedIterator[(Vector[String], BigDecimal)])
  private val writeDigest = new PartitionChecksum.TimedSha256
  private val writer = new BufferedWriter(new OutputStreamWriter(
    new DigestOutputStream(Files.newOutputStream(target), writeDigest), UTF_8))
  writer.write(header + "\n")
  private var current = Vector.empty[String]
  private var movement = BigDecimal(0)
  private var written = ""
  private var rows = 0L

  private def ordered(key: Vector[String]): String = key.mkString("\u0000")
  private def emit(key: Vector[String], opening: BigDecimal, delta: BigDecimal): Unit = {
    val order = ordered(key)
    require(written.compareTo(order) < 0, "Monthly close key order or uniqueness failed")
    writer.write(ReportingSupport.csv(Seq(ReportingSupport.key(key), opening, delta, opening + delta)))
    writer.write('\n')
    written = order
    rows += 1
  }

  private def drainMovement(): Unit = if (current.nonEmpty) {
    val order = ordered(current)
    while (old.hasNext && ordered(old.head._1).compareTo(order) < 0) {
      val (key, opening) = old.next()
      emit(key, opening, BigDecimal(0))
    }
    val opening = if (old.hasNext && old.head._1 == current) old.next()._2 else BigDecimal(0)
    emit(current, opening, movement)
  }

  override def journal(columns: Array[String]): Unit = ()
  override def balance(): Unit = ()
  override def periodMovement(key: Vector[String], amount: BigDecimal): Unit = {
    val account = key.dropRight(1)
    if (account != current) {
      drainMovement()
      current = account
      movement = BigDecimal(0)
    }
    movement += amount
  }

  def finish(): Unit = {
    drainMovement()
    old.foreach { case (key, opening) => emit(key, opening, BigDecimal(0)) }
    expected.foreach(hash => require(readDigest.hex() == hash, "Prior monthly close checksum mismatch"))
    writer.flush()
    Files.write(PartitionChecksum.sidecar(target), (writeDigest.hex() + "\n").getBytes(UTF_8))
    println(s"MONTHLY_CLOSE rows=$rows prior_state_opens=${previous.size}")
  }

  override def close(): Unit = try writer.close() finally input.foreach(_.close())
}
