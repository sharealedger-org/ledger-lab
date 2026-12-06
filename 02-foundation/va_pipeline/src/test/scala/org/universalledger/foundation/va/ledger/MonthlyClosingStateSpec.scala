package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite
import scala.collection.JavaConverters._

class MonthlyClosingStateSpec extends AnyFunSuite {
  test("the next monthly posting carries untouched accounts and rejects a corrupted prior receipt") {
    val dir = Files.createTempDirectory("monthly-close")
    try {
      val first = dir.resolve("first.csv")
      val next = dir.resolve("next.csv")
      val seed = new MonthlyClosingState(first, None)
      try {
        seed.periodMovement(Vector("a", "2031/06"), BigDecimal("10.25"))
        seed.periodMovement(Vector("b", "2031/06"), BigDecimal("-10.25"))
        seed.finish()
      } finally seed.close()
      val step = new MonthlyClosingState(next, Some(first))
      try {
        step.periodMovement(Vector("a", "2032/07"), BigDecimal("-2.00"))
        step.periodMovement(Vector("c", "2032/07"), BigDecimal("2.00"))
        step.finish()
      } finally step.close()
      val values = Files.readAllLines(next, UTF_8).asScala.drop(1).map { line =>
        val parts = line.split(",")
        ReportingSupport.unkey(parts.head).head -> parts.tail.map(BigDecimal(_)).toVector
      }.toMap
      assert(values == Map(
        "a" -> Vector(BigDecimal("10.25"), BigDecimal("-2.00"), BigDecimal("8.25")),
        "b" -> Vector(BigDecimal("-10.25"), BigDecimal(0), BigDecimal("-10.25")),
        "c" -> Vector(BigDecimal(0), BigDecimal("2.00"), BigDecimal("2.00"))))
      Files.write(PartitionChecksum.sidecar(first), (("0" * 64) + "\n").getBytes(UTF_8))
      val rejected = dir.resolve("rejected.csv")
      val bad = new MonthlyClosingState(rejected, Some(first))
      try intercept[IllegalArgumentException](bad.finish())
      finally bad.close()
      assert(!Files.exists(PartitionChecksum.sidecar(rejected)))
    } finally {
      val paths = Files.walk(dir)
      try paths.iterator().asScala.toVector.reverse.foreach(Files.delete)
      finally paths.close()
    }
  }
}
