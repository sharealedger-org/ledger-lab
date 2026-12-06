package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, StandardOpenOption}
import org.universalledger.foundation.va.ledger.ReportingSupport

/** Opt-in fictional events carried by the existing expense and revenue adapters. */
private[va] object PilotFinancialDomains {
  case class Kind(tag: String, family: String, label: String, referenceKey: String,
                  event: String, debit: String, credit: String) {
    val ruleSet = "CCP_SYNTHETIC_FINANCE"
    val ruleId = event
  }

  val PayrollAccrual = Kind("PA", "EXP", "SYNTHETIC PAYROLL ACCRUAL", "302", "PAYROLL_ACCRUAL",
    "PAYROLL_EXPENSE", "PAYROLL_PAYABLE")
  val PayrollPayment = Kind("PP", "EXP", "SYNTHETIC PAYROLL PAYMENT", "303", "PAYROLL_PAYMENT",
    "PAYROLL_PAYABLE", "CASH")
  val TaxAssessment = Kind("TA", "REV", "SYNTHETIC TAX ASSESSMENT", "502", "TAX_ASSESSMENT",
    "TAX_RECEIVABLE", "TAX_REVENUE")
  val TaxSettlement = Kind("TS", "REV", "SYNTHETIC TAX SETTLEMENT", "503", "TAX_SETTLEMENT",
    "CASH", "TAX_RECEIVABLE")

  val kinds = Vector(PayrollAccrual, PayrollPayment, TaxAssessment, TaxSettlement)
  val byTag = kinds.map(kind => kind.tag -> kind).toMap
  val byReference = kinds.map(kind => (kind.family, kind.referenceKey) -> kind).toMap

  def employeeParty(config: PhaseTwoCorpus.Config, index: Int): String =
    StablePartyIdentity.opaque("synthetic-payroll-party", s"${config.population}|$index")

  def appendReferences(root: File): Unit = {
    def append(name: String, records: Seq[Seq[String]]): Unit =
      Files.write(new File(root, name).toPath,
        (records.map(ReportingSupport.csv).mkString("\n") + "\n").getBytes(UTF_8),
        StandardOpenOption.APPEND)
    append("aRefObjectCSV.txt", kinds.filter(_.family == "EXP").map { k =>
      Seq(k.referenceKey, "11", "PAYROLL", "11" + k.referenceKey.takeRight(2), k.label)
    })
    append("aRefSourceCSV.txt", kinds.filter(_.family == "REV").map { k =>
      Seq(k.referenceKey, "5", "SIMULATED", "50" + k.referenceKey.takeRight(2), "", k.label)
    })
    append("VAAccountingRules.csv", kinds.map { k =>
      Seq(k.tag, k.ruleSet, "1", k.ruleId, k.event, k.debit, k.credit,
        if (k.family == "EXP") "object" else "source", "zero", k.credit, "2030-07-01", "9999-12-31")
    })
  }

  def kindsFor(config: PhaseTwoCorpus.Config, index: Int, family: String,
               events: Vector[ComponentVariability.Event]): Map[Int, (Kind, Long)] = {
    if (!config.pilotFinancialDomains || index % 5 != 1 || events.size < 2 || family == "EMP" || family == "PO")
      Map.empty
    else {
      val chronological = events.sortBy(e => (e.day.toEpochDay, e.slot))
      val total = chronological.map(_.cents).sum
      val accrual = if (family == "EXP") PayrollAccrual else TaxAssessment
      val payment = if (family == "EXP") PayrollPayment else TaxSettlement
      val settlements = chronological.tail.map(e => e.slot -> (payment -> (e.cents / 2)))
      settlements.toMap + (chronological.head.slot -> (accrual -> (total - settlements.map(_._2._2).sum)))
    }
  }
}
