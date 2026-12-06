package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.Files
import java.time.{LocalDate, YearMonth}
import org.universalledger.foundation.va.ledger.{ReportingSupport, standardizeAndSort}

/** Financial-source contracts keyed by the owning party and the source relationship. */
private[corpus] object SyntheticContractAssignments {
  import ReportingSupport._

  private val Namespace = "synthetic-source-contract-v1"
  private val dimensionHeader =
    Vector("ipid", "contract_id", "origin_marker", "origin_kind", "effective_from", "effective_to")

  def prepare(input: File, scratch: File, metrics: PrintWriter, chunk: Int): Unit = {
    val pilot = PilotRangeReferences.enabled(input)
    val simulatedAgency = standardizeAndSort.loadApaReferenceData(input.getPath).agencyByName
      .getOrElse("SIMULATED AGENCY", throw new IllegalArgumentException("Missing synthetic agency reference"))
    val unassigned = StablePartyIdentity.opaque(StablePartyIdentity.AgencyUnattributedNamespace, simulatedAgency)
    val rawFile = new File(scratch, "contract_origins.csv")
    val raw = new PrintWriter(rawFile, "UTF-8")
    val deliveryFile = new File(scratch, "contract_delivery.csv")
    val delivery = new PrintWriter(deliveryFile, "UTF-8")
    val assignment = writer(input, "contract_assignments.csv", Seq("source_locator", "contract_id"))
    var assignmentCount = 0L
    val remitters = SyntheticRemitterAssignments.open(input)
    try {
      ConnectedViewsCheck.scan(new File(input, "source_lineage.csv")) { record =>
        val id = record("entity_id")
        val owner = if (record("family") == "REV") remitters.map(_.next(record)).getOrElse(id) else id
        val instrument = if (StablePartyIdentity.unresolved(owner)) unassigned else owner
        val date = LocalDate.parse(record("effective_date"))
        val family = record("family")
        val linkedProcurement = pilot && !StablePartyIdentity.unresolved(id) &&
          record("generation_class") == "wholly_generated" && Set("EXP", "PO")(family)
        val (kind, marker, from, to) = if (linkedProcurement) {
          val year = SyntheticCalendar.fiscalYear(date)
          ("synthetic_procurement_contract", s"FY$year", LocalDate.of(year - 1, 7, 1), LocalDate.of(year, 6, 30))
        } else family match {
          case "EXP" =>
            // Reassigned activities have a prepared supplier ID. Zero-grain EXP uses the simulated agency.
            require(!StablePartyIdentity.unresolved(id) || record("generation_class") == "wholly_generated")
            ("voucher", record("event_id"), date, date)
          case "PO" => ("purchase_order", record("event_id"), date, date)
          case "REV" =>
            val month = YearMonth.from(date)
            ("revenue_source_period", s"SIMULATED RECEIPTS|$month", month.atDay(1), month.atEndOfMonth())
          case family => throw new IllegalArgumentException(s"Unsupported synthetic contract family: $family")
        }
        val contract = StablePartyIdentity.opaque(Namespace, CorpusExternalSort.key(instrument, kind, marker))
        row(assignment, record("locator"), contract)
        row(raw, contract, instrument, contract, marker, kind, from, to)
        val path = record("source_file")
        val ordinal = record("source_row").toLong
        require((path.startsWith("VARawFiles/") || path.startsWith("VAPOData/")) &&
          !path.split("/", -1).contains("..") && ordinal > 0)
        row(delivery, CorpusExternalSort.key(path, f"$ordinal%020d"), path, ordinal, contract,
          record("locator"), record("event_id"), record("family"), owner, record("effective_date"),
          record("amount"), record("posting_period"), PilotFinancialDomains.byTag.get(record("generation_class")).fold("")(_.tag))
        assignmentCount += 1
      }
      remitters.foreach(_.requireComplete())
    } finally {
      remitters.foreach(_.close())
      IdentityAudit.close(raw)
      IdentityAudit.close(delivery)
      IdentityAudit.close(assignment)
    }

    val ordered = new File(scratch, "contract_origins_sorted.csv")
    require(CorpusExternalSort(rawFile, ordered, chunk, metrics) == assignmentCount)
    val byInstrument = new File(scratch, "contract_dimension_by_ipid.csv")
    val uniqueContracts = new PrintWriter(byInstrument, "UTF-8")
    var previous = Vector.empty[String]
    try PhaseTwoCheck.raw(ordered) { fields =>
      val record = fields.drop(1)
      require(record.size == dimensionHeader.size && fields.head == record(1))
      if (previous.nonEmpty && previous(1) == record(1)) {
        require(previous == record, "Conflicting synthetic contract origins")
      } else {
        row(uniqueContracts, (Vector(CorpusExternalSort.key(record(0), record(1))) ++ record):_*)
        previous = record
      }
    } finally IdentityAudit.close(uniqueContracts)
    Files.delete(rawFile.toPath)
    Files.delete(ordered.toPath)
    val dimensions = writer(input, "ContractDimension.csv", dimensionHeader)
    val rangeDimensions = new PilotRangeReferences.Writers(input, "ContractDimension.csv", dimensionHeader, pilot)
    val sortedDimensions = CorpusExternalSort.openStream(byInstrument,
      new File(scratch, "contract_dimension_ipid_sorted.csv"), chunk, metrics)
    try {
      sortedDimensions.foreach { fields =>
        dimensions.println(csv(fields.tail))
        rangeDimensions.row(fields.tail: _*)
      }
      sortedDimensions.finish()
    } finally {
      try sortedDimensions.close() finally {
        IdentityAudit.close(dimensions)
        rangeDimensions.close()
      }
    }
    Files.delete(byInstrument.toPath)
    val orderedDelivery = new File(scratch, "contract_delivery_sorted.csv")
    require(CorpusExternalSort(deliveryFile, orderedDelivery, chunk, metrics) == assignmentCount)
    val partitions = new File(input, "contract_inputs")
    var currentPath = ""
    var nextOrdinal = 1L
    var output: PrintWriter = null
    def closePartition(): Unit = if (output != null) {
      IdentityAudit.close(output)
      output = null
    }
    try PhaseTwoCheck.raw(orderedDelivery) { fields =>
      val path = fields(1)
      if (path != currentPath) {
        closePartition()
        val file = new File(partitions, path + ".ids")
        Files.createDirectories(file.toPath.getParent)
        output = new PrintWriter(file, "UTF-8")
        currentPath = path
        nextOrdinal = 1L
      }
      require(fields(2).toLong == nextOrdinal, "Missing or duplicate source contract ordinal")
      require(fields.size == 12, "Invalid source-control delivery width")
      output.println(csv(if (fields.last.isEmpty) fields.slice(3, 11) else fields.drop(3)))
      nextOrdinal += 1
    } finally closePartition()
    Files.delete(deliveryFile.toPath)
    Files.delete(orderedDelivery.toPath)
    Files.write(new File(input, SourcePairReceipts.Ready).toPath, "v1\n".getBytes("UTF-8"))
  }
}
