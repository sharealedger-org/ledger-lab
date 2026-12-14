package org.universalledger.foundation.va.corpus

import java.io.{File, PrintWriter}
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

class AimStructureV3Spec extends AnyFunSuite {
  private val root = new File("../..").getCanonicalFile
  private def cfg(components: Int = 2000, switch: Int = 2037, seed: String = "spec-v3") =
    PhaseTwoCorpus.Config(seed, components, 2031, 2040, 1000000L, 1200000L, 300000L, variable = true, structure = true, wordingSwitch = switch)
  private def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("aim-v3-test-").toFile
    def remove(x: File): Unit = { if (x.isDirectory) x.listFiles().foreach(remove); Files.delete(x.toPath) }
    try f(d) finally remove(d)
  }

  test("v3 config requires a switch year and v2 configs reject one") {
    temp { d =>
      def write(name: String, lines: String*): File = { val f = new File(d, name); val p = new PrintWriter(f); try lines.foreach(p.println) finally p.close(); f }
      val base = Seq("key,value", "seed,s", "components,100", "firstYear,2031", "lastYear,2035", "expenseCents,1000000", "receiptCents,1200000", "commitmentCents,300000")
      intercept[IllegalArgumentException](PhaseTwoCorpus.config(write("a.csv", base ++ Seq("variability,component-variability-v3"): _*)))
      intercept[IllegalArgumentException](PhaseTwoCorpus.config(write("b.csv", base ++ Seq("variability,component-variability-v2", "wordingSwitchYear,2034"): _*)))
      intercept[IllegalArgumentException](PhaseTwoCorpus.config(write("c.csv", base ++ Seq("variability,component-variability-v3", "wordingSwitchYear,2031"): _*)))
      val ok = PhaseTwoCorpus.config(write("d.csv", base ++ Seq("variability,component-variability-v3", "wordingSwitchYear,2034"): _*))
      assert(ok.structure && ok.wordingSwitch == 2034)
      assert(!PhaseTwoCorpus.config(write("e.csv", base ++ Seq("variability,component-variability-v2"): _*)).structure)
    }
  }

  test("lifecycle is deterministic, has entrants and exiters, and both components of a vendor share it") {
    val c = cfg(20000)
    assert(AimStructureV3.lifecycle(c) == (1 to AimStructureV3.vendorCount(c)).map(v => AimStructureV3.lifecycle(c)(v - 1)).toVector)
    val a = AimStructureV3.lifecycle(cfg(20000, seed = "other")).map(_.exit)
    assert(a != AimStructureV3.lifecycle(c).map(_.exit))
    val lc = AimStructureV3.lifecycle(c)
    assert(lc.exists(_.entry > c.first) && lc.exists(_.exit.nonEmpty) && lc.exists(_.exit.isEmpty))
    assert(lc.forall(v => v.entry <= c.last - AimStructureV3.MinObservedTail || v.entry == c.first))
    assert(lc.forall(v => v.exit.forall(e => e >= v.entry && e < c.last)))
    (1 to 200).foreach { v => (c.first to c.last).foreach(y => assert(AimStructureV3.active(c, 2 * v - 1, y) == AimStructureV3.active(c, 2 * v, y))) }
  }

  test("wording predicts exit before the switch year and not after it") {
    val c = cfg(40000)
    val lc = AimStructureV3.lifecycle(c)
    def rate(positive: Boolean, from: Int, to: Int): Double = {
      var risk = 0; var exits = 0
      lc.filter(_.positive == positive).foreach { v => (from to to).filter(y => y >= v.entry && y <= v.exit.getOrElse(c.last) && y < c.last).foreach { y => risk += 1; if (v.exit.contains(y)) exits += 1 } }
      exits.toDouble / risk
    }
    // exit after year t is an outcome in t+1; the link holds while t+1 < switch
    val beforePositive = rate(true, 2031, 2035); val beforeNeutral = rate(false, 2031, 2035)
    assert(beforeNeutral > beforePositive * 1.6, s"before: pos=$beforePositive neutral=$beforeNeutral")
    val afterPositive = rate(true, 2037, 2039); val afterNeutral = rate(false, 2037, 2039)
    assert(math.abs(afterNeutral - afterPositive) < 0.015, s"after: pos=$afterPositive neutral=$afterNeutral")
  }

  test("the numeric pre-exit signal is present only for signalled exiters and keeps the annual envelope") {
    val c = cfg()
    val lc = AimStructureV3.lifecycle(c)
    val sig = lc.filter(_.signalled).head
    val abr = lc.filter(v => v.exit.nonEmpty && !v.signalled).head
    assert(AimStructureV3.inSignalWindow(c, 2 * sig.index - 1, sig.exit.get))
    assert(!AimStructureV3.inSignalWindow(c, 2 * abr.index - 1, abr.exit.get))
    val budgets = new PhaseTwoCalibration.Budgets(c, None)
    (c.first to c.last).foreach(y => Vector("EXP", "REV", "PO").foreach { f =>
      assert((1 to c.components).map(budgets.component(y, f, _)).sum == budgets.total(y, f), s"envelope $y $f")
      assert((1 to c.components).filterNot(AimStructureV3.active(c, _, y)).forall(budgets.component(y, f, _) == 0L), s"inactive budget $y $f")
    })
  }

  test("control fails when a source row exists for an inactive vendor-year or a lifecycle year has no rows") {
    temp { d =>
      val c = cfg(200)
      val lc = AimStructureV3.lifecycle(c)
      def lineage(name: String, include: (Int, Int) => Boolean): File = {
        val f = new File(d, name); val p = new PrintWriter(f)
        try {
          p.println("locator,event_id,family,entity_id,effective_date,available_date,amount,source_file,source_row,posting_period,generation_class")
          lc.foreach(v => (c.first to c.last).filter(include(v.index, _)).foreach(y => p.println(s"l,e,EXP,${PhaseTwoCorpus.vendor(c, v.index)},${y - 1}-09-15,${y - 1}-09-16,1.00,f,1,p,g")))
        } finally p.close(); f
      }
      def on(v: Int, y: Int): Boolean = { val x = lc(v - 1); x.entry <= y && y <= x.exit.getOrElse(c.last) }
      AimStructureV3.verifyActivity(lineage("good.csv", on), c)
      intercept[IllegalArgumentException](AimStructureV3.verifyActivity(lineage("extra.csv", (_, _) => true), c))
      intercept[IllegalArgumentException](AimStructureV3.verifyActivity(lineage("missing.csv", (v, y) => on(v, y) && !(v == 1 && y == lc.head.entry)), c))
    }
  }
}
