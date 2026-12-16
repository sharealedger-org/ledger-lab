package org.universalledger.foundation.va.ledger

import java.io.{BufferedReader, File, InputStreamReader, PrintWriter}
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, StandardCopyOption}
import scala.collection.JavaConverters._
import scala.collection.mutable

//***************************************************************************************************************
//
//  Step 5w — final reduce of one view from the partitioned extracts (work item A2; see PartitionViews).
//
//  One process per view, so the views reduce in parallel under the approved stage 7c scope.  Inputs are the
//  extract directories in IPID range order (`extractPaths`), output is `outPath/<view file>`.
//
//    --view A|C|D|F|G   merge every extract's sorted partial runs for the view (k-way, key order), combine rows
//                       with equal keys by the view's rules, and stream the final rows.  Bounded by the merge
//                       fan-in; no detail row is read.  F also computes its prior-year columns here, because
//                       an agency's fiscal years arrive consecutively in ascending order.
//    --view B|E|R       concatenate the extracts' vendor-keyed files (survival, vendor-year events, event
//                       records) in range order.  Ranges are contiguous in the opaque ID space, so the result is
//                       the single-pass file; the boundary vendor ids are checked to be strictly ascending.
//
//  Controls (each stops the step, and nothing is published, on failure): totals and counts tie to the sums of
//  the extracts' view_control.csv (AIM_VIEW_CONTRACT §7 controls 1, 7, 8 across partitions; payment totals for D).
//  The output is written under a `.attempt` name and renamed only after the controls pass.
//***************************************************************************************************************
object PartitionViewReduce {
  private val VendorFiles = Map(
    "B" -> ("view_vendor_year_survival.csv", "survival_rows"),
    "E" -> ("view_vendor_year_events.csv", "event_rows"),
    "R" -> ("view_vendor_event_records.csv", "event_record_rows"))

  def apply(params: Map[String, String]): Unit = {
    val view = params("view")
    val extracts = params("extractPaths").split(",").map(_.trim).filter(_.nonEmpty).map(new File(_)).toVector
    require(extracts.nonEmpty && extracts.forall(_.isDirectory), "Committed extract directories required")
    require(extracts.forall(e => new File(e, "EXTRACT_COMPLETE").isFile && new File(e, "view_control.csv").isFile),
      "Every extract must be committed (EXTRACT_COMPLETE) and carry view_control.csv")
    val out = new File(params("outPath")); out.mkdirs()
    val controls = extracts.map(readControl)
    def sum(name: String): BigDecimal = controls.map(c => c(name)).foldLeft(BigDecimal(0))(_ + _)
    val start = System.nanoTime()
    val (file, rows, total) =
      if (VendorFiles.contains(view)) concatenate(view, extracts, out, controls)
      else reduceView(PartialViews.byName(view), extracts, out, params.getOrElse("mergeFanIn", "512").toInt)
    val target = new File(out, file)
    // Controls against the extracts' own totals
    view match {
      case "A" | "C" =>
        require(total.get == sum("survival_total"), s"5w view $view control failed: total ${total.get} != survival total ${sum("survival_total")}")
      case "D" =>
        require(total.get == sum("payment_total"), s"5w view D control failed: total ${total.get} != payment total ${sum("payment_total")}")
      case "F" | "G" =>
        require(total.get == sum("events_total"), s"5w view $view control failed: total ${total.get} != events total ${sum("events_total")}")
      case _ =>
        require(rows == sum(VendorFiles(view)._2), s"5w view $view control failed: $rows rows != extract rows ${sum(VendorFiles(view)._2)}")
    }
    if (view == "R") require(rows == sum("event_count"), s"5w event record control failed: $rows rows != event count ${sum("event_count")}")
    Files.move(new File(out, file + ".attempt").toPath, target.toPath, StandardCopyOption.ATOMIC_MOVE)
    Files.write(new File(out, s"VIEW_${view}_COMPLETE").toPath,
      s"rows=$rows\ntotal=${total.getOrElse("")}\nextracts=${extracts.size}\n".getBytes(StandardCharsets.UTF_8))
    println(s"RESULT step=5w view=$view rc=0 rows=$rows extracts=${extracts.size} elapsed_seconds=${(System.nanoTime() - start) / 1e9}")
  }

  private def readControl(extract: File): Map[String, BigDecimal] = {
    val lines = Files.readAllLines(new File(extract, "view_control.csv").toPath, StandardCharsets.UTF_8).asScala.toVector
    require(lines.headOption.contains("metric,value"), s"Unexpected control header in $extract")
    lines.tail.map { l => val p = l.split(",", 2); p(0) -> BigDecimal(p(1)) }.toMap
  }

  private def concatenate(view: String, extracts: Vector[File], out: File,
                          controls: Vector[Map[String, BigDecimal]]): (String, Long, Option[BigDecimal]) = {
    val (name, _) = VendorFiles(view)
    val attempt = new File(out, name + ".attempt")
    require(!attempt.exists() && !new File(out, name).exists(), s"Reduce output already exists: $name")
    val pw = new PrintWriter(attempt, "UTF-8")
    var rows = 0L
    var last = ""
    var header: String = null
    try {
      extracts.foreach { extract =>
        val reader = new BufferedReader(new InputStreamReader(Files.newInputStream(new File(extract, name).toPath), StandardCharsets.UTF_8), 1 << 20)
        try {
          val head = reader.readLine()
          require(head != null, s"Empty vendor view: $extract/$name")
          if (header == null) { header = head; pw.println(head) } else require(head == header, s"Header mismatch in $extract/$name")
          var first = true
          var line = reader.readLine()
          while (line != null) {
            if (first) {
              val vendor = line.substring(0, line.indexOf(','))
              require(last.isEmpty || vendor.compareTo(last) > 0, s"Extract ranges are not in ascending vendor order at $extract")
              first = false
            }
            pw.println(line)
            rows += 1
            line = reader.readLine()
          }
          // Boundary check uses the last row's vendor of this extract, read from the tail of what was just written.
          last = lastVendor(new File(extract, name)).getOrElse(last)
        } finally reader.close()
      }
    } finally pw.close()
    require(!pw.checkError(), s"Reduce write failed: $attempt")
    (name, rows, None)
  }

  private def lastVendor(file: File): Option[String] = {
    val raf = new java.io.RandomAccessFile(file, "r")
    try {
      var pos = raf.length() - 1
      if (pos <= 0) return None
      // Skip a trailing newline, then walk back to the previous one.
      if (raf.readByteAt(pos) == '\n') pos -= 1
      while (pos > 0 && raf.readByteAt(pos) != '\n') pos -= 1
      raf.seek(if (pos == 0) 0 else pos + 1)
      val line = raf.readLine()
      Option(line).filter(_.contains(",")).map(l => l.substring(0, l.indexOf(',')))
    } finally raf.close()
  }

  private implicit class ByteAt(raf: java.io.RandomAccessFile) {
    def readByteAt(pos: Long): Int = { raf.seek(pos); raf.read() }
  }

  private def reduceView(shape: PartialViews.Shape, extracts: Vector[File], out: File, fanIn: Int): (String, Long, Option[BigDecimal]) = {
    val runs = extracts.flatMap { e =>
      Option(new File(e, s"partials/${shape.name}").listFiles()).getOrElse(Array.empty[File])
        .filter(f => f.isFile && f.getName.matches("run-[0-9]{4}\\.csv")).sortBy(_.getName)
    }
    require(runs.size <= fanIn, s"View ${shape.name} has ${runs.size} partial runs; the merge fan-in bound is $fanIn")
    val attempt = new File(out, shape.file + ".attempt")
    require(!attempt.exists() && !new File(out, shape.file).exists(), s"Reduce output already exists: ${shape.file}")
    val spec = PartialViews.sortSpec(shape)
    val nKey = shape.keyTypes.length
    val nVal = shape.ops.length
    val pw = new PrintWriter(attempt, "UTF-8")
    var rows = 0L
    var total = BigDecimal(0)
    val cursor = SortEngine.openMerge(runs.map(_.getPath), spec)
    try {
      pw.println(shape.header)
      var key: Vector[String] = null
      var acc: Array[BigDecimal] = null
      // View F prior-year state: the current agency's previous fiscal year and its first year.
      var fAgency = ""
      var fFirst = -1
      var fPrev: (Int, String, String) = null // (fiscal year, count, total)

      def emit(): Unit = if (key != null) {
        shape.name match {
          case "A" => pw.println(CKBViews.monthlyRow(key(0), key(1), key(2), acc(0).toLong, acc(1), acc(2).toLong)); total += acc(1)
          case "C" => pw.println(CKBViews.commodityRow(key(0), key(1), key(2), acc(0).toLong, acc(1), acc(2).toLong, acc(3).toLong, acc(4), acc(5))); total += acc(1)
          case "D" => pw.println(CKBViews.paymentRow(key(0), key(1), key(2), key(3), acc(0), acc(1).toLong)); total += acc(0)
          case "G" =>
            val g = new CKBViews.ClassMixAcc
            g.count = acc(0).toLong; g.total = acc(1); g.vendorCount = acc(2).toLong
            pw.println(CKBViews.classMixRow(key(0), key(1), key(2).toInt, g)); total += g.total
          case "F" =>
            val f = new CKBViews.AgencyYearAcc
            f.count = acc(0).toLong; f.total = acc(1); f.sumSq = acc(2); f.vendorCount = acc(3).toLong
            f.firstTimeVendors = acc(4).toLong; f.maxVendorAmt = acc(5); f.monthMask = acc(6).toInt
            val fy = key(1).toInt
            if (key(0) != fAgency) { fAgency = key(0); fFirst = fy; fPrev = null }
            val (priorCount, priorTotal) =
              if (fPrev != null && fPrev._1 == fy - 1) (fPrev._2, fPrev._3)
              else if (fy > fFirst) ("0", "0")
              else ("", "")
            pw.println(CKBViews.agencyYearRow(key(0), fy, f, priorCount, priorTotal))
            fPrev = (fy, f.count.toString, f.total.toString)
            total += f.total
        }
        rows += 1
      }

      while (cursor.hasNext) {
        val parts = cursor.next().split(",", -1)
        require(parts.length == nKey + nVal, s"View ${shape.name} partial row has ${parts.length} columns")
        val k = parts.iterator.take(nKey).toVector
        val v = parts.iterator.drop(nKey).map(BigDecimal(_)).toArray
        if (key != null && k == key) PartialViews.combine(shape.ops, acc, v)
        else { emit(); key = k; acc = v }
      }
      emit()
    } finally { cursor.close(); pw.close() }
    require(!pw.checkError(), s"Reduce write failed: $attempt")
    (shape.file, rows, Some(total))
  }
}
