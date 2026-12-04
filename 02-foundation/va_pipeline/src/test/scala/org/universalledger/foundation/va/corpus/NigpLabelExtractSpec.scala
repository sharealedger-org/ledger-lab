package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import org.apache.commons.csv.{CSVFormat, CSVParser}
import org.scalatest.funsuite.AnyFunSuite
import scala.collection.JavaConverters._

class NigpLabelExtractSpec extends AnyFunSuite {

  private def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("nigp-labels-test-").toFile
    def remove(x: File): Unit = { if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove); Files.delete(x.toPath) }
    try f(d) finally remove(d)
  }

  private val header = Vector("ORDERNUMBER", "VENDORID", "ORDEREDDATE", "x3", "x4", "x5", "x6", "x7", "x8", "x9", "x10",
    "x11", "x12", "NIGPCODE", "NIGPDESCRIPTION", "x15", "x16", "x17", "x18")
  require(header.size == 19)

  /** A 19-column PO record. Real files quote every field, start with a blank line, and break some records over lines. */
  private def rec(order: String, date: String, code: String, desc: String): String = {
    val f = Array.fill(19)("x")
    f(0) = order; f(1) = "V"; f(2) = date; f(13) = code; f(14) = desc
    f.map(v => "\"" + v + "\"").mkString("\t")
  }

  private def poFile(dir: File, fy: Int, records: Seq[String]): Unit = {
    val head = header.map(h => "\"" + h + "\"").mkString("\t")
    Files.write(new File(dir, s"VA_opendata_FY$fy.txt").toPath,
      ("\n" + head + "\n" + records.mkString("\n") + "\n").getBytes(StandardCharsets.UTF_8))
  }

  private def table(f: File): Vector[Vector[String]] = {
    val p = CSVParser.parse(f, StandardCharsets.UTF_8, CSVFormat.DEFAULT)
    try p.iterator().asScala.map(_.iterator().asScala.toVector).toVector finally p.close()
  }

  test("blank first line and quoted header are not read as data; header text is never a code") {
    temp { d =>
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "92000", "Software")))
      val out = new File(d, "labels.csv")
      val r = NigpLabelExtract.extractWithControls(d.getPath, out.getPath)
      val rows = table(out)
      assert(rows.head == Vector("nigp_code", "effective_start_fy", "effective_end_fy", "description"))
      assert(!rows.tail.exists(_.head == "NIGPCODE"))
      assert(rows.tail == Vector(Vector("92000", "2010", "9999", "Software")))
      assert(r.records == 1 && r.rejected == 0)
    }
  }

  test("a record broken over two physical lines is read once, with its code and description intact") {
    temp { d =>
      // The break falls inside a free-text field before the NIGP columns; the continuation line has no date, so it joins the record.
      val broken = rec("P2", "8/1/2009", "20400", "Paper").replaceFirst("\"x\"\t\"x\"\t\"x\"\t\"x\"\t\"20400\"", "\"x\"\t\"x\"\t\"x\"\t\"x\n continues\"\t\"20400\"")
      assert(broken.contains("\n"))
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "92000", "Software"), broken, rec("P3", "9/1/2009", "10100", "Pens")))
      val out = new File(d, "labels.csv")
      val r = NigpLabelExtract.extractWithControls(d.getPath, out.getPath)
      assert(table(out).tail.map(_.head).toSet == Set("92000", "20400", "10100"))
      assert(r.records == 3 && r.rejected == 0)
    }
  }

  test("a description with a comma survives RFC 4180 quoting") {
    temp { d =>
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "20400", "Paper, copy")))
      val out = new File(d, "labels.csv")
      NigpLabelExtract.extract(d.getPath, out.getPath)
      assert(table(out).tail.head == Vector("20400", "2010", "9999", "Paper, copy"))
    }
  }

  test("a code whose description changes gets adjacent dated runs; an unchanged code gets one open-ended run") {
    temp { d =>
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "92000", "Software"), rec("P2", "7/2/2009", "10100", "Pens")))
      poFile(d, 2011, Seq(rec("P3", "7/1/2010", "92000", "Software"), rec("P4", "7/2/2010", "10100", "Pens and pencils")))
      poFile(d, 2012, Seq(rec("P5", "7/1/2011", "92000", "Software"), rec("P6", "7/2/2011", "10100", "Pens and pencils")))
      val out = new File(d, "labels.csv")
      val r = NigpLabelExtract.extractWithControls(d.getPath, out.getPath)
      assert(table(out).tail == Vector(
        Vector("10100", "2010", "2010", "Pens"),
        Vector("10100", "2011", "9999", "Pens and pencils"),
        Vector("92000", "2010", "9999", "Software")))
      assert(r.codes == 2 && r.runs == 3 && r.files == 3)
    }
  }

  test("a code first seen in a later year starts there, not at the first corpus year") {
    temp { d =>
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "92000", "Software")))
      poFile(d, 2011, Seq(rec("P2", "7/1/2010", "92000", "Software"), rec("P3", "7/2/2010", "55500", "New class")))
      val out = new File(d, "labels.csv")
      NigpLabelExtract.extract(d.getPath, out.getPath)
      assert(table(out).tail.contains(Vector("55500", "2011", "9999", "New class")))
    }
  }

  test("records with a wrong field count are counted as rejected, never dropped silently") {
    temp { d =>
      val short = "\"P9\"\t\"V\"\t\"7/9/2009\"\t\"only four\""
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "92000", "Software"), short))
      val out = new File(d, "labels.csv")
      val r = NigpLabelExtract.extractWithControls(d.getPath, out.getPath)
      assert(r.records == 1 && r.rejected == 1)
    }
  }

  test("an empty code or description is skipped") {
    temp { d =>
      poFile(d, 2010, Seq(rec("P1", "7/1/2009", "", "No code"), rec("P2", "7/2/2009", "92000", ""), rec("P3", "7/3/2009", "10100", "Pens")))
      val out = new File(d, "labels.csv")
      NigpLabelExtract.extract(d.getPath, out.getPath)
      assert(table(out).tail.map(_.head) == Vector("10100"))
    }
  }

  test("a directory without PO files fails loudly") {
    temp { d => intercept[IllegalArgumentException](NigpLabelExtract.extract(d.getPath, new File(d, "x.csv").getPath)) }
  }

  test("a 0-byte year file is the declared no-PO-data placeholder: skipped, not an error; the other years still extract") {
    temp { d =>
      poFile(d, 2008, Seq(rec("P1", "7/1/2007", "92000", "Software")))
      Files.write(new File(d, "VA_opendata_FY2009.txt").toPath, Array.emptyByteArray)
      poFile(d, 2010, Seq(rec("P2", "7/1/2009", "92000", "Software")))
      val out = new File(d, "labels.csv")
      val r = NigpLabelExtract.extractWithControls(d.getPath, out.getPath)
      assert(r.files == 2 && r.records == 2)
      assert(table(out).tail == Vector(Vector("92000", "2008", "9999", "Software")))
    }
  }

  test("a directory holding only a 0-byte file fails loudly") {
    temp { d =>
      Files.write(new File(d, "VA_opendata_FY2009.txt").toPath, Array.emptyByteArray)
      intercept[IllegalArgumentException](NigpLabelExtract.extract(d.getPath, new File(d, "x.csv").getPath))
    }
  }
}
