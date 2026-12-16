package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite

private final case class PartitionBuilt(root: Path, extractParams: Int => Map[String, String], inputs: Vector[Path])

/** A2: the partitioned extract plus the 5w reduces must reproduce the single-pass view files byte for byte. */
class PartitionViewsSpec extends AnyFunSuite {
  private val spec = SortEngine.loadSpec("../sort_specs/SortedJE.sortspec")
  private def write(path: Path, lines: Seq[String]): Unit =
    Files.write(path, (lines.mkString("\n") + "\n").getBytes(StandardCharsets.UTF_8))
  private def bytes(path: Path): Vector[Byte] = Files.readAllBytes(path).toVector

  private var serial = 0
  // One debit/offset pair.  Dates are MM/DD/YYYY so both posting and the view month derivation read them.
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

  // Two IPID ranges of two vendors each.  Both ranges touch agencies A1 and A2 and the same classes, so every
  // cross-partition combine rule (sum, min, max, bit-or, vendor counts, first-time vendors) is exercised.
  private def rangeRows(index: Int): Seq[String] = index match {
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

  private def withRoot(test: Path => Unit): Unit = {
    val tempRoot = Paths.get("../../session-run.tmp").toAbsolutePath.normalize()
    Files.createDirectories(tempRoot)
    val dir = Files.createTempDirectory(tempRoot, "partition-views-")
    def remove(file: File): Unit = { if (file.isDirectory) file.listFiles().foreach(remove); Files.delete(file.toPath) }
    try test(dir) finally remove(dir.toFile)
  }

  private def build(root: Path): PartitionBuilt = {
    val references = Files.createDirectories(root.resolve("references"))
    write(references.resolve("aRefAgencyCSV.txt"),
      Seq("AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME", "001,A1,Agency One", "002,A2,Agency Two"))
    write(references.resolve("aRefFundCSV.txt"), Seq("KEY,CODE,NAME", "F1,001,General Fund", "F2,002,Second Fund"))
    val common = Map("refPath" -> references.toString, "packetVendors" -> "0000000001", "reportProfile" -> "expanded",
      "balanceBasis" -> "period_movements", "ilLayout" -> "expanded", "inputOrder" -> "expanded-il")
    val inputs = Vector(0, 1).map { index =>
      val input = Files.createDirectory(root.resolve(s"input-$index"))
      val params = common + ("inPaths" -> input.toString)
      write(input.resolve("SortedJEFY14merged.csv"),
        SortEngine.sortChunk(rangeRows(index), ExpandedInstrumentLedger.sortSpec(spec, params)))
      val posted = FusedPosting.run(input.toFile, input.toFile, "14", params)
      assert(posted.sourceOpens == 1)
      input
    }
    PartitionBuilt(root, index => common + ("inPaths" -> inputs(index).toString), inputs)
  }

  private def extract(built: PartitionBuilt, index: Int, partialKeys: Int): Path = {
    val dir = built.root.resolve(s"extract-$partialKeys-$index")
    CKBViews(built.extractParams(index) ++ Map("outPath" -> dir.toString, "ipidPartition" -> index.toString,
      "ipidPartitionCount" -> "2", "vendorViews" -> "true", "viewPartialKeys" -> partialKeys.toString))
    dir
  }

  private val files = Map(
    "A" -> "view_monthly_order_volume.csv", "B" -> "view_vendor_year_survival.csv",
    "C" -> "view_agency_year_commodity_mix.csv", "D" -> "view_agency_year_payment_totals.csv",
    "E" -> "view_vendor_year_events.csv", "F" -> "view_agency_year_events.csv",
    "G" -> "view_agency_class_year_mix.csv", "R" -> "view_vendor_event_records.csv")

  private def reduceAll(extracts: Seq[Path], out: Path): Unit = files.keys.foreach { view =>
    PartitionViewReduce(Map("view" -> view, "extractPaths" -> extracts.mkString(","), "outPath" -> out.toString))
  }

  private def singlePass(built: PartitionBuilt): Path = {
    val out = built.root.resolve("single")
    CKBViews(Map("inPaths" -> built.inputs.mkString(","), "outPath" -> out.toString, "ilLayout" -> "expanded"))
    out
  }

  test("partitioned extract plus 5w reduce reproduces every single-pass view byte for byte") {
    withRoot { root =>
      val built = build(root)
      val single = singlePass(built)
      // 2 partial keys forces several sorted runs per view; 1000 keeps one run.  Both must give the same bytes.
      Seq(2, 1000).foreach { keys =>
        val extracts = Vector(0, 1).map(extract(built, _, keys))
        val reduced = root.resolve(s"reduced-$keys")
        reduceAll(extracts, reduced)
        files.foreach { case (view, name) =>
          assert(Files.size(single.resolve(name)) > 0)
          assert(bytes(reduced.resolve(name)) == bytes(single.resolve(name)), s"view $view differs at viewPartialKeys=$keys")
          assert(Files.isRegularFile(reduced.resolve(s"VIEW_${view}_COMPLETE")))
        }
        if (keys == 2) assert(extracts.forall(e => e.resolve("partials/A").toFile.listFiles().length > 1),
          "small viewPartialKeys must spill several runs")
      }
      val f = Files.readAllLines(single.resolve(files("F"))).toArray.map(_.toString)
      assert(f.length > 4)
      assert(f.exists(_.startsWith("A1,2014,")) && f.exists(_.startsWith("A1,2016,")))
    }
  }

  test("5w must-fail: a changed control total publishes nothing; an uncommitted extract is refused") {
    withRoot { root =>
      val built = build(root)
      val extracts = Vector(0, 1).map(extract(built, _, 1000))
      val control = extracts(1).resolve("view_control.csv")
      val original = new String(Files.readAllBytes(control), StandardCharsets.UTF_8)
      val payment = "payment_total,(.*)".r.findFirstMatchIn(original).get.group(1)
      val changed = original.replace(s"payment_total,$payment", s"payment_total,${BigDecimal(payment) + BigDecimal("0.01")}")
      assert(changed != original)
      Files.write(control, changed.getBytes(StandardCharsets.UTF_8))
      val out = root.resolve("failed")
      val error = intercept[IllegalArgumentException] {
        PartitionViewReduce(Map("view" -> "D", "extractPaths" -> extracts.mkString(","), "outPath" -> out.toString))
      }
      assert(error.getMessage.contains("control failed"))
      assert(!Files.exists(out.resolve(files("D"))) && !Files.exists(out.resolve("VIEW_D_COMPLETE")))
      Files.write(control, original.getBytes(StandardCharsets.UTF_8))
      Files.delete(extracts(0).resolve("EXTRACT_COMPLETE"))
      val refused = intercept[IllegalArgumentException] {
        PartitionViewReduce(Map("view" -> "A", "extractPaths" -> extracts.mkString(","), "outPath" -> root.resolve("refused").toString))
      }
      assert(refused.getMessage.contains("committed"))
    }
  }

  test("5w must-fail: extract ranges out of vendor order, a run bound and a missing view bound are rejected") {
    withRoot { root =>
      val built = build(root)
      val extracts = Vector(0, 1).map(extract(built, _, 2))
      val swapped = intercept[IllegalArgumentException] {
        PartitionViewReduce(Map("view" -> "B", "extractPaths" -> extracts.reverse.mkString(","), "outPath" -> root.resolve("swapped").toString))
      }
      assert(swapped.getMessage.contains("ascending vendor order"))
      val tooMany = intercept[IllegalArgumentException] {
        PartitionViewReduce(Map("view" -> "A", "extractPaths" -> extracts.mkString(","), "outPath" -> root.resolve("bound").toString,
          "mergeFanIn" -> "1"))
      }
      assert(tooMany.getMessage.contains("fan-in bound"))
      val unbounded = intercept[IllegalArgumentException] {
        CKBViews(built.extractParams(0) ++ Map("outPath" -> root.resolve("unbounded").toString, "ipidPartition" -> "0",
          "ipidPartitionCount" -> "2", "vendorViews" -> "true"))
      }
      assert(unbounded.getMessage.contains("viewPartialKeys"))
    }
  }
}
