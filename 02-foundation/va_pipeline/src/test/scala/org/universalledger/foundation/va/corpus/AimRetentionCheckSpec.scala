package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

class AimRetentionCheckSpec extends AnyFunSuite {

  // ── helpers ──────────────────────────────────────────────────────────────────

  def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("aim-retention-test-").toFile
    def remove(x: File): Unit = {
      if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove)
      x.delete()
    }
    try f(d) finally remove(d)
  }

  /** Write a headerless SortedJE CSV with 39 fields; cols not in the map get "0". */
  def writeSje(file: File, rows: Seq[Map[Int, String]]): Unit = {
    val pw = new PrintWriter(file, "UTF-8")
    rows.foreach { m =>
      pw.println((0 until 39).map(i => m.getOrElse(i, "0")).mkString(","))
    }
    pw.close()
  }

  /** Build a 39-field row with the given vendor/event/po/date slots. */
  def row(vendor: String, event: String, po: String = "PO-X", date: String = "01/15/2031"): Map[Int, String] =
    Map(0 -> vendor, 2 -> po, 5 -> event, 24 -> date)

  val COMMITMENT         = "COMMITMENT"
  val EXPENSE_PAYMENT    = "EXPENSE_PAYMENT"
  val SEASONALITY        = "SEASONALITY_PRESERVED_IN_COMMITMENT"
  val FRICTION           = "FRICTION_VISIBLE_IN_COMMITMENT"
  val NO_LOSS            = "NO_INFORMATION_LOSS"
  val MISLEADS           = "COMMITMENT_MISLEADS"
  val STRESS             = "STRESS_SIGNAL_IN_COMMITMENT_LAG"
  val INSUFF             = "INSUFFICIENT_DATA"

  /** Write a minimal truth CSV. */
  def writeTruth(file: File, rows: Seq[(String, String)]): Unit = {
    val pw = new PrintWriter(file, "UTF-8")
    pw.println("eva_id,archetype,ordering_q1_share,amendment_rate,lag_days_median,assignment_basis")
    rows.foreach { case (id, arch) =>
      pw.println(s"$id,$arch,0.0000,0.0000,,OBSERVED")
    }
    pw.close()
  }

  // ── fiscalQ1 (private helper tested indirectly via SEASONALITY pass/fail) ───

  test("SEASONALITY vendor passes when ≥ 50% of commitment SJEs have Q1 dates (Jul-Sep)") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      // 3 Q1 dates (Aug), 1 non-Q1 — 75% ≥ 50%
      writeSje(sjeFile, Seq(
        row("V1", COMMITMENT, date = "08/15/2030"),
        row("V1", COMMITMENT, date = "08/15/2030"),
        row("V1", COMMITMENT, date = "08/15/2030"),
        row("V1", COMMITMENT, date = "01/15/2031")
      ))
      writeTruth(truthFile, Seq("V1" -> SEASONALITY))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
      assert(new File(outDir, "RETENTION_CHECK_COMPLETE").isFile)
      val lines = scala.io.Source.fromFile(new File(outDir, "retention_checks.csv")).getLines().toVector
      assert(lines.exists(l => l.contains("V1") && l.contains("PASS")))
    }
  }

  test("SEASONALITY vendor fails when < 50% of commitment SJEs have Q1 dates") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      // 1 Q1, 3 non-Q1 — 25% < 50%
      writeSje(sjeFile, Seq(
        row("V1", COMMITMENT, date = "08/15/2030"),
        row("V1", COMMITMENT, date = "01/15/2031"),
        row("V1", COMMITMENT, date = "01/15/2031"),
        row("V1", COMMITMENT, date = "01/15/2031")
      ))
      writeTruth(truthFile, Seq("V1" -> SEASONALITY))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      intercept[IllegalStateException] {
        AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      }
      assert(new File(outDir, "retention_failures.csv").isFile)
    }
  }

  test("FRICTION vendor passes when ≥ 50% of commitment SJEs have revision-suffix PO numbers") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      // 2 with -R1 suffix, 1 without — 66.7% ≥ 50%
      writeSje(sjeFile, Seq(
        row("V2", COMMITMENT, po = "PO-V2-2031-R1"),
        row("V2", COMMITMENT, po = "PO-V2-2031-R1"),
        row("V2", COMMITMENT, po = "PO-V2-2031")
      ))
      writeTruth(truthFile, Seq("V2" -> FRICTION))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
      val lines = scala.io.Source.fromFile(new File(outDir, "retention_checks.csv")).getLines().toVector
      assert(lines.exists(l => l.contains("V2") && l.contains("PASS")))
    }
  }

  test("FRICTION vendor passes with -V\\d+ revision suffix") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      writeSje(sjeFile, Seq(
        row("V3", COMMITMENT, po = "PO-V3-2031-V3"),
        row("V3", COMMITMENT, po = "PO-V3-2031-V3")
      ))
      writeTruth(truthFile, Seq("V3" -> FRICTION))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
    }
  }

  test("NO_LOSS vendor always passes (presence only)") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      writeSje(sjeFile, Seq(
        row("V4", COMMITMENT, date = "01/15/2031"),
        row("V4", EXPENSE_PAYMENT, date = "03/15/2031")
      ))
      writeTruth(truthFile, Seq("V4" -> NO_LOSS))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
      val lines = scala.io.Source.fromFile(new File(outDir, "retention_checks.csv")).getLines().toVector
      assert(lines.exists(l => l.contains("V4") && l.contains("PASS")))
    }
  }

  test("COMMITMENT_MISLEADS vendor passes when at least one Q1 commitment date present") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      writeSje(sjeFile, Seq(
        row("V5", COMMITMENT, date = "08/15/2030"),  // Q1 commitment
        row("V5", EXPENSE_PAYMENT, date = "03/15/2031")  // non-Q1 payment
      ))
      writeTruth(truthFile, Seq("V5" -> MISLEADS))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
    }
  }

  test("INSUFFICIENT_DATA vendors are skipped (not counted)") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      writeSje(sjeFile, Seq(row("V_INSUFF", COMMITMENT)))
      writeTruth(truthFile, Seq("V_INSUFF" -> INSUFF))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 0)
    }
  }

  test("vendors not in truth sidecar are treated as INSUFFICIENT_DATA (skipped)") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      writeSje(sjeFile, Seq(row("UNKNOWN_VENDOR", COMMITMENT)))
      writeTruth(truthFile, Seq.empty)
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 0)
    }
  }

  test("multiple vendors across multiple files all checked correctly") {
    temp { base =>
      val sjeFile1 = new File(base, "SortedJEFY31q1PO.csv")
      val sjeFile2 = new File(base, "SortedJEFY32q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      // SortedJE files are sorted by vendor id — A < B < C
      writeSje(sjeFile1, Seq(
        row("A_SEAS",    COMMITMENT, date = "08/15/2030"),  // Q1 → PASS
        row("B_FRICT",   COMMITMENT, po   = "PO-B-R1")     // revision → PASS
      ))
      writeSje(sjeFile2, Seq(
        row("C_NOLOSS",  COMMITMENT, date = "01/15/2032")   // presence → PASS
      ))
      writeTruth(truthFile, Seq(
        "A_SEAS"   -> SEASONALITY,
        "B_FRICT"  -> FRICTION,
        "C_NOLOSS" -> NO_LOSS
      ))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile1, sjeFile2), truth, outDir)
      assert(n == 3)
      val lines = scala.io.Source.fromFile(new File(outDir, "retention_checks.csv")).getLines().drop(1).toVector
      assert(lines.length == 3)
      assert(lines.forall(_.endsWith("PASS")))
    }
  }

  test("STRESS_SIGNAL vendor treated as NO_LOSS (passes on presence)") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      writeSje(sjeFile, Seq(row("V_STRESS", COMMITMENT, date = "03/28/2031")))
      writeTruth(truthFile, Seq("V_STRESS" -> STRESS))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
    }
  }

  test("non-COMMITMENT SJE rows are not counted toward signal") {
    temp { base =>
      val sjeFile  = new File(base, "SortedJEFY31q1PO.csv")
      val truthFile = new File(base, "truth.csv")
      val outDir   = new File(base, "out")
      // All rows are EXPENSE_PAYMENT, not COMMITMENT → 0 commitment rows, threshold met for NO_LOSS
      writeSje(sjeFile, Seq(
        row("V_EP", EXPENSE_PAYMENT, date = "08/15/2030"),
        row("V_EP", EXPENSE_PAYMENT, date = "08/15/2030")
      ))
      writeTruth(truthFile, Seq("V_EP" -> NO_LOSS))
      val truth = AimRetentionCheck.loadTruth(truthFile)
      val n = AimRetentionCheck.check(Seq(sjeFile), truth, outDir)
      assert(n == 1)
    }
  }
}
