package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.US_ASCII
import java.nio.file.{Files, Path}
import java.security.MessageDigest

private[ledger] object PartitionChecksum {
  def sidecar(path: Path): Path = path.resolveSibling(path.getFileName.toString + ".sha256")

  def expected(path: Path): String = {
    val receipt = sidecar(path)
    require(Files.isRegularFile(receipt) && Files.size(receipt) == 65, s"Missing or invalid checksum receipt: $receipt")
    val content = new String(Files.readAllBytes(receipt), US_ASCII)
    require(content.matches("[0-9a-f]{64}\n"), s"Invalid checksum receipt: $receipt")
    content.substring(0, 64)
  }

  /** Time digest work separately from stream I/O and record processing. */
  final class TimedSha256 extends MessageDigest("SHA-256") {
    private val delegate = MessageDigest.getInstance("SHA-256")
    private var elapsed = 0L
    def nanos: Long = elapsed

    override def engineUpdate(byte: Byte): Unit = {
      val start = System.nanoTime()
      delegate.update(byte)
      elapsed += System.nanoTime() - start
    }

    override def engineUpdate(bytes: Array[Byte], offset: Int, length: Int): Unit = {
      val start = System.nanoTime()
      delegate.update(bytes, offset, length)
      elapsed += System.nanoTime() - start
    }

    override def engineDigest(): Array[Byte] = {
      val start = System.nanoTime()
      val result = delegate.digest()
      elapsed += System.nanoTime() - start
      result
    }

    override def engineReset(): Unit = {
      delegate.reset()
      elapsed = 0L
    }

    def hex(): String = digest().map(byte => f"${byte & 255}%02x").mkString
  }
}
