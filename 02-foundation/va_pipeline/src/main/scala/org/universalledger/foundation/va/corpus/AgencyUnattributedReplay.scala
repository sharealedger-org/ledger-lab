package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.file.{Files, StandardCopyOption}
import org.universalledger.foundation.va.ledger.{GLPost, LedgerApp, ReportingSupport, SortEngine, post}
import scala.collection.mutable
import scala.io.Source

/** One-year diagnostic replay of an immutable journal that retained the zero sentinel. */
object AgencyUnattributedReplay {
  import ReportingSupport._
  private val Namespace = "agency-unattributed"

  def main(args: Array[String]): Unit = {
    val params = LedgerApp.parseArgs(args)
    val journal = new File(params("journal"))
    val baselineGl = new File(params("baselineGl"))
    val year = params("year")
    require(year.matches("[0-9]{4}") && journal.getName == s"SortedJEFY${year.takeRight(2)}merged.csv")
    require(ComponentPilot.sha(journal) == params("journalSha256"), "Committed journal hash mismatch")
    require(ComponentPilot.sha(baselineGl) == params("glSha256"), "Committed GL hash mismatch")
    val target = new File(params("out"))
    val attempt = new File(target.getPath + ".attempt")
    require(!target.exists() && !attempt.exists() && attempt.mkdirs(), "Expected a fresh replay path")

    val assignments = mutable.Map.empty[String, String]
    val assignedIds = mutable.Set.empty[String]
    val openPairs = mutable.Map.empty[String, (String, BigDecimal, String)]
    val totals = mutable.Map.empty[(String, String, String, String), (Long, BigDecimal)]
    val ranges = new OpaqueIdRanges(1)
    var rowsRead = 0L
    var reassigned = 0L
    var verifiedPairs = 0L
    var previousId = ""
    val input = Source.fromFile(journal, "UTF-8")
    val transformed = input.getLines().map { line =>
      val fields = line.split(",", -1)
      require(fields.length == 39, "Replay requires canonical SJEs")
      require(previousId.compareTo(fields(0)) <= 0, "Committed input is out of instrument order")
      previousId = fields(0)
      rowsRead += 1
      if (fields(0) == "0000000000") {
        val agency = fields(12)
        require(agency.nonEmpty && fields(35).startsWith("SRC1:"), "Unattributed row lacks agency or lineage")
        val id = assignments.getOrElseUpdate(agency, {
          val assigned = StablePartyIdentity.opaque(Namespace, agency)
          require(assignedIds.add(assigned), "Agency identity collision")
          assigned
        })
        val amount = BigDecimal(fields(25))
        val direction = fields(31)
        require(direction == "D" || direction == "O", "Invalid zero-sentinel journal direction")
        openPairs.remove(fields(35)) match {
          case Some((otherId, otherAmount, otherDirection)) =>
            require(otherId == id && otherAmount + amount == 0 && otherDirection != direction,
              "Unattributed assignment split a journal pair or changed its balance")
            verifiedPairs += 1
          case None => openPairs(fields(35)) = (id, amount, direction)
        }
        val key = (agency, fields(6), fields(18), direction)
        val (count, total) = totals.getOrElse(key, (0L, BigDecimal(0)))
        totals(key) = (count + 1, total + amount)
        reassigned += 1
        id + line.substring(line.indexOf(','))
      } else {
        ranges.partitionOf(fields(0))
        require(!assignedIds(fields(0)), "Unattributed assignment collides with an existing instrument")
        line
      }
    }

    val replay = new File(attempt, journal.getName)
    val sortSpec = SortEngine.loadSpec(params("sortspec"))
    require(sortSpec.map(_.colIndex) == Vector(0) ++ (9 to 22))
    val (rowsWritten, spills) = try SortEngine.externalSort(transformed, replay.getPath, sortSpec,
      params.getOrElse("chunk", "100000").toInt, new File(attempt, "sort_spill").getPath)
    finally input.close()
    require(rowsWritten == rowsRead && reassigned == 2 * verifiedPairs && openPairs.isEmpty,
      "Replay row or journal-pair reconciliation failed")
    require(reassigned > 0, "No zero-sentinel rows found")

    post(attempt.getPath + "/", attempt.getPath + "/", year)
    GLPost(Map("inPath" -> attempt.getPath, "outPath" -> attempt.getPath, "year" -> year))
    require(ComponentPilot.sha(new File(attempt, s"GL$year.csv")) == params("glSha256"), "Replay GL changed")

    val crosswalk = writer(attempt, "agency_identity_assignments.csv",
      Seq("source_value", "opaque_id", "origin_kind", "namespace", "identity_contract"))
    try assignments.toVector.sortBy(_._2).foreach { case (agency, id) =>
      row(crosswalk, agency, id, "agency_unattributed", Namespace, StablePartyIdentity.Version)
    } finally IdentityAudit.close(crosswalk)
    val control = writer(attempt, "unattributed_control_totals.csv",
      Seq("agency", "source_system", "currency", "direction", "rows", "amount"))
    try totals.toVector.sortBy(_._1).foreach { case ((agency, source, currency, direction), (count, amount)) =>
      row(control, agency, source, currency, direction, count, amount)
    } finally IdentityAudit.close(control)
    val receipt = writer(attempt, "replay_controls.csv", Seq("journal_sha256", "gl_sha256", "rows",
      "reassigned_rows", "verified_pairs", "agency_ids", "sort_spills", "status"))
    try row(receipt, params("journalSha256"), params("glSha256"), rowsWritten, reassigned,
      verifiedPairs, assignments.size, spills, "PASS")
    finally IdentityAudit.close(receipt)
    Files.move(attempt.toPath, target.toPath, StandardCopyOption.ATOMIC_MOVE)
  }
}
