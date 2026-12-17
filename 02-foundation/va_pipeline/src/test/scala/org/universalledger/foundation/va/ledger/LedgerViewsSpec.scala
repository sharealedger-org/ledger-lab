package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite

/** Day-one flow: the extract reads LDGR only. Its views are compared with the SJE-fed views on the same data. */
class LedgerViewsSpec extends AnyFunSuite {
  private val spec = SortEngine.loadSpec("../sort_specs/SortedJE.sortspec")
  private def write(path: Path, lines: Seq[String]): Unit =
    Files.write(path, (lines.mkString("\n") + "\n").getBytes(StandardCharsets.UTF_8))
  private def lines(path: Path): Vector[String] = Files.readAllLines(path).toArray.map(_.toString).toVector
  private var serial = 0
  private def family(vendor: String, contract: String, commit: String, period: String, event: String,
                     amount: String, agency: String, nigp: String, date: String, fund: String): Seq[String] = {
    serial += 1
    val a = Array.fill(39)("0")
    a(0) = vendor; a(1) = contract; a(2) = commit; a(3) = s"$vendor-$serial"; a(4) = "1"; a(5) = event; a(6) = "fixture"
    a(9) = "ACTUALS"; a(10) = "FIN"; a(11) = "BOOK"; a(12) = agency; a(13) = fund; a(14) = nigp
    a(16) = if (event == "COMMITMENT") "COMMIT" else "EXP1"
    a(18) = "USD"; a(19) = "TXN"; a(20) = "USD"; a(21) = "BASE"; a(22) = period; a(23) = date; a(24) = date; a(25) = amount
    a(29) = "fixture-rules-v1"; a(30) = "rule-1"; a(31) = "D"
    val b = a.clone(); b(4) = "2"; b(13) = "0000"; b(14) = "0000"; b(16) = "0000"
    b(25) = (-BigDecimal(amount)).toString; b(31) = "O"
    Seq(a.mkString(","), b.mkString(","))
  }
  private def id(digit: String): String = "v" + digit + "0" * 35

  private def cleanRows(index: Int): Seq[String] = index match {
    case 0 =>
      val v1 = id("1"); val v2 = id("2")
      family(v1, "C1", "PO1", "2013/07", "COMMITMENT", "100.50", "A1", "06012", "07/15/2013", "F1") ++
      family(v1, "C1", "PO1-V2", "2013/08", "COMMITMENT", "20.25", "A1", "06012", "08/10/2013", "F1") ++
      family(v1, "C1", "PO2", "2014/07", "COMMITMENT", "300", "A1", "07033", "07/05/2014", "F1") ++
      family(v1, "C1", "PAY1", "2013/07", "PAYMENT", "50", "A1", "0600", "07/20/2013", "F1") ++
      family(v2, "C2", "PO3", "2013/07", "COMMITMENT", "40", "A1", "06099", "07/03/2013", "F1") ++
      family(v2, "C2", "PO4", "2014/08", "COMMITMENT", "60.10", "A2", "07033", "08/04/2014", "F2") ++
      family(v2, "C2", "PO5", "2013/09", "COMMITMENT", "15", "A2", "06012", "09/09/2013", "F2") ++
      family(v2, "C2", "PAY2", "2014/08", "PAYMENT", "75", "A2", "0700", "08/09/2014", "F2")
    case _ =>
      val v6 = id("6"); val v8 = id("8")
      family(v6, "C6", "PO6", "2013/07", "COMMITMENT", "10", "A1", "06012", "07/30/2013", "F1") ++
      family(v6, "C6", "PO7", "2015/09", "COMMITMENT", "11", "A1", "06012", "09/09/2015", "F1") ++
      family(v6, "C6", "PO8", "2014/01", "COMMITMENT", "5.5", "A2", "09001", "01/02/2014", "F2") ++
      family(v8, "C8", "PO9", "2014/07", "COMMITMENT", "700", "A1", "07033", "07/07/2014", "F1") ++
      family(v8, "C8", "PO10", "2014/07", "COMMITMENT", "80", "A2", "06012", "07/08/2014", "F2") ++
      family(v8, "C8", "PAY3", "2014/07", "PAYMENT", "25", "A1", "0600", "07/09/2014", "F1")
  }
  // Same keys as PO1 and PO9, with a negative line in the same ledger key as a positive one.
  private def negativeRows(index: Int): Seq[String] = cleanRows(index) ++ (index match {
    case 0 => family(id("1"), "C1", "PO1", "2013/07", "COMMITMENT", "-30", "A1", "06012", "07/16/2013", "F1")
    case _ => family(id("8"), "C8", "PO9", "2014/07", "COMMITMENT", "-200", "A1", "07033", "07/10/2014", "F1")
  })

  private def withRoot(test: Path => Unit): Unit = {
    val tempRoot = Paths.get("../../session-run.tmp").toAbsolutePath.normalize()
    Files.createDirectories(tempRoot)
    val dir = Files.createTempDirectory(tempRoot, "ledger-views-")
    def remove(file: File): Unit = { if (file.isDirectory) file.listFiles().foreach(remove); Files.delete(file.toPath) }
    try test(dir) finally remove(dir.toFile)
  }

  private case class Built(inputs: Vector[Path], common: Map[String, String])
  private def build(root: Path, rows: Int => Seq[String]): Built = {
    val references = Files.createDirectories(root.resolve("references"))
    write(references.resolve("aRefAgencyCSV.txt"),
      Seq("AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME", "001,A1,Agency One", "002,A2,Agency Two"))
    write(references.resolve("aRefFundCSV.txt"), Seq("KEY,CODE,NAME", "F1,001,General Fund", "F2,002,Second Fund"))
    val common = Map("refPath" -> references.toString, "reportProfile" -> "expanded", "balanceBasis" -> "period_movements",
      "ilLayout" -> "expanded", "inputOrder" -> "expanded-il")
    val inputs = Vector(0, 1).map { index =>
      val input = Files.createDirectory(root.resolve(s"input-$index"))
      val params = common + ("inPaths" -> input.toString)
      write(input.resolve("SortedJEFY14merged.csv"),
        SortEngine.sortChunk(rows(index), ExpandedInstrumentLedger.sortSpec(spec, params)))
      assert(FusedPosting.run(input.toFile, input.toFile, "14", params).sourceOpens == 1)
      input
    }
    Built(inputs, common)
  }

  private val Views = Vector("A" -> "view_monthly_order_volume.csv", "B" -> "view_vendor_year_survival.csv",
    "C" -> "view_agency_year_commodity_mix.csv", "D" -> "view_agency_year_payment_totals.csv",
    "F" -> "view_agency_year_events.csv", "G" -> "view_agency_class_year_mix.csv")

  /** Extract every partition and reduce views A B C D F G. `ledgerOnly` selects the new path. */
  private def views(root: Path, built: Built, ledgerOnly: Boolean): (Vector[Path], Path) = {
    val tag = if (ledgerOnly) "ledger" else "sje"
    val extracts = Vector(0, 1).map { index =>
      val dir = root.resolve(s"$tag-extract-$index")
      val extra = if (ledgerOnly) Map("ledgerOnly" -> "true", "packetVendors" -> "") else Map("packetVendors" -> "0000000001")
      CKBViews(built.common ++ extra ++ Map("inPaths" -> built.inputs(index).toString, "outPath" -> dir.toString,
        "ipidPartition" -> index.toString, "ipidPartitionCount" -> "2", "vendorViews" -> "true", "viewPartialKeys" -> "1000"))
      dir
    }
    val reduced = root.resolve(s"$tag-reduced")
    Views.foreach { case (view, _) =>
      PartitionViewReduce(Map("view" -> view, "extractPaths" -> extracts.mkString(","), "outPath" -> reduced.toString))
    }
    (extracts, reduced)
  }
  private def control(extract: Path): Map[String, String] =
    lines(extract.resolve("view_control.csv")).tail.map { l => val p = l.split(",", 2); p(0) -> p(1) }.toMap

  test("ledger-only views equal the SJE-fed views byte for byte when no cell has a negative line") {
    withRoot { root =>
      val built = build(root, cleanRows)
      val (_, old) = views(root, built, ledgerOnly = false)
      val (extracts, fresh) = views(root, built, ledgerOnly = true)
      Views.foreach { case (view, name) =>
        assert(lines(fresh.resolve(name)) == lines(old.resolve(name)), s"view $view differs")
        assert(Files.isRegularFile(fresh.resolve(s"VIEW_${view}_COMPLETE")))
      }
      extracts.foreach { e =>
        assert(control(e)("ledger_inexact_sides") == "0")
        assert(!Files.exists(e.resolve("view_vendor_year_events.csv")) && !Files.exists(e.resolve("view_vendor_event_records.csv")))
        // no SJE input was opened: the manifest lists no movement file
        val manifest = lines(e.resolve("input_manifest.csv"))
        assert(manifest.exists(_.startsWith("balance,")) && !manifest.exists(_.startsWith("movement,")))
        assert(!Files.exists(e.resolve("movement_source_detail.csv")))
      }
    }
  }

  test("negative lines: only View C min and View F stddev may differ, and the extract counts the inexact sides") {
    withRoot { root =>
      val built = build(root, negativeRows)
      val (_, old) = views(root, built, ledgerOnly = false)
      val (extracts, fresh) = views(root, built, ledgerOnly = true)
      Seq("A", "B", "D", "G").foreach { view =>
        val name = Views.toMap.apply(view)
        assert(lines(fresh.resolve(name)) == lines(old.resolve(name)), s"view $view differs")
      }
      // C: every column but min_order_amount (index 7) equals the SJE-fed view
      def drop(row: String, index: Int): String = row.split(",", -1).zipWithIndex.filter(_._2 != index).map(_._1).mkString(",")
      val cName = Views.toMap.apply("C")
      assert(lines(fresh.resolve(cName)).map(drop(_, 7)) == lines(old.resolve(cName)).map(drop(_, 7)))
      // F: every column but stddev_line_amount (index 5) equals the SJE-fed view
      val fName = Views.toMap.apply("F")
      assert(lines(fresh.resolve(fName)).map(drop(_, 5)) == lines(old.resolve(fName)).map(drop(_, 5)))
      assert(extracts.map(e => control(e)("ledger_inexact_sides").toLong).sum > 0)
      // The old selection (amount >= 0) also drops the negative offset leg of every positive commitment, so this counts
      // all negative commitment lines, not only the two negative direct lines added above.
      assert(extracts.map(e => control(e)("ledger_negative_commitment_lines_excluded").toLong).sum > 2)
      // What differs, for the record: C min and F stddev on the two keys that mix positive and negative lines.
      info("C old: " + lines(old.resolve(cName)).filter(_.startsWith("A1,2013/07,060")).mkString(" | "))
      info("C new: " + lines(fresh.resolve(cName)).filter(_.startsWith("A1,2013/07,060")).mkString(" | "))
      info("F old: " + lines(old.resolve(fName)).filter(_.startsWith("A1,2014")).mkString(" | "))
      info("F new: " + lines(fresh.resolve(fName)).filter(_.startsWith("A1,2014")).mkString(" | "))
    }
  }

  test("must-fail: ledgerOnly refuses SJE-derived outputs, and the extract control stops a broken total") {
    withRoot { root =>
      val built = build(root, cleanRows)
      val dir = root.resolve("refused")
      val bad = built.common ++ Map("inPaths" -> built.inputs(0).toString, "outPath" -> dir.toString, "ledgerOnly" -> "true",
        "ipidPartition" -> "0", "ipidPartitionCount" -> "2", "vendorViews" -> "true", "viewPartialKeys" -> "1000",
        "packetVendors" -> "", "movementSourceView" -> "true")
      val error = intercept[IllegalArgumentException](CKBViews(bad))
      assert(error.getMessage.contains("ledgerOnly requires"))
      // A tampered view_control total must stop the reduce and publish nothing.
      val (extracts, _) = views(root, built, ledgerOnly = true)
      val control0 = extracts.head.resolve("view_control.csv")
      write(control0, lines(control0).map(l => if (l.startsWith("payment_total,")) "payment_total,1" else l))
      val out = root.resolve("tampered")
      intercept[IllegalArgumentException](
        PartitionViewReduce(Map("view" -> "D", "extractPaths" -> extracts.mkString(","), "outPath" -> out.toString)))
      assert(!Files.exists(out.resolve("VIEW_D_COMPLETE")) && !Files.exists(out.resolve("view_agency_year_payment_totals.csv")))
    }
  }
}
