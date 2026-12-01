package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite
import scala.collection.mutable

class VendorMasterBuildSpec extends AnyFunSuite {

  def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("vmb-test-").toFile
    def remove(x: File): Unit = {
      if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove)
      Files.delete(x.toPath)
    }
    try f(d) finally remove(d)
  }

  /** Write a minimal VA_opendata tab-delimited PO file. Header follows the real 19-column format. */
  def writePoFile(dir: File, name: String, rows: Seq[(String, String, String, String, String)]): File = {
    // 19 columns: PONUMBER AGENCY ORDEREDDATE VENDORCOMMODITYDESC QUANTITYORDERED PRICE
    //             VENDORID VENDORNAME VENDORADDRESS VENDORCITY VENDORSTATE VENDORPOSTALCODE
    //             VENDORLOC_EMAILADDRESS NIGPCODE NIGPDESCRIPTION UOMCode UOMDesc VENDORPARTNUMBER MANPARTNUMBER
    val header = Seq("PONUMBER","AGENCY","ORDEREDDATE","VENDORCOMMODITYDESC","QUANTITYORDERED","PRICE",
                     "VENDORID","VENDORNAME","VENDORADDRESS","VENDORCITY","VENDORSTATE","VENDORPOSTALCODE",
                     "VENDORLOC_EMAILADDRESS","NIGPCODE","NIGPDESCRIPTION","UOMCode","UOMDesc",
                     "VENDORPARTNUMBER","MANPARTNUMBER")
    val f = new File(dir, name)
    val pw = new java.io.PrintWriter(f, "UTF-8")
    try {
      pw.println()  // leading blank line present in real files
      pw.println(header.map(c => s""""$c"""").mkString("\t"))
      rows.foreach { case (po, agency, vendorId, vendorName, nigp) =>
        pw.println(Seq(s""""$po"""", s""""$agency"""", """"02/01/2016"""",
          """"Services"""", """"1"""", """"100.00"""",
          s""""$vendorId"""", s""""$vendorName"""",
          """"1 Main St"""", """"Richmond"""", """"VA"""", """"23219"""",
          """""""", s""""$nigp"""", """"Services"""",
          """"EA"""", """"each"""", """""""", """"""""
        ).mkString("\t"))
      }
    } finally pw.close()
    f
  }

  // ── streamPoFile ─────────────────────────────────────────────────────────────

  test("streamPoFile accumulates name→ID votes from a single file") { temp { d =>
    val rows = Seq(
      ("PO-001", "AgencyA", "799849187", "TSRC INC",    "78557"),
      ("PO-002", "AgencyA", "799849187", "TSRC INC",    "78557"),
      ("PO-003", "AgencyB", "123456789", "BLUE SKY LLC","06000")
    )
    val f = writePoFile(d, "VA_opendata_FY2016.txt", rows)
    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()

    val n = VendorMasterBuild.streamPoFile(f, votes, addrMap)
    assert(n == 3L)
    assert(votes("TSRC INC")("799849187") == 2L)
    assert(votes("BLUE SKY LLC")("123456789") == 1L)
    assert(addrMap.contains("TSRC INC"))
  }}

  test("streamPoFile skips rows with blank VENDORID") { temp { d =>
    val rows = Seq(
      ("PO-001", "AgencyA", "",          "UNKNOWN CO",  "06000"),
      ("PO-002", "AgencyA", "799849187", "TSRC INC",    "06000")
    )
    val f = writePoFile(d, "VA_opendata_FY2016.txt", rows)
    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()
    val n = VendorMasterBuild.streamPoFile(f, votes, addrMap)
    assert(n == 1L, "Only the row with a valid VENDORID should be counted")
    assert(!votes.contains("UNKNOWN CO"))
    assert(votes.contains("TSRC INC"))
  }}

  test("streamPoFile skips the 999999999999 placeholder VENDORID") { temp { d =>
    val rows = Seq(
      ("PO-001", "AgencyA", "999999999999", "Funtastic Fitness", "96168"),
      ("PO-002", "AgencyA", "123456789",    "REAL VENDOR LLC",   "06000")
    )
    val f = writePoFile(d, "VA_opendata_FY2016.txt", rows)
    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()
    val n = VendorMasterBuild.streamPoFile(f, votes, addrMap)
    assert(n == 1L)
    assert(!votes.contains("FUNTASTIC FITNESS"))
  }}

  test("streamPoFile skips rows where VENDORNAME contains no letters (numeric/price data quality error)") { temp { d =>
    val rows = Seq(
      ("PO-001", "AgencyA", "126",       "126.36",      "06000"),  // price in name field
      ("PO-002", "AgencyA", "799849187", "TSRC INC",    "06000"),  // real vendor
      ("PO-003", "AgencyA", "123456789", "004321519",   "06000"),  // 9-digit ID in name field
      ("PO-004", "AgencyA", "987654321", "1",           "06000")   // single digit
    )
    val f = writePoFile(d, "VA_opendata_FY2016.txt", rows)
    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()
    val n = VendorMasterBuild.streamPoFile(f, votes, addrMap)
    assert(n == 1L, s"Only the row with a real vendor name should be counted, got $n")
    assert(votes.contains("TSRC INC"))
    assert(!votes.contains("126.36"))
    assert(!votes.contains("004321519"))
  }}

  test("streamPoFile skips rows where VENDORID fails the shape guard") { temp { d =>
    val rows = Seq(
      ("PO-001", "AgencyA", "126.36",    "TSRC INC",    "06000"),  // price in ID field
      ("PO-002", "AgencyA", "799849187", "REAL CORP",   "06000")   // valid ID
    )
    val f = writePoFile(d, "VA_opendata_FY2016.txt", rows)
    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()
    val n = VendorMasterBuild.streamPoFile(f, votes, addrMap)
    assert(n == 1L, "Only the row with a valid VENDORID shape should be counted")
    assert(votes.contains("REAL CORP"))
    assert(!votes.contains("TSRC INC"))  // TSRC INC's row was rejected due to bad VENDORID
  }}

  test("streamPoFile normalizes vendorName to uppercase for the lookup key") { temp { d =>
    val rows = Seq(
      ("PO-001", "AgencyA", "799849187", "Tsrc Inc", "06000"),
      ("PO-002", "AgencyA", "799849187", "TSRC INC", "06000")
    )
    val f = writePoFile(d, "VA_opendata_FY2016.txt", rows)
    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()
    VendorMasterBuild.streamPoFile(f, votes, addrMap)
    // Both rows normalize to "TSRC INC"
    assert(votes("TSRC INC")("799849187") == 2L)
  }}

  // ── resolveVotes ─────────────────────────────────────────────────────────────

  test("resolveVotes returns one pair per name, highest-vote ID wins collision") {
    val votes = mutable.Map(
      "TSRC INC"    -> mutable.Map("799849187" -> 10L),
      "BLUE SKY LLC"-> mutable.Map("123456789" -> 5L, "987654321" -> 2L)
    )
    val (pairs, collisions) = VendorMasterBuild.resolveVotes(votes)
    assert(pairs.length == 2)
    val tsrc = pairs.find(_._1 == "TSRC INC").get
    assert(tsrc._2 == "799849187")
    val blue = pairs.find(_._1 == "BLUE SKY LLC").get
    assert(blue._2 == "123456789", "Highest-vote ID should win: 10 vs 2")
    assert(collisions == 1L)
  }

  test("resolveVotes returns pairs sorted by name") {
    val votes = mutable.Map(
      "ZETA CORP" -> mutable.Map("100" -> 1L),
      "ALPHA INC" -> mutable.Map("200" -> 1L)
    )
    val (pairs, _) = VendorMasterBuild.resolveVotes(votes)
    assert(pairs.map(_._1) == Vector("ALPHA INC", "ZETA CORP"))
  }

  test("resolveVotes returns zero collisions when all names map to exactly one ID") {
    val votes = mutable.Map(
      "ACME INC" -> mutable.Map("111" -> 3L),
      "BEST CO"  -> mutable.Map("222" -> 1L)
    )
    val (pairs, collisions) = VendorMasterBuild.resolveVotes(votes)
    assert(collisions == 0L)
    assert(pairs.length == 2)
  }

  // ── writeVendorMaster ────────────────────────────────────────────────────────

  test("writeVendorMaster writes header + one row per pair in the right schema") { temp { d =>
    val pairs = Vector("TSRC INC" -> "799849187", "BLUE SKY LLC" -> "123456789")
    val addrMap = mutable.Map(
      "TSRC INC"     -> Array("P.O. Box 1810", "Ashland", "VA", "23005", "78557"),
      "BLUE SKY LLC" -> Array("", "", "", "", "")
    )
    val out = new File(d, "VendorMaster_full.csv")
    val written = VendorMasterBuild.writeVendorMaster(pairs, addrMap, out)
    assert(written == 2L)
    val lines = scala.io.Source.fromFile(out, "UTF-8").getLines().toVector
    assert(lines.head.startsWith("instID,"))
    assert(lines.head.contains("instHolderName"))
    assert(lines(1).startsWith("799849187,"))
    assert(lines(1).contains("TSRC INC"))
    assert(lines(2).startsWith("123456789,"))
  }}

  test("writeVendorMaster CSV-quotes names containing commas") { temp { d =>
    val pairs = Vector("SMITH, JONES & CO" -> "111")
    val addrMap = mutable.Map("SMITH, JONES & CO" -> Array("", "", "", "", ""))
    val out = new File(d, "VendorMaster_full.csv")
    VendorMasterBuild.writeVendorMaster(pairs, addrMap, out)
    val lines = scala.io.Source.fromFile(out, "UTF-8").getLines().toVector
    assert(lines(1).contains("\"SMITH, JONES & CO\""), s"Comma-containing name must be quoted: ${lines(1)}")
  }}

  // ── build (integration) ───────────────────────────────────────────────────────

  test("build produces VendorMaster_full.csv and VENDORMASTER_COMPLETE from a minimal PO directory") { temp { d =>
    val poDir = new File(d, "VAPOData")
    poDir.mkdirs()

    // Write two minimal PO files representing two fiscal years
    writePoFile(poDir, "VA_opendata_FY2003.txt", Seq(
      ("PO-001", "AgencyA", "799849187", "TSRC INC",    "78557"),
      ("PO-002", "AgencyA", "123456789", "BLUE SKY LLC","06000")
    ))
    writePoFile(poDir, "VA_opendata_FY2004.txt", Seq(
      ("PO-003", "AgencyA", "799849187", "TSRC INC",    "78557"),
      ("PO-004", "AgencyB", "456789123", "ACME INC",    "06000")
    ))

    val outFile = new File(d, "VendorMaster_full.csv")
    VendorMasterBuild.build(poDir, outFile)

    // VendorMaster_full.csv must exist
    assert(outFile.isFile, "VendorMaster_full.csv missing")
    val lines = scala.io.Source.fromFile(outFile, "UTF-8").getLines().toVector
    assert(lines.head.startsWith("instID,"), "Header row wrong")
    // 3 distinct vendor names across both files
    assert(lines.length == 4, s"Expected header + 3 data rows, got ${lines.length}")

    // VENDORMASTER_COMPLETE must exist alongside the CSV
    val marker = new File(d, "VENDORMASTER_COMPLETE")
    assert(marker.isFile, "VENDORMASTER_COMPLETE missing")
    val markerContent = new String(Files.readAllBytes(marker.toPath), "UTF-8")
    assert(markerContent.contains("vendor_names=3"), s"Wrong count in marker: $markerContent")

    // The resulting file must be loadable by standardizeAndSort.loadVendorMaster
    // We verify this by checking that the header has instID and instHolderName
    assert(lines.head.contains("instHolderName"), "instHolderName column missing")
    assert(lines.head.contains("instID"),         "instID column missing")

    // attempt file must have been cleaned up
    assert(!new File(d, "VendorMaster_full.csv.attempt.csv").exists())
  }}

  test("build includes all vendor names reachable across multiple years") { temp { d =>
    val poDir = new File(d, "VAPOData")
    poDir.mkdirs()

    // FY2003: 2 vendors; FY2004: adds 1 new vendor
    writePoFile(poDir, "VA_opendata_FY2003.txt", Seq(
      ("PO-001", "A", "100", "VENDOR A", "06000"),
      ("PO-002", "A", "200", "VENDOR B", "06000")
    ))
    writePoFile(poDir, "VA_opendata_FY2004.txt", Seq(
      ("PO-003", "A", "300", "VENDOR C", "06000")
    ))

    val outFile = new File(d, "VendorMaster_full.csv")
    VendorMasterBuild.build(poDir, outFile)

    val lines = scala.io.Source.fromFile(outFile, "UTF-8").getLines().toVector
    assert(lines.length == 4, s"Expected header + 3 vendors, got ${lines.length}")
    val names = lines.tail.map(_.split(",", -1)(1))  // instHolderName is col index 3; check by content
    val content = lines.tail.mkString("\n")
    assert(content.contains("VENDOR A"))
    assert(content.contains("VENDOR B"))
    assert(content.contains("VENDOR C"))
  }}
}
