package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.Files
import java.time.LocalDate
import org.universalledger.foundation.va.ledger.ReportingSupport._

/** Fictional remitter roles authored alongside their source events. */
private[corpus] object SyntheticRemitterAssignments {
  val Version = "synthetic-remitter-assignment-v1"
  val Ready = "REMITTER_POSTING_READY"
  private val AssignmentHeader = Vector("source_locator", "source_file", "source_row", "remitter_id")

  def open(input: File): Option[Lookup] =
    Option(new File(input, Ready)).filter(_.isFile)
      .map(_ => new Lookup(new File(input, "remitter_assignments.csv")))

  final class Lookup(file: File) extends AutoCloseable {
    private val assignments = new Input(file, "remitter_assignment", true)
    if (assignments.header != AssignmentHeader) {
      assignments.close()
      throw new IllegalArgumentException(s"Invalid remitter assignment header: $file")
    }

    def next(source: Map[String, String]): String = {
      val fields = assignments.next().getOrElse(throw new IllegalArgumentException("Missing remitter assignment"))
      require(fields.size == 4 && fields.take(3) ==
        Vector(source("locator"), source("source_file"), source("source_row")) &&
        StablePartyIdentity.hasCommonShape(fields(3)), "Remitter assignment does not match source lineage")
      fields(3)
    }

    def requireComplete(): Unit =
      require(assignments.next().isEmpty, "Unexpected additional remitter assignments")

    override def close(): Unit = assignments.close()
  }
  private val sourceLabels = Vector(
    "ESTIMATED CORPORATE INCOME TAX PAYMENTS",
    "EMPLOYER WITHHOLDING TAXES",
    "ESTIMATED INCOME TAX",
    "INDIVIDUAL INCOME TAX",
    "GENERAL STATE SALES AND USE TAX",
    "MOTOR VEHICLE RENTAL TAX",
    "RECORDING DEEDS & CONTRACTS"
  )

  // Every second corporate role also holds the supplier role in the same recipe.
  private def sharedSupplier(index: Int): Boolean = (index - 1) % (2 * sourceLabels.size) == 0

  def payer(config: PhaseTwoCorpus.Config, index: Int): String =
    if (sharedSupplier(index)) PhaseTwoCorpus.vendor(config, (index + 1) / 2)
    else StablePartyIdentity.opaque("synthetic-remitter", s"${config.population}|$index")
}

private[corpus] final class SyntheticRemitterAssignments(out: File, config: PhaseTwoCorpus.Config) {
  import SyntheticRemitterAssignments._

  private val dimensionHeader = Vector("remitter_id", "remitter_class", "reference_source_label", "identity_origin",
    "effective_from", "effective_to", "assignment_version")
  private val dimension = writer(out, "RemitterDimension.csv", dimensionHeader)
  private val rangeDimensions = new PilotRangeReferences.Writers(out, "RemitterDimension.csv",
    dimensionHeader, config.pilotFinancialDomains)
  try {
    val from = LocalDate.of(config.first - 1, 7, 1)
    val to = LocalDate.of(config.last, 6, 30)
    val orderedPayers = (1 to config.components).iterator
      .map(index => payer(config, index) -> index).toVector.sortBy(_._1)
    orderedPayers.foreach { case (id, index) =>
      val label = sourceLabels((index - 1) % sourceLabels.size)
      val remitterClass = SyntheticRevenuePrep.remitterClass(label).get
      val origin = if (sharedSupplier(index)) "shared_fictional_supplier" else "fictional_remitter"
      row(dimension, id, remitterClass, label, origin, from, to, Version)
      rangeDimensions.row(id, remitterClass, label, origin, from, to, Version)
    }
  } finally {
    IdentityAudit.close(dimension)
    rangeDimensions.close()
  }

  private val assignments = writer(out, "remitter_assignments.csv", AssignmentHeader)

  // Revenue shares one determination key and reaches emission in date order.
  // Keep one open delivery stream; enforce each partition's complete ordinal sequence.
  private var delivery: Option[(String, PrintWriter)] = None
  private var nextOrdinal = 1L

  def assign(id: String, locator: String, path: String, ordinal: Long): Unit = {
    if (delivery.forall(_._1 != path)) {
      delivery.foreach(open => IdentityAudit.close(open._2))
      delivery = None
      val file = new File(out, "remitter_inputs/" + path + ".ids")
      require(!file.exists(), "Revenue source partition reopened")
      Files.createDirectories(file.toPath.getParent)
      delivery = Some(path -> new PrintWriter(file, "UTF-8"))
      nextOrdinal = 1L
    }
    require(ordinal == nextOrdinal, "Missing or duplicate source remitter ordinal")
    delivery.get._2.println(id)
    nextOrdinal += 1
    row(assignments, locator, path, ordinal, id)
  }

  def close(): Unit =
    try delivery.foreach(open => IdentityAudit.close(open._2))
    finally IdentityAudit.close(assignments)
}
