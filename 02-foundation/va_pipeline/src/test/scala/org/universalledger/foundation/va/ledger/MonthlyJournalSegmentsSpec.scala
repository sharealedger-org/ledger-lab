package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.security.MessageDigest
import java.time.YearMonth
import org.scalatest.funsuite.AnyFunSuite
import scala.collection.JavaConverters._

class MonthlyJournalSegmentsSpec extends AnyFunSuite {
  private def journal(id: String, period: String, amount: String): String = {
    val fields = Array.fill(39)("")
    fields(0) = "v" + id * 36
    fields(22) = period
    fields(25) = amount
    fields.mkString(",")
  }

  test("final merge sink preserves month and IPID ordering with signed rows and matching checksums") {
    val root = Files.createTempDirectory("monthly-journal")
    try {
      val segments = root.resolve("segments")
      val sink = new MonthlyJournalSegments(segments, 2036, 2)
      val early = journal("1", "0036/07", "7.01")
      val offset = journal("1", "2035/07", "-7.01")
      val later = journal("8", "2036/01", "9")
      Vector(early, offset, later).foreach(sink.append)
      assert(!Files.exists(segments))
      sink.publish(3)
      val july = segments.resolve("0/2035-07/FY36/SortedJEFY36merged.csv")
      val january = segments.resolve("1/2036-01/FY36/SortedJEFY36merged.csv")
      assert(Files.readAllLines(july, UTF_8).asScala.toVector == Vector(early, offset))
      assert(Files.readAllLines(january, UTF_8).asScala.toVector == Vector(later))
      for (path <- Seq(july, january)) {
        val expected = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))
          .map(byte => f"${byte & 255}%02x").mkString
        assert(PartitionChecksum.expected(path) == expected)
      }
      assert(MonthlyJournalSegments.totalBytes(segments) == Files.size(july) + Files.size(january))
    } finally {
      val paths = Files.walk(root)
      try paths.iterator().asScala.toVector.reverse.foreach(Files.delete)
      finally paths.close()
    }
  }

  test("fiscal and calendar periods normalize to the same month and reject fiscal-year drift") {
    assert(MonthlyJournalSegments.month("0036/07", 2036) == YearMonth.of(2035, 7))
    assert(MonthlyJournalSegments.month("2035/07", 2036) == YearMonth.of(2035, 7))
    intercept[IllegalArgumentException](MonthlyJournalSegments.month("2036/07", 2036))
    intercept[IllegalArgumentException](MonthlyJournalSegments.month("2036", 2036))
  }
}
