package org.universalledger.foundation.va.ledger

import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite

/** Pivot-theorem fixture: one posting read, three arms, CAR rounds, controls with failing counterparts. */
class PivotTheoremFixtureSpec extends AnyFunSuite {
  private def withDir(f: Path => Unit): Unit = {
    val dir = Files.createTempDirectory(Paths.get("../../session-run.tmp"), "pivot-")
    try f(dir) finally {
      def remove(file: java.io.File): Unit = { if (file.isDirectory) file.listFiles().foreach(remove); Files.delete(file.toPath) }
      remove(dir.toFile)
    }
  }

  test("every round: GL cannot answer, IL and subledger-by-join answer, all match the oracle, with one SJE read") {
    withDir { dir =>
      val result = PivotTheoremFixture.run(dir.toFile, PivotTheoremFixture.Config(vendors = 60, pairs = 3000))
      assert(result.journalOpens == 1)
      assert(result.tie.endsWith("status=PASS"))
      val byRound = result.lines.filter(_.round > 0)
      assert(byRound.map(_.round).distinct.sorted == Vector(1, 2, 3, 4))
      assert(byRound.filter(_.arm == "GL").forall(!_.canAnswer))
      assert(byRound.filter(_.arm == "IL").forall(_.canAnswer))
      // Agency-by-attribute: the vendor-keyed subledger holds no agency, so it cannot answer; attribute-only it can.
      assert(byRound.filter(l => l.arm == "SUB" && l.question == "Qa").forall(_.canAnswer))
      assert(byRound.filter(l => l.arm == "SUB" && l.question == "Qb").forall(!_.canAnswer))
      // The GL's only route is a rebuild from the SJEs: one more read per question, with a wider key.
      val rebuilds = byRound.filter(_.arm == "GL_EMBEDDED_KEY_REBUILD")
      assert(rebuilds.size == 8 && rebuilds.forall(_.sjeReadsAdded == 1))
      assert(rebuilds.forall(_.verdict == "REBUILT_MATCHES_ORACLE"))
      assert(byRound.filter(_.arm == "IL").forall(_.sjeReadsAdded == 0))
      // The wider key grows with each round of attributes.
      val qa = rebuilds.filter(_.question == "Qa").sortBy(_.round).map(_.rows)
      assert(qa == qa.sorted && qa.last > qa.head)
      assert(Files.isRegularFile(dir.resolve("pivot_report.csv")))
    }
  }

  test("an arm answers only if its key holds each dimension or carries IPID for a CAR attribute") {
    import PivotTheoremFixture.canAnswer
    val gl = Set("agency", "nominal", "fund", "object", "period", "dir")
    assert(canAnswer(gl, Seq("agency", "fund")))
    assert(!canAnswer(gl, Seq("instGeoRegion")))
    assert(canAnswer(Set("ipid", "period"), Seq("instGeoRegion", "instSizeTier")))
    assert(!canAnswer(Set("ipid", "period"), Seq("agency", "instGeoRegion")))
  }

  test("key refinement passes when the GL equals the IL projection and must fail when it does not") {
    val il = Map((Vector("A1", "EXP1", "F1", "060", "0014/07"), "D") -> BigDecimal(50),
      (Vector("A1", "EXP1", "F1", "060", "0014/08"), "D") -> BigDecimal(7))
    PivotTheoremFixture.refinementCheck(il, il)
    val wrongAmount = il.updated(il.keys.head, BigDecimal("50.01"))
    assert(intercept[IllegalArgumentException](PivotTheoremFixture.refinementCheck(il, wrongAmount)).getMessage.contains("Key refinement failed"))
    assert(intercept[IllegalArgumentException](PivotTheoremFixture.refinementCheck(il, il - il.keys.head)).getMessage.contains("Key refinement failed"))
  }

  test("an answer that differs from the oracle by one cent or one cell is rejected") {
    import PivotTheoremFixture.sameAnswer
    val a = Map(Vector("SE") -> BigDecimal("10.00"), Vector("NE") -> BigDecimal("5.5"))
    assert(sameAnswer(a, Map(Vector("SE") -> BigDecimal("10"), Vector("NE") -> BigDecimal("5.50"))))
    assert(!sameAnswer(a, a.updated(Vector("SE"), BigDecimal("10.01"))))
    assert(!sameAnswer(a, a - Vector("NE")))
  }
}
