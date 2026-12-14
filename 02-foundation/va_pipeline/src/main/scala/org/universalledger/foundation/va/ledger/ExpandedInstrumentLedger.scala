package org.universalledger.foundation.va.ledger

import java.io.{BufferedWriter, File, OutputStreamWriter}
import java.math.MathContext
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, StandardCopyOption}
import java.security.{DigestInputStream, DigestOutputStream}
import java.time.LocalDate
import org.universalledger.foundation.va.corpus.PhaseTwoBaselineNormalize
import scala.io.Source

/** Contract-first breakdown within the assigned instrument, with exact period movement measures. */
private[ledger] object ExpandedInstrumentLedger {
  private val Anchor = Vector(
    SortEngine.SortField("transContractID", 1, "CH", "A"),
    SortEngine.SortField("transCommitmentID", 2, "CH", "A"),
    SortEngine.SortField("transBusinessEventCode", 5, "CH", "A"))
  private val MetricNames = Vector("N", "NPos", "NNeg", "NZero", "Sum", "SumPos", "SumNeg",
    "Min", "Max", "SumSq", "FirstDate", "LastDate")
  val Header = Vector("ldgrIPID", "ldgrContractID", "ldgrCommitmentID", "ldgrBusinessEventCode") ++
    ReportingSupport.ledgerHeader.slice(5, 19) ++
    Vector("ldgrOpeningAmount", "ldgrMovementAmount", "ldgrClosingAmount") ++
    MetricNames.map("ldgrD" + _) ++ MetricNames.map("ldgrO" + _)

  def enabled(params: Map[String, String]): Boolean = {
    val layout = params.getOrElse("ilLayout", "legacy")
    require(layout == "legacy" || layout == "expanded", s"Unsupported IL layout: $layout")
    layout == "expanded"
  }

  def sortSpec(base: SortEngine.SortSpec, params: Map[String, String]): SortEngine.SortSpec = {
    if (!enabled(params)) base
    else {
      require(base.map(_.colIndex) == Vector(0) ++ (9 to 22).toVector &&
        base.forall(field => field.typeCode == "CH" && field.order == "A"),
        "Expanded IL requires the canonical ascending journal sort")
      base.take(1) ++ Anchor ++ base.drop(1)
    }
  }

  private[ledger] val KeyColumns = Vector(0, 1, 2, 5) ++ (9 to 22)

  private final class Movement {
    private val zero = BigDecimal(0, MathContext.UNLIMITED)
    private var positive = zero
    private var negative = zero
    private var squares = zero
    private var min: Option[BigDecimal] = None
    private var max: Option[BigDecimal] = None
    private var first: Option[LocalDate] = None
    private var last: Option[LocalDate] = None
    private var nPos = 0L
    private var nNeg = 0L
    private var nZero = 0L

    def sum: BigDecimal = positive + negative
    def count: Long = nPos + nNeg + nZero

    def add(amount: BigDecimal, date: LocalDate): Unit = {
      if (amount.signum > 0) { positive += amount; nPos += 1 }
      else if (amount.signum < 0) { negative += amount; nNeg += 1 }
      else nZero += 1
      squares += amount * amount
      min = Some(min.fold(amount)(_.min(amount)))
      max = Some(max.fold(amount)(_.max(amount)))
      if (first.forall(date.isBefore)) first = Some(date)
      if (last.forall(date.isAfter)) last = Some(date)
    }

    def fields: Vector[Any] = Vector(nPos + nNeg + nZero, nPos, nNeg, nZero, sum, positive, negative,
      min.fold("")(_.toString), max.fold("")(_.toString), squares, first.fold("")(_.toString), last.fold("")(_.toString))
  }

  def postFresh(journals: Seq[File], input: File, output: File,
                       params: Map[String, String], observer: Option[post.Observer]): Unit = {
    val granularity = params.getOrElse("periodGranularity", params.getOrElse("postGranularity", "monthly"))
    require(Set("monthly", "annual")(granularity), "Expanded IL requires monthly or annual posting")
    val annualSegments = params.get("annualSegmentInputs").contains("true")
    require(!annualSegments || granularity == "annual")
    require(journals.nonEmpty && journals.forall(f => SortedJEInputs.isMerged(f.getName)) &&
      (annualSegments || journals.map(f => SortedJEInputs.yearOf(f.getName)).distinct.size == journals.size),
      "Expanded IL requires one merged journal per fiscal year")
    val yearInputs = if (annualSegments) {
      require(journals.map(_.getCanonicalFile).distinct.size == journals.size, "Duplicate annual journal segment")
      journals.groupBy(f => SortedJEInputs.yearOf(f.getName)).toVector.sortBy(_._1).map(_._2)
    } else journals.map(Seq(_))
    yearInputs.foreach { yearJournals =>
      require(yearJournals.size <= 12, "Annual posting accepts at most twelve month segments per range")
      val journal = yearJournals.head
      val year = "20" + SortedJEInputs.yearOf(journal.getName)
      val name = s"LDGR$year.csv"
      val target = new File(output, name).toPath
      val receipt = PartitionChecksum.sidecar(target)
      require(!Files.exists(new File(input, name).toPath) && !Files.exists(target),
        "Expanded posting requires a fresh ledger until opening input is wired")
      require(!Files.exists(receipt), s"Checksum receipt already exists: $receipt")
      val pending = Files.createTempFile(output.toPath, name, ".tmp")
      val pendingReceipt = PartitionChecksum.sidecar(pending)
      val digest = new PartitionChecksum.TimedSha256
      var publishedReceipt = false
      try {
        val writer = new BufferedWriter(new OutputStreamWriter(
          new DigestOutputStream(Files.newOutputStream(pending), digest), StandardCharsets.UTF_8), 65536)
        val journalPath = journal.toPath
        val journalDigest = if (!annualSegments && Files.isRegularFile(PartitionChecksum.sidecar(journalPath)))
          Some(new PartitionChecksum.TimedSha256) else None
        val (lines, source): (Iterator[String], AutoCloseable) = if (annualSegments) {
          val spec = KeyColumns.dropRight(1).map(index => SortEngine.SortField(s"column$index", index, "CH", "A"))
          val cursor = SortEngine.openCommittedJournalMerge(yearJournals, spec)
          cursor -> cursor
        } else {
          val stream = Files.newInputStream(journalPath)
          val input = Source.fromInputStream(
            journalDigest.fold(stream)(digest => new DigestInputStream(stream, digest)), "UTF-8")
          input.getLines() -> input
        }
        // Optional bounded slice (MILM Feasibility Study step 6): keep only SJE rows whose agency key
        // (field 12, carried by both legs of every pair) equals agencyFilter. The whole journal is still
        // read once, so the checksum and key-order controls are unchanged and no new pass is added.
        val agencyFilter = params.get("agencyFilter")
        val sliceWriter = params.get("sliceJournalOut").map { path =>
          require(agencyFilter.nonEmpty, "sliceJournalOut requires agencyFilter")
          require(!Files.exists(new File(path).toPath), s"Slice journal already exists: $path")
          new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(new File(path).toPath), StandardCharsets.UTF_8), 65536)
        }
        var readRows = 0L
        var skippedRows = 0L
        var journalRows = 0L
        var ledgerRows = 0L
        var firstIpid = ""
        var lastIpid = ""
        var directRows = 0L
        var offsetRows = 0L
        var directTotal = BigDecimal(0, MathContext.UNLIMITED)
        var offsetTotal = BigDecimal(0, MathContext.UNLIMITED)
        try {
          writer.write(Header.mkString(","))
          writer.newLine()
          yearJournals.foreach(file => observer.foreach(_.opened(file)))
          var key = Vector.empty[String]
          var direct = new Movement
          var offset = new Movement
          def flush(): Unit = if (key.nonEmpty) {
            val movement = direct.sum + offset.sum
            directRows += direct.count
            offsetRows += offset.count
            directTotal += direct.sum
            offsetTotal += offset.sum
            writer.write(ReportingSupport.csv(key ++ Vector(BigDecimal(0), movement, movement) ++
              direct.fields ++ offset.fields))
            writer.newLine()
            if (ledgerRows == 0) firstIpid = key.head
            lastIpid = key.head
            ledgerRows += 1
            observer.foreach(_.balance())
            observer.foreach(_.periodMovement(key, movement))
          }
          lines.foreach { line =>
            val fields = line.split(",", -1)
            require(fields.length == 39 && fields(0).nonEmpty, "Expanded IL requires canonical keyed SJEs")
            readRows += 1
            if (agencyFilter.exists(_ != fields(12))) skippedRows += 1
            else {
            sliceWriter.foreach { out => out.write(line); out.newLine() }
            val monthlyKey = KeyColumns.map(fields)
            // Period is the last key field. Projecting it to the file's fiscal year
            // preserves the order of every other key field and needs no new sort.
            val nextKey = if (granularity == "annual") {
              require(ReportingSupport.fiscalYear(fields(22)).toString == year,
                s"Journal period is outside FY$year at row ${journalRows + 1}")
              monthlyKey.updated(monthlyKey.size - 1, year)
            } else monthlyKey
            if (nextKey != key) {
              val firstDifference = key.indices.find(i => key(i) != nextKey(i))
              require(firstDifference.forall(i => key(i).compareTo(nextKey(i)) < 0),
                s"Expanded IL journal is out of key order at row ${journalRows + 1}")
              flush()
              key = nextKey
              direct = new Movement
              offset = new Movement
            }
            val amount = BigDecimal(fields(25), MathContext.UNLIMITED)
            val date = PhaseTwoBaselineNormalize.date(fields(24)).getOrElse(
              throw new IllegalArgumentException(s"Invalid transaction date at SJE row ${journalRows + 1}"))
            fields(31) match {
              case "D" => direct.add(amount, date)
              case "O" => offset.add(amount, date)
              case direction => throw new IllegalArgumentException(s"Invalid journal direction: $direction")
            }
            observer.foreach(_.journal(fields))
            journalRows += 1
            }
          }
          flush()
          agencyFilter.foreach { agency =>
            require(journalRows > 0, s"Agency slice $agency kept no rows")
            require((directTotal + offsetTotal).signum == 0, s"Agency slice $agency does not balance")
            println(s"SLICE_CONTROL year=$year agency=$agency rows_read=$readRows rows_kept=$journalRows " +
              s"rows_skipped=$skippedRows ledger_rows=$ledgerRows " +
              s"net_amount=${(directTotal + offsetTotal).bigDecimal.stripTrailingZeros.toPlainString}")
          }
        } finally {
          try source.close() finally try writer.close() finally sliceWriter.foreach(_.close())
        }
        journalDigest.foreach { observed =>
          require(observed.hex() == PartitionChecksum.expected(journalPath),
            s"Committed journal checksum mismatch: $journal")
        }
        Files.write(pendingReceipt, (digest.hex() + "\n").getBytes(StandardCharsets.US_ASCII))
        Files.move(pendingReceipt, receipt, StandardCopyOption.ATOMIC_MOVE)
        publishedReceipt = true
        Files.move(pending, target, StandardCopyOption.ATOMIC_MOVE)
        println(s"RECONCILIATION step=3 year=$year check=ledger_write_checksum hash_nanos=${digest.nanos}")
        println(s"RESULT step=3 year=$year rc=0 records_read=$journalRows records_written=$ledgerRows first_ipid=$firstIpid last_ipid=$lastIpid")
        println(s"POSTING_CONTROL year=$year direct_rows=$directRows offset_rows=$offsetRows " +
          s"direct_amount=${directTotal.bigDecimal.stripTrailingZeros.toPlainString} " +
          s"offset_amount=${offsetTotal.bigDecimal.stripTrailingZeros.toPlainString}")
        println(s"RESOURCE step=3 year=$year jvm_heap_bytes=${Runtime.getRuntime.totalMemory()}")
      } finally {
        if (publishedReceipt && !Files.exists(target)) Files.deleteIfExists(receipt)
        Files.deleteIfExists(pendingReceipt)
        Files.deleteIfExists(pending)
      }
    }
  }
}
