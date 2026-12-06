package org.universalledger.foundation.va.ledger

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, Paths}
import org.scalatest.funsuite.AnyFunSuite
import org.apache.commons.csv.{CSVFormat, CSVParser}
import scala.collection.JavaConverters._

class ReportingPassSpec extends AnyFunSuite {
  import ReportingSupport._
  private val spec = SortEngine.loadSpec("../sort_specs/SortedJE.sortspec")
  private def write(path: Path, lines: Seq[String]): Unit = Files.write(path, (lines.mkString("\n") + "\n").getBytes(StandardCharsets.UTF_8))
  private def table(file: Path): Vector[Map[String, String]] = {
    val parser = CSVParser.parse(file.toFile, StandardCharsets.UTF_8, CSVFormat.DEFAULT)
    try {
      val all = parser.iterator().asScala.map(_.iterator().asScala.toVector).toVector
      all.tail.map(r => all.head.zip(r).toMap)
    } finally parser.close()
  }
  private def pair(v: String, period: String, amount: String, account: String, event: String, contract: String = "0"): Seq[String] = {
    val a = Array.fill(39)("0")
    a(0) = v; a(1) = contract; a(3) = s"$v-$period-$account-$amount"; a(4) = "1"
    a(5) = event; a(6) = "fixture"; a(9) = "ACTUALS"; a(10) = "FIN"; a(11) = "BOOK"
    a(12) = "A1"; a(13) = "F1"; a(14) = "060"; a(16) = account
    a(18) = "USD"; a(19) = "TXN"; a(20) = "USD"; a(21) = "BASE"
    a(22) = period; a(23) = "2013/07/31"; a(24) = "2013/07/31"; a(25) = amount
    a(29) = "fixture-rules-v1"; a(30) = "rule-1"; a(31) = "D"
    val b = a.clone(); b(4) = "2"; b(13) = "0000"; b(14) = "0000"; b(16) = "0000"; b(25) = (-BigDecimal(amount)).toString; b(31) = "O"
    Seq(a.mkString(","), b.mkString(","))
  }
  private def fixture(root: Path): Map[String, String] = {
    val input = Files.createDirectories(root.resolve("inputs"))
    val references = Files.createDirectories(root.resolve("references"))
    val rows14 = pair("0000000001", "0014/07", "100", "EXP1", "PAYMENT") ++
      pair("0000000001", "0014/07", "-10", "EXP1", "PAYMENT") ++
      pair("0000000001", "2013/07", "120", "COMMIT", "COMMITMENT", "C1") ++
      pair("0000000001", "2013/08", "-20", "COMMIT", "COMMITMENT", "C1") ++
      pair("0000000002", "0014/08", "50", "EXP1", "PAYMENT") ++
      pair("0000000000", "0014/07", "300", "REV1", "REVENUE_RECEIPT")
    val rows15 = pair("0000000001", "0015/07", "80", "EXP1", "PAYMENT") ++
      pair("0000000001", "2014/07", "90", "COMMIT", "COMMITMENT", "C1")
    Seq("14" -> rows14, "15" -> rows15).foreach { case (y, rows) =>
      write(input.resolve(s"SortedJEFY${y}merged.csv"), SortEngine.sortChunk(rows, spec))
      post(input.toString + "/", input.toString + "/", y)
    }
    // Merged-component duplicate must not be read again.
    write(input.resolve("SortedJEFY14q1exp.csv"), SortEngine.sortChunk(rows14, spec))
    write(root.resolve("vendors.csv"), Seq("instID,instHolderName,instEffectDate,instEffectEndDate",
      "0000000001,\"Acme, Old\",2000-01-01,2014-06-30", "0000000001,Acme New,2014-07-01,9999-99-99"))
    write(root.resolve("contracts.csv"), Seq("vendor_id,contract_id,effective_from,effective_to,description",
      "0000000001,C1,2000-01-01,2014-06-30,Original", "0000000001,C1,2014-07-01,9999-12-31,Renewed"))
    write(references.resolve("aRefAgencyCSV.txt"), Seq("AGY_AGENCY_CODE,AGY_AGENCY_KEY,AGY_AGENCY_NAME", "001,A1,Agency One"))
    write(references.resolve("aRefFundCSV.txt"), Seq("KEY,CODE,NAME", "F1,001,General Fund"))
    Map("inPaths" -> input.toString, "vendorMaster" -> root.resolve("vendors.csv").toString,
      "contractDimensions" -> root.resolve("contracts.csv").toString, "refPath" -> references.toString,
      "packetVendors" -> "0000000001", "reportProfile" -> "expanded", "balanceBasis" -> "period_movements")
  }
  private def withFixture(f: (Path, Map[String, String]) => Unit): Unit = {
    val dir = Files.createTempDirectory(Paths.get("../../session-run.tmp"), "reporting-")
    try f(dir, fixture(dir)) finally {
      def remove(file: File): Unit = { if (file.isDirectory) file.listFiles().foreach(remove); Files.delete(file.toPath) }
      remove(dir.toFile)
    }
  }
  private def run(dir: Path, params: Map[String, String], name: String, buffer: Int = 2, fanIn: Int = 2): Path = {
    val out = dir.resolve(name)
    CKBViews(params ++ Map("outPath" -> out.toString, "spillRows" -> buffer.toString,
      "aggregateKeys" -> params.getOrElse("aggregateKeys", buffer.toString), "mergeFanIn" -> fanIn.toString))
    ReportingReduce(Map("outPath" -> out.toString, "mergeFanIn" -> fanIn.toString, "reduceChunkRows" -> buffer.toString))
    out
  }
  test("expanded IL reporting reconciles signed measures and rejects changed ledger bytes") {
    withFixture { (root, params) =>
      val input = Files.createDirectory(root.resolve("expanded-input"))
      val journal = input.resolve("SortedJEFY14merged.csv")
      val base = params + ("ilLayout" -> "expanded")
      val rows = (pair("0000000001", "0014/07", "100", "EXP1", "PAYMENT", "C1") ++
        pair("0000000001", "0014/07", "-30", "EXP1", "PAYMENT", "C1"))
        .map(_.replace("2013/07/31", "2013-07-31"))
      write(journal, SortEngine.sortChunk(rows, ExpandedInstrumentLedger.sortSpec(spec, base)))
      ExpandedInstrumentLedger.postFresh(Seq(journal.toFile), input.toFile, input.toFile, base, None)
      val contracts = root.resolve("ipid-contracts.csv")
      val header = "ipid,contract_id,effective_from,effective_to"
      val contractRows = Seq("0000000001,C1,2013-07-01,2014-06-30", "0000000002,C2,2013-07-01,2014-06-30")
      write(contracts, header +: contractRows)
      val options = base - "vendorMaster" ++ Map("inPaths" -> input.toString, "inputOrder" -> "expanded-il",
        "contractDimensions" -> contracts.toString, "maxIndexedBlocks" -> "1")
      val reported = run(root, options, "expanded-report")
      val standalone = root.resolve("standalone-ledger-controls")
      ExpandedLedgerControlView(Map("inPaths" -> input.toString, "outPath" -> standalone.toString))
      assert(Files.readAllBytes(reported.resolve("ledger_period_controls.csv"))
        .sameElements(Files.readAllBytes(standalone.resolve("ledger_period_controls.csv"))))
      val balance = table(reported.resolve("aim_balances.csv")).head
      assert(balance("feature_version") == "expanded_il_direction_sums_v1")
      assert(BigDecimal(balance("debit_amount")) == 70 && BigDecimal(balance("offset_amount")) == -70)
      assert(balance("ledger_rows") == "2")
      assert(table(reported.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
      assert(table(reported.resolve("extract_metrics.csv")).find(_("metric") == "order_index_blocks").get("value") == "0")
      write(contracts, header +: contractRows.reverse)
      val disorder = intercept[IllegalArgumentException] {
        CKBViews(options + ("outPath" -> root.resolve("unsorted-contracts").toString))
      }
      assert(disorder.getMessage.contains("Unsorted vendor stream"))
      write(contracts, header +: contractRows)
      val ledger = input.resolve("LDGR2014.csv")
      val contents = new String(Files.readAllBytes(ledger), StandardCharsets.UTF_8)
      Files.write(ledger, contents.replace("C1", "C2").getBytes(StandardCharsets.UTF_8))
      val failed = root.resolve("expanded-corrupt")
      val error = intercept[IllegalArgumentException] { CKBViews(options + ("outPath" -> failed.toString)) }
      assert(error.getMessage.contains("Expanded ledger checksum mismatch"))
      assert(!Files.exists(failed.resolve("EXTRACT_COMPLETE")))
    }
  }
  test("IPID extracts reconcile in place and reduce the same cross-partition totals") {
    withFixture { (root, base) =>
      val ids = Vector("v" + "1" + "0" * 35, "v" + "8" + "0" * 35)
      val rows = ids.zipWithIndex.map { case (id, index) =>
        pair(id, "0014/07", (100 + index).toString, "EXP1", "PAYMENT")
          .map(_.replace("2013/07/31", "2013-07-31"))
      }
      def posted(name: String, records: Seq[String], fused: Boolean = false): Map[String, String] = {
        val input = Files.createDirectory(root.resolve(name))
        val journal = input.resolve("SortedJEFY14merged.csv")
        val params = base - "vendorMaster" - "contractDimensions" ++ Map("ilLayout" -> "expanded", "inputOrder" -> "expanded-il",
          "inPaths" -> input.toString)
        write(journal, SortEngine.sortChunk(records, ExpandedInstrumentLedger.sortSpec(spec, params)))
        if (fused) {
          val result = FusedPosting.run(input.toFile, input.toFile, "14", params)
          assert(result.sourceOpens == 1 && result.journalRows == records.size)
          assert(Files.isRegularFile(input.resolve("GL2014.csv")))
          assert(Files.isRegularFile(input.resolve("PERM_TBL2014.csv")))
        } else {
          ExpandedInstrumentLedger.postFresh(Seq(journal.toFile), input.toFile, input.toFile, params, None)
        }
        params
      }
      val baseline = run(root, posted("whole", rows.flatten), "whole-report")
      val extracts = rows.zipWithIndex.map { case (records, index) =>
        val dir = root.resolve(s"partition-$index")
        val options = posted(s"input-$index", records, fused = true) ++ Map("outPath" -> dir.toString,
          "ipidPartition" -> index.toString, "ipidPartitionCount" -> "2")
        CKBViews(options)
        assert(table(dir.resolve("ledger_checksum_controls.csv")).forall(_("status") == "PASS"))
        val error = intercept[IllegalArgumentException] {
          CKBViews(options ++ Map("outPath" -> root.resolve(s"wrong-$index").toString,
            "ipidPartition" -> (1 - index).toString))
        }
        assert(error.getMessage.contains("IPID outside reporting partition"))
        dir
      }
      val reduced = Files.createDirectory(root.resolve("combined"))
      ReportingReduce(Map("outPath" -> reduced.toString, "extractPaths" -> extracts.mkString(","),
        "sortLanes" -> "2"))
      assert(extracts.indices.forall(i => Files.isRegularFile(reduced.resolve(s"sort-$i.started")) &&
        Files.isRegularFile(reduced.resolve(s"sort-$i.complete"))))
      assert(Files.isRegularFile(reduced.resolve("REDUCE_MERGE_STARTED")))
      assert(table(reduced.resolve("cross_vendor_totals.csv")) == table(baseline.resolve("cross_vendor_totals.csv")))
      assert(extracts.flatMap(p => table(p.resolve("aim_balances.csv"))).toSet ==
        table(baseline.resolve("aim_balances.csv")).toSet)
    }
  }
  test("expanded annual posting and reporting use the ordered monthly journal without resorting") {
    withFixture { (root, base) =>
      val input = Files.createDirectory(root.resolve("annual-input"))
      val journal = input.resolve("SortedJEFY31merged.csv")
      val controlInput = Files.createDirectory(root.resolve("annual-control"))
      write(controlInput.resolve("config.csv"), Seq("key,value", "seed,annual-test", "components,2",
        "firstYear,2031", "lastYear,2031", "expenseCents,6250", "receiptCents,1200", "commitmentCents,1200"))
      val id = "v" + "1" * 36
      def family(period: String, amount: String, account: String, event: String, system: String): Seq[String] =
        pair(id, period, amount, account, event).map { value =>
          val fields = value.replace("2013/07/31", "2030-07-31").split(",", -1)
          fields(6) = system
          fields.mkString(",")
        }
      val rows = family("0031/07", "100", "EXP1", "PAYMENT", "Payment Sys") ++
        family("0031/08", "25", "EXP1", "PAYMENT", "Payment Sys") ++
        family("0031/07", "24", "REV1", "REVENUE_RECEIPT", "Revenue Sys") ++
        family("2030/07", "24", "PO1", "COMMITMENT", "PO Sys")
      val params = base - "vendorMaster" - "contractDimensions" ++ Map(
        "inPaths" -> input.toString, "inputOrder" -> "expanded-il",
        "ilLayout" -> "expanded", "periodGranularity" -> "annual",
        "syntheticControlInput" -> controlInput.toString)
      write(journal, SortEngine.sortChunk(rows, ExpandedInstrumentLedger.sortSpec(spec, params)))
      val posted = FusedPosting.run(input.toFile, input.toFile, "31", params)
      assert(posted.sourceOpens == 1 && posted.journalRows == 8 && posted.ledgerRows == 6)
      val ledger = table(input.resolve("LDGR2031.csv"))
      assert(ledger.map(_("ldgrLedgerPeriod")).distinct == Vector("2031"))
      assert(table(input.resolve("generation_balance_controls.csv")).map(_("status")) == Vector.fill(3)("PASS"))
      val reported = run(root, params, "annual-report")
      assert(table(reported.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
      assert(table(reported.resolve("ledger_checksum_controls.csv")).forall(_("status") == "PASS"))
      assert(table(reported.resolve("cross_vendor_totals.csv")).exists(r =>
        r("fiscal_year") == "2031" && r("account") == "EXP1" && BigDecimal(r("amount")) == 125))
      val incorrect = new org.universalledger.foundation.va.corpus.GenerationEnvelopeControl(controlInput.toFile, 2031)
      rows.drop(2).foreach(row => incorrect.accept(row.split(",", -1)))
      val rejected = Files.createDirectory(root.resolve("bad-envelope"))
      intercept[IllegalArgumentException](incorrect.finish(rejected.toFile))
      assert(table(rejected.resolve("generation_balance_controls.csv")).count(_("status") == "FAIL") == 1)
    }
  }
  test("canonical quotes remain literal through actual posting and indexed reporting") {
    val root=Files.createTempDirectory(Paths.get("../../session-run.tmp"),"literal-quotes-")
    val input=Files.createDirectories(root.resolve("input"))
    val quoted="\"VENDOR\" unusual quoted description"
    val commitment="\"PO\"literal"
    val rows=pair("0000000000","0014/07","17.25","EXP1","EXPENSE_PAYMENT").map { line=>
      val r=line.split(",",-1);r(2)=commitment;r(8)=quoted;r.mkString(",")
    }
    write(input.resolve("SortedJEFY14merged.csv"),SortEngine.sortChunk(rows,spec))
    post(input.toString+"/",input.toString+"/","14")
    val out=run(root,Map("inPaths"->input.toString,"reportProfile"->"expanded","packetVendors"->"0000000000"),"report")
    assert(table(out.resolve("reconciliation.csv")).forall(_("status")=="PASS"))
    val packets=table(out.resolve("analysis_packets.csv"))
    def field(r:Map[String,String],index:Int):String={
      val p=CSVParser.parse(r("canonical_record_csv"),CSVFormat.DEFAULT)
      try p.getRecords.get(0).get(index) finally p.close()
    }
    assert(packets.exists(r=>r("kind")=="movement" && field(r,8)==quoted))
    assert(packets.exists(r=>r("kind")=="balance" && field(r,2)==commitment))
    assert(table(out.resolve("input_manifest.csv")).filter(r=>Set("movement","balance")(r("kind"))).map(_("rows").toLong).sum==4)
  }
  test("presorted reporting equals indexed reporting; wrong order is rejected") {
    withFixture { (dir,params) =>
      val source=Files.createDirectories(dir.resolve("quote-prefix-source"))
      val rows=(pair("c1246","0014/07","17.25","EXP1","EXPENSE_PAYMENT") ++
        pair("c12464","0014/08","29.50","EXP1","EXPENSE_PAYMENT") ++
        pair("0000000000","0014/07","100","REV1","REVENUE_RECEIPT")).map { line=>
        val r=line.split(",",-1);r(8)="\"LITERAL\" description";r.mkString(",")
      }
      write(source.resolve("SortedJEFY14merged.csv"),SortEngine.sortChunk(rows,spec))
      post(source.toString+"/",source.toString+"/","14")
      val meta=Files.createDirectories(source.resolve("metrics"))
      write(meta.resolve("run_manifest.csv"),Seq("run_id,experiment_id,status","fixture,actual_post_fixture,complete"))
      val assignments=dir.resolve("assignments.csv")
      write(assignments,Seq("vendor_id,template_instrument_id","c1246,SIM_I000001","c12464,SIM_I000002"))
      val options=Map("reportProfile"->"expanded","inPaths"->source.toString,"refPath"->params("refPath"),
        "syntheticHistories"->new File("../../data/synthetic/reclass_history_v1").getCanonicalPath,
        "syntheticAssignments"->assignments.toString,"syntheticAsOf"->"2012-06-30","syntheticRunDate"->"2016-07-01",
        "packetVendors"->"c1246")
      val indexed=run(dir,options,"indexed")
      val sorted=dir.resolve("sorted")
      org.universalledger.foundation.va.corpus.ReportingSort.prepare(Vector(source.toFile),sorted.toFile,1,2)
      val sequential=run(dir,options ++ Map("inPaths"->sorted.resolve("FY14").toString,"inputOrder"->"presorted"),"sequential")
      val indexedPacket = table(indexed.resolve("analysis_packets.csv"))
      val sortedPacket = table(sequential.resolve("analysis_packets.csv"))
      assert(indexedPacket.nonEmpty && sortedPacket.nonEmpty)
      assert(indexedPacket.map(_("source")).toSet != sortedPacket.map(_("source")).toSet)
      Seq("movement_history.csv","balance_history.csv","reconciliation.csv","relationships.csv","vendor_activity.csv",
        "aim_movements.csv","aim_balances.csv","aim_combined.csv","cross_vendor_totals.csv","vendor_temporal_cuts.csv",
        "vendor_temporal_summary.csv","vendor_attribute_totals.csv","vendor_attribute_summary.csv","synthetic_conservation.csv",
        "synthetic_vendor_coverage.csv","synthetic_validation.csv","aggregate_nodes.csv","aggregate_links.csv").foreach { name=>
          assert(Files.readAllBytes(indexed.resolve(name)).toVector==Files.readAllBytes(sequential.resolve(name)).toVector,name)
        }
      assert(table(sequential.resolve("extract_metrics.csv")).find(_("metric")=="reporting_input_passes").get("value")=="1")
      assert(!sequential.toFile.listFiles().exists(_.getName.startsWith("order_index_")))
      // SortEngine now orders by tuple, the same order as reportingKey, so disorder must be made explicit.
      val wrong=Files.createDirectories(dir.resolve("wrong-order-source"))
      source.toFile.listFiles().filter(_.isFile).foreach(f=>Files.copy(f.toPath,wrong.resolve(f.getName)))
      Files.copy(Files.createDirectories(source.resolve("metrics")).resolve("run_manifest.csv"),
        Files.createDirectories(wrong.resolve("metrics")).resolve("run_manifest.csv"))
      write(wrong.resolve("SortedJEFY14merged.csv"),SortEngine.sortChunk(rows,spec).reverse)
      intercept[IllegalArgumentException](run(dir,options + ("inputOrder"->"presorted") + ("inPaths"->wrong.toString),"wrong-order"))
    }
  }
  test("reporting enforces physical UTF-8 byte bounds") {
    withFixture { (dir,_) =>
      val source=Files.createDirectories(dir.resolve("byte-bound-source"))
      val rows=(pair("v1","0014/07","17.25","EXP1","EXPENSE_PAYMENT") ++
        pair("v1","0014/07","29.50","EXP1","EXPENSE_PAYMENT")).map { line=>
        val fields=line.split(",",-1);fields(8)="é"*600;fields.mkString(",")
      }
      val longest=rows.maxBy(_.getBytes(StandardCharsets.UTF_8).length)
      val exact=longest.getBytes(StandardCharsets.UTF_8).length
      val tighter=longest.length+8
      assert(longest.length<tighter && tighter<exact)
      write(source.resolve("SortedJEFY14merged.csv"),SortEngine.sortChunk(rows,spec))
      post(source.toString+"/",source.toString+"/","14")
      write(Files.createDirectories(source.resolve("metrics")).resolve("run_manifest.csv"),
        Seq("run_id,status","fixture,complete"))
      val options=Map("reportProfile"->"expanded","inPaths"->source.toString)
      intercept[IllegalArgumentException] {
        run(dir,options + ("maxRecordBytes"->tighter.toString),"serial-byte-fail")
      }
      run(dir,options + ("maxRecordBytes"->exact.toString),"serial-byte-exact")
    }
  }
  test("relationships carry commodity_description from a dated NIGP table, taking the run with the latest end year") {
    withFixture { (dir, params) =>
      // Fixture commodity is 060. Two runs for the same code: the open-ended run must win regardless of file order.
      write(Paths.get(params("refPath")).resolve("aRefNigpCSV.txt"), Seq("nigp_code,effective_start_fy,effective_end_fy,description",
        "060,2012,9999,Current label", "060,2003,2011,Older label"))
      val out = run(dir, params, "nigp-labels")
      val rel = table(out.resolve("relationships.csv"))
      assert(rel.nonEmpty && rel.forall(_("commodity_description") == "Current label"))
      val metrics = table(out.resolve("extract_metrics.csv")).map(r => r("metric") -> r("value")).toMap
      assert(metrics("labels_missing") == "0")
      // Both dated runs stay visible to the platform; the join only picks one.
      val refs = table(out.resolve("reference_attributes.csv")).filter(_("table") == "aRefNigpCSV.txt")
      assert(refs.count(r => r("attribute") == "description") == 2)
      assert(refs.exists(r => r("attribute") == "effective_start_fy" && r("value") == "2003"))
    }
  }
  test("relationships.csv has an empty commodity_description and labels_missing=1 when no NIGP table exists, and the run still passes") {
    withFixture { (dir, params) =>
      val out = run(dir, params, "no-nigp-labels")
      val rel = table(out.resolve("relationships.csv"))
      assert(rel.nonEmpty && rel.forall(_("commodity_description").isEmpty))
      assert(table(out.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
      val metrics = table(out.resolve("extract_metrics.csv")).map(r => r("metric") -> r("value")).toMap
      assert(metrics("labels_missing") == "1")
    }
  }
  test("a code missing from the NIGP table leaves commodity_description empty without failing") {
    withFixture { (dir, params) =>
      write(Paths.get(params("refPath")).resolve("aRefNigpCSV.txt"), Seq("nigp_code,effective_start_fy,effective_end_fy,description",
        "999,2003,9999,Some other code"))
      val out = run(dir, params, "nigp-code-missing")
      assert(table(out.resolve("relationships.csv")).forall(_("commodity_description").isEmpty))
      assert(table(out.resolve("extract_metrics.csv")).find(_("metric") == "labels_missing").get("value") == "0")
    }
  }

  test("the reporting pass emits a navigable aggregate-evidence view reconciled to relationships") {
    withFixture { (dir, params) =>
      val out = run(dir, params, "aggregate-dag")
      val rel = table(out.resolve("relationships.csv"))
      val nodes = table(out.resolve("aggregate_nodes.csv"))
      assert(rel.nonEmpty && nodes.nonEmpty)
      def money(s: String) = BigDecimal(s)
      val amounts = nodes.filter(_("measure") == "amount")
      rel.foreach { r =>
        val contract = if (r("contract_id").isEmpty) "0" else r("contract_id")
        val id = Vector("agency" -> r("agency"), "commodity" -> r("commodity"), "contract_id" -> contract,
          "currency" -> r("currency"), "event" -> r("event"), "fiscal_year" -> r("fiscal_year"),
          "fund" -> r("fund"), "vendor" -> r("vendor_id")).map { case (d, v) => s"$d=$v" }.mkString("|")
        val leaf = amounts.filter(n => n("vendor_id") == r("vendor_id") && n("node_id") == id)
        assert(leaf.size == 1 && money(leaf.head("value")) == money(r("amount")), id)
      }
      val roots = amounts.filter(_("node_id").count(_ == '|') == 2)
      assert(roots.nonEmpty)
      roots.foreach { root =>
        val fy = root("period").stripPrefix("FY")
        val cells = rel.filter(r => r("vendor_id") == root("vendor_id") && r("fiscal_year") == fy && r("currency") == root("unit"))
        assert(cells.nonEmpty && money(root("value")) == cells.map(r => money(r("amount"))).sum, root("node_id"))
      }
      val vendor = "0000000001"
      val graph = AggregateEvidenceGraph.loadEngine(out.resolve("aggregate_nodes.csv"), out.resolve("aggregate_links.csv"), vendor)
      val leaves = graph.nodes.filter(_.scope.size == 8)
      assert(leaves.nonEmpty)
      leaves.foreach { leaf =>
        val parents = graph.parents(leaf.id).map(_.scope.map(_._1).toSet)
        assert(parents.exists(_.contains("event")) && parents.exists(_.contains("agency")), leaf.id)
      }
      assert(graph.encodings.size == 3)
      assert(intercept[IllegalArgumentException](AggregateEvidenceGraph.loadEngine(
        out.resolve("aggregate_nodes.csv"), out.resolve("aggregate_links.csv"), "absent-vendor"))
        .getMessage.contains("No evidence for vendor"))
    }
  }
  test("real posting output reconciles; features and effective dimensions remain aligned") {
    withFixture { (dir, params) =>
      val out = run(dir, params, "report")
      assert(table(out.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
      val combined = table(out.resolve("aim_combined.csv"))
      val a = combined.find(r => r("vendor_id") == "0000000001" && r("fiscal_year") == "2014").get
      assert(a("vendor_name") == "Acme, Old")
      assert(a("name_status") == "matched_asof")
      assert(a("currency") == "USD")
      assert(BigDecimal(a("debit_amount")) == 190)
      assert(a("po_count") == "2" && BigDecimal(a("committed_amount")) == 140) // legacy sign selection
      assert(a("signed_direct_po_count") == "2" && BigDecimal(a("signed_direct_po_amount")) == 100)
      assert(a("eligible_matched_vendor") == "true")
      assert(combined.find(r => r("vendor_id") == "0000000001" && r("fiscal_year") == "2015").get("vendor_name") == "Acme New")
      assert(combined.find(_("vendor_id") == "0000000000").get("eligible_matched_vendor") == "false")
      val cuts = table(out.resolve("cross_vendor_totals.csv"))
      val payment = cuts.find(r => r("side") == "movement" && r("account") == "EXP1" && r("fiscal_year") == "2014").get
      assert(BigDecimal(payment("amount")) == 140 && payment("contributors") == "2")
      assert(table(out.resolve("relationships.csv")).exists(_("agency_description") == "Agency One"))
      assert(table(out.resolve("analysis_packets.csv")).forall(_("vendor_id") == "0000000001"))
      val manifest = table(out.resolve("input_manifest.csv"))
      assert(!manifest.exists(_("path").endsWith("q1exp.csv")))
      assert(manifest.filter(_("kind") == "movement").map(_("rows").toInt).sum == 16)
      assert(manifest.forall(_("sha256").length == 64))
      manifest.foreach { r =>
        val bytes = Files.readAllBytes(new File(r("path")).toPath)
        val expected = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).map(b => f"${b & 255}%02x").mkString
        assert(r("sha256") == expected)
      }
      assert(Files.exists(out.resolve("REPORT_COMPLETE")))
    }
  }
  test("tiny spills and direct precision preserve materialized aggregates") {
    withFixture { (dir, params) =>
      val small = run(dir, params, "small", 1, 2)
      val large = run(dir, params, "large", 1000, 16)
      Seq("cross_vendor_totals.csv", "aim_combined.csv", "reconciliation.csv", "relationships.csv").foreach { name =>
        assert(java.util.Arrays.equals(Files.readAllBytes(small.resolve(name)), Files.readAllBytes(large.resolve(name))), name)
      }
      locally {
        val root=Files.createTempDirectory(Paths.get("../../session-run.tmp"),"reporting-precision-")
        val text="12390.129999999999992041921359486877918243"
        val value=new scala.math.BigDecimal(new java.math.BigDecimal(text),java.math.MathContext.DECIMAL128)
        val denominator=BigDecimal("18798.749999999999992041921359486877918243")
        def share(inline:Boolean,capacity:Int,name:String):String={
          val sums=new ReportingSums(root.resolve(name).toFile,capacity,2,inline,33554432)
          sums.add(Vector("a"),value);sums.add(Vector("b"),BigDecimal(1));sums.add(Vector("c"),BigDecimal(2))
          var result=""
          sums.foreach { (k,v)=>if(k==Vector("a"))result=(v.head/denominator).toString }
          sums.close();result
        }
        try {
          val expected=share(false,100,"materialized")
          assert(expected==(BigDecimal(text)/denominator).toString)
          assert(share(true,100,"direct")==expected)
          assert(share(true,1,"spilled-direct")==expected)
        } finally Files.delete(root)
      }
      val metrics = table(small.resolve("reduce_metrics.csv")).map(r => r("metric") -> r("value")).toMap
      assert(metrics("merge_passes").toInt == 1 && metrics("sort_runs").toInt >= 2)
    }
  }
  test("a corrupted actual posted balance blocks publication and downstream reduction") {
    withFixture { (dir, params) =>
      val file = dir.resolve("inputs/LDGR2014.csv")
      val lines = scala.io.Source.fromFile(file.toFile); val raw = try lines.getLines().toVector finally lines.close()
      val cols = raw(1).split(",", -1); cols(19) = (BigDecimal(cols(19)) + 1).toString
      write(file, raw.updated(1, cols.mkString(",")))
      val out = dir.resolve("bad")
      intercept[IllegalArgumentException] { CKBViews(params + ("outPath" -> out.toString)) }
      assert(!Files.exists(out.resolve("EXTRACT_COMPLETE")))
      assert(table(out.resolve("reconciliation.csv")).exists(_("status") == "FAIL"))
      intercept[IllegalArgumentException] { ReportingReduce(Map("outPath" -> out.toString)) }
    }
  }
  test("feature bounds, reference bounds and duplicate inputs fail closed; disorder is indexed") {
    withFixture { (dir, params) =>
      intercept[IllegalArgumentException] { CKBViews(params ++ Map("outPath" -> dir.resolve("cap").toString, "maxFeatureKeys" -> "2")) }
      intercept[IllegalArgumentException] { CKBViews(params ++ Map("outPath" -> dir.resolve("refcap").toString, "maxReferenceBytes" -> "1")) }
      intercept[IllegalArgumentException] { CKBViews(params ++ Map("outPath" -> dir.resolve("indexcap").toString, "maxIndexedBlocks" -> "1")) }
      intercept[IllegalArgumentException] { CKBViews(params ++ Map("outPath" -> dir.resolve("recordcap").toString, "maxRecordBytes" -> "10")) }
      intercept[IllegalArgumentException] { CKBViews(params ++ Map("outPath" -> dir.resolve("dup").toString, "inPaths" -> (params("inPaths") + "," + params("inPaths")))) }
      val f = dir.resolve("inputs/SortedJEFY14merged.csv")
      val src = scala.io.Source.fromFile(f.toFile); val lines = try src.getLines().toVector finally src.close()
      write(f, lines.reverse)
      val reordered = run(dir, params, "disorder")
      assert(table(reordered.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
    }
  }
  test("fiscal-year contract distinguishes payment fiscal labels from calendar PO dates") {
    assert(fiscalYear("0014/07") == 2014)
    assert(fiscalYear("2013/07") == 2014)
    assert(fiscalYear("2014/06") == 2014)
    intercept[IllegalArgumentException] { fiscalYear("0014/13") }
  }
  test("missing balance side, invalid amount and overlapping dimensions remain explicit") {
    withFixture { (dir, params) =>
      val f = dir.resolve("vendors.csv")
      write(f, Seq("instID,instHolderName,instEffectDate,instEffectEndDate", "0000000001,First,2000-01-01,9999-12-31", "0000000001,Second,2000-01-01,9999-12-31"))
      val good = run(dir, params, "ambiguous")
      assert(table(good.resolve("aim_combined.csv")).filter(_("vendor_id") == "0000000001").forall(_("name_status") == "ambiguous"))
      val ledger = dir.resolve("inputs/LDGR2014.csv")
      val src = scala.io.Source.fromFile(ledger.toFile); val lines = try src.getLines().toVector finally src.close()
      write(ledger, lines.take(1) ++ lines.drop(2))
      intercept[IllegalArgumentException] { CKBViews(params + ("outPath" -> dir.resolve("missing-side").toString)) }
      val bad = lines(1).split(",", -1); bad(19) = "not-an-amount"
      write(ledger, lines.updated(1, bad.mkString(",")))
      intercept[NumberFormatException] { CKBViews(params + ("outPath" -> dir.resolve("bad-amount").toString)) }
    }
  }
  test("opening plus movements is a distinct explicit reconciliation basis") {
    withFixture { (dir, params) =>
      val file = dir.resolve("inputs/LDGR2014.csv")
      val src = scala.io.Source.fromFile(file.toFile); val lines = try src.getLines().toVector finally src.close()
      val original = lines(1).split(",", -1)
      val opening = original.clone(); opening(19) = "10"
      val changed = original.clone(); changed(19) = (BigDecimal(changed(19)) + 10).toString
      val openingFile = dir.resolve("opening.csv")
      write(openingFile, Seq(lines.head, opening.mkString(",")))
      write(file, lines.updated(1, changed.mkString(",")))
      val out = run(dir, params ++ Map("openingFiles" -> openingFile.toString, "balanceBasis" -> "opening_plus_movements"), "with-opening")
      assert(table(out.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
    }
  }
  test("literal variable-width IDs retain identity across arbitrary physical order and dimension joins") {
    withFixture { (dir, params) =>
      val input = Files.createDirectory(dir.resolve("literal-input"))
      val rows = pair("c12464", "0014/07", "7", "EXP1", "PAYMENT") ++
        pair("c1246", "0014/07", "11", "EXP1", "PAYMENT") ++
        pair("999999999999", "0014/07", "13", "EXP1", "PAYMENT")
      write(input.resolve("SortedJEFY14merged.csv"), SortEngine.sortChunk(rows, spec))
      post(input.toString + "/", input.toString + "/", "14")
      write(dir.resolve("literal-vendors.csv"), Seq("instID,instHolderName", "c12464,Simulated Four", "c1246,Simulated Six"))
      val out = run(dir, params ++ Map("inPaths" -> input.toString, "vendorMaster" -> dir.resolve("literal-vendors.csv").toString), "literal")
      val combined = table(out.resolve("aim_combined.csv"))
      assert(combined.find(_("vendor_id") == "c1246").get("vendor_name") == "Simulated Six")
      assert(combined.find(_("vendor_id") == "c12464").get("vendor_name") == "Simulated Four")
      assert(combined.find(_("vendor_id") == "999999999999").get("attributed") == "false")
      assert(table(out.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
    }
  }
  test("source currencies cannot mix merely because their currency types match") {
    withFixture { (dir, params) =>
      val input = Files.createDirectory(dir.resolve("currency-input"))
      val usd = pair("0000000001", "0014/07", "10", "EXP1", "PAYMENT")
      val eur = pair("0000000001", "0014/07", "20", "EXP1", "PAYMENT").map { line =>
        val r = line.split(",", -1); r(18) = "EUR"; r(20) = "EUR"; r.mkString(",")
      }
      write(input.resolve("SortedJEFY14merged.csv"), SortEngine.sortChunk(usd ++ eur, spec))
      post(input.toString + "/", input.toString + "/", "14")
      val error = intercept[IllegalArgumentException] {
        CKBViews(params ++ Map("inPaths" -> input.toString, "outPath" -> dir.resolve("mixed-currency").toString))
      }
      assert(error.getMessage.contains("mixes currencies"))
    }
  }
  test("a legitimate and an unattributed group exceed the old row guard with bounded aggregation") {
    withFixture { (dir, params) =>
      val input = Files.createDirectory(dir.resolve("large-input"))
      val p = new java.io.PrintWriter(input.resolve("SortedJEFY14merged.csv").toFile, "UTF-8")
      try Seq("0000000000", "SIM_VENDOR_0001").foreach { id =>
        val sorted = SortEngine.sortChunk(pair(id, "0014/07", "1.25", "EXP1", "PAYMENT"), spec)
        sorted.foreach { row =>
          (1 to 125001).foreach { n =>
            val r = row.split(",", -1); r(3) = s"simulated-$id-$n"; p.println(r.mkString(","))
          }
        }
      } finally p.close()
      post(input.toString + "/", input.toString + "/", "14")
      val out = run(dir, params + ("inPaths" -> input.toString) + ("aggregateKeys" -> "1"), "large-group")
      assert(table(out.resolve("reconciliation.csv")).forall(_("status") == "PASS"))
      val feature = table(out.resolve("aim_combined.csv")).find(_("vendor_id") == "SIM_VENDOR_0001").get
      assert(BigDecimal(feature("debit_amount")) == BigDecimal("156251.25"))
      val metrics = table(out.resolve("extract_metrics.csv")).map(r => r("metric") -> r("value")).toMap
      assert(metrics("peak_vendor_rows").toLong > 250000)
      assert(metrics("aggregate_capacity_keys") == "1")
    }
  }
  test("synthetic date cuts and master dimensions conserve actual posted inputs with bounded spill equivalence") {
    withFixture { (dir, params) =>
      val input = Files.createDirectory(dir.resolve("dated-input"))
      def dated(amount: String, day: String): Seq[String] = pair("0000000001", "2014/06", amount, "EXP1", "PAYMENT").map { line =>
        val r = line.split(",", -1); r(24) = day; r.mkString(",")
      }
      val rows = dated("100", "2014/06/22") ++ dated("25", "06-23-14") ++ dated("-10", "2014-06-24") ++
        pair("0000000002", "2013/07", "40", "EXP1", "PAYMENT") ++ pair("0000000000", "2014/06", "300", "REV1", "REVENUE_RECEIPT")
      write(input.resolve("SortedJEFY14merged.csv"), SortEngine.sortChunk(rows, spec))
      post(input.toString + "/", input.toString + "/", "14")
      write(dir.resolve("assignments.csv"), Seq("vendor_id,template_instrument_id", "0000000001,SIM_I000001", "0000000002,SIM_I000002"))
      write(dir.resolve("enriched.csv"), Seq("instID,instHolderName,instEffectDate,instEffectEndDate,instSizeTier,instCounterpartySector", "0000000001,Simulated Acme,2000-01-01,9999-99-99,LARGE,COMMERCIAL"))
      val p = params ++ Map("inPaths" -> input.toString, "vendorMaster" -> dir.resolve("enriched.csv").toString,
        "syntheticHistories" -> "../../data/synthetic/reclass_history_v1", "syntheticRunDate" -> "2015-07-01", "syntheticAsOf" -> "2014-06-30", "syntheticAssignments" -> dir.resolve("assignments.csv").toString)
      val small = run(dir, p + ("syntheticAggregateKeys" -> "1"), "dated-small", 1, 2)
      val large = run(dir, p + ("syntheticAggregateKeys" -> "1000"), "dated-large", 1000, 16)
      Seq("vendor_temporal_cuts.csv", "vendor_attribute_totals.csv", "synthetic_conservation.csv", "synthetic_vendor_coverage.csv", "vendor_temporal_summary.csv", "vendor_attribute_summary.csv").foreach { name =>
        assert(java.util.Arrays.equals(Files.readAllBytes(small.resolve(name)), Files.readAllBytes(large.resolve(name))), name)
      }
      assert(table(small.resolve("synthetic_validation.csv")).size == 20)
      assert(table(small.resolve("synthetic_validation.csv")).forall(_("status") == "PASS"))
      assert(table(small.resolve("synthetic_conservation.csv")).forall(_("status") == "PASS"))
      val cuts = table(small.resolve("vendor_temporal_cuts.csv")).filter(r => r("vendor_id") == "0000000001" && r("side") == "movement" && r("direction") == "D")
      def sum(rs: Vector[Map[String, String]]) = rs.map(r => BigDecimal(r("amount"))).sum
      val switch = cuts.filter(_("date_mode") == "EVENT_DATE")
      assert(sum(switch.filter(_("synthetic_hierarchy_path").contains("SIM_S01"))) == 100)
      assert(sum(switch.filter(_("synthetic_hierarchy_path").contains("SIM_S02"))) == 15)
      Seq("AS_OF", "RUN_DATE").foreach { mode =>
        val recast = cuts.filter(_("date_mode") == mode)
        assert(sum(recast) == 115 && recast.forall(_("synthetic_hierarchy_path").contains("SIM_S02")))
      }
      val coverage = table(small.resolve("synthetic_vendor_coverage.csv"))
      assert(coverage.find(_("vendor_id") == "0000000000").get("template_instrument_id").isEmpty)
      assert(coverage.forall(_("identity_rekeyed") == "false"))
      val attributes = table(small.resolve("vendor_attribute_totals.csv"))
      assert(attributes.exists(r => r("vendor_id") == "0000000001" && r("attribute") == "instSizeTier" && r("attribute_value") == "LARGE"))
      assert(attributes.exists(r => r("vendor_id") == "0000000002" && r("attribute_status") == "missing_vendor"))
      val m = table(small.resolve("synthetic_metrics.csv")).map(r => r("metric") -> r("value")).toMap
      assert(m("financial_rows").toLong == rows.size + table(input.resolve("LDGR2014.csv")).size)
      assert(m("peak_partial_keys") == "1")
    }
  }
  test("synthetic reporting rejects incorrect history expectations instead of publishing") {
    withFixture { (dir, params) =>
      val pack = Files.createDirectory(dir.resolve("bad-pack"))
      val source = new File("../../data/synthetic/reclass_history_v1")
      source.listFiles().filter(_.isFile).foreach(f => Files.copy(f.toPath, pack.resolve(f.getName)))
      val file = pack.resolve("lookup_cases.csv")
      val text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
      Files.write(file, text.replace("REF-agency-SIM_A405-v2", "WRONG_VERSION").getBytes(StandardCharsets.UTF_8))
      val out = dir.resolve("bad-synthetic")
      intercept[IllegalArgumentException] { CKBViews(params ++ Map("outPath" -> out.toString, "syntheticHistories" -> pack.toString, "syntheticRunDate" -> "2015-07-01")) }
      assert(!Files.exists(out.resolve("EXTRACT_COMPLETE")))
    }
  }
  test("append-only spill: key space far above the buffer reduces to the in-memory sums with one spill file and one merge") {
    val root = Files.createTempDirectory(Paths.get("../../session-run.tmp"), "append-spill-")
    try {
      val rnd = new scala.util.Random(42)
      val keys = (0 until 500).map(i => key(Seq("balance", "2014", f"A$i%03d", "F1", "ACC", "USD")))
      val rows = (0 until 5000).map(_ => (keys(rnd.nextInt(keys.size)), BigDecimal(rnd.nextInt(100000)) / 100, 1L, 1L))
      val expected = rows.groupBy(_._1).map { case (k, v) => k -> (v.map(_._2).sum, v.map(_._3).sum, v.map(_._4).sum) }
      val spills = new Spills(root.toFile, 10)
      rows.foreach { case (k, a, n, c) => spills.add(k, a, n, c) }
      spills.flush()
      assert(spills.peak <= 10 && spills.chunks == 1)
      assert(root.toFile.list().sorted.toSeq == Seq("spill_all.csv"), "extract must leave exactly one spill file")
      assert(scala.io.Source.fromFile(root.resolve("spill_all.csv").toFile, "UTF-8").getLines().size.toLong == spills.partials)
      assert(spills.partials > expected.size, "the buffer was too small to avoid duplicate partial rows")
      Files.write(root.resolve("EXTRACT_COMPLETE"), s"${spills.chunks}\n".getBytes(StandardCharsets.UTF_8))
      ReportingReduce(Map("outPath" -> root.toString, "reduceChunkRows" -> "300"))
      val metrics = table(root.resolve("reduce_metrics.csv")).map(r => r("metric") -> r("value")).toMap
      assert(metrics("merge_passes") == "1" && metrics("sort_runs").toInt > 1 && metrics("output_rows").toInt == expected.size)
      assert(!Files.exists(root.resolve("reduce_work")))
      val got = table(root.resolve("cross_vendor_totals.csv")).map { r =>
        key(Seq(r("side"), r("fiscal_year"), r("agency"), r("fund"), r("account"), r("currency"))) ->
          ((BigDecimal(r("amount")), r("rows").toLong, r("contributors").toLong))
      }
      assert(got.size == expected.size && got.toMap == expected)
      assert(got.map(_._1) == got.map(_._1).sorted, "output must be in key order")
    } finally {
      def remove(file: File): Unit = { if (file.isDirectory) file.listFiles().foreach(remove); Files.delete(file.toPath) }
      remove(root.toFile)
    }
  }

  test("export connected fixture for separate-process orchestration when requested") {
    sys.env.get("CKB_REPORT_FIXTURE_EXPORT").foreach { path =>
      val root = Paths.get(path); require(!Files.exists(root)); Files.createDirectories(root)
      fixture(root)
    }
  }
}
