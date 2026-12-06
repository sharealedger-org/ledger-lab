package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Paths}
import java.security.DigestInputStream
import scala.collection.JavaConverters._
import scala.io.Source

/** The measured GL build and the separately reported permutation diagnostic share the journal read. */
object RightWallPosting {
  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val year = params("year")
    require(year.matches("[0-9]{2}"), "Expected a two-digit fiscal year")
    val out = new File(params("outPath"))
    require(out.isDirectory, s"Missing output directory: $out")
    val journals = Files.readAllLines(Paths.get(params("journals")), UTF_8).asScala.toVector.map { line =>
      val fields = line.split("\t", -1)
      require(fields.length == 2 && fields(1).matches("[0-9a-f]{64}"), "Invalid committed journal receipt")
      val file = Paths.get(fields(0))
      require(file.isAbsolute && file.getFileName.toString == s"SortedJEFY${year}merged.csv")
      file -> fields(1)
    }
    require(journals.nonEmpty && journals.map(_._1.toRealPath()).distinct.size == journals.size)
    val gl = new GLPost.Accumulator(new File(out, s"GL20$year.csv"), maxKeys = 1000000)
    val permutation = new PermutationGenerator.Accumulator(Map("outPath" -> out.getPath,
      "year" -> year, "permMaxGLKeys" -> "1000000", "permMaxVendors" -> "1000000", "permMergeFanIn" -> "16"))
    val started = System.nanoTime()
    var glNanos = 0L
    var diagnosticNanos = 0L
    var previousIpid = ""
    var count = 0L
    try {
      permutation.addInputBytes(journals.map { case (file, _) => Files.size(file) }.sum)
      journals.foreach { case (file, expected) =>
        val digest = new PartitionChecksum.TimedSha256
        val stream = new DigestInputStream(Files.newInputStream(file), digest)
        val input = Source.fromInputStream(stream, "UTF-8")
        try input.getLines().foreach { line =>
          val columns = line.split(",", -1)
          require(columns.length == 39 && columns(0).nonEmpty && columns(0) >= previousIpid,
            s"Noncanonical or out-of-order journal: $file")
          previousIpid = columns(0)
          val beforeGl = System.nanoTime()
          gl.accept(columns)
          val beforeDiagnostic = System.nanoTime()
          glNanos += beforeDiagnostic - beforeGl
          permutation.accept(columns)
          diagnosticNanos += System.nanoTime() - beforeDiagnostic
          count += 1
        } finally input.close()
        require(digest.hex() == expected, s"Journal checksum mismatch: $file")
      }
      require(gl.rows == count && permutation.rows == count, "GL and permutation source counts differ")
      val beforeGl = System.nanoTime()
      gl.finish()
      val beforeDiagnostic = System.nanoTime()
      glNanos += beforeDiagnostic - beforeGl
      permutation.finish()
      val ended = System.nanoTime()
      diagnosticNanos += ended - beforeDiagnostic
      val receipt = ReportingSupport.writer(out, "right_wall_metrics.csv",
        Seq("journal_rows", "journal_opens", "gl_rows", "permutation_rows", "wall_nanos",
          "gl_work_nanos", "permutation_diagnostic_nanos"))
      try ReportingSupport.row(receipt, count, journals.size, gl.size, permutation.outputRows,
        ended - started, glNanos, diagnosticNanos)
      finally org.universalledger.foundation.va.corpus.PhaseTwoCorpus.close(receipt)
    } finally permutation.close()
  }
}
