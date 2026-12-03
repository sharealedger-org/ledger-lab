package org.universalledger.foundation.va.corpus

import java.io.{BufferedReader, BufferedWriter, File, FileReader, FileWriter, PrintWriter}
import scala.collection.mutable

/**
 * NigpLabelExtract — one-time utility that builds aim_nigp_labels.csv from raw PO files.
 *
 * Purpose: produce a display-label sidecar for MilmSession without coupling label data
 * to the corpus sort/engine pass.  Labels are decoration; codes flow through the engine.
 * This utility is run once from the raw PO files and stored in data/.  The corpus pass
 * never touches it.
 *
 * Design rationale:
 *   NIGP descriptions live in raw PO files (column 14: NIGPDESCRIPTION).  They never need
 *   to flow through the external sort, the posting engine, or the reporting pass — only the
 *   5-digit code (column 13: NIGPCODE) is a sort key.  Injecting descriptions into the
 *   engine path would add bytes to every sorted SJE row for every PO record — roughly 15–20
 *   bytes/row × 15.6M PO rows = 230–310 MB of additional sort I/O per corpus pass.
 *
 *   Instead: stream the PO files once here (< 1 second), write a small lookup file
 *   (~5,000 rows × 30 bytes = 150 KB), and have MilmSession read it at session open.
 *
 * Output schema (aim_nigp_labels.csv):
 *   nigp_code, description
 *
 * Usage (from LedgerApp dispatcher, step "nle"):
 *   --step nle --inPath data/VAPOData/ --out data/aim_nigp_labels.csv
 *
 * Or call NigpLabelExtract.extract() directly in a Scala session.
 */
object NigpLabelExtract {

  // PO file column indices (tab-delimited, 0-indexed after header)
  private val NIGP_CODE_COL = 13
  private val NIGP_DESC_COL = 14

  /**
   * Stream all VA PO files in poDir, accumulate the first observed NIGP description
   * for each code, and write aim_nigp_labels.csv to outPath.
   *
   * @param poDir    directory containing VA_opendata_FY20YY.txt files
   * @param outPath  output CSV path (created or overwritten)
   * @return         number of distinct NIGP codes written
   */
  def extract(poDir: String, outPath: String): Int = {
    val labels = mutable.LinkedHashMap[String, String]() // code → first-seen description

    val dir = new File(poDir)
    require(dir.isDirectory, s"NigpLabelExtract: not a directory: $poDir")

    val files = Option(dir.listFiles()).getOrElse(Array.empty[File])
      .filter(f => f.isFile && f.getName.startsWith("VA_opendata_FY20") && f.getName.endsWith(".txt"))
      .sortBy(_.getName)

    for (f <- files) {
      val br = new BufferedReader(new FileReader(f))
      try {
        val header = br.readLine()
        if (header != null) {
          var line = br.readLine()
          while (line != null) {
            val cols = line.split("\t", -1)
            if (cols.length > NIGP_DESC_COL) {
              val code = cols(NIGP_CODE_COL).trim
              val desc = cols(NIGP_DESC_COL).trim
              if (code.nonEmpty && desc.nonEmpty && !labels.contains(code))
                labels(code) = desc
            }
            line = br.readLine()
          }
        }
      } finally br.close()
    }

    val pw = new PrintWriter(new BufferedWriter(new FileWriter(outPath)))
    try {
      pw.println("nigp_code,description")
      labels.foreach { case (code, desc) =>
        // Escape description: replace any comma or newline with a space.
        pw.println(code + "," + desc.replace(",", " ").replace("\n", " ").replace("\r", " "))
      }
    } finally pw.close()

    println(s"NigpLabelExtract: wrote ${labels.size} NIGP codes → $outPath")
    labels.size
  }
}
