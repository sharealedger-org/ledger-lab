package org.universalledger.foundation.va.ledger

import java.io.File

/** Sorted physical files retain the original input path and row ordinal. */
object ReportingOrigins {
  case class Origin(sorted: String, source: String, rows: Long, bytes: Long,
    sourceHash: String, sidecarBytes: Long, sidecarHash: String)

  def load(sortedRoot: File): Map[String, Origin] = {
    val in = new ReportingSupport.Input(new File(sortedRoot, "sort_manifest.csv"), "sort_manifest", true)
    val columns = in.header.zipWithIndex.toMap
    require(Set("source","output","rows","bytes","source_sha256","origin_bytes","origin_sha256").subsetOf(columns.keySet))
    val result = scala.collection.mutable.HashMap[String, Origin]()
    try {
      var r = in.next()
      while (r.nonEmpty) {
        val v = r.get
        require(v.size == in.header.size)
        val sorted = new File(sortedRoot, v(columns("output"))).getCanonicalPath
        val source = new File(v(columns("source"))).getCanonicalPath
        val rows = v(columns("rows")).toLong
        val bytes = v(columns("bytes")).toLong
        val originBytes = v(columns("origin_bytes")).toLong
        val sourceHash = v(columns("source_sha256"))
        val originHash = v(columns("origin_sha256"))
        require(rows >= 0 && rows <= Long.MaxValue / 8 && originBytes == rows * 8 &&
          sourceHash.matches("[0-9a-f]{64}") && originHash.matches("[0-9a-f]{64}"))
        require(!result.contains(sorted) && new File(sorted + ".origin").length() == originBytes,
          s"Missing or duplicate origin sidecar: $sorted")
        result(sorted) = Origin(sorted, source, rows, bytes, sourceHash, originBytes, originHash)
        r = in.next()
      }
    } finally in.close()
    require(result.nonEmpty && result.values.map(_.source).toSet.size == result.size)
    result.toMap
  }
}
