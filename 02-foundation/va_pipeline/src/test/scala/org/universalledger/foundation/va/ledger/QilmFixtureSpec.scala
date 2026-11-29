package org.universalledger.foundation.va.ledger

import org.scalatest.funsuite.AnyFunSuite

class QilmFixtureSpec extends AnyFunSuite {
  test("all fixture populations reconcile, with single supported measure-specific explanations") {
    val populations = (0 until 128).map(QilmFixture.population("train", _, 701))
    populations.foreach(QilmFixture.verify)
    val pairs = populations.map(p => QilmFixture.answer(p, "amount") -> QilmFixture.answer(p, "rows"))
    assert(pairs.exists { case (amount, rows) => amount != rows })
    assert(pairs.map(_._1).toSet == (QilmFixture.branches :+ "none").toSet)
    assert(populations.exists(_.events.exists(_.cents < 0)))
    assert(populations.exists(_.events.forall(_.cents == 0)))
  }

  test("paired encodings exclude supervision and preserve ordered quantities and categorical child labels") {
    val p = QilmFixture.population("test", 1, 907)
    QilmFixture.branches.foreach { b =>
      val amount = QilmFixture.render(p, "amount", b)
      val rows = QilmFixture.render(p, "rows", b)
      assert(amount.last == rows.last)
      assert(amount.last.toString.split("\\|").length == 20)
      assert("<NUM>".r.findAllIn(amount(7).toString).length == 20)
      assert(amount(7).toString.contains("group-"))
      assert(!amount(7).toString.contains(p.id))
      assert(!amount(7).toString.contains("answer="))
    }
    val none = QilmFixture.render(p, "amount", "none")
    assert(none.last.toString.split("\\|").length == 4)
  }

  test("invalid measure or branch and duplicate event identities fail explicitly") {
    val p = QilmFixture.population("test", 1, 907)
    intercept[IllegalArgumentException](QilmFixture.answer(p, "balance"))
    intercept[IllegalArgumentException](QilmFixture.children(p, "unknown", false))
    intercept[IllegalArgumentException](QilmFixture.verify(p.copy(events = p.events :+ p.events.head)))
  }
}
