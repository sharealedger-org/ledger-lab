package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite
import java.io.File

class MilmCorpusProfileSpec extends AnyFunSuite {

  test("profileCarFile correctly profiles VendorMaster_full.csv if present") {
    val candidates = Seq(
      new File("data/VendorMaster_full.csv"),
      new File("../../data/VendorMaster_full.csv"),
      new File("/Users/ktwitchell001/workspace/sharealedger/ledger-lab/data/VendorMaster_full.csv")
    )
    candidates.find(_.exists()).foreach { f =>
      val p = MilmCorpusProfile.profileCarFile(f)
      assert(p.isDefined)
      val cp = p.get
      assert(cp.totalRows == 77153)
      assert(cp.columns.exists(_.columnName == "instID"))
      assert(cp.columns.find(_.columnName == "instHolderName").get.distinctCount > 70000)
    }
  }
}
