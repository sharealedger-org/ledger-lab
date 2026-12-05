package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.file.{Files, Path, Paths}

import org.scalatest.funsuite.AnyFunSuite
import org.universalledger.foundation.va.corpus.StablePartyIdentity

import scala.io.Source

// ── Tests for Step ttl (APA Technical Transform Layer) ──────────────────────────────────────
//
//  Architecture contract being tested:
//    - applyAPA discovers monthly APA expenditure CSVs under an "FY YYYY Expenditure" folder,
//      resolves AGENCY_NAME / FUND_NAME / OBJECT_NAME / PROGRAM_NAME to numeric keys via the
//      DPB reference tables (aRef*.txt), and writes one SortedJEFY{yr}q{n}exp.csv per quarter.
//    - loadApaReferenceData loads the four reference tables and returns an ApaReferenceData
//      with the expected map sizes.
//    - Each source row produces exactly 2 SJE rows (debit + credit) that sum to zero.
//    - Rows with invalid amounts are skipped; name-unresolved rows still produce SJE rows
//      (with key "0") — the reference miss is counted in unresolved_ref, not dropped.
//    - Revenue files (AGENCY_NAME / AMOUNT / FUND_NAME / LOCALITY / SOURCE_TYPE / SOURCE /
//      DEPOSIT_DATE) are routed to the revenue path.
//    - RESULT step=ttl and RESOURCE step=ttl log lines are emitted.

class ApaTtlSpec extends AnyFunSuite {

  test("APA source locators distinguish duplicate documents and rejected rows and survive root relocation") {
    withTempDirectory("ttl-lineage-") { root =>
      val doc = "DOC, \"quoted\" \u03b1"
      val csvRow = ReportingSupport.csv(Vector("The College of William and Mary in Virginia", "45.32",
        "HIGHER EDUCATION OPERATING", "VIRGINIA", "LAUNDRY & LINEN SERVICES", "CUSTODIAL SERVICE",
        "SERVITEX INC", doc, "04-30-03"))
      def run(name: String): Vector[Vector[String]] = {
        val base = Files.createDirectory(root.resolve(name)); val in = Files.createDirectory(base.resolve("VARawFiles"))
        val fy = Files.createDirectory(in.resolve("FY 2003 Expenditure")); val out = Files.createDirectory(base.resolve("out"))
        writeRefTables(base)
        writeExpFile(fy, "Apr", csvRow, "", "BAD", csvRow)
        val rules = base.resolve("VAAccountingRules.csv")
        Files.write(rules, ("recordType,ruleSetId,ruleVersion,ruleId,businessEventCode,debitAccountExpression,creditAccountExpression,debitProjectExpression,creditProjectExpression,offsetDescription,effectiveStart,effectiveEnd\n" +
          "E,TEST_RULES,7,TEST_EXPENSE,EXPENSE_PAYMENT,EXP+object,0000,object,zero,CASH_CLEARING,2003-01-01,9999-12-31\n").getBytes("UTF-8"))
        standardizeAndSort.applyAPA(Map("inPath"->in.toString,"refPath"->base.toString,"outPath"->out.toString,
          "year"->"2003","type"->"E","chunkSize"->"1"))
        val src = Source.fromFile(out.resolve("SortedJEFY03q4exp.csv").toFile,"UTF-8")
        try src.getLines().map(_.split(",",-1).toVector).toVector finally src.close()
      }
      val a=run("a"); val b=run("b"); assert(a==b && a.size==4)
      def decode(s: String): String = new String(java.util.Base64.getUrlDecoder.decode(s),"UTF-8")
      assert(a.forall(r=>r.size==39 && decode(r(7).stripPrefix("DOC1:"))==doc && r(29)=="TEST_RULES" && r(30)=="TEST_EXPENSE" && decode(r(34).stripPrefix("RULE1:"))=="7"))
      val groups=a.groupBy(_(35)); assert(groups.size==2)
      assert(groups.keys.map(_.split(":").last).toSet==Set("1","4"))
      groups.foreach { case (loc,rows)=>
        assert(decode(loc.split(":")(1))=="VARawFiles/FY 2003 Expenditure/Expenditures Apr 2003.csv")
        assert(rows.size==2 && rows.map(r=>BigDecimal(r(25))).sum==0)
      }
    }
  }

  test("APA revenue source identity includes fiscal folder when filenames repeat") {
    withTempDirectory("ttl-receipt-lineage-") { root =>
      val in=Files.createDirectory(root.resolve("VARawFiles")); writeRefTables(root)
      val locators=Vector(2003,2013).map { year =>
        val fy=Files.createDirectory(in.resolve(s"FY $year Revenue")); val out=Files.createDirectory(root.resolve(s"out$year"))
        Files.write(fy.resolve("Revenues Apr.csv"),(revHeader+"\n"+revRowJul+"\n").getBytes("UTF-8"))
        standardizeAndSort.applyAPA(Map("inPath"->in.toString,"refPath"->root.toString,"outPath"->out.toString,"year"->year.toString,"type"->"R"))
        val src=Source.fromFile(out.resolve(s"SortedJEFY${year.toString.takeRight(2)}rev.csv").toFile,"UTF-8")
        val rows=try src.getLines().map(_.split(",",-1)).toVector finally src.close()
        assert(rows.size==2 && rows.forall(_(7)=="Unknown")); assert(rows.map(_(35)).distinct.size==1)
        rows.head(35)
      }
      assert(locators.distinct.size==2)
    }
  }

  private def withTempDirectory(prefix: String)(test: Path => Unit): Unit = {
    val tempRoot = Paths.get("../../session-run.tmp").toAbsolutePath.normalize()
    Files.createDirectories(tempRoot)
    val tempDir = Files.createTempDirectory(tempRoot, prefix)
    try test(tempDir)
    finally deleteRecursively(tempDir)
  }

  private def deleteRecursively(path: Path): Unit = {
    val file = path.toFile
    if (file.isDirectory) Option(file.listFiles()).getOrElse(Array.empty[File]).foreach(child => deleteRecursively(child.toPath))
    Files.deleteIfExists(path)
  }

  // ── Reference table fixture: minimal aRef*.txt files ───────────────────────────
  // Creates the four reference tables as real CSV files under refDir.
  private def writeRefTables(refDir: Path): Unit = {
    // Agency: AGY_AGENCY_CODE, AGY_AGENCY_KEY, AGY_AGENCY_NAME
    Files.write(refDir.resolve("aRefAgencyCSV.txt"),
      "AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME\n204,237,The College of William and Mary in Virginia\n207,238,University of Virginia-Academic Division\n".getBytes("UTF-8"))
    // Fund: FNDDTL_FUND_DETAIL_KEY, FNDDTL_FUND_DETAIL_CODE, FNDDTL_FUND_DETAIL_NAME, ...
    Files.write(refDir.resolve("aRefFundCSV.txt"),
      "FNDDTL_FUND_DETAIL_KEY,FNDDTL_FUND_DETAIL_CODE,FNDDTL_FUND_DETAIL_NAME,FND_FUND_CODE,FND_FUND_NAME\n1552,0100,HIGHER EDUCATION OPERATING,01,GENERAL\n1553,0200,AUXILIARY ENTERPRISE,02,SPECIAL REVENUE\n".getBytes("UTF-8"))
    // Object: OBJ_OBJECT_KEY, 2-DIGIT OBJECT CODE, 2-DIGIT OBJECT NAME, 4-DIGIT OBJECT CODE, 4-DIGIT OBJECT NAME
    Files.write(refDir.resolve("aRefObjectCSV.txt"),
      "OBJ_OBJECT_KEY,2-DIGIT OBJECT CODE,2-DIGIT OBJECT NAME,4-DIGIT OBJECT CODE,4-DIGIT OBJECT NAME\n56,12,CONTRACTUAL SERVICES,1260,LAUNDRY & LINEN SERVICES\n57,13,SUPPLIES AND MATERIALS,1310,PRINTING SERVICES\n".getBytes("UTF-8"))
    // Program: SPRG_SUB_PROGRAM_KEY, ..., SPRG_SUB_PROGRAM_NAME
    Files.write(refDir.resolve("aRefProgramCSV.txt"),
      "SPRG_SUB_PROGRAM_KEY,PFCN_FUNCTION_CODE,PFCN_FUNCTION_NAME,PRG_PROGRAM_CODE,PRG_PROGRAM_NAME,SPRG_SUB_PROGRAM_CODE,,SPRG_SUB_PROGRAM_NAME\n2701,1,EDUCATION,201,INSTRUCTION,20101,,CUSTODIAL SERVICE\n2702,1,EDUCATION,201,INSTRUCTION,20102,,COMPUTING SUPPORT\n".getBytes("UTF-8"))
    // Source: SRC_SOURCE_KEY, SRCCLS_SOURCE_CLASS_CODE, ..., SRC_SOURCE_NAME
    Files.write(refDir.resolve("aRefSourceCSV.txt"),
      "SRC_SOURCE_KEY,SRCCLS_SOURCE_CLASS_CODE,SRCCLS_SOURCE_CLASS_NAME,SRC_SOURCE_CODE,,SRC_SOURCE_NAME\n801,1,TAXES,1001,,LOCAL FUND TAXES\n802,2,FEES,1002,,LOCAL FUND INSTITUTIONAL REVENUE\n".getBytes("UTF-8"))
  }

  // ── APA expenditure file fixture ────────────────────────────────────────────
  private val expHeader =
    "\"AGENCY_NAME\",\"AMOUNT\",\"FUND_NAME\",\"LOCALITY\",\"OBJECT_NAME\",\"PROGRAM_NAME\",\"VENDOR_NAME\",\"VOUCHER_NUMBER\",\"VOUCHER_DATE\""

  // Row in Q1 (Jul 2002): agency=The College of William and Mary in Virginia
  private val expRowJul =
    "\"The College of William and Mary in Virginia\",45.32,\"HIGHER EDUCATION OPERATING\",\"VIRGINIA\",\"LAUNDRY & LINEN SERVICES\",\"CUSTODIAL SERVICE\",\"SERVITEX INC\",\"001526A\",07-08-02"

  // Row in Q4 (Apr 2003)
  private val expRowApr =
    "\"The College of William and Mary in Virginia\",1195.22,\"HIGHER EDUCATION OPERATING\",\"VIRGINIA\",\"PRINTING SERVICES\",\"COMPUTING SUPPORT\",\"PRINTING CO\",\"6003040\",04-30-03"

  private def writeExpFile(fyDir: Path, month: String, rows: String*): Path = {
    val csvFile = fyDir.resolve(s"Expenditures $month 2003.csv")
    val content = (expHeader +: rows).mkString("\n") + "\n"
    Files.write(csvFile, content.getBytes("UTF-8"))
    csvFile
  }

  // ── APA revenue file fixture ─────────────────────────────────────────────────
  private val revHeader =
    "\"AGENCY_NAME\",\"AMOUNT\",\"FUND_NAME\",\"LOCALITY\",\"SOURCE_TYPE\",\"SOURCE\",\"DEPOSIT_DATE\""

  private val revRowJul =
    "\"University of Virginia - College at Wise\",240,\"HIGHER EDUCATION LOCAL FUNDS UNRESTRICTED\",\"VIRGINIA\",\"TAXES\",\"LOCAL FUND TAXES\",07-31-02"

  test("APA malformed records are isolated, headers are validated, and ambiguous names fail") {
    withTempDirectory("ttl-strict-") { dir =>
      val raw = Files.createDirectory(dir.resolve("raw"))
      val fy = Files.createDirectory(raw.resolve("FY 2003 Expenditure"))
      val out = Files.createDirectory(dir.resolve("out"))
      val refs = Files.createDirectory(dir.resolve("refs")); writeRefTables(refs)
      val master = dir.resolve("master.csv")
      Files.write(master, "instID,instHolderName\n1,SERVITEX INC\n".getBytes("UTF-8"))
      val source = writeExpFile(fy, "Jul", expRowJul, "", expRowJul.replace("45.32", "invalid"),
        "AGENCY,10,FUND,VA,OBJECT,PROGRAM,\"unterminated", "AGENCY,10,FUND")
      val params = Map("inPath" -> raw.toString, "outPath" -> out.toString, "refPath" -> refs.toString,
        "vendormaster" -> master.toString, "year" -> "2003", "type" -> "E")
      standardizeAndSort.applyAPA(params)
      val rejectFile = out.toFile.listFiles().find(_.getName.endsWith("rejects.csv")).get
      val rejected = Source.fromFile(rejectFile, "UTF-8")
      val evidence = try rejected.mkString finally rejected.close()
      assert(evidence.contains("invalid_amount") && evidence.contains("malformed_csv") && evidence.contains("schema_width"))
      assert(evidence.contains(",4,invalid_amount,")) // physical lines include blank records
      val produced = Source.fromFile(out.resolve("SortedJEFY03q1exp.csv").toFile, "UTF-8")
      val rows = try produced.getLines().toVector finally produced.close()
      assert(rows.size == 2 && rows.map(_.split(",", -1)(25)).map(BigDecimal(_)).sum == 0)
      Files.write(source, "WRONG,HEADER\n".getBytes("UTF-8"))
      intercept[IllegalArgumentException] { standardizeAndSort.applyAPA(params) }
      Files.write(master, "instID,instHolderName\n1,SERVITEX INC\n2,SERVITEX INC\n".getBytes("UTF-8"))
      intercept[IllegalArgumentException] { standardizeAndSort.applyAPA(params) }
    }
  }

  // ── Test 1: reference table loading ─────────────────────────────────────────
  test("loadApaReferenceData loads four reference tables with correct entry counts") {
    withTempDirectory("ttl-ref-") { tempDir =>
      writeRefTables(tempDir)
      val ref = standardizeAndSort.loadApaReferenceData(tempDir.toString)
      assert(ref.agencyByName.size == 2,  s"Expected 2 agency entries; got ${ref.agencyByName.size}")
      assert(ref.fundByName.size == 2,    s"Expected 2 fund entries; got ${ref.fundByName.size}")
      assert(ref.objectByName.size == 2,  s"Expected 2 object entries; got ${ref.objectByName.size}")
      assert(ref.programByName.size == 2, s"Expected 2 program entries; got ${ref.programByName.size}")
      assert(ref.sourceByName.size == 2,  s"Expected 2 source entries; got ${ref.sourceByName.size}")
    }
  }

  // ── Test 2: applyAPA discovers Q1 expenditure file and produces 2 SJE rows per source row ──
  test("Step ttl: applyAPA produces 2 SJE rows per source row with 39 columns") {
    withTempDirectory("ttl-cols-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      writeExpFile(fyDir, "Jul 2002", expRowJul)

      standardizeAndSort.applyAPA(Map(
        "inPath"  -> inDir.toString,
        "refPath" -> refDir.toString,
        "outPath" -> outDir.toString,
        "year"    -> "2003",
        "type"    -> "E"
      ))

      val q1File = outDir.resolve("SortedJEFY03q1exp.csv").toFile
      assert(q1File.exists(), "SortedJEFY03q1exp.csv should be created")
      val src  = Source.fromFile(q1File, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.length == 2, s"Expected 2 SJE rows (1 source × 2), got ${rows.length}")
      assert(rows.forall(_.split(",", -1).length == 39),
        s"Every row must have 39 columns; got ${rows.map(_.split(",", -1).length).distinct}")
    }
  }

  // ── Test 3: debit + credit amounts cancel ───────────────────────────────────
  test("Step ttl: debit and credit amounts cancel within each journal group") {
    withTempDirectory("ttl-balance-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      writeExpFile(fyDir, "Jul 2002", expRowJul)

      standardizeAndSort.applyAPA(Map(
        "inPath"  -> inDir.toString,
        "refPath" -> refDir.toString,
        "outPath" -> outDir.toString,
        "year"    -> "2003",
        "type"    -> "E"
      ))

      val src  = Source.fromFile(outDir.resolve("SortedJEFY03q1exp.csv").toFile, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.length == 2)
      val amounts = rows.map(r => BigDecimal(r.split(",", -1)(25)))
      assert(amounts.sum == BigDecimal(0), s"Debit + credit must sum to 0; got ${amounts.sum}")
    }
  }

  // ── Test 4: agency name resolved to key (col 12 = transLegalEntityID) ───────
  test("Step ttl: repeated agency names use historical reference precedence in balanced SJEs") {
    withTempDirectory("ttl-agencykey-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      Files.write(refDir.resolve("aRefAgencyCSV.txt"),
        ("AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME\n" +
          "912,160,Department of Veterans Services\n" +
          "912,360,Department of Veterans Services\n").getBytes("UTF-8"))
      writeExpFile(fyDir, "Jul 2002",
        expRowJul.replace("The College of William and Mary in Virginia", "Department of Veterans Services"))

      standardizeAndSort.applyAPA(Map(
        "inPath"  -> inDir.toString,
        "refPath" -> refDir.toString,
        "outPath" -> outDir.toString,
        "year"    -> "2003",
        "type"    -> "E"
      ))

      val src  = Source.fromFile(outDir.resolve("SortedJEFY03q1exp.csv").toFile, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      // The debit row (lineId=1) carries agency at col 12
      val debitRow = rows.find(_.split(",", -1)(4) == "1").get
      val agencyKey = debitRow.split(",", -1)(12)
      assert(agencyKey == "360")
      assert(rows.size == 2 && rows.map(r => BigDecimal(r.split(",", -1)(25))).sum == 0)
    }
  }

  // ── Test 5: files routed to correct quarter ──────────────────────────────────
  test("Step ttl: monthly files are routed to correct fiscal quarters") {
    withTempDirectory("ttl-quarters-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      // Q1 file (Jul 2002) and Q4 file (Apr 2003)
      writeExpFile(fyDir, "Jul 2002", expRowJul)
      writeExpFile(fyDir, "Apr 2003", expRowApr)

      standardizeAndSort.applyAPA(Map(
        "inPath"  -> inDir.toString,
        "refPath" -> refDir.toString,
        "outPath" -> outDir.toString,
        "year"    -> "2003",
        "type"    -> "E"
      ))

      val q1File = outDir.resolve("SortedJEFY03q1exp.csv").toFile
      val q4File = outDir.resolve("SortedJEFY03q4exp.csv").toFile
      assert(q1File.exists(), "Q1 output file should be created")
      assert(q4File.exists(), "Q4 output file should be created")

      val q1Rows = { val s = Source.fromFile(q1File, "UTF-8"); try s.getLines().filter(_.trim.nonEmpty).toVector finally s.close() }
      val q4Rows = { val s = Source.fromFile(q4File, "UTF-8"); try s.getLines().filter(_.trim.nonEmpty).toVector finally s.close() }
      assert(q1Rows.length == 2, s"Q1 should have 2 rows; got ${q1Rows.length}")
      assert(q4Rows.length == 2, s"Q4 should have 2 rows; got ${q4Rows.length}")

      // Q2 and Q3 have no source files — output should not be created
      assert(!outDir.resolve("SortedJEFY03q2exp.csv").toFile.exists(), "Q2 should not be created (no source)")
      assert(!outDir.resolve("SortedJEFY03q3exp.csv").toFile.exists(), "Q3 should not be created (no source)")
    }
  }

  // ── Test 6: revenue files routed to rev output ──────────────────────────────
  test("Step ttl: revenue files produce SortedJEFY03rev.csv with correct schema") {
    withTempDirectory("ttl-revenue-") { tempDir =>
      val inDir   = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val revFyDir = Files.createDirectory(inDir.resolve("FY 2003 Revenue"))
      val refDir  = Files.createDirectory(tempDir.resolve("data"))
      val outDir  = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)

      // Write one revenue month file
      val revFile = revFyDir.resolve("Revenues Jul 2002.csv")
      Files.write(revFile, (revHeader + "\n" + revRowJul + "\n").getBytes("UTF-8"))

      standardizeAndSort.applyAPA(Map(
        "inPath"  -> inDir.toString,
        "refPath" -> refDir.toString,
        "outPath" -> outDir.toString,
        "year"    -> "2003",
        "type"    -> "R"
      ))

      val revOut = outDir.resolve("SortedJEFY03rev.csv").toFile
      assert(revOut.exists(), "SortedJEFY03rev.csv should be created")
      val src  = Source.fromFile(revOut, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.length == 2, s"Expected 2 revenue SJE rows; got ${rows.length}")
      assert(rows.forall(_.split(",", -1).length == 39), "Revenue rows must have 39 columns")
      val amounts = rows.map(r => BigDecimal(r.split(",", -1)(25)))
      assert(amounts.sum == BigDecimal(0), s"Revenue debit+credit must sum to 0; got ${amounts.sum}")
    }
  }

  test("combined monthly TTL preserves revenue and expenditure through posting") {
    withTempDirectory("ttl-both-post-") { tempDir =>
      val inDir = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val expDir = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val revDir = Files.createDirectory(inDir.resolve("FY 2003 Revenue"))
      val refs = Files.createDirectory(tempDir.resolve("refs"))
      val out = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refs)
      writeExpFile(expDir, "Jul", expRowJul)
      Files.write(revDir.resolve("Revenues Jul 2002.csv"),
        (revHeader + "\n" + revRowJul.replace("HIGHER EDUCATION LOCAL FUNDS UNRESTRICTED", "HIGHER EDUCATION OPERATING") + "\n").getBytes("UTF-8"))
      val master = tempDir.resolve("vendorMaster.csv")
      Files.write(master, ("instID,instHolderName,instEffectDate,instEffectEndDate\n" +
        "0000000001,SERVITEX INC,2001-01-01,9999-99-99\n").getBytes("UTF-8"))
      val params = Map("inPath" -> inDir.toString, "vendormaster" -> master.toString,
        "refPath" -> refs.toString, "outPath" -> out.toString,
        "year" -> "03", "type" -> "B", "periodGranularity" -> "monthly")
      standardizeAndSort.applyAPA(params)
      def rows(file: File): Vector[Array[String]] = {
        val source = Source.fromFile(file, "UTF-8")
        try source.getLines().filter(_.nonEmpty).map(_.split(",", -1)).toVector
        finally source.close()
      }
      val partitions = out.toFile.listFiles().filter(_.getName.startsWith("SortedJE"))
      val sjes = partitions.toVector.flatMap(rows)
      assert(sjes.size == 4)
      assert(sjes.groupBy(_(3)).values.forall(_.map(r => BigDecimal(r(25))).sum == 0))
      assert(sjes.filter(_(16).startsWith("REV")).map(r => BigDecimal(r(25))).sum == BigDecimal(240))
      val receipt = sjes.find(_(16) == "REV801").get
      assert(receipt(13) == "1552")
      assert(receipt(24) == "07-31-02")
      assert(sjes.filter(_(16).startsWith("EXP")).map(r => BigDecimal(r(25))).sum == BigDecimal("45.32"))
      post(out.toString + "/", out.toString + "/", "03")
      val ledger = rows(out.resolve("LDGR2003.csv").toFile).tail
      assert(ledger.map(r => BigDecimal(r(19))).sum == 0)
      assert(ledger.filter(_(12).startsWith("REV")).map(r => BigDecimal(r(19))).sum == BigDecimal(240))
      assert(ledger.filter(_(12).startsWith("EXP")).map(r => BigDecimal(r(19))).sum == BigDecimal("45.32"))

      val opaque = Files.createDirectory(tempDir.resolve("opaque"))
      standardizeAndSort.applyAPA(params ++ Map("outPath" -> opaque.toString, "identityMode" -> "opaque"))
      val crosswalk = rows(opaque.resolve("IdentityCrosswalkFY2003.csv").toFile).tail
      assert(crosswalk.length == 2)
      assert(crosswalk.forall(_(0).matches("v[0-9]{36}")))
      assert(crosswalk.map(_(0)) == crosswalk.map(_(0)).distinct.sorted)
      assert(crosswalk.map(_(2)).toSet == Set("master_vendor", "revenue_source"))
      assert(crosswalk.exists(r => r(1) == "0000000001" &&
        r(0) == StablePartyIdentity.observedVendor(r(1))))
      val inverse = crosswalk.map(r => r(0) -> r(1)).toMap
      val opaqueSjes = partitions.toVector.flatMap(file => rows(opaque.resolve(file.getName).toFile))
      val restored = opaqueSjes.map(r => (inverse.getOrElse(r(0), r(0)) +: r.drop(1)).mkString(","))
      assert(restored.sorted == sjes.map(_.mkString(",")).sorted)
      post(opaque.toString + "/", opaque.toString + "/", "03")
      val opaqueLedger = rows(opaque.resolve("LDGR2003.csv").toFile).tail
      def ledgerWithoutOrdinal(records: Vector[Array[String]], mapping: Map[String, String] = inverse): Vector[String] =
        records.map(r => (mapping.getOrElse(r(0), r(0)) +: (r.slice(1, 3) ++ r.drop(4))).mkString(",")).sorted
      assert(ledgerWithoutOrdinal(opaqueLedger) == ledgerWithoutOrdinal(ledger))
      Seq(out, opaque).foreach { dir =>
        GLPost(Map("inPath" -> dir.toString, "outPath" -> dir.toString, "year" -> "03"))
      }
      assert(Files.readAllBytes(out.resolve("GL2003.csv"))
        .sameElements(Files.readAllBytes(opaque.resolve("GL2003.csv"))))

      val poDir = Files.createDirectory(tempDir.resolve("VAPOData"))
      val poHeader = "PONUMBER\tAGENCY\tORDEREDDATE\tVENDORCOMMODITYDESC\tQUANTITYORDERED\tPRICE\tVENDORID\tVENDORNAME\tVENDORADDRESS\tVENDORCITY\tVENDORSTATE\tVENDORPOSTALCODE\tVENDORLOC_EMAILADDRESS\tNIGPCODE\tNIGPDESCRIPTION\tUOMCode\tUOMDesc\tVENDORPARTNUMBER\tMANPARTNUMBER"
      val poRow = "PO1\t237\t07/08/2002\tLAUNDRY\t1\t20.00\t0000000001\tSERVITEX INC\tADDR\tCITY\tVA\t00000\temail\t08015\tBadges\tEA\teach\t\t"
      val nonMasterRow = poRow.replace("PO1\t", "PO2\t").replace(
        "\t0000000001\tSERVITEX INC\t", "\tB42\tOTHER SUPPLIER\t")
      Files.write(poDir.resolve("VA_opendata_FY2003.txt"), s"$poHeader\n$poRow\n$nonMasterRow\n".getBytes("UTF-8"))
      val identityMap = tempDir.resolve("identity_map.csv")
      val masterOpaqueId = crosswalk.find(_(1) == "0000000001").get.apply(0)
      Files.write(identityMap,
        ("original_id,artificial_id,status,identity_contract\n" +
          s"0000000001,$masterOpaqueId,existing_group_encoding_only,${StablePartyIdentity.Version}\n").getBytes("UTF-8"))
      val poParams = Map("inPath" -> poDir.toString, "year" -> "03", "vendormaster" -> master.toString,
        "periodGranularity" -> "monthly")
      standardizeAndSort.applyPO(poParams + ("outPath" -> out.toString))
      standardizeAndSort.applyPO(poParams ++ Map("outPath" -> opaque.toString, "identityMode" -> "opaque",
        "identityMap" -> identityMap.toString))
      LedgerApp.dispatch("2m", out.toString, out.toString, "", "", "03")
      def mergeOpaque(): Unit =
        LedgerApp.dispatch("2m", opaque.toString, opaque.toString, "", "", "03",
          Map("identityMode" -> "opaque", "vendormaster" -> master.toString, "agencyUnattributed" -> "true"))
      val poCrosswalkPath = opaque.resolve("IdentityCrosswalkFY2003q1PO.csv")
      val poCrosswalk = Files.readAllBytes(poCrosswalkPath)
      val header = new String(poCrosswalk, "UTF-8").takeWhile(_ != '\n')
      val conflictingId = StablePartyIdentity.opaque("va-po-vendor", "0000000001")
      Files.write(poCrosswalkPath,
        s"$header\n$conflictingId,0000000001,po_vendor,PO,va-po-vendor,${StablePartyIdentity.Version},po_source_id,\n".getBytes("UTF-8"))
      val conflict = intercept[IllegalArgumentException](mergeOpaque())
      assert(conflict.getMessage.contains("Conflicting opaque keys"))
      assert(!Files.exists(opaque.resolve("SortedJEFY03merged.csv")))
      Files.write(poCrosswalkPath, poCrosswalk)
      mergeOpaque()
      val merged = rows(opaque.resolve("SortedJEFY03merged.csv").toFile)
      assert(merged.count(_(0) == masterOpaqueId) == 4)
      val datedMaster = rows(opaque.resolve("VendorMasterFY2003.csv").toFile)
      assert(datedMaster.head.takeRight(2).toVector == Vector("origin_id", "origin_kind"))
      assert(datedMaster.tail.exists(_.toVector == Vector(masterOpaqueId, "SERVITEX INC",
        "2001-01-01", "9999-99-99", "0000000001", "master_vendor")))
      val nonMasterId = StablePartyIdentity.opaque("va-po-vendor", "B42")
      assert(datedMaster.tail.exists(_.toVector == Vector(nonMasterId, "OTHER SUPPLIER",
        "2002-07-01", "2003-06-30", "B42", "po_vendor")))
      val mergedInverse = inverse + (nonMasterId -> "B42")
      val restoredMerged = merged.map(r => (mergedInverse(r(0)) +: r.drop(1)).mkString(",")).sorted
      assert(restoredMerged == rows(out.resolve("SortedJEFY03merged.csv").toFile).map(_.mkString(",")).sorted)
      val mergedLedgers = Seq(out, opaque).map { dir =>
        Files.delete(dir.resolve("LDGR2003.csv"))
        post(dir.toString + "/", dir.toString + "/", "03")
        GLPost(Map("inPath" -> dir.toString, "outPath" -> dir.toString, "year" -> "03"))
        rows(dir.resolve("LDGR2003.csv").toFile).tail
      }
      assert(ledgerWithoutOrdinal(mergedLedgers.head) == ledgerWithoutOrdinal(mergedLedgers.last, mergedInverse))
      assert(Files.readAllBytes(out.resolve("GL2003.csv"))
        .sameElements(Files.readAllBytes(opaque.resolve("GL2003.csv"))))
    }
  }

  test("annual TTL emits four-digit fiscal periods for abbreviated years") {
    withTempDirectory("ttl-annual-period-") { tempDir =>
      val in = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val exp = Files.createDirectory(in.resolve("FY 2003 Expenditure"))
      val rev = Files.createDirectory(in.resolve("FY 2003 Revenue"))
      val refs = Files.createDirectory(tempDir.resolve("refs"))
      val out = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refs)
      writeExpFile(exp, "Jul", expRowJul)
      Files.write(rev.resolve("Revenues Jul 2002.csv"),
        (revHeader + "\n" + revRowJul.replace("HIGHER EDUCATION LOCAL FUNDS UNRESTRICTED", "HIGHER EDUCATION OPERATING") + "\n").getBytes("UTF-8"))
      standardizeAndSort.applyAPA(Map("inPath" -> in.toString, "refPath" -> refs.toString,
        "outPath" -> out.toString, "year" -> "03", "type" -> "B", "periodGranularity" -> "annual"))
      val files = out.toFile.listFiles().filter(_.getName.startsWith("SortedJE"))
      val rows = files.toVector.flatMap { file =>
        val source = Source.fromFile(file, "UTF-8")
        try source.getLines().filter(_.nonEmpty).map(_.split(",", -1)).toVector finally source.close()
      }
      assert(rows.size == 4 && rows.forall(_(22) == "2003"))
      assert(rows.groupBy(_(3)).values.forall(_.map(r => BigDecimal(r(25))).sum == 0))
    }
  }

  // ── Test 7: RESULT and RESOURCE log lines emitted ──────────────────────────
  test("Step ttl: RESULT step=ttl and RESOURCE step=ttl are emitted to stdout") {
    withTempDirectory("ttl-metrics-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      writeExpFile(fyDir, "Jul 2002", expRowJul)

      val output = new java.io.ByteArrayOutputStream()
      Console.withOut(new java.io.PrintStream(output)) {
        standardizeAndSort.applyAPA(Map(
          "inPath"  -> inDir.toString,
          "refPath" -> refDir.toString,
          "outPath" -> outDir.toString,
          "year"    -> "2003",
          "type"    -> "E"
        ))
      }
      val log = output.toString("UTF-8")
      assert(log.contains("RESULT step=ttl"), s"Expected 'RESULT step=ttl' in output")
      assert(log.contains("RESOURCE step=ttl"), s"Expected 'RESOURCE step=ttl' in output")
    }
  }

  // ── Test 8: unresolved reference names still produce rows (key="0") ─────────
  test("Step ttl: source rows with unknown agency name still produce SJE rows with key '0'") {
    withTempDirectory("ttl-unresolved-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)

      // Row with an agency name NOT in the reference table
      val unknownAgencyRow =
        "\"Unknown New Agency\",100.00,\"HIGHER EDUCATION OPERATING\",\"VIRGINIA\"," +
        "\"LAUNDRY & LINEN SERVICES\",\"CUSTODIAL SERVICE\",\"SOME VENDOR\",\"VCH001\",07-15-02"
      writeExpFile(fyDir, "Jul 2002", unknownAgencyRow)

      standardizeAndSort.applyAPA(Map(
        "inPath"  -> inDir.toString,
        "refPath" -> refDir.toString,
        "outPath" -> outDir.toString,
        "year"    -> "2003",
        "type"    -> "E"
      ))

      val q1File = outDir.resolve("SortedJEFY03q1exp.csv").toFile
      assert(q1File.exists(), "Output should still be created for unresolved rows")
      val src  = Source.fromFile(q1File, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.length == 2, s"Unresolved row should still produce 2 SJE rows; got ${rows.length}")
      // transLegalEntityID (col 12) should be "0" for unresolved agency
      val agencyKeys = rows.map(_.split(",", -1)(12))
      assert(agencyKeys.forall(_ == "0"), s"Agency key should be '0' for unresolved name; got $agencyKeys")
    }
  }


  // ── Test 9: two-digit --year must select the 4-digit fiscal-year folder ─────
  // "--year 03" arrives as 3. Matching the bare digit also selects "FY 2013 Expenditure".
  test("Step ttl: year '03' reads FY 2003 and not FY 2013 (folders share the digit 3)") {
    withTempDirectory("ttl-yearfolder-") { tempDir =>
      val inDir   = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fy2003  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val fy2013  = Files.createDirectory(inDir.resolve("FY 2013 Expenditure"))
      val refDir  = Files.createDirectory(tempDir.resolve("data"))
      val outDir  = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      writeExpFile(fy2003, "Jul 2002", expRowJul)                       // 1 source row
      writeExpFile(fy2013, "Jul 2012", expRowJul, expRowJul, expRowJul) // 3 source rows

      val output = new java.io.ByteArrayOutputStream()
      Console.withOut(output) {
        standardizeAndSort.applyAPA(Map(
          "inPath"            -> inDir.toString,
          "refPath"           -> refDir.toString,
          "outPath"           -> outDir.toString,
          "year"              -> "03",
          "type"              -> "E",
          "periodGranularity" -> "monthly"
        ))
      }

      val outFile = outDir.resolve("SortedJEFY03_0003_07_exp.csv").toFile
      assert(outFile.exists(), "monthly output for Jul should be created")
      val src  = Source.fromFile(outFile, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.length == 2, s"FY 2003 has 1 source row (2 SJE rows); got ${rows.length} (FY 2013 has 3 source rows)")

      val log = output.toString("UTF-8")
      assert(log.contains("Source folder (Expenditure FY2003): " + fy2003.toAbsolutePath), s"log should name the FY 2003 folder:\n$log")
      assert(log.contains("data_lines=1 source=1 unresolved_ref=0 blank=0"), s"per-file reconciliation line missing:\n$log")
    }
  }

  // ── Test 10: comma inside a quoted OBJECT_NAME field does not shift VENDOR_NAME ──
  //
  // This is the regression guard for IDENTITY_AUDIT_FINDINGS_2026-11-14.md §2.
  // Before apaCsv used CSVFormat.RFC4180, 23M APA expenditure rows had their VENDOR_NAME
  // field shifted when OBJECT_NAME or FUND_NAME contained a literal comma inside quotes.
  //
  // Example row (OBJECT_NAME = "LAUNDRY & LINEN SERVICES, NEC"):
  //   "College of WM",45.32,"HIGHER EDUCATION OPERATING","VIRGINIA",
  //   "LAUNDRY & LINEN SERVICES, NEC","CUSTODIAL SERVICE","ACME CORP","VCH001","07-08-02"
  //
  // A naive split-on-comma would yield cols(6) = "CUSTODIAL SERVICE" instead of "ACME CORP",
  // then cols.length == 10 (not 9) → schema_width reject.  Under RFC-4180 parsing:
  //   cols.length == 9, cols(4) == "LAUNDRY & LINEN SERVICES, NEC", cols(6) == "ACME CORP".
  test("apaTTL: comma inside quoted OBJECT_NAME does not shift VENDOR_NAME (RFC-4180 parser)") {
    withTempDirectory("ttl-quoted-comma-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)

      // Write VendorMaster with the correct vendor name so VENDOR_NAME lookup proves the column
      val masterFile = tempDir.resolve("vm.csv").toFile
      java.nio.file.Files.write(masterFile.toPath,
        "instID,instHolderName\n0000000001,ACME CORP\n".getBytes("UTF-8"))

      // Row where OBJECT_NAME contains a comma inside double-quotes
      val rowWithCommaInObject =
        "\"The College of William and Mary in Virginia\",45.32," +
        "\"HIGHER EDUCATION OPERATING\",\"VIRGINIA\"," +
        "\"LAUNDRY & LINEN SERVICES, NEC\"," +           // comma inside quotes
        "\"CUSTODIAL SERVICE\"," +
        "\"ACME CORP\"," +
        "\"VCH001\"," +
        "\"07-08-02\""
      writeExpFile(fyDir, "Jul 2002", rowWithCommaInObject)

      standardizeAndSort.applyAPA(Map(
        "inPath"       -> inDir.toString,
        "refPath"      -> refDir.toString,
        "outPath"      -> outDir.toString,
        "vendormaster" -> masterFile.getAbsolutePath,
        "year"         -> "2003",
        "type"         -> "E"
      ))

      // The row must be accepted (not schema_width-rejected): expect exactly 2 SJE rows
      val q1File = outDir.resolve("SortedJEFY03q1exp.csv").toFile
      assert(q1File.exists(), "SortedJEFY03q1exp.csv must be created — row was not rejected")
      val src  = Source.fromFile(q1File, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).toVector finally src.close()
      assert(rows.length == 2,
        s"Expected 2 SJE rows from 1 source row with quoted-comma object; got ${rows.length}")

      // transIPID (col 0) must be the vendormaster entry for ACME CORP (not UNKNOWN_INST)
      // — this proves that VENDOR_NAME was resolved correctly from col(6)
      val instIds = rows.map(_.split(",", -1)(0))
      assert(instIds.forall(_ == "0000000001"),
        s"instID should be '0000000001' (ACME CORP lookup); got $instIds — VENDOR_NAME may be shifted")
    }
  }

  // S2: the typed fallback classifies by the true "2-DIGIT OBJECT CODE" of the reference row, not by
  // take(2) of the surrogate OBJ_OBJECT_KEY. Key 247 is class 11 (take(2) = "24" would miss it); key 11 is
  // class 12 (take(2) = "11" would wrongly make it a payroll batch). Amounts and row counts are unchanged.
  test("Step ttl: typed fallback uses the true object class, not the first two digits of the object key") {
    withTempDirectory("ttl-objclass-") { tempDir =>
      val inDir  = Files.createDirectory(tempDir.resolve("VARawFiles"))
      val fyDir  = Files.createDirectory(inDir.resolve("FY 2003 Expenditure"))
      val refDir = Files.createDirectory(tempDir.resolve("data"))
      val outDir = Files.createDirectory(tempDir.resolve("out"))
      writeRefTables(refDir)
      Files.write(refDir.resolve("aRefObjectCSV.txt"),
        ("OBJ_OBJECT_KEY,2-DIGIT OBJECT CODE,2-DIGIT OBJECT NAME,4-DIGIT OBJECT CODE,4-DIGIT OBJECT NAME\n" +
         "247,11,PERSONAL SERVICES,1112,SOCIAL SECURITY AND MEDICARE\n" +
         "11,12,CONTRACTUAL SERVICES,1299,DECOY OBJECT\n").getBytes("UTF-8"))
      val master = tempDir.resolve("vm.csv")
      Files.write(master, "instID,instHolderName\n0000000001,ACME CORP\n".getBytes("UTF-8"))

      def row(obj: String, amount: String) =
        "\"The College of William and Mary in Virginia\"," + amount + ",\"HIGHER EDUCATION OPERATING\",\"VIRGINIA\",\"" +
          obj + "\",\"CUSTODIAL SERVICE\",\"NOBODY INC\",\"V1\",07-08-02"
      writeExpFile(fyDir, "Jul 2002", row("SOCIAL SECURITY AND MEDICARE", "100.00"), row("DECOY OBJECT", "50.00"))

      standardizeAndSort.applyAPA(Map("inPath" -> inDir.toString, "refPath" -> refDir.toString,
        "outPath" -> outDir.toString, "vendormaster" -> master.toAbsolutePath.toString, "year" -> "2003", "type" -> "E"))

      val src  = Source.fromFile(outDir.resolve("SortedJEFY03q1exp.csv").toFile, "UTF-8")
      val rows = try src.getLines().filter(_.trim.nonEmpty).map(_.split(",", -1)).toVector finally src.close()
      assert(rows.length == 4, s"Row count must be 2 per source row; got ${rows.length}")
      assert(rows.map(r => BigDecimal(r(25))).sum == BigDecimal(0))
      val expected = StablePartyIdentity.opaque("PAYROLL_BATCH", "237:2701", "PB")
      assert(rows.map(_(0)).groupBy(identity).mapValues(_.length).toMap == Map(expected -> 2, "0000000000" -> 2),
        s"Class 11 row must get the PB id and the class 12 decoy must stay unknown; got ${rows.map(_(0)).toVector}")
    }
  }
}
