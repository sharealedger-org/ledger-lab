package org.universalledger.foundation.va.corpus

import java.io.{BufferedInputStream, BufferedWriter, File, FileInputStream, FileWriter, PrintWriter}
import scala.collection.mutable
import org.universalledger.foundation.va.ledger.PORecordReader
import org.universalledger.foundation.va.ledger.ReportingSupport.csv

/**
 * NigpLabelExtract — builds the dated NIGP commodity label reference table from the raw PO files.
 *
 * Purpose: produce `aRefNigpCSV.txt`, read by the reporting extract (ReportingPass) like the other
 * `aRef*` reference tables, so relationships.csv carries `commodity_description`. Labels are decoration;
 * the code is what flows through sort and posting. Descriptions never enter the sorted SJE path.
 *
 * Input: VA_opendata_FY20YY.txt files (tab-delimited, a blank first line, then the header). Records are
 * found with PORecordReader, which handles embedded line breaks and the blank leading line. Rejected
 * records are counted and reported, never silently dropped. Size is about 6 GB for FY2003–FY2018; this is a
 * single-threaded streaming pass with one small map per file plus one small map across files.
 *
 * Output schema (aRefNigpCSV.txt, comma-separated, RFC 4180 quoting):
 *   nigp_code, effective_start_fy, effective_end_fy, description
 * One row per (code, description) run. effective_end_fy is 9999 on the latest run. A run ends the year
 * before the next run for the same code starts. The first run starts at the first fiscal year the code
 * is seen in these files; earlier years are unknown, not "always".
 *
 * Within one file, the first description seen for a code is used. The extract join keys on code alone
 * and takes the latest run (ReportingPass); the dates are carried so a date-effective join can be added later.
 *
 * Usage (LedgerApp step "nle"): --step nle --inPath <dir with VA_opendata_FY20YY.txt> --out data/aRefNigpCSV.txt
 */
object NigpLabelExtract {

  // 0-indexed columns in the 19-column PO files: header text NIGPCODE, NIGPDESCRIPTION.
  private val NIGP_CODE_COL = 13
  private val NIGP_DESC_COL = 14
  private val OPEN_END = 9999
  private val FileName = """VA_opendata_FY(20\d\d)\.txt""".r

  /** One description run for a code: [startFy, endFy] where endFy is filled in at write time. */
  final case class Run(startFy: Int, description: String)

  /** What a pass observed; returned so tests and the caller can check controls. */
  final case class Result(codes: Int, runs: Int, files: Int, records: Long, rejected: Long)

  def extract(poDir: String, outPath: String): Int = extractWithControls(poDir, outPath).codes

  def extractWithControls(poDir: String, outPath: String): Result = {
    val dir = new File(poDir)
    require(dir.isDirectory, s"NigpLabelExtract: not a directory: $poDir")

    val named = Option(dir.listFiles()).getOrElse(Array.empty[File])
      .filter(f => f.isFile && FileName.pattern.matcher(f.getName).matches())
      .sortBy(_.getName)
    // A 0-byte file is the declared "no PO data for this year" placeholder (FY2009; see
    // FULL_CORPUS_RUN_CHECKLIST.md). It is reported, not read.
    val (empty, files) = named.partition(_.length() == 0L)
    empty.foreach(f => println(s"NigpLabelExtract: skipping empty file ${f.getName}"))
    require(files.nonEmpty, s"NigpLabelExtract: no non-empty VA_opendata_FY20YY.txt files in $poDir")

    val runs = mutable.LinkedHashMap[String, mutable.ArrayBuffer[Run]]()
    var records = 0L
    var rejected = 0L

    for (f <- files) {
      val fy = f.getName match { case FileName(y) => y.toInt }
      val seen = mutable.LinkedHashMap[String, String]() // code -> first description in this file
      val reader = new PORecordReader(new BufferedInputStream(new FileInputStream(f), 1 << 20))
      try {
        require(reader.headerFieldCount > NIGP_DESC_COL, s"NigpLabelExtract: ${f.getName} has ${reader.headerFieldCount} columns")
        while (reader.hasNext) reader.next() match {
          case r: PORecordReader.Rec =>
            records += 1
            val code = r.fields(NIGP_CODE_COL).trim
            val desc = r.fields(NIGP_DESC_COL).trim
            if (code.nonEmpty && desc.nonEmpty && !seen.contains(code)) seen(code) = desc
          case _: PORecordReader.Rej => rejected += 1
        }
      } finally reader.close()

      seen.foreach { case (code, desc) =>
        val list = runs.getOrElseUpdate(code, mutable.ArrayBuffer[Run]())
        if (list.isEmpty || list.last.description != desc) list += Run(fy, desc)
      }
    }

    val pw = new PrintWriter(new BufferedWriter(new FileWriter(outPath)))
    var written = 0
    try {
      pw.println("nigp_code,effective_start_fy,effective_end_fy,description")
      runs.toVector.sortBy(_._1).foreach { case (code, list) =>
        list.zipWithIndex.foreach { case (run, i) =>
          val end = if (i + 1 < list.size) list(i + 1).startFy - 1 else OPEN_END
          pw.println(csv(Seq(code, run.startFy, end, run.description)))
          written += 1
        }
      }
    } finally pw.close()

    val result = Result(runs.size, written, files.length, records, rejected)
    println(s"NigpLabelExtract: ${result.codes} codes, ${result.runs} runs, ${result.files} files, " +
      s"${result.records} records read, ${result.rejected} rejected → $outPath")
    result
  }
}
