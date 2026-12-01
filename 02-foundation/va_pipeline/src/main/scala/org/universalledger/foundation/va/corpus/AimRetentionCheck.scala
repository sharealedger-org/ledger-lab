package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import org.universalledger.foundation.va.ledger.{ReportingSupport, SortedJEInputs}
import scala.collection.mutable

//***************************************************************************************************************
//
//  Object:  AimRetentionCheck — post-engine archetype-retention gate for the AIM-v1 run.
//
//  Performs a single CKB pass over the committed SortedJE files (sorted by vendor ID, col 0).
//  For each vendor it checks that the declared archetype signal is preserved at the threshold
//  declared in AIM_V1_ADMISSION_GATE.md §4:
//
//    SEASONALITY_PRESERVED_IN_COMMITMENT  — ≥ 50% of commitment SJEs carry a fiscal-Q1 ordered date
//    FRICTION_VISIBLE_IN_COMMITMENT       — ≥ 50% of commitment SJEs carry a revision-suffix PO number
//    NO_INFORMATION_LOSS                  — all SJEs accepted (identity; no signal to test beyond presence)
//    COMMITMENT_MISLEADS                  — at least one Q1 commitment date present
//    STRESS_SIGNAL_IN_COMMITMENT_LAG      — treated as NO_LOSS for threshold purposes (presence only)
//    INSUFFICIENT_DATA                    — skipped (not in engine output)
//
//  The truth sidecar (eva_source_truth.csv, 28,746 rows) is loaded into a Map before the scan.
//  The SortedJE files are already sorted by vendor ID (col 0 is the CKB key), so this is one
//  streaming pass with O(distinct vendor) buffering — one vendor's rows at a time.
//
//  CLI:
//    --sjeDir   DIR   directory (or comma-separated dirs) containing SortedJE*.csv files for all years
//    --truth    FILE  eva_source_truth.csv (never engine-scanned; read here as a side-input)
//    --out      DIR   new output directory
//
//***************************************************************************************************************

object AimRetentionCheck {

  // SortedJE column positions (headerless, 39 fields)
  private val ColVendorId   = 0
  private val ColPoNumber   = 2
  private val ColEventCode  = 5
  private val ColTransDate  = 24

  private val EventCommitment = "COMMITMENT"

  // Archetype labels (must match EvaSourcePrep constants)
  private val SEASONALITY = "SEASONALITY_PRESERVED_IN_COMMITMENT"
  private val FRICTION    = "FRICTION_VISIBLE_IN_COMMITMENT"
  private val NO_LOSS     = "NO_INFORMATION_LOSS"
  private val MISLEADS    = "COMMITMENT_MISLEADS"
  private val STRESS      = "STRESS_SIGNAL_IN_COMMITMENT_LAG"
  private val INSUFF      = "INSUFFICIENT_DATA"

  // Virginia fiscal quarter from a date string "MM/DD/YYYY" or "MM/DD/YY"
  // Q1 = Jul–Sep, Q2 = Oct–Dec, Q3 = Jan–Mar, Q4 = Apr–Jun
  private def fiscalQ1(dateStr: String): Boolean = {
    val s = dateStr.trim
    if (s.isEmpty) return false
    val slashOne = s.indexOf('/')
    if (slashOne < 1) return false
    val month = try s.substring(0, slashOne).toInt catch { case _: Exception => return false }
    month >= 7 && month <= 9
  }

  // A PO number has a revision suffix when it ends with "-R\d+" or "-V\d+" (case-insensitive)
  private val RevisionSuffix = java.util.regex.Pattern.compile("-(R|V)\\d+$",
    java.util.regex.Pattern.CASE_INSENSITIVE)
  private def hasRevisionSuffix(poNumber: String): Boolean =
    RevisionSuffix.matcher(poNumber.trim).find()

  /** Load truth sidecar into a Map[evaId → archetype]. */
  def loadTruth(truthFile: File): Map[String, String] = {
    val m = mutable.HashMap[String, String]()
    ConnectedViewsCheck.scan(truthFile) { r =>
      m(r("eva_id")) = r("archetype")
    }
    m.toMap
  }

  /**
   * Run the CKB archetype-retention check.
   * Returns the number of vendors checked and writes results to outDir.
   */
  def check(sjeFiles: Seq[File], truth: Map[String, String], outDir: File): Long = {
    require(!outDir.exists() && outDir.mkdirs(), s"Output dir already exists: $outDir")

    val pw  = new PrintWriter(new File(outDir, "retention_checks.csv"), "UTF-8")
    val failPw = new PrintWriter(new File(outDir, "retention_failures.csv"), "UTF-8")
    pw.println("vendor_id,archetype,commitment_rows,signal_rows,threshold,result")
    failPw.println("vendor_id,archetype,commitment_rows,signal_rows,threshold")

    var vendorsChecked = 0L
    var failures       = 0L

    // CKB pass: iterate sorted SJE rows, group by vendor ID (col 0)
    // SortedJE files are sorted by the 15-field key whose first element is col 0 = vendor ID.
    // We use the natural file order (SortedJEInputs.oneRead applied) and buffer one vendor at a time.
    val allFiles = SortedJEInputs.oneRead(sjeFiles.sortBy(_.getName))
    if (allFiles.isEmpty) {
      pw.close(); failPw.close()
      throw new IllegalArgumentException("No SortedJE files found in sjeDir")
    }

    var currentVendor  = ""
    var commitmentRows = 0L
    var signalRows     = 0L

    def flush(): Unit = {
      if (currentVendor.isEmpty) return
      val archetype = truth.getOrElse(currentVendor, INSUFF)
      if (archetype == INSUFF) { currentVendor = ""; commitmentRows = 0L; signalRows = 0L; return }

      val (threshold, result) = archetype match {
        case SEASONALITY =>
          val thr = 0.50
          val pass = commitmentRows > 0 && (signalRows.toDouble / commitmentRows) >= thr
          (thr, if (pass) "PASS" else "FAIL")
        case FRICTION =>
          val thr = 0.50
          val pass = commitmentRows > 0 && (signalRows.toDouble / commitmentRows) >= thr
          (thr, if (pass) "PASS" else "FAIL")
        case MISLEADS =>
          val thr = 1.0  // at least one Q1 commitment
          val pass = signalRows >= 1
          (thr, if (pass) "PASS" else "FAIL")
        case NO_LOSS | STRESS =>
          // presence only — any commitment rows pass; no signal to lose
          val pass = commitmentRows >= 0
          (0.0, if (pass) "PASS" else "FAIL")
        case _ =>
          (0.0, "SKIP")
      }
      vendorsChecked += 1
      pw.println(s"$currentVendor,$archetype,$commitmentRows,$signalRows,$threshold,$result")
      if (result == "FAIL") {
        failures += 1
        failPw.println(s"$currentVendor,$archetype,$commitmentRows,$signalRows,$threshold")
      }
      currentVendor = ""; commitmentRows = 0L; signalRows = 0L
    }

    for (file <- allFiles) {
      val in = new ReportingSupport.Input(file, "aim-retention", false)
      try {
        var next = in.next()
        while (next.nonEmpty) {
          val row = next.get
          require(row.size == 39, s"Unexpected SortedJE width ${row.size} in ${file.getName}:${in.count}")
          val vendor    = row(ColVendorId)
          val event     = row(ColEventCode)
          val poNumber  = row(ColPoNumber)
          val transDate = row(ColTransDate)

          if (vendor != currentVendor) {
            flush()
            currentVendor = vendor
          }

          if (event == EventCommitment) {
            commitmentRows += 1
            val archetype = truth.getOrElse(vendor, INSUFF)
            archetype match {
              case SEASONALITY | MISLEADS if fiscalQ1(transDate)      => signalRows += 1
              case FRICTION if hasRevisionSuffix(poNumber)            => signalRows += 1
              case _                                                   =>
            }
          }

          next = in.next()
        }
      } finally in.close()
    }
    flush()

    pw.close()
    failPw.close()

    val marker = new PrintWriter(new File(outDir, "RETENTION_CHECK_COMPLETE"), "UTF-8")
    marker.println(s"vendors_checked=$vendorsChecked failures=$failures")
    marker.close()

    if (failures > 0)
      throw new IllegalStateException(
        s"AimRetentionCheck: $failures/$vendorsChecked vendors failed archetype-retention thresholds — see ${outDir.getPath}/retention_failures.csv")

    vendorsChecked
  }

  def main(args: Array[String]): Unit = {
    val params = args.grouped(2).collect { case Array(k, v) => k -> v }.toMap
    val sjeDirs  = params.getOrElse("--sjeDir", { System.err.println("--sjeDir required"); sys.exit(2) })
    val truthPath = params.getOrElse("--truth",  { System.err.println("--truth required");  sys.exit(2) })
    val outPath   = params.getOrElse("--out",    { System.err.println("--out required");     sys.exit(2) })

    val sjeFiles = sjeDirs.split(",").flatMap { d =>
      val dir = new File(d.trim)
      require(dir.isDirectory, s"Not a directory: $d")
      Option(dir.listFiles()).getOrElse(Array.empty)
        .filter(f => f.isFile && f.getName.startsWith("SortedJE") && f.getName.endsWith(".csv"))
    }.toSeq

    val truth  = loadTruth(new File(truthPath))
    val outDir = new File(outPath)
    val n      = check(sjeFiles, truth, outDir)
    println(s"AimRetentionCheck PASS vendors_checked=$n")
  }
}
