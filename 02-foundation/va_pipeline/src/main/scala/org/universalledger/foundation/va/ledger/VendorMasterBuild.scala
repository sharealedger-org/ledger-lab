package org.universalledger.foundation.va.ledger

import java.io.{File, PrintWriter}
import java.nio.file.{Files, StandardCopyOption}
import java.nio.charset.StandardCharsets
import scala.collection.mutable

/**
 * VendorMasterBuild — build VendorMaster_full.csv from raw PO files.
 *
 * Problem: standardizeAndSort resolves payment transIPID by looking up
 * VENDOR_NAME.toUpperCase → instID in VendorMaster.  When VendorMaster is
 * incomplete, unmatched payments land in the zero-vendor group (UNKNOWN_INST),
 * losing their instrument identity before posting.
 *
 * The PO files (VA_opendata_FY20XX.txt) carry both VENDORID (col 6) and
 * VENDORNAME (col 7) on every row — they are the authoritative name→ID mapping
 * for the Virginia corpus.  This step streams all 14 years of PO files and
 * produces the complete VendorMaster_full.csv.
 *
 * Deduplication rules (matching what standardizeAndSort.uniqueLookup enforces):
 *   - Same VENDORNAME, same VENDORID → one row (keep first occurrence)
 *   - Same VENDORNAME, different VENDORIDs → keep the VENDORID seen most often;
 *     log a NAME_COLLISION warning to stderr (this is a data quality issue, not
 *     a code bug)
 *   - Different VENDORNAMEs, same VENDORID → all retained as separate rows
 *     (a vendor may trade under multiple names; each name resolves to its ID)
 *
 * Output schema matches VendorMaster.scala / standardizeAndSort.loadVendorMaster:
 *   instID, instEffectDate, instEffectEndDate, instHolderName, instTypeID,
 *   instVendorAddress, instVendorCity, instVendorState, instVendorPostalCode,
 *   instAuditTrail
 *
 * Step label: vmb   (invoked via LedgerApp --step vmb)
 *
 * CLI:
 *   sbt "run --step vmb --poPath /path/to/VAPOData --out data/VendorMaster_full.csv"
 *
 * Memory contract: accumulates one entry per distinct VENDORNAME (vote map).
 * Peak heap = O(distinct vendor names × avg name length).  For 98,865 vendors
 * this is well under 32 MB.
 */
object VendorMasterBuild {

  private val EFFECT_DATE     = "2003-01-01"
  private val EFFECT_END_DATE = "9999-99-99"
  private val INST_TYPE       = "EXP"

  // Column indices in VA_opendata_FY20XX.txt (tab-delimited, 0-indexed after unquoting)
  private val COL_PONUMBER  = 0
  private val COL_AGENCY    = 1
  private val COL_VENDORID  = 6
  private val COL_VENDORNAME= 7
  private val COL_ADDR      = 8
  private val COL_CITY      = 9
  private val COL_STATE     = 10
  private val COL_ZIP       = 11
  private val COL_NIGP      = 13
  private val MIN_COLS      = 14  // need at least through NIGPCODE

  /** Unquote a tab-delimited field (strips surrounding double-quotes). */
  private def unq(s: String): String = s.trim.stripPrefix("\"").stripSuffix("\"")

  /**
   * Stream a single PO file; accumulate votes for each (vendorName → vendorId).
   *
   * Returns the number of rows read (excluding header).
   */
  def streamPoFile(
    file:      File,
    votes:     mutable.Map[String, mutable.Map[String, Long]],  // normName → (id → count)
    addrMap:   mutable.Map[String, Array[String]]               // normName → address fields (last seen)
  ): Long = {
    var rows = 0L
    implicit val codec = scala.io.Codec.UTF8
      .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
      .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
    val src = scala.io.Source.fromFile(file)(codec)
    try {
      val lines = src.getLines()
      // Skip the leading blank line present in VA_opendata files, then read header
      val firstLine = if (lines.hasNext) lines.next() else return 0L
      val headerLine = if (firstLine.trim.isEmpty && lines.hasNext) lines.next() else firstLine
      val header = headerLine.split("\t", -1).map(unq).map(_.toUpperCase)

      // Validate expected column positions (the format is stable across all 14 years)
      if (header.length < MIN_COLS ||
          !header(COL_VENDORID).contains("VENDORID") ||
          !header(COL_VENDORNAME).contains("VENDORNAME")) {
        System.err.println(s"[VendorMasterBuild] unexpected header in ${file.getName}, skipping")
        return 0L
      }

      for (line <- lines if line.trim.nonEmpty) {
        val cols = line.split("\t", -1).map(unq)
        if (cols.length >= MIN_COLS) {
          val vendorId   = cols(COL_VENDORID).trim
          val vendorName = cols(COL_VENDORNAME).trim.toUpperCase  // normalize for lookup
          // VENDORID shape guard (mirrors applyPO): 0–3 letters, digits, optional -SUFFIX.
          // Rejects prices, amounts, or addresses that ended up in the VENDORID column.
          val validVendorId = vendorId.matches("[A-Za-z]{0,3}\\d+(-[A-Za-z]+)?")
          // VENDORNAME plausibility guard: a real vendor name must contain at least one letter.
          // Rejects numeric prices (e.g. "126.36"), bare 9-digit numbers, single digits, etc.
          val validVendorName = vendorName.exists(_.isLetter)
          if (validVendorId && validVendorName &&
              vendorId != "999999999999") {
            val idVotes = votes.getOrElseUpdate(vendorName, mutable.Map())
            idVotes(vendorId) = idVotes.getOrElse(vendorId, 0L) + 1L
            addrMap(vendorName) = Array(
              cols.lift(COL_ADDR).getOrElse("").take(80),
              cols.lift(COL_CITY).getOrElse("").take(40),
              cols.lift(COL_STATE).getOrElse("").take(2),
              cols.lift(COL_ZIP).getOrElse("").take(10),
              cols.lift(COL_NIGP).getOrElse("").take(10)
            )
            rows += 1
          }
        }
      }
    } finally src.close()
    rows
  }

  /**
   * Resolve votes → canonical (vendorName, vendorId) pairs.
   *
   * Returns (resolved rows, collision count).
   * Collision = same name maps to more than one VENDORID (highest-vote ID wins).
   */
  def resolveVotes(
    votes: mutable.Map[String, mutable.Map[String, Long]]
  ): (Vector[(String, String)], Long) = {
    var collisions = 0L
    val pairs = votes.toVector.sortBy(_._1).map { case (name, idVotes) =>
      val best = idVotes.maxBy(_._2)._1
      if (idVotes.size > 1) {
        collisions += 1
        System.err.println(s"[VendorMasterBuild] NAME_COLLISION: '$name' maps to ${idVotes.size} IDs, using $best")
      }
      name -> best
    }
    (pairs, collisions)
  }

  /** Write VendorMaster_full.csv; returns rows written. */
  def writeVendorMaster(
    pairs:   Vector[(String, String)],
    addrMap: mutable.Map[String, Array[String]],
    out:     File
  ): Long = {
    val pw = new PrintWriter(out, "UTF-8")
    try {
      pw.println("instID,instEffectDate,instEffectEndDate,instHolderName,instTypeID," +
                 "instVendorAddress,instVendorCity,instVendorState,instVendorPostalCode,instAuditTrail")
      pairs.foreach { case (name, id) =>
        val addr = addrMap.getOrElse(name, Array.fill(5)(""))
        pw.println(csvJoin(Seq(
          id, EFFECT_DATE, EFFECT_END_DATE, name, INST_TYPE,
          addr(0), addr(1), addr(2), addr(3), ""
        )))
      }
    } finally pw.close()
    pairs.length.toLong
  }

  private def csvJoin(fields: Seq[String]): String =
    fields.map { f =>
      val s = f.replace("\"", "\"\"")
      if (s.contains(",") || s.contains("\"") || s.contains("\n")) s""""$s"""" else s
    }.mkString(",")

  /**
   * Full build run.
   *   poPath — directory containing VA_opendata_FY20XX.txt files (all years)
   *   out    — destination CSV path (must not exist)
   */
  def build(poPath: File, out: File): Unit = {
    require(poPath.isDirectory, s"poPath is not a directory: $poPath")
    require(!out.exists(), s"Output already exists: $out")

    val attempt = new File(out.getParent, out.getName + ".attempt")
    require(!attempt.exists(), s"Attempt file already exists: $attempt")

    // Discover all PO files in year order
    val poFiles = (2003 to 2016).flatMap { yr =>
      val f = new File(poPath, s"VA_opendata_FY$yr.txt")
      if (f.isFile) Some(f)
      else {
        // Try two-digit suffix form (VA_opendata_FY2003.txt may not exist but FY03 might)
        val f2 = new File(poPath, f"VA_opendata_FY${yr % 100}%02d.txt")
        if (f2.isFile) Some(f2) else None
      }
    }
    require(poFiles.nonEmpty, s"No PO files found in $poPath")
    println(s"[VendorMasterBuild] found ${poFiles.size} PO files in $poPath")

    val votes   = mutable.Map[String, mutable.Map[String, Long]]()
    val addrMap = mutable.Map[String, Array[String]]()
    var totalRows = 0L

    for (f <- poFiles) {
      val n = streamPoFile(f, votes, addrMap)
      totalRows += n
      println(s"[VendorMasterBuild] ${f.getName}: $n rows  (running total: $totalRows)")
    }

    val (pairs, collisions) = resolveVotes(votes)
    println(s"[VendorMasterBuild] distinct vendor names: ${pairs.length}  collisions: $collisions")

    // Write to attempt path first, then atomic rename
    val attemptOut = new File(out.getParent, out.getName + ".attempt.csv")
    require(!attemptOut.exists())
    val written = writeVendorMaster(pairs, addrMap, attemptOut)
    Files.move(attemptOut.toPath, out.toPath, StandardCopyOption.ATOMIC_MOVE)

    // Write gate marker alongside the CSV
    val marker = new File(out.getParent, "VENDORMASTER_COMPLETE")
    Files.write(marker.toPath,
      s"vendor_names=$written rows_read=$totalRows collisions=$collisions\n".getBytes("UTF-8"))

    println(s"RESULT step=vmb vendor_names=$written rows_read=$totalRows collisions=$collisions output=$out")
  }

  def apply(params: Map[String, String]): Unit = {
    val poPath = params.getOrElse("poPath",
      throw new IllegalArgumentException("--poPath is required"))
    val outPath = params.getOrElse("out",
      throw new IllegalArgumentException("--out is required"))
    build(new File(poPath), new File(outPath))
  }
}
