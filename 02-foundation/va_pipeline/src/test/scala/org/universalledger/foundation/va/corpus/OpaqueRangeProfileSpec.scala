package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite

class OpaqueRangeProfileSpec extends AnyFunSuite {
  private def id(n: BigInt): String = {
    val digits = n.toString
    "v" + ("0" * (36 - digits.length)) + digits
  }

  test("equal-width ranges cover the whole ID space with exact integer cut points") {
    val space = BigInt(10).pow(36)
    val ranges = new OpaqueIdRanges(3)
    val first = (space + 2) / 3
    val second = (space * 2 + 2) / 3
    assert(ranges.lowerBounds == Vector(id(0), id(first), id(second)))
    assert(Vector(BigInt(0), first - 1, first, second - 1, second, space - 1)
      .map(n => ranges.partitionOf(id(n))) == Vector(0, 0, 1, 1, 2, 2))
    assert(new OpaqueIdRanges(1).partitionOf(id(space - 1)) == 0)
    intercept[IllegalArgumentException](ranges.partitionOf("0000000000"))
    intercept[IllegalArgumentException](ranges.partitionOf(id(1).replace('v', 'e')))
    intercept[IllegalArgumentException](ranges.partitionOf(id(1).dropRight(1) + "x"))
  }

  test("the profile conserves rows and counts a hot ID independently per source domain") {
    val ranges = new OpaqueIdRanges(2)
    val first = id(0)
    val second = id(1)
    val last = id(BigInt(10).pow(36) - 1)
    def row(id: String, source: String): String =
      (Vector(id, "0", "0", "journal", "1", "EVENT", source) ++ Vector.fill(32)("")).mkString(",")
    val input = Vector.fill(4)(row(first, "Payment Sys")) ++
      Vector(row(first, "PO Sys"), row(second, "Payment Sys"), row(last, "PO Sys"))
    val result = OpaqueRangeProfile.scan(input.iterator, ranges)
    assert(result == Vector(
      OpaqueRangeProfile.Result("PO Sys", 0, 1, 1, 1),
      OpaqueRangeProfile.Result("PO Sys", 1, 1, 1, 1),
      OpaqueRangeProfile.Result("Payment Sys", 0, 5, 2, 4),
      OpaqueRangeProfile.Result("Payment Sys", 1, 0, 0, 0)))
    assert(result.map(_.rows).sum == input.size)
    intercept[IllegalArgumentException](OpaqueRangeProfile.scan(input.reverseIterator, ranges))
  }
}
