package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

class EvaCrosswalkSpec extends AnyFunSuite {

  def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("eva-crosswalk-test-").toFile
    def remove(x: File): Unit = { if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove); Files.delete(x.toPath) }
    try f(d) finally remove(d)
  }

  // ── normalizeVendorName ───────────────────────────────────────────────────────

  test("normalizeVendorName uppercases and strips INC suffix") {
    // "Corp" is NOT a suffix here (it is part of the name); only "Inc." is stripped
    assert(EvaCrosswalk.normalizeVendorName("Acme Services Inc.") == "ACME SERVICES")
  }

  test("normalizeVendorName strips LLC suffix") {
    assert(EvaCrosswalk.normalizeVendorName("Blue Sky, LLC") == "BLUE SKY")
  }

  test("normalizeVendorName strips LTD suffix") {
    assert(EvaCrosswalk.normalizeVendorName("GLOBAL SERVICES LTD") == "GLOBAL SERVICES")
  }

  test("normalizeVendorName strips CORP suffix") {
    assert(EvaCrosswalk.normalizeVendorName("ACME CORP") == "ACME")
  }

  test("normalizeVendorName strips CO suffix") {
    assert(EvaCrosswalk.normalizeVendorName("SMITH & CO.") == "SMITH")
  }

  test("normalizeVendorName strips all punctuation (hyphens, ampersands, periods)") {
    // Non-alphanumeric chars are replaced with a space and then collapsed:
    // "A&B" → "A B", "SERVICES INC." (INC stripped) → "SERVICES"
    assert(EvaCrosswalk.normalizeVendorName("A&B SERVICES INC.") == "A B SERVICES")
  }

  test("normalizeVendorName collapses multiple spaces") {
    assert(EvaCrosswalk.normalizeVendorName("  TSRC   INC  ") == "TSRC")
  }

  test("normalizeVendorName handles already-stripped name") {
    assert(EvaCrosswalk.normalizeVendorName("TSRC") == "TSRC")
  }

  test("normalizeVendorName returns empty string for blank input") {
    assert(EvaCrosswalk.normalizeVendorName("") == "")
    assert(EvaCrosswalk.normalizeVendorName("  ") == "")
  }

  test("normalizeVendorName strips CORPORATION suffix (long form)") {
    assert(EvaCrosswalk.normalizeVendorName("ACME CORPORATION") == "ACME")
  }

  test("normalizeVendorName strips INCORPORATED suffix") {
    assert(EvaCrosswalk.normalizeVendorName("STAPLES INCORPORATED") == "STAPLES")
  }

  test("normalizeVendorName normalizes equivalent names the same way") {
    // These two should produce the same normalized form so the join fires
    val va  = EvaCrosswalk.normalizeVendorName("TSRC INC")
    val eva = EvaCrosswalk.normalizeVendorName("TSRC INC.")
    assert(va == eva, s"Expected same normalized form but got '$va' vs '$eva'")
  }

  // ── streamEvaVendorNames ──────────────────────────────────────────────────────

  test("streamEvaVendorNames collects most-common name per eVA ID") { temp { d =>
    val hdr = "eVA ID,Entity Code,Vendor Name,NIGP #,Order #,Ordered Date,Most Recent Receiving Date\n"
    // EV1 appears 3× with same name; EV2 appears 2× with two different names (first wins tie-break by count)
    val csv =
      "EV1,A199,TSRC INC,06000,PO-001,8/1/2021,9/1/2021\n" +
      "EV1,A199,TSRC INC,06000,PO-002,8/5/2021,9/5/2021\n" +
      "EV1,A199,TSRC INC,06000,PO-003,9/1/2021,10/1/2021\n" +
      "EV2,A199,BLUE SKY LLC,06000,PO-004,8/1/2021,9/1/2021\n" +
      "EV2,A199,BLUE SKY LLC,06000,PO-005,8/5/2021,9/5/2021\n" +
      "EV2,A199,BLUE SKY,06000,PO-006,9/1/2021,10/1/2021\n"
    val f = new File(d, "eva_procurement_2021.csv")
    Files.write(f.toPath, (hdr + csv).getBytes("UTF-8"))

    val result = EvaCrosswalk.streamEvaVendorNames(Seq(f))
    assert(result("EV1") == "TSRC INC")
    assert(result("EV2") == "BLUE SKY LLC")  // 2 votes vs 1 vote
  }}

  test("streamEvaVendorNames skips file missing vendor_name column") { temp { d =>
    val hdr = "eVA ID,Entity Code,Order #,Ordered Date,Most Recent Receiving Date\n"
    val csv = "EV1,A199,PO-001,8/1/2021,9/1/2021\n"
    val f = new File(d, "eva_procurement_2021.csv")
    Files.write(f.toPath, (hdr + csv).getBytes("UTF-8"))

    val result = EvaCrosswalk.streamEvaVendorNames(Seq(f))
    assert(result.isEmpty, "No results expected when vendor_name column is missing")
  }}

  test("streamEvaVendorNames handles quoted-header eVA file") { temp { d =>
    val hdr = "\"eVA ID\",\"Entity Code\",\"Vendor Name\",\"NIGP #\",\"Order #\",\"Ordered Date\",\"Most Recent Receiving Date\"\n"
    val csv = "EV3,A100,ACME INC,06000,PO-010,8/1/2021,9/1/2021\n"
    val f = new File(d, "eva_procurement_2024.csv")
    Files.write(f.toPath, (hdr + csv).getBytes("UTF-8"))
    val result = EvaCrosswalk.streamEvaVendorNames(Seq(f))
    assert(result.get("EV3") == Some("ACME INC"))
  }}

  test("streamEvaVendorNames ignores rows with blank eVA ID or blank vendor name") { temp { d =>
    val hdr = "eVA ID,Entity Code,Vendor Name,NIGP #,Order #,Ordered Date,Most Recent Receiving Date\n"
    val csv =
      ",A199,TSRC INC,06000,PO-001,8/1/2021,9/1/2021\n" +      // blank eVA ID
      "EV5,A199,,06000,PO-002,8/1/2021,9/1/2021\n"               // blank vendor name
    val f = new File(d, "eva_procurement_2021.csv")
    Files.write(f.toPath, (hdr + csv).getBytes("UTF-8"))
    val result = EvaCrosswalk.streamEvaVendorNames(Seq(f))
    assert(result.isEmpty)
  }}

  // ── readVaMaster ──────────────────────────────────────────────────────────────

  test("readVaMaster builds normalized-name to vaVendorId map") { temp { d =>
    val csv =
      "instID,instEffectDate,instEffectEndDate,instHolderName,instTypeID\n" +
      "799849187,2003-01-01,9999-99-99,TSRC INC,EXP\n" +
      "123456789,2003-01-01,9999-99-99,BLUE SKY LLC,EXP\n"
    val f = new File(d, "VendorMaster.csv")
    Files.write(f.toPath, csv.getBytes("UTF-8"))

    val result = EvaCrosswalk.readVaMaster(f)
    // Key is the normalized form; TSRC INC → TSRC, BLUE SKY LLC → BLUE SKY
    assert(result.get("TSRC") == Some("799849187"), s"result=$result")
    assert(result.get("BLUE SKY") == Some("123456789"))
  }}

  test("readVaMaster returns empty map when file is missing instID column") { temp { d =>
    val csv = "vendorId,instHolderName\n100,ACME INC\n"
    val f = new File(d, "VendorMaster.csv")
    Files.write(f.toPath, csv.getBytes("UTF-8"))
    val result = EvaCrosswalk.readVaMaster(f)
    assert(result.isEmpty)
  }}

  test("readVaMaster keeps first entry when two VA vendors normalize to same name") { temp { d =>
    // Both normalize to "ACME"
    val csv =
      "instID,instHolderName\n" +
      "111,ACME INC\n" +
      "222,ACME CORP\n"
    val f = new File(d, "VendorMaster.csv")
    Files.write(f.toPath, csv.getBytes("UTF-8"))
    val result = EvaCrosswalk.readVaMaster(f)
    assert(result.get("ACME") == Some("111"), "First entry should win")
  }}

  // ── buildCrosswalk ────────────────────────────────────────────────────────────

  test("buildCrosswalk returns EXACT_NORMALIZED when normalized names match") {
    val evaNames = Map("EV1" -> "TSRC INC.")   // normalizes to TSRC
    val vaMaster  = Map("TSRC" -> "799849187")  // key is already normalized
    val rows = EvaCrosswalk.buildCrosswalk(evaNames, vaMaster)
    assert(rows.length == 1)
    assert(rows.head.matchQuality == "EXACT_NORMALIZED")
    assert(rows.head.vaVendorId   == "799849187")
  }

  test("buildCrosswalk returns NO_MATCH when no VA master entry exists") {
    val evaNames = Map("EV99" -> "UNKNOWN VENDOR")
    val vaMaster  = Map("TSRC" -> "799849187")
    val rows = EvaCrosswalk.buildCrosswalk(evaNames, vaMaster)
    assert(rows.length == 1)
    assert(rows.head.matchQuality == "NO_MATCH")
    assert(rows.head.vaVendorId   == "")
  }

  test("buildCrosswalk sorts output by evaId") {
    val evaNames = Map("ZZ1" -> "ACME INC", "AA1" -> "TSRC INC")
    val vaMaster  = Map("ACME" -> "100", "TSRC" -> "200")
    val rows = EvaCrosswalk.buildCrosswalk(evaNames, vaMaster)
    assert(rows.map(_.evaId) == Vector("AA1", "ZZ1"))
  }

  // ── writeCrosswalk ────────────────────────────────────────────────────────────

  test("writeCrosswalk writes header + rows and returns correct counts") { temp { d =>
    val rows = Vector(
      EvaCrosswalk.CrosswalkRow("EV1", "799849187", "TSRC INC",    "TSRC",   "EXACT_NORMALIZED"),
      EvaCrosswalk.CrosswalkRow("EV2", "",           "UNKNOWN CORP", "",       "NO_MATCH"),
      EvaCrosswalk.CrosswalkRow("EV3", "123456789", "BLUE SKY LLC","BLUE SKY","EXACT_NORMALIZED")
    )
    val out = new File(d, "eva_crosswalk.csv")
    val (matched, unmatched) = EvaCrosswalk.writeCrosswalk(rows, out)
    assert(matched   == 2L)
    assert(unmatched == 1L)

    val lines = scala.io.Source.fromFile(out, "UTF-8").getLines().toVector
    assert(lines.head == "eva_id,va_vendor_id,eva_vendor_name,va_vendor_name,match_quality")
    assert(lines.length == 4, s"Expected header + 3 data rows, got ${lines.length}")
    assert(lines(1).startsWith("EV1,799849187"))
    assert(lines(2).startsWith("EV2,,"))
    assert(lines(3).startsWith("EV3,123456789"))
  }}

  test("writeCrosswalk CSV-quotes names containing commas") { temp { d =>
    val rows = Vector(
      EvaCrosswalk.CrosswalkRow("EV1", "100", "SMITH, JONES INC", "SMITH JONES", "EXACT_NORMALIZED")
    )
    val out = new File(d, "eva_crosswalk.csv")
    EvaCrosswalk.writeCrosswalk(rows, out)
    val lines = scala.io.Source.fromFile(out, "UTF-8").getLines().toVector
    assert(lines(1).contains("\"SMITH, JONES INC\""), s"Name with comma should be quoted: ${lines(1)}")
  }}

  // ── prepare integration ───────────────────────────────────────────────────────

  test("prepare writes CROSSWALK_COMPLETE and eva_crosswalk.csv with correct structure") { temp { d =>
    // Build a minimal eVA dir with one file
    val evaDir = new File(d, "eva")
    evaDir.mkdirs()
    val evaHdr = "eVA ID,Entity Code,Vendor Name,NIGP #,Order #,Ordered Date,Most Recent Receiving Date\n"
    val evaRows =
      "EV1,A199,TSRC INC,06000,PO-001,8/1/2021,9/1/2021\n" +
      "EV2,A199,BLUE SKY LLC,06000,PO-002,8/5/2021,9/5/2021\n" +
      "EV3,A199,MYSTERY WIDGETS INC,06000,PO-003,9/1/2021,10/1/2021\n"
    Files.write(new File(evaDir, "eva_procurement_2021.csv").toPath, (evaHdr + evaRows).getBytes("UTF-8"))

    // Build a minimal VendorMaster
    val masterCsv = new File(d, "VendorMaster.csv")
    Files.write(masterCsv.toPath,
      ("instID,instEffectDate,instEffectEndDate,instHolderName,instTypeID\n" +
       "799849187,2003-01-01,9999-99-99,TSRC INC,EXP\n" +
       "123456789,2003-01-01,9999-99-99,BLUE SKY LLC,EXP\n").getBytes("UTF-8"))

    val outDir = new File(d, "output")
    EvaCrosswalk.prepare(evaDir, masterCsv, outDir)

    // CROSSWALK_COMPLETE must exist
    assert(new File(outDir, "CROSSWALK_COMPLETE").isFile, "CROSSWALK_COMPLETE missing")

    // eva_crosswalk.csv must exist and have expected structure
    val crosswalkFile = new File(outDir, "eva_crosswalk.csv")
    assert(crosswalkFile.isFile, "eva_crosswalk.csv missing")
    val lines = scala.io.Source.fromFile(crosswalkFile, "UTF-8").getLines().toVector
    assert(lines.head == "eva_id,va_vendor_id,eva_vendor_name,va_vendor_name,match_quality")
    assert(lines.length == 4, s"Expected header + 3 rows, got ${lines.length}")

    // EV1 and EV2 should match; EV3 (MYSTERY WIDGETS INC) has no VA counterpart
    val matchedRows = lines.tail.filter(_.endsWith("EXACT_NORMALIZED"))
    assert(matchedRows.length == 2, s"Expected 2 matched rows, got ${matchedRows.length}")

    val noMatchRows = lines.tail.filter(_.endsWith("NO_MATCH"))
    assert(noMatchRows.length == 1, s"Expected 1 NO_MATCH row, got ${noMatchRows.length}")
    assert(noMatchRows.head.startsWith("EV3,"), s"EV3 should be the NO_MATCH row: ${noMatchRows.head}")

    // attempt directory must have been atomically renamed
    assert(!new File(outDir.getPath + ".attempt").exists(), ".attempt directory should not remain after success")
  }}
}
