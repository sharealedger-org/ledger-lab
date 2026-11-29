package org.universalledger.foundation.va.ledger

import java.io.File
import org.universalledger.foundation.va.corpus.SyntheticReferenceHistory

/** Prepare the existing reporting input receipt without running a serial report. */
object ReportingParentManifest {
  import ReportingSupport._

  def prepare(sorted: File, histories: Option[File], references: Option[File], vendor: Option[File],
      assignments: Option[File], contract: Option[File], output: File, maxRecordBytes:Int=1048576): Unit = {
    require(maxRecordBytes>0)
    require(new File(sorted, "SORT_COMPLETE").isFile, "Reporting sort is incomplete")
    histories.foreach(h => require(new File(h, "GENERATION_COMPLETE").isFile, "Synthetic histories are incomplete"))
    references.foreach(r => require(r.isDirectory))
    require(!output.exists())

    val receipt = new Input(new File(sorted, "sort_manifest.csv"), "sort_manifest", true)
    val financial = scala.collection.mutable.ArrayBuffer[(String, File, Long, Long, String)]()
    try {
      val columns = receipt.header.zipWithIndex.toMap
      require(Set("output", "kind", "rows", "bytes", "sorted_sha256").subsetOf(columns.keySet))
      var r = receipt.next()
      while (r.nonEmpty) {
        val values = r.get
        require(values.size == receipt.header.size)
        val kind = values(columns("kind"))
        require(Set("movement", "balance", "opening", "vendor", "contract", "synthetic_assignment")(kind))
        val file = new File(sorted, values(columns("output"))).getCanonicalFile
        val rows = values(columns("rows")).toLong
        val bytes = values(columns("bytes")).toLong
        val hash = values(columns("sorted_sha256"))
        require(file.isFile && file.length() == bytes && rows >= 0 && hash.matches("[0-9a-f]{64}"))
        if(Set("movement", "balance", "opening")(kind)) financial += ((kind, file, rows, bytes, hash))
        r = receipt.next()
      }
    } finally receipt.close()
    require(financial.exists(_._1 == "movement") && financial.exists(_._1 == "balance"))
    require(financial.map(_._2).distinct.size == financial.size, "Duplicate sorted input")

    val out = new java.io.PrintWriter(output, "UTF-8")
    def scan(file: File, kind: String): Unit = {
      require(file.isFile, s"Missing input: $file")
      val size = file.length()
      val modified = file.lastModified()
      val bounded=if(Set("vendor","contract","synthetic_assignment")(kind)) maxRecordBytes else 0
      val in = new Input(file.getCanonicalFile, kind, true, false, bounded)
      try {
        while (in.next().nonEmpty) ()
        require(file.length() == size && file.lastModified() == modified, s"Input changed: $file")
        row(out, kind, in.file.getCanonicalPath, in.count, size, in.hash)
      } finally in.close()
    }
    try {
      out.println(csv(Seq("kind", "path", "rows", "bytes", "sha256")))
      histories.foreach { h =>
        SyntheticReferenceHistory.schemas.foreach(s => scan(new File(h, s.name + ".csv"), "synthetic_history"))
        Seq("lookup_cases", "hierarchy_cases").foreach(n => scan(new File(h, n + ".csv"), "synthetic_expectations"))
      }
      references.toVector.flatMap(r => Option(r.listFiles()).getOrElse(Array.empty[File]))
        .filter(f => f.isFile && f.getName.startsWith("aRef") && f.getName.endsWith(".txt"))
        .sortBy(_.getName).foreach(f => scan(f, "reference"))
      val selected = financial.map { case (kind, file, rows, bytes, hash) =>
        (kind, file, Some((rows, bytes, hash)))
      } ++ vendor.toVector.map(f => ("vendor", f.getCanonicalFile, None)) ++
        assignments.toVector.map(f => ("synthetic_assignment", f.getCanonicalFile, None)) ++
        contract.toVector.map(f => ("contract", f.getCanonicalFile, None))
      require(selected.map(_._2).distinct.size == selected.size, "Duplicate selected input")
      selected.sortBy { case (kind, file, _) => (kind, file.getPath) }.foreach {
        case (kind, file, Some((rows, bytes, hash))) => row(out, kind, file.getPath, rows, bytes, hash)
        case (kind, file, None) => scan(file, kind)
      }
    } finally {
      out.flush()
      val bad = out.checkError()
      out.close()
      require(!bad, s"Failed writing manifest: $output")
    }
  }

  def main(args: Array[String]): Unit = {
    val p = LedgerApp.parseArgs(args)
    prepare(new File(p("sorted")), p.get("histories").map(new File(_)), p.get("references").map(new File(_)),
      p.get("vendor").map(new File(_)), p.get("assignments").map(new File(_)), p.get("contract").map(new File(_)),
      new File(p("out")),p.getOrElse("maxRecordBytes","1048576").toInt)
  }
}
