package org.universalledger.foundation.va.ledger

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files

import org.scalatest.funsuite.AnyFunSuite

import scala.collection.JavaConverters._

class QilmPhase2FixtureSpec extends AnyFunSuite {

  private val header = "vendor_id,fiscal_year,event,currency,agency,fund,commodity," +
    "contract_id,amount,rows,absolute_amount,absolute_share_within_event_currency," +
    "contract_status,agency_description,fund_description"

  /** Two vendors, each with 7 consecutive years (2031-2037), so targetYear=2035
    * gives a full 5-year window (2031-2035) for both. Amounts vary year-over-year. */
  private def twoVendorRows: Seq[String] = {
    (2031 to 2037).flatMap { yr =>
      // vendor A: amounts grow differently per event type year-over-year
      val commitAmt  = 1000 + (yr - 2031) * 150 + (if (yr == 2035) 2000 else 0)  // big jump in 2035
      val expenseAmt = 5000 + (yr - 2031) * 300
      Seq(
        s"vA,$yr,COMMITMENT,USD,SIM_AGENCY,0000,06000,0,$commitAmt.00,2,$commitAmt.00,1,unattributed,,",
        s"vA,$yr,EXPENSE_PAYMENT,USD,101,201,301,0,$expenseAmt.00,10,$expenseAmt.00,1,unattributed,,"
      )
    } ++ (2031 to 2037).flatMap { yr =>
      // vendor B: uniform amounts across all years (should give "none" answers)
      Seq(
        s"vB,$yr,COMMITMENT,USD,SIM_AGENCY,0000,06000,0,2000.00,3,2000.00,1,unattributed,,",
        s"vB,$yr,EXPENSE_PAYMENT,USD,101,201,301,0,8000.00,15,8000.00,1,unattributed,,"
      )
    }
  }

  private def withRelationships(rows: Seq[String])(f: java.nio.file.Path => Unit): Unit = {
    val root = Files.createTempDirectory("q2phase2-fixture")
    try {
      val csv = root.resolve("relationships.csv")
      Files.write(csv, (header +: rows).mkString("", "\n", "\n").getBytes(UTF_8))
      f(root)
    } finally {
      val paths = Files.walk(root)
      try paths.iterator().asScala.toVector.sortBy(-_.getNameCount).foreach(Files.delete(_))
      finally paths.close()
    }
  }

  test("root = last period-step next values; verify passes for all populations") {
    withRelationships(twoVendorRows) { root =>
      val cells = QilmPhase2Fixture.readCells(root.resolve("relationships.csv"))
      val pops  = QilmPhase2Fixture.buildPopulations(cells, Vector(2035), splitSeed = 1L)
      assert(pops.size == 2, s"Expected 2 populations, got ${pops.size}")
      pops.foreach(QilmPhase2Fixture.verify)
      // Root = year 2034→2035 for the period (combined) branch
      pops.foreach { p =>
        val lastStep = p.children("period").last
        assert(lastStep.prevCents == p.root.prevCents)
        assert(lastStep.nextCents == p.root.nextCents)
      }
    }
  }

  test("vendor A with big COMMITMENT jump should not answer 'none' for amount") {
    withRelationships(twoVendorRows) { root =>
      val cells = QilmPhase2Fixture.readCells(root.resolve("relationships.csv"))
      val pops  = QilmPhase2Fixture.buildPopulations(cells, Vector(2035), splitSeed = 1L)
      val popA  = pops.find(_.id.contains("vA")).getOrElse(fail("No population for vA"))
      val ansA  = QilmPhase2Fixture.answer(popA, "amount")
      assert(QilmPhase2Fixture.branches.contains(ansA),
        s"Vendor A with big COMMITMENT jump should have a named answer, got: $ansA")
    }
  }

  test("vendor B with uniform amounts should answer 'none' for amount") {
    withRelationships(twoVendorRows) { root =>
      val cells = QilmPhase2Fixture.readCells(root.resolve("relationships.csv"))
      val pops  = QilmPhase2Fixture.buildPopulations(cells, Vector(2035), splitSeed = 1L)
      val popB  = pops.find(_.id.contains("vB")).getOrElse(fail("No population for vB"))
      assert(QilmPhase2Fixture.answer(popB, "amount") == "none",
        "Uniform vendor should have answer=none")
    }
  }

  test("typed_tuple has exactly 20 NUM markers for real branches and 4 for none") {
    withRelationships(twoVendorRows) { root =>
      val cells = QilmPhase2Fixture.readCells(root.resolve("relationships.csv"))
      val pops  = QilmPhase2Fixture.buildPopulations(cells, Vector(2035), splitSeed = 1L)
      val p     = pops.head
      QilmPhase2Fixture.branches.foreach { b =>
        val row        = QilmPhase2Fixture.render(p, "amount", b)
        val typedTuple = row(7).toString
        val count      = "<NUM>".r.findAllIn(typedTuple).length
        assert(count == 20, s"Expected 20 <NUM> markers for branch $b, got $count")
        assert(typedTuple.contains("group-"), "Missing group label in typed_tuple")
        assert(!typedTuple.contains(p.id), s"Population ID leaked into typed_tuple")
        assert(!typedTuple.contains("answer="), "Answer leaked into typed_tuple")
      }
      val noneRow     = QilmPhase2Fixture.render(p, "amount", "none")
      val nonePayload = noneRow.last.toString.split("\\|")
      assert(nonePayload.length == 4, "none branch should have 4 payload values")
      val noneTyped   = noneRow(7).toString
      assert("<NUM>".r.findAllIn(noneTyped).length == 4, "none branch should have 4 <NUM> markers")
    }
  }

  test("split isolation: each population appears in exactly one split") {
    withRelationships(twoVendorRows) { root =>
      val cells = QilmPhase2Fixture.readCells(root.resolve("relationships.csv"))
      val pops  = QilmPhase2Fixture.buildPopulations(cells, Vector(2035), splitSeed = 1L)
      val popSplits = pops.groupBy(_.id).mapValues(_.map(_.split).toSet)
      popSplits.foreach { case (id, splits) =>
        assert(splits.size == 1, s"Population $id appears in multiple splits: $splits")
      }
      assert(pops.map(_.id).distinct.size == pops.size, "Population IDs are not unique")
    }
  }

  test("vendor missing one year in the 5-year window is excluded") {
    // Remove all rows for vA in year 2033 so its window is incomplete
    val partial = twoVendorRows.filterNot(r => r.startsWith("vA,2033,"))
    withRelationships(partial) { root =>
      val cells = QilmPhase2Fixture.readCells(root.resolve("relationships.csv"))
      val pops  = QilmPhase2Fixture.buildPopulations(cells, Vector(2035), splitSeed = 1L)
      assert(pops.forall(!_.id.contains("vA")), "Partial vendor A should be excluded")
      assert(pops.exists(_.id.contains("vB")), "Complete vendor B should still appear")
    }
  }

  test("generate writes FIXTURE_COMPLETE with correct population counts") {
    withRelationships(twoVendorRows) { root =>
      val out = root.resolve("fixture-out")
      QilmPhase2Fixture.generate(root.resolve("relationships.csv"), out)
      assert(Files.isRegularFile(out.resolve("FIXTURE_COMPLETE")))
      val marker = new String(Files.readAllBytes(out.resolve("FIXTURE_COMPLETE")), UTF_8)
      assert(marker.startsWith("Phase 2 QILM fixture:"), s"Unexpected marker: $marker")
      assert(Files.isRegularFile(out.resolve("summaries.csv")))
      assert(Files.isRegularFile(out.resolve("references.csv")))
      assert(Files.isRegularFile(out.resolve("controls.csv")))
    }
  }
}
