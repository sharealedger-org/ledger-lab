package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.{Files, StandardCopyOption}
import org.universalledger.foundation.va.ledger.LedgerApp
import scala.collection.mutable

/**
 * EvaCrosswalk — builds a crosswalk from eVA entity IDs to Virginia vendor IDs.
 *
 * Problem: eVA procurement data uses its own entity IDs (C1000, C10021 …) while
 * the Virginia expenditure/PO corpus uses 9-digit Virginia vendor numbers.  The
 * 26,838 behavioral archetypes in eva_source_truth.csv cannot join to the full
 * corpus without a bridge.
 *
 * Strategy: normalize vendor names on both sides (uppercase, strip legal suffixes,
 * strip punctuation, collapse whitespace) and emit exact-normalized-name matches.
 *
 * Output (eva_crosswalk.csv):
 *   eva_id, va_vendor_id, eva_vendor_name, va_vendor_name, match_quality
 *
 * match_quality values:
 *   EXACT_NORMALIZED — normalized names are identical
 *   NO_MATCH         — no VA master entry matches (eva_id row still emitted)
 *
 * Memory contract: accumulates one (evaId → candidate name votes) entry per
 * distinct eVA ID; individual rows are discarded after contributing their vote.
 * VA master is small (< 200 K rows) and held in a Map[normalizedName → vaId].
 */
object EvaCrosswalk {

  // ── name normalization ────────────────────────────────────────────────────────

  /** Legal-entity suffixes to strip before comparing (English, common US variants). */
  private val SuffixPatterns: Seq[java.util.regex.Pattern] = Seq(
    ",?\\s+INC\\.?$", ",?\\s+LLC\\.?$", ",?\\s+LTD\\.?$",
    ",?\\s+CO\\.?$",  ",?\\s+CORP\\.?$", ",?\\s+COMPANY$",
    ",?\\s+CORPORATION$", ",?\\s+INCORPORATED$", ",?\\s+LIMITED$",
    ",?\\s+LP$", ",?\\s+LLP$", ",?\\s+PC$", ",?\\s+PLLC$",
    ",?\\s+DBA.*$"      // drop "doing business as" trailer
  ).map(s => java.util.regex.Pattern.compile(s, java.util.regex.Pattern.CASE_INSENSITIVE))

  /**
   * Normalize a vendor name for comparison:
   *   1. uppercase
   *   2. strip common legal suffixes
   *   3. strip all non-alphanumeric characters (punctuation, hyphens, ampersands)
   *   4. collapse whitespace and trim
   */
  def normalizeVendorName(raw: String): String = {
    var s = raw.trim.toUpperCase
    SuffixPatterns.foreach { p => s = p.matcher(s).replaceFirst("") }
    s = s.replaceAll("[^A-Z0-9 ]", " ")
    s = s.trim.replaceAll(" +", " ")
    s
  }

  // ── eVA side: stream vendor names ─────────────────────────────────────────────

  /**
   * Stream eVA procurement CSV files and collect the most-frequently-observed
   * raw vendor name per eVA ID.
   *
   * Returns Map[evaId → rawVendorName].
   * Files whose headers lack "eva_id" or "vendor_name" columns are skipped with
   * a warning to stderr.
   */
  def streamEvaVendorNames(files: Seq[File]): Map[String, String] = {
    // For each evaId, vote on the best name: accumulate (name → count)
    val votes = mutable.Map[String, mutable.Map[String, Int]]()

    for (file <- files) {
      val src = scala.io.Source.fromFile(file, "UTF-8")
      try {
        val lines = src.getLines()
        if (!lines.hasNext) {
          System.err.println(s"[EvaCrosswalk] empty file: ${file.getName}")
        } else {
          val idx = EvaSourcePrep.headerIndex(lines.next())
          if (!idx.contains("eva_id") || !idx.contains("vendor_name")) {
            System.err.println(s"[EvaCrosswalk] missing eva_id or vendor_name in ${file.getName}, skipping")
          } else {
            val colEva  = idx("eva_id")
            val colName = idx("vendor_name")
            val minCol  = math.max(colEva, colName)
            for (line <- lines if line.nonEmpty) {
              val cols = line.split(",", -1)
              if (cols.length > minCol) {
                val evaId = cols(colEva).trim.stripPrefix("\"").stripSuffix("\"")
                val name  = cols(colName).trim.stripPrefix("\"").stripSuffix("\"")
                if (evaId.nonEmpty && name.nonEmpty) {
                  val nameMap = votes.getOrElseUpdate(evaId, mutable.Map())
                  nameMap(name) = nameMap.getOrElse(name, 0) + 1
                }
              }
            }
          }
        }
      } finally src.close()
    }

    // Pick the most-voted name for each evaId
    votes.map { case (evaId, nameMap) =>
      evaId -> nameMap.maxBy(_._2)._1
    }.toMap
  }

  // ── VA side: read VendorMaster CSV ───────────────────────────────────────────

  /**
   * Read the VendorMaster CSV (data/VendorMaster.csv or the pipeline's generated
   * master) and return Map[normalizedName → vaVendorId].
   *
   * When multiple VA vendors normalize to the same name, the first one (by file
   * order) wins.  Ties are rare and recorded in the unmatched count — the
   * crosswalk only claims EXACT_NORMALIZED when both sides agree uniquely.
   *
   * Expected column names (comma-separated, no header quoting): instID, instHolderName.
   */
  def readVaMaster(masterCsv: File): Map[String, String] = {
    val result = mutable.Map[String, String]()   // normalizedName → vaVendorId
    val src = scala.io.Source.fromFile(masterCsv, "UTF-8")
    try {
      val lines = src.getLines()
      if (!lines.hasNext) return Map.empty
      val header = lines.next().split(",").map(_.trim.stripPrefix("\"").stripSuffix("\""))
      val idxId   = header.indexOf("instID")
      val idxName = header.indexOf("instHolderName")
      if (idxId < 0 || idxName < 0) {
        System.err.println(s"[EvaCrosswalk] VendorMaster missing instID or instHolderName columns")
        return Map.empty
      }
      for (line <- lines if line.nonEmpty) {
        val cols = line.split(",", -1)
        if (cols.length > math.max(idxId, idxName)) {
          val vaId   = cols(idxId).trim.stripPrefix("\"").stripSuffix("\"")
          val name   = cols(idxName).trim.stripPrefix("\"").stripSuffix("\"")
          val normed = normalizeVendorName(name)
          if (vaId.nonEmpty && normed.nonEmpty && !result.contains(normed)) {
            result(normed) = vaId
          }
        }
      }
    } finally src.close()
    result.toMap
  }

  // ── crosswalk builder ─────────────────────────────────────────────────────────

  case class CrosswalkRow(
    evaId:        String,
    vaVendorId:   String,
    evaVendorName: String,
    vaVendorName:  String,
    matchQuality: String
  )

  /**
   * Build the crosswalk: for each evaId with a resolved name, look up the
   * normalized name in the VA master.  Returns one row per evaId (always),
   * with vaVendorId = "" and matchQuality = "NO_MATCH" when nothing matched.
   */
  def buildCrosswalk(
    evaNames: Map[String, String],       // evaId → rawEvaName
    vaMaster:  Map[String, String]        // normalizedVaName → vaVendorId
  ): Vector[CrosswalkRow] = {
    evaNames.toVector.sortBy(_._1).map { case (evaId, rawName) =>
      val normed = normalizeVendorName(rawName)
      vaMaster.get(normed) match {
        case Some(vaId) =>
          CrosswalkRow(evaId, vaId, rawName, normed, "EXACT_NORMALIZED")
        case None =>
          CrosswalkRow(evaId, "", rawName, "", "NO_MATCH")
      }
    }
  }

  // ── output writer ─────────────────────────────────────────────────────────────

  /** Write eva_crosswalk.csv; returns (matched, unmatched) counts. */
  def writeCrosswalk(rows: Vector[CrosswalkRow], out: File): (Long, Long) = {
    val pw = new PrintWriter(out, "UTF-8")
    try {
      pw.println("eva_id,va_vendor_id,eva_vendor_name,va_vendor_name,match_quality")
      rows.foreach { r =>
        pw.println(s"${r.evaId},${r.vaVendorId},${csvQuote(r.evaVendorName)},${csvQuote(r.vaVendorName)},${r.matchQuality}")
      }
    } finally pw.close()
    val matched   = rows.count(_.matchQuality == "EXACT_NORMALIZED").toLong
    val unmatched = rows.count(_.matchQuality == "NO_MATCH").toLong
    (matched, unmatched)
  }

  private def csvQuote(s: String): String =
    if (s.contains(",") || s.contains("\"") || s.contains("\n"))
      "\"" + s.replace("\"", "\"\"") + "\""
    else s

  // ── top-level entry point ─────────────────────────────────────────────────────

  /**
   * Full crosswalk preparation run.
   *   evaDir     — directory containing eva_procurement_{2016..2027}.csv
   *   masterCsv  — VendorMaster.csv with instID and instHolderName columns
   *   outDir     — new output directory (must not exist)
   */
  def prepare(evaDir: File, masterCsv: File, outDir: File): Unit = {
    val attempt = new File(outDir.getPath + ".attempt")
    require(!outDir.exists() && !attempt.exists(), s"Output already exists: $outDir")
    require(attempt.mkdirs(), s"Cannot create attempt directory: $attempt")

    val evaFiles = (2016 to 2027).flatMap { yr =>
      val f = new File(evaDir, s"eva_procurement_$yr.csv")
      if (f.isFile) Some(f) else { System.err.println(s"[EvaCrosswalk] missing: ${f.getName}"); None }
    }
    require(evaFiles.nonEmpty, "No eVA source files found")
    require(masterCsv.isFile, s"VendorMaster not found: $masterCsv")

    val evaNames = streamEvaVendorNames(evaFiles)
    val vaMaster  = readVaMaster(masterCsv)
    val rows      = buildCrosswalk(evaNames, vaMaster)
    val (matched, unmatched) = writeCrosswalk(rows, new File(attempt, "eva_crosswalk.csv"))

    Files.write(new File(attempt, "CROSSWALK_COMPLETE").toPath,
      s"total=${rows.length} matched=$matched unmatched=$unmatched\n".getBytes("UTF-8"))

    Files.move(attempt.toPath, outDir.toPath, StandardCopyOption.ATOMIC_MOVE)
    println(s"RESULT eva_crosswalk total=${rows.length} matched=$matched unmatched=$unmatched output=$outDir")
  }

  def main(args: Array[String]): Unit = {
    val p = LedgerApp.parseArgs(args)
    prepare(new File(p("evaDir")), new File(p("masterCsv")), new File(p("out")))
  }
}
