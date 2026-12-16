package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

class EnrichVirginiaSpec extends AnyFunSuite {
  import EnrichVirginia._

  // The UTF-8 BOM as the bytes EF BB BF, read as ISO-8859-1 characters (the generator copies bytes).
  private val Bom = "\u00EF\u00BB\u00BF"
  private val ExpHeader = "AGENCY_NAME,AMOUNT,FUND_NAME,LOCALITY,OBJECT_NAME,PROGRAM_NAME,VENDOR_NAME,VOUCHER_NUMBER,VOUCHER_DATE"
  private val RevHeader = "AGENCY_NAME,AMOUNT,FUND_NAME,LOCALITY,SOURCE_TYPE,SOURCE,DEPOSIT_DATE"
  private val p = Params("test-seed", payrollBand = BigDecimal(1000), revenueBand = BigDecimal(1000), maxSplit = 50)

  private def remove(f: File): Unit = { if (f.isDirectory) Option(f.listFiles()).getOrElse(Array.empty).foreach(remove); Files.delete(f.toPath) }
  private def temp(body: File => Unit): Unit = {
    val d = Files.createTempDirectory("enrich-virginia-").toFile
    try body(d) finally remove(d)
  }
  private def write(f: File, s: String): Unit = { f.getParentFile.mkdirs(); Files.write(f.toPath, s.getBytes(StandardCharsets.ISO_8859_1)) }
  private def read(f: File): String = new String(Files.readAllBytes(f.toPath), StandardCharsets.ISO_8859_1)

  /** Fixture: BOM header, CRLF, a quoted amount, negative and zero payroll, a blank line, kept vendor rows, a revenue file. */
  private def fixture(root: File): Unit = {
    val exp =
      Bom + ExpHeader + "\r\n" +
      "\"ADMIN\",\"1,234.50\",\"GEN\",\"VIRGINIA\",\"SALARIES\",\"PROG A\",\"Payroll\",\"V1\",07-15-09\r\n" +
      "\"ADMIN\",2500.00,\"GEN\",\"VIRGINIA\",\"SUPPLIES\",\"PROG A\",\"ACME CO, INC\",\"V2\",07-16-09\r\n" +
      "\r\n" +
      "\"ADMIN\",-7000.10,\"GEN\",\"VIRGINIA\",\"SALARIES\",\"PROG A\",\"PAYROLL\",\"V3\",08-01-09\r\n" +
      "\"ADMIN\",0,\"GEN\",\"VIRGINIA\",\"SALARIES\",\"PROG A\",\"Payroll\",\"V4\",08-02-09\r\n" +
      "\"ADMIN\",-0.01,\"GEN\",\"VIRGINIA\",\"SALARIES\",\"PROG A\",\"Payroll\",\"V5\",08-03-09\r\n" +
      "\"ADMIN\",5.00,\"GEN\",\"VIRGINIA\",\"SALARIES\",\"PROG A\",\"Payroll\",\"V6\",08-04-09"   // no final newline
    val rev =
      RevHeader + "\n" +
      "\"TAX\",9000.55,\"GEN\",\"VIRGINIA\",\"Taxes\",\"EMPLOYER WITHHOLDING TAXES\",07-31-09\n" +
      "\"TAX\",120.00,\"GEN\",\"VIRGINIA\",\"Other\",\"COPY FEES\",07-31-09\n"
    write(new File(root, "FY 2009 Expenditure/Expenditures Jul 2009.csv"), exp)
    write(new File(root, "FY 2009 Revenue/Revenues Jul 2009.csv"), rev)
  }

  private def generated(body: (File, File) => Unit): Unit = temp { d =>
    val source = new File(d, "src"); val out = new File(d, "out"); fixture(source)
    EnrichVirginiaRun.generate(source, out, 2009, p)
    body(source, out)
  }

  test("kept rows are unchanged bytes, payroll and tax rows are replaced, only AMOUNT differs") {
    generated { (source, out) =>
      val before = read(new File(source, "FY 2009 Expenditure/Expenditures Jul 2009.csv"))
      val after = read(new File(out, "VARawFiles/FY 2009 Expenditure/Expenditures Jul 2009.csv"))
      assert(after.contains("\"ADMIN\",2500.00,\"GEN\",\"VIRGINIA\",\"SUPPLIES\",\"PROG A\",\"ACME CO, INC\",\"V2\",07-16-09\r\n"))
      assert(after.startsWith(Bom + ExpHeader + "\r\n"))
      // The last original row has no final newline, so the last generated part must not have one either.
      assert(before.endsWith("08-04-09") && after.endsWith("08-04-09"))
      val gen = after.split("\r\n").filter(l => l.contains("Payroll") || l.contains("PAYROLL"))
      assert(gen.length > 3 && gen.forall(l => l.contains("\"ADMIN\"") && l.contains("\"SALARIES\"") && l.contains("09,") == false))
      // Only AMOUNT differs: the text with the amount field blanked is identical for every part of the V1 row.
      def blank(l: String) = replaceAmount(l, "X")
      val v1 = gen.filter(_.contains("\"V1\"")).map(blank).distinct
      assert(v1.length == 1 && v1.head.endsWith("\"Payroll\",\"V1\",07-15-09"))
      val rev = read(new File(out, "VARawFiles/FY 2009 Revenue/Revenues Jul 2009.csv"))
      assert(rev.contains("\"TAX\",120.00,\"GEN\",\"VIRGINIA\",\"Other\",\"COPY FEES\",07-31-09\n"))
    }
  }

  test("every control passes on a fresh generation, and the reconstruction is the original hash") {
    generated { (source, out) =>
      assert(EnrichVirginiaRun.verify(out, 2009, p))
      assert(new File(out, "ENRICH_VERIFIED_2009").isFile)
      val rel = "FY 2009 Expenditure/Expenditures Jul 2009.csv"
      val original = Files.readAllBytes(new File(source, rel).toPath)
      val rebuilt = EnrichVirginiaRun.reconstruct(new File(out, "VARawFiles/" + rel), new File(out, "audit/" + rel + ".audit.csv"),
        new File(out, "party_inputs/VARawFiles/" + rel + ".ids"), rel)
      assert(rebuilt == hex(sha256().digest(original)))
    }
  }

  test("splitAmounts sums exactly for positive, negative, zero and awkward totals") {
    for (t <- Seq("1234.50", "-7000.10", "0", "-0.01", "5.00", "100.03", "0.07").map(BigDecimal(_)); n <- Seq(1, 2, 3, 7, 50)) {
      val parts = splitAmounts(t, n)
      assert(parts.size == n && parts.sum == t, s"total=$t n=$n parts=$parts")
    }
  }

  test("party ids are deterministic, opaque in shape, and differ across seeds") {
    val a = partyId(p, "payroll", "ADMIN", "f#1", 0, 2009)
    assert(a == partyId(p, "payroll", "ADMIN", "f#1", 0, 2009))
    assert(org.universalledger.foundation.va.corpus.StablePartyIdentity.hasCommonShape(a))
    assert(a != partyId(Params("other-seed"), "payroll", "ADMIN", "f#1", 0, 2009))
  }

  test("must fail 1: an altered part amount fails the sum control") {
    generated { (_, out) =>
      val f = new File(out, "VARawFiles/FY 2009 Expenditure/Expenditures Jul 2009.csv")
      val text = read(f)
      write(f, text.replaceFirst("\"ADMIN\",(-?[0-9.]+),", "\"ADMIN\",999999.99,"))
      assert(!EnrichVirginiaRun.verify(out, 2009, p))
      assert(!new File(out, "ENRICH_VERIFIED_2009").exists())
    }
  }

  test("must fail 2: a dropped audit row fails the reproduction control") {
    generated { (_, out) =>
      val f = new File(out, "audit/FY 2009 Expenditure/Expenditures Jul 2009.csv.audit.csv")
      val lines = read(f).split("\n")
      write(f, (lines.take(1) ++ lines.drop(2)).mkString("\n") + "\n")
      assert(!EnrichVirginiaRun.verify(out, 2009, p))
    }
  }

  test("must fail 3: marking a generated row as original fails the added-rows control") {
    generated { (_, out) =>
      val f = new File(out, "party_inputs/VARawFiles/FY 2009 Expenditure/Expenditures Jul 2009.csv.ids")
      val lines = read(f).split("\n")
      val i = lines.indexWhere(_ != "-")
      assert(i >= 0)
      lines(i) = "-"
      write(f, lines.mkString("\n") + "\n")
      assert(!EnrichVirginiaRun.verify(out, 2009, p))
    }
  }

  test("the enriched file has one ids line per data line, '-' only on kept rows") {
    generated { (_, out) =>
      val rel = "FY 2009 Expenditure/Expenditures Jul 2009.csv"
      val enriched = new LineReader(new java.io.FileInputStream(new File(out, "VARawFiles/" + rel)))
      var n = -1; var l = enriched.next(); while (l != null) { n += 1; l = enriched.next() }; enriched.close()
      val ids = read(new File(out, "party_inputs/VARawFiles/" + rel + ".ids")).split("\n")
      assert(ids.length == n)
      // kept rows: the vendor row and the blank line. No payroll part is marked '-'.
      assert(ids.count(_ == "-") == 2)
    }
  }
}
