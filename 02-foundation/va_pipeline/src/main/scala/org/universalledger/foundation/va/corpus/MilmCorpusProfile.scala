package org.universalledger.foundation.va.corpus

import java.io.File
import scala.io.Source

/**
 * MilmCorpusProfile — Counts-only profile of PERM_TBL<yyyy>.csv for all 14 years and CAR columns.
 *
 * Implements Step 4 of the MILM Feasibility Study (docs/MILM_STRUCTURAL_LOSS_DESIGN.md §8.2 Step 4).
 * Pure Scala inspection tool; adds no physical passes, does not touch CKB production path.
 */
object MilmCorpusProfile {

  case class PermYearProfile(
    year:                Int,
    totalKeys:           Long,
    singleEventKeys:     Long,
    multiEventKeys:      Long,
    multiInstKeys:       Long,
    maxRowCount:         Long,
    maxInstCount:        Long,
    bucket1:             Long, // row_count = 1
    bucket2_10:          Long, // row_count 2..10
    bucket11_100:        Long, // row_count 11..100
    bucket101_1000:      Long, // row_count 101..1000
    bucketOver1000:      Long, // row_count > 1000
    instBucket1:         Long, // d_transIPID = 1
    instBucket2_5:       Long, // d_transIPID 2..5
    instBucket6_20:      Long, // d_transIPID 6..20
    instBucket21_100:    Long, // d_transIPID 21..100
    instBucketOver100:   Long  // d_transIPID > 100
  ) {
    def singleEventPct: Double = if (totalKeys == 0) 0.0 else (singleEventKeys.toDouble / totalKeys) * 100.0
    def multiInstPct: Double   = if (totalKeys == 0) 0.0 else (multiInstKeys.toDouble / totalKeys) * 100.0
  }

  case class ColumnProfile(
    columnName:     String,
    totalRows:      Long,
    populatedCount: Long,
    distinctCount:  Long
  ) {
    def populatedPct: Double = if (totalRows == 0) 0.0 else (populatedCount.toDouble / totalRows) * 100.0
  }

  case class CarProfile(
    fileName: String,
    totalRows: Long,
    columns:   Vector[ColumnProfile]
  )

  def profilePermFile(file: File, year: Int): Option[PermYearProfile] = {
    if (!file.exists() || !file.canRead) return None

    var totalKeys: Long = 0
    var singleEvent: Long = 0
    var multiEvent: Long = 0
    var multiInst: Long = 0
    var maxRow: Long = 0
    var maxInst: Long = 0

    var b1: Long = 0
    var b2_10: Long = 0
    var b11_100: Long = 0
    var b101_1000: Long = 0
    var bOver1000: Long = 0

    var ib1: Long = 0
    var ib2_5: Long = 0
    var ib6_20: Long = 0
    var ib21_100: Long = 0
    var ibOver100: Long = 0

    val src = Source.fromFile(file, "UTF-8")
    try {
      val lines = src.getLines()
      if (lines.hasNext) {
        val header = lines.next().split(",")
        val rowCountIdx = header.indexOf("row_count")
        val ipidIdx = header.indexOf("d_transIPID")

        if (rowCountIdx >= 0 && ipidIdx >= 0) {
          while (lines.hasNext) {
            val line = lines.next()
            val cols = line.split(",")
            if (cols.length > math.max(rowCountIdx, ipidIdx)) {
              val rc = cols(rowCountIdx).trim.toLong
              val ipids = cols(ipidIdx).trim.toLong

              totalKeys += 1
              if (rc == 1) {
                singleEvent += 1
                b1 += 1
              } else {
                multiEvent += 1
                if (rc <= 10) b2_10 += 1
                else if (rc <= 100) b11_100 += 1
                else if (rc <= 1000) b101_1000 += 1
                else bOver1000 += 1
              }

              if (rc > maxRow) maxRow = rc
              if (ipids > maxInst) maxInst = ipids

              if (ipids > 1) multiInst += 1

              if (ipids <= 1) ib1 += 1
              else if (ipids <= 5) ib2_5 += 1
              else if (ipids <= 20) ib6_20 += 1
              else if (ipids <= 100) ib21_100 += 1
              else ibOver100 += 1
            }
          }
        }
      }
    } finally {
      src.close()
    }

    Some(PermYearProfile(
      year, totalKeys, singleEvent, multiEvent, multiInst, maxRow, maxInst,
      b1, b2_10, b11_100, b101_1000, bOver1000,
      ib1, ib2_5, ib6_20, ib21_100, ibOver100
    ))
  }

  def profileCarFile(file: File): Option[CarProfile] = {
    if (!file.exists() || !file.canRead) return None

    val src = Source.fromFile(file, "UTF-8")
    try {
      val lines = src.getLines()
      if (!lines.hasNext) return None
      val header = lines.next().split(",").map(_.trim)
      val numCols = header.length
      val distinctSets = Array.fill(numCols)(collection.mutable.Set[String]())
      val populatedCounts = Array.fill(numCols)(0L)
      var totalRows = 0L

      while (lines.hasNext) {
        val line = lines.next()
        val parts = line.split(",", -1)
        totalRows += 1
        for (i <- 0 until math.min(numCols, parts.length)) {
          val v = parts(i).trim
          if (v.nonEmpty && v != "null" && v != "NULL") {
            populatedCounts(i) += 1
            distinctSets(i) += v
          }
        }
      }

      val colProfiles = header.indices.map { i =>
        ColumnProfile(header(i), totalRows, populatedCounts(i), distinctSets(i).size.toLong)
      }.toVector

      Some(CarProfile(file.getName, totalRows, colProfiles))
    } finally {
      src.close()
    }
  }

  def main(args: Array[String]): Unit = {
    // With arguments: each is a PERM_TBL<yyyy>.csv path; profile those files only (exploration runs).
    if (args.nonEmpty) {
      println("FY | Total GL Keys | Single Event (Bound CA=0) | Multi Inst (Max non-zero IS) | Max Events | Max Inst")
      args.foreach { path =>
        val f = new File(path)
        val year = "PERM_TBL(\\d{4})\\.csv".r.findFirstMatchIn(f.getName).map(_.group(1).toInt).getOrElse(0)
        profilePermFile(f, year) match {
          case Some(p) =>
            println(f"${p.year} | ${p.totalKeys}%,d | ${p.singleEventKeys}%,d (${p.singleEventPct}%.2f%%) | ${p.multiInstKeys}%,d (${p.multiInstPct}%.2f%%) | ${p.maxRowCount}%,d | ${p.maxInstCount}%,d")
          case None => println(s"$path | NOT FOUND or unreadable")
        }
      }
      return
    }
    val goldRoot = new File("/Users/ktwitchell001/Library/CloudStorage/OneDrive-Personal/LedgerLabOutputs-Gold")
    println("=== MILM CORPUS PROFILE: PERM_TBL (FY03 - FY16) ===")
    println("FY | Total GL Keys | Single Event (Bound CA=0) | Multi Inst (Max non-zero IS) | Max Events | Max Inst")
    println("---|---|---|---|---|---")

    for (yy <- 3 to 16) {
      val fyStr = f"FY$yy%02d"
      val year = 2000 + yy
      val f = new File(goldRoot, s"$fyStr/PERM_TBL$year.csv")
      profilePermFile(f, year) match {
        case Some(p) =>
          println(f"${p.year} | ${p.totalKeys}%,d | ${p.singleEventKeys}%,d (${p.singleEventPct}%.2f%%) | ${p.multiInstKeys}%,d (${p.multiInstPct}%.2f%%) | ${p.maxRowCount}%,d | ${p.maxInstCount}%,d")
        case None =>
          println(s"$year | NOT FOUND at ${f.getPath}")
      }
    }

    println("\n=== MILM CAR PROFILE: VENDOR MASTERS ===")
    val candidates = Seq(
      new File("data/VendorMaster_full.csv"),
      new File("../../data/VendorMaster_full.csv"),
      new File("/Users/ktwitchell001/workspace/sharealedger/ledger-lab/data/VendorMaster_full.csv")
    )
    val fullCar = candidates.find(_.exists()).getOrElse(new File("data/VendorMaster_full.csv"))
    val fixtureCandidates = Seq(
      new File("data/VendorMaster.csv"),
      new File("../../data/VendorMaster.csv"),
      new File("/Users/ktwitchell001/workspace/sharealedger/ledger-lab/data/VendorMaster.csv")
    )
    val fixtureCar = fixtureCandidates.find(_.exists()).getOrElse(new File("data/VendorMaster.csv"))

    Seq(fullCar, fixtureCar).foreach { f =>
      profileCarFile(f) match {
        case Some(cp) =>
          println(s"\n--- ${cp.fileName} (${cp.totalRows} rows) ---")
          println("Column Name | Populated Count (%) | Distinct Count")
          println("---|---|---")
          cp.columns.foreach { c =>
            println(f"${c.columnName} | ${c.populatedCount}%,d (${c.populatedPct}%.1f%%) | ${c.distinctCount}%,d")
          }
        case None =>
          println(s"${f.getName} not found")
      }
    }
  }
}
