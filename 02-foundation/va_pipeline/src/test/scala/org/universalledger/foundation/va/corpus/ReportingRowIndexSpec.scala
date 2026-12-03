package org.universalledger.foundation.va.corpus

import java.io._
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

class ReportingRowIndexSpec extends AnyFunSuite {

  /** Build a fake sorted movement file with the given vendorIDs and return the File. */
  private def makeSortedFile(dir: File, vendorIDs: Vector[String]): File = {
    val f = new File(dir, "SortedJEFY14merged.csv")
    val pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(f), UTF_8))
    try {
      // Movement files have no header; each line is "vendorID,..." (39-field canonical row)
      vendorIDs.foreach { vid =>
        val row = Array.fill(39)("0"); row(0) = vid
        pw.println(row.mkString(","))
      }
    } finally pw.close()
    f
  }

  private def withTempDir(f: File => Unit): Unit = {
    val dir = Files.createTempDirectory("rowindex-test-").toFile
    try f(dir) finally deleteDir(dir)
  }

  private def deleteDir(dir: File): Unit = {
    Option(dir.listFiles()).getOrElse(Array.empty[File]).foreach { child =>
      if (child.isDirectory) deleteDir(child) else child.delete()
    }
    dir.delete()
  }

  test("write creates sidecar with correct entry count for a file larger than samplePeriod") {
    withTempDir { dir =>
      val n = 2500
      val sorted = (1 to n).map(i => f"$i%010d").toVector
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val sidecar = new File(f.getPath + ReportingRowIndex.extension)
      assert(sidecar.isFile, "sidecar file must be created")
      // Expected entries: rows 0, 1000, 2000 → 3 entries
      val tree = ReportingRowIndex.load(f).getOrElse(fail("sidecar not found"))
      assert(tree.length == 4, s"tree.length should be 4 (n+1=3+1), got ${tree.length}")
    }
  }

  test("write is idempotent: second call does not overwrite existing sidecar") {
    withTempDir { dir =>
      val sorted = (1 to 1500).map(i => f"$i%010d").toVector
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val sidecar = new File(f.getPath + ReportingRowIndex.extension)
      val sizeBefore = sidecar.length()
      val modBefore  = sidecar.lastModified()
      ReportingRowIndex.write(f)
      assert(sidecar.length() == sizeBefore, "sidecar must not change on second write")
      assert(sidecar.lastModified() == modBefore, "sidecar mtime must not change on second write")
    }
  }

  test("byte offsets in sidecar point to actual row starts") {
    withTempDir { dir =>
      val n = 3000
      val sorted = (1 to n).map(i => f"$i%010d").toVector
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val tree = ReportingRowIndex.load(f).getOrElse(fail("sidecar not found"))
      // Each tree entry is in Eytzinger order; verify by doing a linear scan of the original file
      // and confirming that each sampled offset points to a row whose first field starts there.
      val raf = new RandomAccessFile(f, "r")
      try {
        // Collect all (vendorID, byteOffset) from the tree and verify each offset
        val n2 = tree.length - 1
        var i = 1
        while (i <= n2) {
          val (vid, off) = tree(i)
          raf.seek(off)
          val bytes = new ByteArrayOutputStream(128)
          var c = raf.read()
          while (c != -1 && c != 10) { bytes.write(c); c = raf.read() }
          val line = new String(bytes.toByteArray, UTF_8).stripSuffix("\r")
          val firstField = line.substring(0, line.indexOf(','))
          assert(firstField == vid, s"tree($i): expected vendorID=$vid at offset $off but got $firstField")
          i += 1
        }
      } finally raf.close()
    }
  }

  test("search returns -1 when target is less than all entries") {
    withTempDir { dir =>
      val sorted = Vector("0000000010", "0000000020", "0000000030")
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val tree = ReportingRowIndex.load(f).getOrElse(fail("sidecar not found"))
      // All entries have vid > "0000000000"
      assert(ReportingRowIndex.search(tree, "0000000000") == -1L)
    }
  }

  test("search returns offset of exact match") {
    withTempDir { dir =>
      // 1001 rows so we get 2 samples: row 0 and row 1000
      val sorted = (1 to 1001).map(i => f"$i%010d").toVector
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val tree = ReportingRowIndex.load(f).getOrElse(fail("sidecar not found"))
      // The first sample (row 0) should have offset 0
      val off0 = ReportingRowIndex.search(tree, sorted.head)
      assert(off0 == 0L, s"offset for first row should be 0, got $off0")
    }
  }

  test("search returns largest offset <= target") {
    withTempDir { dir =>
      // 2001 rows → 3 samples (rows 0, 1000, 2000)
      val n = 2001
      val sorted = (1 to n).map(i => f"$i%010d").toVector
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val tree = ReportingRowIndex.load(f).getOrElse(fail("sidecar not found"))
      // For target = sorted(1500) (between samples at row 1000 and row 2000),
      // the returned offset should be <= the actual offset of sorted(1500)
      // and should be > the offset of sorted(1000-1) (previous sample).
      val offSample1000 = ReportingRowIndex.search(tree, sorted(1000))  // exact match of sample
      val offMid        = ReportingRowIndex.search(tree, sorted(1500))  // between samples
      val offSample2000 = ReportingRowIndex.search(tree, sorted(2000))  // exact match of last sample
      assert(offSample1000 >= 0L)
      assert(offMid >= offSample1000, "mid offset must be >= sample at 1000")
      assert(offMid <= offSample2000, "mid offset must be <= sample at 2000")
    }
  }

  test("load returns None when sidecar does not exist") {
    withTempDir { dir =>
      val f = new File(dir, "nonexistent.csv")
      assert(ReportingRowIndex.load(f).isEmpty)
    }
  }

  test("small file under samplePeriod: sidecar has 1 entry for row 0") {
    withTempDir { dir =>
      val sorted = Vector("0000000001", "0000000002", "0000000003")
      val f = makeSortedFile(dir, sorted)
      ReportingRowIndex.write(f)
      val tree = ReportingRowIndex.load(f).getOrElse(fail("sidecar not found"))
      assert(tree.length == 2, s"expected 2 (1+1), got ${tree.length}")
      assert(tree(1)._1 == "0000000001")
      assert(tree(1)._2 == 0L)
    }
  }

  // Regression: non-(2^k-1) entry count left null slots in the Eytzinger tree,
  // causing MatchError in write() and search().  Reproduce with n=2 (not 1 or 3).
  test("write and search do not crash for non-(2^k-1) entry counts (n=2, n=4, n=5)") {
    withTempDir { dir =>
      // n entries => n sampled rows => tree of size n+1.
      // n=2: tree slots 1,2 filled; slot 3 is right child of 1 and unreachable with 2 entries.
      // n=4: similarly leaves slot 7 unreachable.
      // n=5: slots 1-5 have 5 entries in BFS layout but slot 7 is unreachable.
      Seq(2, 4, 5, 6, 10).foreach { n =>
        // Create a file with exactly n*samplePeriod rows so we get exactly n samples.
        val period = ReportingRowIndex.samplePeriod
        val rows = (0 until n * period).map(i => f"vendor_$i%010d").sorted.toVector
        val f = new File(dir, s"test_n$n.csv")
        val pw = new java.io.PrintWriter(f, "UTF-8")
        rows.foreach(v => pw.println(s"$v,ACTUALS,FIN,BOOK,100,0,0,0,EXP6,0,USD,TXN,USD,BASE-LE,2016/01,100,1"))
        pw.close()
        // write must not throw
        ReportingRowIndex.write(f)
        // load must succeed and return a tree
        val tree = ReportingRowIndex.load(f).getOrElse(fail(s"n=$n: sidecar not found"))
        assert(tree.length == n + 1, s"n=$n: tree.length=${tree.length}, expected ${n+1}")
        // search must not throw for any target
        val result = ReportingRowIndex.search(tree, rows.head)
        assert(result >= 0L, s"n=$n: search for first entry must return a valid offset")
        val resultLast = ReportingRowIndex.search(tree, rows.last)
        assert(resultLast >= 0L, s"n=$n: search for last entry must return a valid offset")
      }
    }
  }
}
