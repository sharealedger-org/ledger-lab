package org.universalledger.foundation.va.corpus
import java.io.File
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite
import org.universalledger.foundation.va.ledger.ReportingSupport
class PhaseTwoCorpusSpec extends AnyFunSuite {
  test("financial period controls preserve monthly periods and map both source forms to fiscal year") {
    assert(PhaseTwoCheck.expectedPeriod("0031/07","monthly")=="0031/07")
    assert(PhaseTwoCheck.expectedPeriod("0031/07","annual")=="2031")
    assert(PhaseTwoCheck.expectedPeriod("2030/12","annual")=="2031")
    assert(PhaseTwoCheck.expectedPeriod("2031/06","annual")=="2031")
    intercept[IllegalArgumentException](PhaseTwoCheck.expectedPeriod("0031/07","daily"))
  }
  val root=new File("../..").getCanonicalFile
  def temp(f:File=>Unit):Unit={
    val d=Files.createTempDirectory("phase2-test-").toFile
    def remove(x:File):Unit={if(x.isDirectory)x.listFiles().foreach(remove);Files.delete(x.toPath)}
    try f(d) finally remove(d)
  }
  def generate(d:File,chunk:Int):Unit=PhaseTwoCorpus.generate(new File(root,"data/synthetic/phase2_generation_v1/fixture.csv"),new File(root,"data/synthetic/connected_reporting_v1"),new File(root,"data/synthetic/reclass_history_v1"),d,chunk)
  test("deterministic package content across external merge levels and source chunk sizes") {temp { d=>
    val a=new File(d,"a");val b=new File(d,"b");generate(a,2);generate(b,100)
    def files(dir:File):Vector[File]=dir.listFiles().toVector.flatMap(f=>if(f.isDirectory)files(f) else Vector(f))
    files(a).filterNot(f=>f.getPath.replace('\\','/').contains("/generation/")||f.getName=="manifest.csv").foreach { f=>
      val relative=a.toPath.relativize(f.toPath)
      assert(ComponentPilot.sha(f)==ComponentPilot.sha(b.toPath.resolve(relative).toFile),relative.toString)
    }
    var rows=0;var expenses=BigDecimal(0)
    ConnectedViewsCheck.scan(new File(a,"source_lineage.csv")){r=>rows+=1;if(r("family")=="EXP")expenses+=BigDecimal(r("amount"));assert(r("available_date")>=r("effective_date"))}
    assert(rows==224 && expenses==80000)
    val dimensions=scala.collection.mutable.Map.empty[String,Map[String,String]]
    var previousContractKey = ""
    ConnectedViewsCheck.scan(new File(a,"ContractDimension.csv")){r=>
      assert(StablePartyIdentity.hasCommonShape(r("contract_id")))
      val key = CorpusExternalSort.key(r("ipid"), r("contract_id"))
      assert(key > previousContractKey)
      previousContractKey = key
      assert(dimensions.put(r("contract_id"),r).isEmpty)
    }
    val assignments=scala.collection.mutable.Map.empty[String,String]
    ConnectedViewsCheck.scan(new File(a,"contract_assignments.csv")){r=>
      assert(assignments.put(r("source_locator"),r("contract_id")).isEmpty)
      assert(dimensions.contains(r("contract_id")))
    }
    assert(assignments.size==rows)
    assert(assignments.values.toSet==dimensions.keySet.toSet)
    ConnectedViewsCheck.scan(new File(a,"source_lineage.csv")){r=>
      val contract=dimensions(assignments(r("locator")))
      assert(contract("effective_from")<=r("effective_date") && r("effective_date")<=contract("effective_to"))
      if(r("family")=="PO"){
        assert(contract("origin_marker")==r("event_id") && contract("origin_kind")=="purchase_order")
        assert(contract("ipid")==r("entity_id"))
      }
    }
    assert(new File(a,"VARawFiles/FY 2031 Expenditure/Expenditures Jul 2030.csv").isFile)
    assert(new File(a,"VAPOData/VA_opendata_FY2032.txt").isFile)
  }}
  test("generation retains canceled and unobserved outcomes without scoring missing as zero") {temp {d=>
    val out=new File(d,"out");generate(out,16)
    var canceled=0;var unobserved=0;var late=0
    ConnectedViewsCheck.scan(new File(out,"private/outcomes.csv")){r=>
      if(r("observation_status")=="canceled"){canceled+=1;assert(r("value").isEmpty)}
      if(r("observation_status")=="unobserved"){unobserved+=1;assert(r("value").isEmpty && r("available_at").isEmpty)}
    }
    ConnectedViewsCheck.scan(new File(out,"evidence/records.csv")){r=>if(r("kind")=="delivery" && r("available_at").take(10)>r("effective_date"))late+=1;assert(!r.contains("private_context"))}
    assert(canceled==2 && unobserved==2 && late>0)
  }}
  test("invalid generation horizon is rejected before attempt publication") {temp {d=>
    val f=new File(d,"bad.csv")
    Files.write(f.toPath,"key,value\nseed,v1\ncomponents,4\nfirstYear,2030\nlastYear,2031\nexpenseCents,1000000\nreceiptCents,1200000\ncommitmentCents,300000\n".getBytes("UTF-8"))
    intercept[IllegalArgumentException](PhaseTwoCorpus.generate(f,new File(root,"data/synthetic/connected_reporting_v1"),new File(root,"data/synthetic/reclass_history_v1"),new File(d,"out"),16))
    assert(!new File(d,"out/GENERATION_COMPLETE").exists())
  }}
  test("cutoff consumer excludes private answers and late corrections and rejects changed source bytes") {temp {d=>
    val out=new File(d,"input");generate(out,16)
    val early=new File(d,"early");PhaseTwoCheck.sources(out,early,"2030-09-01T23:59:59Z")
    assert(!new File(early,"outcomes.csv").exists() && !new File(early,"modernization.csv").exists())
    ConnectedViewsCheck.scan(new File(early,"records.csv")){r=>assert(r("kind")!="invoice" && r("kind")!="delivery");assert(!r.contains("private_context"))}
    val f=new File(out,"evidence/openings.csv")
    Files.write(f.toPath,new String(Files.readAllBytes(f.toPath),"UTF-8").replace("4000000","4000001").getBytes("UTF-8"))
    val bad=new File(d,"bad")
    intercept[IllegalArgumentException](PhaseTwoCheck.sources(out,bad,"2030-09-01T23:59:59Z"))
    assert(!new File(bad,"SOURCE_INSPECTION_COMPLETE").exists())
  }}
  test("calendar emits a real leap day and the final day of the fiscal year") {
    assert(PhaseTwoCorpus.eventDay(2032,7,29).toString=="2032-02-29")
    assert(PhaseTwoCorpus.eventDay(2031,11,13).toString=="2031-06-30")
  }
  test("prepared remitter roles cover all modeled classes and preserve revenue source identity and totals") {temp {d=>
    val fixture = new File(root, "data/synthetic/phase2_generation_v1/fixture.csv")
    val cfg = new File(d, "remitter-fixture.csv")
    val original = new String(Files.readAllBytes(fixture.toPath), "UTF-8")
    Files.write(cfg.toPath, original.replace("components,4", "components,15").getBytes("UTF-8"))
    val out = new File(d, "prepared")
    PhaseTwoCorpus.generate(cfg,new File(root,"data/synthetic/connected_reporting_v1"),
      new File(root,"data/synthetic/reclass_history_v1"),out,64)
    val vendors = scala.collection.mutable.Set.empty[String]
    ConnectedViewsCheck.scan(new File(out,"VendorMaster.csv"))(r=>vendors+=r("instID"))
    val remitters = scala.collection.mutable.Map.empty[String,Map[String,String]]
    var previousRemitter = ""
    ConnectedViewsCheck.scan(new File(out,"RemitterDimension.csv")) { r=>
      val id = r("remitter_id")
      assert(StablePartyIdentity.hasCommonShape(id))
      assert(previousRemitter < id)
      previousRemitter = id
      assert(remitters.put(id,r).isEmpty)
      assert(SyntheticRevenuePrep.remitterClass(r("reference_source_label")).contains(r("remitter_class")))
      assert(vendors(id) == (r("identity_origin")=="shared_fictional_supplier"))
      if(vendors(id)) assert(r("remitter_class")=="corporate_income")
    }
    assert(remitters.size==15 && remitters.values.map(_("remitter_class")).toSet.size==7)
    assert(remitters.keySet.count(vendors)==2)
    val assignments = scala.collection.mutable.Map.empty[String,Map[String,String]]
    ConnectedViewsCheck.scan(new File(out,"remitter_assignments.csv"))(r=>
      assert(assignments.put(r("source_locator"),r).isEmpty))
    val totals = scala.collection.mutable.Map.empty[Int,BigDecimal].withDefaultValue(BigDecimal(0))
    val used = scala.collection.mutable.Set.empty[String]
    val deliveries = scala.collection.mutable.Map.empty[String,java.util.List[String]]
    val contractOwners = scala.collection.mutable.Map.empty[String,String]
    ConnectedViewsCheck.scan(new File(out,"ContractDimension.csv"))(r=>contractOwners(r("contract_id"))=r("ipid"))
    val sourceContracts = scala.collection.mutable.Map.empty[String,String]
    ConnectedViewsCheck.scan(new File(out,"contract_assignments.csv"))(r=>sourceContracts(r("source_locator"))=r("contract_id"))
    ConnectedViewsCheck.scan(new File(out,"source_lineage.csv")) { r=>
      if(r("family")=="REV") {
        val assignment = assignments.remove(r("locator")).get
        assert(assignment("source_file")==r("source_file") && assignment("source_row")==r("source_row"))
        val id = assignment("remitter_id")
        assert(contractOwners(sourceContracts(r("locator")))==id)
        val source = r("source_file")
        val ordered = deliveries.getOrElseUpdate(source,
          Files.readAllLines(new File(out,"remitter_inputs/"+source+".ids").toPath))
        assert(ordered.get(r("source_row").toInt-1)==id)
        used+=id
        val day = java.time.LocalDate.parse(r("effective_date"))
        val remit = remitters(id)
        assert(remit("effective_from")<=day.toString && day.toString<=remit("effective_to"))
        val fy = day.getYear + (if(day.getMonthValue>=7) 1 else 0)
        totals(fy)+=BigDecimal(r("amount"))*100
      } else assert(!assignments.contains(r("locator")))
    }
    assert(assignments.isEmpty && used==remitters.keySet)
    val budgets = new PhaseTwoCalibration.Budgets(PhaseTwoCorpus.config(cfg),None)
    (2031 to 2032).foreach(y=>assert(totals(y)==budgets.total(y,"REV")))
    assert(deliveries.values.map(_.size()).sum==360)
    val manifest = scala.collection.mutable.Set.empty[String]
    ConnectedViewsCheck.scan(new File(out,"manifest.csv"))(r=>manifest+=r("path"))
    assert(manifest("RemitterDimension.csv") && manifest("remitter_assignments.csv"))
    assert(manifest(SyntheticRemitterAssignments.Ready))
  }}
  test("frozen report envelopes allocate exact annual cents and preserve all private context references") {temp {d=>
    val cfg=new File(root,"data/synthetic/phase2_generation_v1/fixture.csv")
    val cal=new File(root,"data/synthetic/phase2_generation_v1/reported_annual_calibration.csv")
    val c=PhaseTwoCorpus.config(cfg);val budgets=new PhaseTwoCalibration.Budgets(c,Some(cal))
    val out=new File(d,"calibrated")
    PhaseTwoCorpus.generate(cfg,new File(root,"data/synthetic/connected_reporting_v1"),new File(root,"data/synthetic/reclass_history_v1"),out,16,Some(cal))
    val sums=scala.collection.mutable.Map[(Int,String),BigDecimal]().withDefaultValue(BigDecimal(0))
    ConnectedViewsCheck.scan(new File(out,"source_lineage.csv")){r=>
      val day=java.time.LocalDate.parse(r("effective_date"));val fy=day.getYear+(if(day.getMonthValue>=7)1 else 0)
      sums((fy,r("family")))+=BigDecimal(r("amount"))*100
    }
    (2031 to 2032).foreach(y=>Vector("EXP","REV","PO").foreach(f=>assert(sums((y,f))==budgets.total(y,f))))
    val contexts=scala.collection.mutable.Set[String]()
    ConnectedViewsCheck.scan(new File(out,"private/contexts.csv"))(r=>assert(contexts.add(r("context_id"))))
    assert(contexts.size==16)
    ConnectedViewsCheck.scan(new File(out,"private/event_truth.csv"))(r=>assert(contexts(r("private_context"))))
    ConnectedViewsCheck.scan(new File(out,"private/memberships.csv"))(r=>assert(contexts(r("context_id"))))
    PhaseTwoCheck.sources(out,new File(d,"cutoff"),"2030-09-01T23:59:59Z")
    assert(!new File(d,"cutoff/party_crosswalk.csv").exists())
  }}
  test("external sort fails byte conservation for an unterminated internal partition") {temp {d=>
    val in=new File(d,"input.csv");Files.write(in.toPath,"ab,payload".getBytes("UTF-8"))
    val m=ReportingSupport.writer(d,"metrics.csv",CorpusExternalSort.header)
    try intercept[IllegalArgumentException](CorpusExternalSort(in,new File(d,"sorted.csv"),2,m))finally IdentityAudit.close(m)
  }}
  test("streamed final merges match materialized rows through multiple levels without final files") {temp {d=>
    val in=new File(d,"input.csv")
    val records=(0 until 128).reverse.map(i=>ReportingSupport.csv(Vector(f"$i%04d","quoted, value",s"unicode-\u03b1-$i")))
    Files.write(in.toPath,(records.mkString("\n")+"\n").getBytes("UTF-8"))
    val m=ReportingSupport.writer(d,"metrics.csv",CorpusExternalSort.header)
    val file=new File(d,"file.csv");val label=new File(d,"stream.csv")
    val stream=CorpusExternalSort.openStream(in,label,1,m)
    try {
      CorpusExternalSort(in,file,1,m)
      val expected=Vector.newBuilder[Vector[String]]
      PhaseTwoCheck.raw(file)(expected+=_)
      assert(stream.toVector==expected.result())
      stream.finish()
      assert(!label.exists() && !new File(label.getPath+".sort").exists())
    }finally {stream.close();IdentityAudit.close(m)}
    val receipts=Vector.newBuilder[Map[String,String]]
    ConnectedViewsCheck.scan(new File(d,"metrics.csv"))(receipts+=_)
    val rows=receipts.result()
    val streamed=rows.find(_("delivery_mode")=="stream").get
    val materialized=rows.find(_("delivery_mode")=="file").get
    assert(streamed("stream_rows")=="128" && streamed("stream_bytes").toLong==in.length())
    assert(streamed("final_materialized_bytes")=="0")
    assert(streamed("max_open_runs").toInt<=16 && streamed("merge_levels").toInt>=2)
    assert(streamed("cumulative_sort_bytes").toLong<materialized("cumulative_sort_bytes").toLong)
  }}
  test("incomplete or byte-corrupt final streams fail and retain diagnostic sort runs") {temp {d=>
    Vector("00,payload\n01,payload\n","00,payload").zipWithIndex.foreach {case(text,i)=>
      val in=new File(d,s"input-$i.csv");Files.write(in.toPath,text.getBytes("UTF-8"))
      val label=new File(d,s"stream-$i.csv")
      val m=ReportingSupport.writer(d,s"metrics-$i.csv",CorpusExternalSort.header)
      val stream=CorpusExternalSort.openStream(in,label,1,m)
      try {
        stream.next()
        intercept[IllegalArgumentException](stream.finish())
        assert(!label.exists())
      }finally {stream.close();IdentityAudit.close(m)}
      assert(new File(label.getPath+".sort").isDirectory)
      ConnectedViewsCheck.scan(new File(d,s"metrics-$i.csv"))(r=>assert(r("delivery_mode")=="stream_incomplete"))
    }
  }}
  test("financial pair consumer preserves provenance, duplicate and missing-extra detection") {
    def encoded(prefix:String,value:String):String=prefix+java.util.Base64.getUrlEncoder.withoutPadding()
      .encodeToString(value.getBytes("UTF-8"))
    val expected=Vector("00","source-1","event-1","EXP","vendor-1","2030-07-01","-1.25","0031/07")
    def leg(side:String):Vector[String]=Vector("00","source-1","vendor-1","07-01-30",
      if(side=="D")"-1.25" else "1.25",side,encoded("DOC1:","event-1"),
      "VA_PUBLIC_EXPENSE","VA_EXPENSE_OBJECT",encoded("RULE1:","1"),"0031/07")
    val actual=Vector(leg("D"),leg("O"))
    assert(PhaseTwoCheck.verifyPairs(Iterator(expected),actual.iterator,"monthly")==1)
    assert(PhaseTwoCheck.verifyPairs(Iterator(expected),actual.map(_.updated(10,"2031")).iterator,"annual")==1)
    Vector(
      actual.take(1),
      actual :+ leg("D"),
      Vector(leg("D"),leg("D")),
      actual.updated(1,leg("O").updated(1,"different-source")),
      actual.updated(1,leg("O").updated(7,"wrong-rule")),
      actual.updated(1,leg("O").updated(6,encoded("DOC1:","wrong-event"))),
      actual.updated(1,leg("O").updated(3,"07-02-30")),
      actual.updated(1,leg("O").updated(10,"0031/08"))
    ).foreach(bad=>intercept[IllegalArgumentException](PhaseTwoCheck.verifyPairs(Iterator(expected),bad.iterator,"monthly")))
    intercept[IllegalArgumentException](PhaseTwoCheck.verifyPairs(Vector(expected,expected).iterator,(actual++actual).iterator,"monthly"))
  }
}
