package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite
import org.universalledger.foundation.va.ledger.standardizeAndSort
import scala.io.Source

/** Engine hook for enrichment: TTL with --partyInputs carries generated party ids; without it nothing changes. */
class EnrichVirginiaTtlSpec extends AnyFunSuite {
  private val p = EnrichVirginia.Params("ttl-seed", payrollBand = BigDecimal(100), revenueBand = BigDecimal(100), maxSplit = 8)

  private def withTemp(body: Path => Unit): Unit = {
    val root = Paths.get("../../session-run.tmp").toAbsolutePath.normalize()
    Files.createDirectories(root)
    val dir = Files.createTempDirectory(root, "enrich-ttl-")
    def remove(f: File): Unit = { if (f.isDirectory) Option(f.listFiles()).getOrElse(Array.empty).foreach(remove); Files.deleteIfExists(f.toPath) }
    try body(dir) finally remove(dir.toFile)
  }

  private def write(f: Path, s: String): Unit = { Files.createDirectories(f.getParent); Files.write(f, s.getBytes("UTF-8")) }

  private def refs(dir: Path): Unit = {
    Files.createDirectories(dir)
    write(dir.resolve("aRefAgencyCSV.txt"), "AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME\n204,237,The College of William and Mary in Virginia\n")
    write(dir.resolve("aRefFundCSV.txt"), "FNDDTL_FUND_DETAIL_KEY,FNDDTL_FUND_DETAIL_CODE,FNDDTL_FUND_DETAIL_NAME,FND_FUND_CODE,FND_FUND_NAME\n1552,0100,HIGHER EDUCATION OPERATING,01,GENERAL\n")
    write(dir.resolve("aRefObjectCSV.txt"), "OBJ_OBJECT_KEY,2-DIGIT OBJECT CODE,2-DIGIT OBJECT NAME,4-DIGIT OBJECT CODE,4-DIGIT OBJECT NAME\n56,12,CONTRACTUAL SERVICES,1260,LAUNDRY & LINEN SERVICES\n")
    write(dir.resolve("aRefProgramCSV.txt"), "SPRG_SUB_PROGRAM_KEY,PFCN_FUNCTION_CODE,PFCN_FUNCTION_NAME,PRG_PROGRAM_CODE,PRG_PROGRAM_NAME,SPRG_SUB_PROGRAM_CODE,,SPRG_SUB_PROGRAM_NAME\n2701,1,EDUCATION,201,INSTRUCTION,20101,,CUSTODIAL SERVICE\n")
    write(dir.resolve("aRefSourceCSV.txt"), "SRC_SOURCE_KEY,SRCCLS_SOURCE_CLASS_CODE,SRCCLS_SOURCE_CLASS_NAME,SRC_SOURCE_CODE,,SRC_SOURCE_NAME\n801,1,TAXES,1001,,EMPLOYER WITHHOLDING TAXES\n")
  }

  private val ExpHeader = "\"AGENCY_NAME\",\"AMOUNT\",\"FUND_NAME\",\"LOCALITY\",\"OBJECT_NAME\",\"PROGRAM_NAME\",\"VENDOR_NAME\",\"VOUCHER_NUMBER\",\"VOUCHER_DATE\""
  private val RevHeader = "\"AGENCY_NAME\",\"AMOUNT\",\"FUND_NAME\",\"LOCALITY\",\"SOURCE_TYPE\",\"SOURCE\",\"DEPOSIT_DATE\""
  private val Agency = "\"The College of William and Mary in Virginia\""

  private def source(root: Path): Unit = {
    val exp = Seq(ExpHeader,
      s"""$Agency,450.00,"HIGHER EDUCATION OPERATING","VIRGINIA","LAUNDRY & LINEN SERVICES","CUSTODIAL SERVICE","PAYROLL","P1",07-08-02""",
      s"""$Agency,45.32,"HIGHER EDUCATION OPERATING","VIRGINIA","LAUNDRY & LINEN SERVICES","CUSTODIAL SERVICE","SERVITEX INC","V1",07-09-02""",
      s"""$Agency,-120.00,"HIGHER EDUCATION OPERATING","VIRGINIA","LAUNDRY & LINEN SERVICES","CUSTODIAL SERVICE","Payroll","P2",07-10-02""").mkString("\n") + "\n"
    val rev = Seq(RevHeader,
      s"""$Agency,1000.00,"HIGHER EDUCATION OPERATING","VIRGINIA","TAXES","EMPLOYER WITHHOLDING TAXES",07-31-02""").mkString("\n") + "\n"
    write(root.resolve("FY 2003 Expenditure/Expenditures Jul 2002.csv"), exp)
    write(root.resolve("FY 2003 Revenue/Revenues Jul 2002.csv"), rev)
  }

  private def rows(f: File): Vector[Array[String]] = {
    val s = Source.fromFile(f, "UTF-8")
    try s.getLines().filter(_.nonEmpty).map(_.split(",", -1)).toVector finally s.close()
  }

  test("TTL with partyInputs gives generated rows their generated ids, keeps original rows, and ties to the unenriched totals") {
    withTemp { tmp =>
      val original = tmp.resolve("orig"); val refDir = tmp.resolve("refs"); val enrichedRoot = tmp.resolve("enriched")
      source(original); refs(refDir)
      val master = tmp.resolve("vendorMaster.csv")
      write(master, "instID,instHolderName,instEffectDate,instEffectEndDate\n0000000001,SERVITEX INC,2001-01-01,9999-99-99\n")
      EnrichVirginiaRun.generate(original.toFile, enrichedRoot.toFile, 2003, p)
      assert(EnrichVirginiaRun.verify(enrichedRoot.toFile, 2003, p))

      val base = Map("vendormaster" -> master.toString, "refPath" -> refDir.toString, "year" -> "03", "type" -> "B",
        "periodGranularity" -> "monthly", "identityMode" -> "opaque", "agencyUnattributed" -> "true")
      val outPlain = Files.createDirectory(tmp.resolve("outPlain")); val outEnriched = Files.createDirectory(tmp.resolve("outEnriched"))
      standardizeAndSort.applyAPA(base ++ Map("inPath" -> original.toString, "outPath" -> outPlain.toString))
      standardizeAndSort.applyAPA(base ++ Map("inPath" -> enrichedRoot.resolve("VARawFiles").toString, "outPath" -> outEnriched.toString,
        "partyInputs" -> enrichedRoot.resolve("party_inputs").toString))

      val plain = outPlain.toFile.listFiles().filter(_.getName.startsWith("SortedJE")).toVector.flatMap(rows)
      val enriched = outEnriched.toFile.listFiles().filter(_.getName.startsWith("SortedJE")).toVector.flatMap(rows)
      // Amounts by family tie exactly: the replacement parts sum to the original rows.
      def total(r: Vector[Array[String]], fam: String) = r.filter(_(16).startsWith(fam)).map(x => BigDecimal(x(25))).sum
      assert(total(plain, "EXP") == total(enriched, "EXP") && total(plain, "REV") == total(enriched, "REV"))
      assert(enriched.size > plain.size)
      // Journals still balance.
      assert(enriched.groupBy(_(3)).values.forall(_.map(x => BigDecimal(x(25))).sum == 0))
      // Plain run: payroll and revenue collapse to agency-unattributed or the zero sentinel. Enriched run: they use generated ids.
      val crosswalk = rows(outEnriched.resolve("IdentityCrosswalkFY2003.csv").toFile).tail
      val generatedKinds = crosswalk.filter(_(2) == "generated_party")
      assert(generatedKinds.nonEmpty && generatedKinds.forall(_(0).matches("v[0-9]{36}")))
      val generatedIds = generatedKinds.map(_(0)).toSet
      val generatedRows = enriched.filter(r => generatedIds(r(0)))
      assert(generatedRows.nonEmpty)
      // The real vendor row keeps its original master vendor id and is the only EXP row not carried by a generated id.
      val vendorId = org.universalledger.foundation.va.corpus.StablePartyIdentity.observedVendor("0000000001")
      assert(enriched.exists(r => r(0) == vendorId && r(16).startsWith("EXP")))
      assert(enriched.filter(r => r(16).startsWith("EXP") && !generatedIds(r(0))).forall(_(0) == vendorId))
      // The merge step validates every crosswalk entry; generated parties must pass it, and a forged one must not.
      val crosswalkPath = outEnriched.resolve("IdentityCrosswalkFY2003.csv")
      val validated = standardizeAndSort.validateIdentityCrosswalks(Seq(crosswalkPath -> "APA"))
      assert(generatedIds.subsetOf(validated._1))
      val lines = new String(Files.readAllBytes(crosswalkPath), "UTF-8").split("\n").toVector
      val forgedLine = lines.tail.find(_.contains("generated_party")).get.replace("enrich_virginia_v1", "other_rule")
      Files.write(crosswalkPath, (lines.head +: lines.tail.map(l => if (l.contains("generated_party")) forgedLine else l)).mkString("\n").getBytes("UTF-8"))
      intercept[IllegalArgumentException](standardizeAndSort.validateIdentityCrosswalks(Seq(crosswalkPath -> "APA")))
    }
  }

  test("TTL fails when the party id file is short") {
    withTemp { tmp =>
      val original = tmp.resolve("orig"); val refDir = tmp.resolve("refs"); val enrichedRoot = tmp.resolve("enriched")
      source(original); refs(refDir)
      val master = tmp.resolve("vendorMaster.csv")
      write(master, "instID,instHolderName,instEffectDate,instEffectEndDate\n0000000001,SERVITEX INC,2001-01-01,9999-99-99\n")
      EnrichVirginiaRun.generate(original.toFile, enrichedRoot.toFile, 2003, p)
      val ids = enrichedRoot.resolve("party_inputs/VARawFiles/FY 2003 Expenditure/Expenditures Jul 2002.csv.ids")
      val lines = new String(Files.readAllBytes(ids), "ISO-8859-1").split("\n")
      Files.write(ids, lines.dropRight(1).mkString("\n").getBytes("ISO-8859-1"))
      val out = Files.createDirectory(tmp.resolve("out"))
      val failure = intercept[IllegalArgumentException] {
        standardizeAndSort.applyAPA(Map("vendormaster" -> master.toString, "refPath" -> refDir.toString, "year" -> "03", "type" -> "E",
          "periodGranularity" -> "monthly", "identityMode" -> "opaque", "agencyUnattributed" -> "true",
          "inPath" -> enrichedRoot.resolve("VARawFiles").toString, "outPath" -> out.toString,
          "partyInputs" -> enrichedRoot.resolve("party_inputs").toString))
      }
      assert(failure.getMessage.contains("Missing party id"))
    }
  }
}
