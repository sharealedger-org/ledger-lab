package org.universalledger.foundation.va.corpus

import java.io.File
import org.universalledger.foundation.va.ledger.ReportingSupport
import scala.collection.mutable

/** Annual controls accumulated by the posting reader that already consumes every SJE. */
final class GenerationEnvelopeControl(input: File, year: Int) {
  private val config = PhaseTwoCorpus.config(new File(input, "config.csv"))
  require(year >= config.first && year <= config.last, s"Unexpected synthetic fiscal year $year")
  private val calibration = Option(new File(input, "annual_calibration.csv")).filter(_.isFile)
  private val budgets = new PhaseTwoCalibration.Budgets(config, calibration)
  private val families = Map("Payment Sys" -> "EXP", "Revenue Sys" -> "REV", "PO Sys" -> "PO")
  private val nominal = mutable.Map.empty[String, (Long, BigDecimal)]
  private val agencyIds = mutable.Map.empty[String, String]
  private val unattributed = mutable.Map.empty[(String, String, String, String), (Long, BigDecimal)]

  def accept(fields: Array[String]): Unit = {
    val family = families.getOrElse(fields(6),
      throw new IllegalArgumentException(s"Unknown synthetic source system: ${fields(6)}"))
    require(fields(18) == "USD", s"Unsupported currency for synthetic envelope: ${fields(18)}")
    if (fields(31) == "D") {
      val (count, amount) = nominal.getOrElse(family, (0L, BigDecimal(0)))
      nominal(family) = (count + 1, amount + BigDecimal(fields(25)))
    }
    val agency = fields(12)
    val agencyId = agencyIds.getOrElseUpdate(agency,
      StablePartyIdentity.opaque(StablePartyIdentity.AgencyUnattributedNamespace, agency))
    if (fields(0) == agencyId) {
      val key = (agency, fields(6), fields(18), fields(31))
      val (count, amount) = unattributed.getOrElse(key, (0L, BigDecimal(0)))
      unattributed(key) = (count + 1, amount + BigDecimal(fields(25)))
    }
  }

  def finish(out: File): Unit = {
    import ReportingSupport._
    val control = writer(out, "generation_balance_controls.csv",
      Seq("relationship_id", "fiscal_year", "family", "currency", "basis", "expected_source",
        "nominal_rows", "expected_amount", "actual_amount", "delta", "status"))
    var failures = 0
    try Seq("EXP", "REV", "PO").foreach { family =>
      val expected = BigDecimal(budgets.total(year, family)) / 100
      val (rows, actual) = nominal.getOrElse(family, (0L, BigDecimal(0)))
      val delta = actual - expected
      if (delta != 0) failures += 1
      val source = if (budgets.calibrated && family != "PO") "annual_calibration.csv" else "config.csv"
      row(control, "phase2_annual_nominal_envelope_v1", year, family, "USD", "signed_nominal_sje",
        source, rows, expected, actual, delta, if (delta == 0) "PASS" else "FAIL")
    } finally {
      control.flush()
      val failed = control.checkError()
      control.close()
      require(!failed, "Cannot write annual envelope controls")
    }
    require(failures == 0, s"$failures synthetic annual envelopes failed; see $out/generation_balance_controls.csv")
    val unattributedView = writer(out, "unattributed_control_totals.csv",
      Seq("fiscal_year", "agency", "source_system", "currency", "direction", "rows", "amount"))
    try unattributed.toVector.sortBy(_._1).foreach { case ((agency, system, currency, direction), (rows, amount)) =>
      row(unattributedView, year, agency, system, currency, direction, rows, amount)
    } finally PhaseTwoCorpus.close(unattributedView)
  }
}
