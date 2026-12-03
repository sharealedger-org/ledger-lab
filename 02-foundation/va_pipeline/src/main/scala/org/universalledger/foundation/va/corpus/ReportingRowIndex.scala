package org.universalledger.foundation.va.corpus

import java.io._
import java.nio.charset.StandardCharsets.UTF_8
import scala.collection.mutable.ArrayBuffer

/**
 * Sparse row-position index for sorted movement files.
 *
 * Written by ReportingSort.sortFile after the target file is complete.
 * Read by ReportingRanges.boundary() to skip to the nearest sampled position
 * instead of doing a blind binary search over the full 8+ GB byte range.
 *
 * File format (Eytzinger BFS order, 1-indexed):
 *   4-byte big-endian int  n (entry count)
 *   For each i in 1..n:
 *     2-byte big-endian short  vendorID UTF-8 byte length
 *     vendorID UTF-8 bytes
 *     8-byte big-endian long   byteOffset (file-absolute, points to row start)
 *
 * Runtime: tree is 1-indexed Array of size n+1.
 *   tree(1) = root, tree(2i) = left child, tree(2i+1) = right child.
 * Search: Eytzinger walk — no division, predictable array access.
 */
object ReportingRowIndex {
  val samplePeriod: Int = 1000
  val extension: String = ".rowindex"

  /**
   * Scan `sortedFile` once and write its rowindex sidecar.
   * Movement files have no header; every row is a data row starting at byte 0.
   * Idempotent: skips write if the sidecar already exists.
   */
  def write(sortedFile: File): Unit = {
    val sidecar = new File(sortedFile.getPath + extension)
    if (sidecar.exists()) return
    val entries = new ArrayBuffer[(String, Long)]()
    // Buffered read with explicit byte-position tracking.
    // 1 MiB buffer balances throughput against GC pressure.
    val in = new BufferedInputStream(new FileInputStream(sortedFile), 1048576)
    val lineBuf = new ByteArrayOutputStream(256)
    try {
      var rowIndex = 0L
      var pos = 0L      // current byte position (= bytes consumed so far)
      var rowStart = 0L
      var c = in.read()
      while (c != -1) {
        rowStart = pos
        // Accumulate bytes until LF (ASCII 10) or EOF
        while (c != -1 && c != 10) { lineBuf.write(c); pos += 1; c = in.read() }
        if (c == 10) { pos += 1; c = in.read() }  // consume LF and advance
        if (lineBuf.size() > 0) {
          if (rowIndex % samplePeriod == 0) {
            val line = new String(lineBuf.toByteArray, UTF_8).stripSuffix("\r")
            val comma = line.indexOf(',')
            val vendorID = if (comma > 0) line.substring(0, comma) else line
            entries += ((vendorID, rowStart))
          }
          rowIndex += 1
        }
        lineBuf.reset()
      }
    } finally { in.close() }
    if (entries.isEmpty) return
    val sorted = entries.toArray
    val n = sorted.length
    // Rearrange into Eytzinger (BFS) layout in a 1-indexed array
    val tree = new Array[(String, Long)](n + 1)
    eytzingerBuild(sorted, tree, 1, 0, n)
    val out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(sidecar), 65536))
    try {
      // Write all n BFS-ordered slots, using a sentinel (empty vendorId, offset -1) for
      // positions that eytzingerBuild left null (unfilled leaves in non-(2^k-1) trees).
      // This preserves the BFS layout so the reader's 2*i / 2*i+1 navigation is correct.
      out.writeInt(n)
      var i = 1
      while (i <= n) {
        if (tree(i) != null) {
          val (vid, off) = tree(i)
          val bytes = vid.getBytes(UTF_8)
          out.writeShort(bytes.length)
          out.write(bytes)
          out.writeLong(off)
        } else {
          out.writeShort(0)   // sentinel: zero-length vendorId
          out.writeLong(-1L)  // sentinel: invalid offset
        }
        i += 1
      }
    } finally out.close()
  }

  /**
   * Load the rowindex sidecar for `sortedFile`.
   * Returns the Eytzinger tree (1-indexed Array of size n+1), or None if absent.
   */
  def load(sortedFile: File): Option[Array[(String, Long)]] = {
    val sidecar = new File(sortedFile.getPath + extension)
    if (!sidecar.isFile) return None
    val in = new DataInputStream(new BufferedInputStream(new FileInputStream(sidecar), 65536))
    try {
      val n = in.readInt()
      if (n <= 0) return None
      val tree = new Array[(String, Long)](n + 1)
      var i = 1
      while (i <= n) {
        val len = in.readShort() & 0xFFFF
        val bytes = new Array[Byte](len)
        if (len > 0) in.readFully(bytes)
        val off = in.readLong()
        // Sentinel slots (len=0, off=-1) remain null in the array; search skips them.
        if (len > 0) tree(i) = (new String(bytes, UTF_8), off)
        i += 1
      }
      Some(tree)
    } finally in.close()
  }

  /**
   * Search the Eytzinger tree for the largest byteOffset where vendorID <= target.
   * Returns that offset, or -1 if all sampled entries are strictly greater than target.
   */
  def search(tree: Array[(String, Long)], target: String): Long = {
    val n = tree.length - 1
    var i = 1
    var best = -1L
    while (i <= n) {
      if (tree(i) == null) {
        // Sentinel slot (unfilled Eytzinger leaf): treat as "larger than target",
        // which is the conservative choice — navigate left toward smaller values.
        i = 2 * i
      } else {
        val (vid, off) = tree(i)
        if (vid <= target) { best = off; i = 2 * i + 1 }  // go right: larger values
        else i = 2 * i                                      // go left: smaller values
      }
    }
    best
  }

  /** Fill `tree` in Eytzinger (BFS) order from sorted array `src[lo, hi)`. */
  private def eytzingerBuild(src: Array[(String, Long)], tree: Array[(String, Long)],
                             node: Int, lo: Int, hi: Int): Unit = {
    if (lo >= hi || node >= tree.length) return
    val mid = lo + (hi - lo) / 2
    tree(node) = src(mid)
    eytzingerBuild(src, tree, 2 * node,     lo,      mid)
    eytzingerBuild(src, tree, 2 * node + 1, mid + 1, hi)
  }
}
