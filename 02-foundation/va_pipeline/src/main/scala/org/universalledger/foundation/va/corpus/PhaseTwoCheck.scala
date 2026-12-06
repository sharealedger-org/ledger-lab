package org.universalledger.foundation.va.corpus
import java.io.{File,PrintWriter}
import java.nio.file.Files
import java.time.{Instant,LocalDate}
import java.time.format.DateTimeFormatter
import org.universalledger.foundation.va.ledger.{LedgerApp,ReportingSupport}
/** Bounded source inspection and exact post-engine provenance verification. No accounting production. */
object PhaseTwoCheck {
  import ReportingSupport._
  import PhaseTwoCorpus.close
  private val poDate = DateTimeFormatter.ofPattern("MM/dd/yyyy")
  private val apaDate = DateTimeFormatter.ofPattern("MM-dd-yy")
  private val sourceRules = Map("EXP" -> ("VA_PUBLIC_EXPENSE", "VA_EXPENSE_OBJECT"),
    "REV" -> ("VA_PUBLIC_REVENUE", "VA_REVENUE_SOURCE"), "PO" -> ("VA_PO_BUILTIN", "PO_QUANTITY_PRICE"))
  def cardinality(input:File,name:String):Long={var result:Option[Long]=None;ConnectedViewsCheck.scan(new File(input,"cardinality_manifest.csv")){r=>if(r("metric")==name){require(result.isEmpty);result=Some(r("value").toLong)}};result.getOrElse(throw new IllegalArgumentException("Missing cardinality "+name))}
  def raw(file:File)(f:Vector[String]=>Unit):Long={
    val s=scala.io.Source.fromFile(file,"UTF-8");var n=0L
    try s.getLines().foreach{l=>require(l.length<=16384);f(IdentityAudit.strict(l).getOrElse(throw new IllegalArgumentException("Bad CSV")));n+=1}finally s.close();n
  }
  def sources(input:File,out:File,cutoff:String):Unit={
    val c=PhaseTwoCorpus.config(new File(input,"config.csv"));require(!out.exists() && out.mkdirs())
    val t=Instant.parse(cutoff);val checks=writer(out,"source_checks.csv",Seq("check","rows","status"))
    val sm=writer(out,"sort_metrics.csv",CorpusExternalSort.header)
    try {
      var financial=0L
      val totals=scala.collection.mutable.Map[(Int,String),BigDecimal]().withDefaultValue(BigDecimal(0))
      val calibration=new File(input,"annual_calibration.csv")
      val budgets=new PhaseTwoCalibration.Budgets(c,if(calibration.isFile)Some(calibration)else None)
      ConnectedViewsCheck.scan(new File(input,"source_lineage.csv")){r=>
        val d=LocalDate.parse(r("effective_date"));require(r("available_date")>=r("effective_date"));val money=BigDecimal(r("amount"));financial+=1
        val y=d.getYear+(if(d.getMonthValue>=7)1 else 0);require(y>=c.first && y<=c.last)
        totals((y,r("family")))+=money*100
      }
      require(financial==cardinality(input,"financial_sources"));row(checks,"source_lineage_expected_count",financial,"PASS")
      (c.first to c.last).foreach(y=>Vector("EXP","REV","PO").foreach { f=>require(totals((y,f))==BigDecimal(budgets.total(y,f)),s"Annual envelope mismatch $y/$f");row(checks,s"annual_envelope_${y}_$f",1,"PASS") })
      // Explicit allowlist. No traversal of private or generation directories.
      val families=Vector("financial_events.csv"->"available_date","responsibility.csv"->"available_date","parties.csv"->"available_at","proposals.csv"->"available_at","records.csv"->"available_at","references.csv"->"available_at","scenarios.csv"->"issued_at","openings.csv"->"available_at","drivers.csv"->"available_at","dependencies.csv"->"available_at","cash_plans.csv"->"available_at","funding_instruments.csv"->"available_at","funding_schedules.csv"->"available_at")
      families.foreach {case(name,availability)=>
        val in=new Input(new File(input,"evidence/"+name),"evidence",true)
        require(in.header==PhaseTwoSchemas.headers(name),s"Unsupported evidence schema $name")
        require(in.header.contains(availability) && !in.header.exists(x=>Set("private_context","mechanism","truth")(x)))
        val p=writer(out,name,in.header);var emitted=0L
        val keys=new File(out,name+".keys");val kp=new PrintWriter(keys,"UTF-8")
        try {var n=in.next();while(n.nonEmpty){
          val r=n.get;require(r.size==in.header.size);val at=r(in.header.indexOf(availability))
          kp.println(PhaseTwoSchemas.identity(name,r)+",identity")
          val instant=if(at.length==10)SyntheticCalendar.parseDate(at).atStartOfDay(java.time.ZoneOffset.UTC).toInstant else SyntheticCalendar.parseInstant(at)
          if(!instant.isAfter(t)){p.println(csv(r));emitted+=1};n=in.next()
        }}finally {in.close();close(p);close(kp)}
        val sorted=new File(out,name+".sorted_keys");CorpusExternalSort(keys,sorted,100000,sm)
        var previous="";val unique=raw(sorted){r=>require(r(0)!=previous,s"Duplicate evidence identity $name");previous=r(0)}
        if(name=="responsibility.csv")require(unique==cardinality(input,"responsibility_sources"),"Missing responsibility output")
        require(keys.delete() && sorted.delete());row(checks,"unique_identity_"+name,unique,"PASS")
        row(checks,"cutoff_export_"+name,emitted,"PASS")
      }
      var missing=0L;var canceled=0L
      ConnectedViewsCheck.scan(new File(input,"private/outcomes.csv")){r=>
        if(Set("canceled","unobserved")(r("observation_status")))require(r("value").isEmpty,"Missing/canceled outcome incorrectly numeric")
        if(r("observation_status")=="unobserved"){require(r("available_at").isEmpty);missing+=1}
        if(r("observation_status")=="canceled")canceled+=1
      }
      require(missing>0 && canceled>0);row(checks,"explicit_censoring_and_cancellation",missing+canceled,"PASS")
      var hashCount=0L
      ConnectedViewsCheck.scan(new File(input,"manifest.csv")){r=>
        val f=new File(input,r("path"));require(f.isFile && f.length()==r("bytes").toLong && ComponentPilot.sha(f)==r("sha256"),s"Manifest mismatch: $f");hashCount+=1
      }
      row(checks,"immutable_package_hashes",hashCount,"PASS")
    }finally {close(checks);close(sm)}
    Files.write(new File(out,"SOURCE_INSPECTION_COMPLETE").toPath,(cutoff+"\n").getBytes("UTF-8"))
  }
  def expectedPeriod(sourcePeriod:String,granularity:String):String=granularity match {
    case "monthly" => sourcePeriod
    case "annual" => fiscalYear(sourcePeriod).toString
    case _ => throw new IllegalArgumentException(s"Unsupported period granularity: $granularity")
  }
  def verifyPairs(expected:Iterator[Vector[String]],actual:Iterator[Vector[String]],granularity:String):Long =
    verifyPairs(expected,actual,granularity,false)

  /** The adapter already has the independent source sidecar and both legs before sorting. */
  private[va] def verifyPreparedPair(contractAndSource: Vector[String], legs: Seq[String], granularity: String): Unit = {
    require(Set(8, 9)(contractAndSource.size) && legs.size == 2, "Invalid prepared source or SJE pair width")
    val source = contractAndSource.slice(1, 8)
    val expected = Vector("") ++ source ++ Vector(contractAndSource.head) ++ contractAndSource.drop(8)
    val output = legs.iterator.map { line =>
      val row = line.split(",", -1)
      require(row.length == 39, "Prepared control requires a canonical SJE")
      Vector("", row(35), row(0), row(24), row(25), row(31), row(7), row(29), row(30),
        row(34), row(22), row(12), row(1))
    }
    verifyPairs(Iterator.single(expected), output, granularity, agencyUnattributed = true)
  }

  private def verifyPairs(expected:Iterator[Vector[String]],actual:Iterator[Vector[String]],
                          granularity:String,agencyUnattributed:Boolean):Long={
    var pairs=0L;var previous=""
    def decode(s:String,prefix:String):String={require(s.startsWith(prefix));new String(java.util.Base64.getUrlDecoder.decode(s.substring(prefix.length)),"UTF-8")}
    while(expected.hasNext){
      val r=expected.next();require(r.size==8 || (agencyUnattributed && Set(9, 10)(r.size)),"Expected control record width")
      require(r(1)!=previous,"Duplicate expected locator");previous=r(1)
      var amount=BigDecimal(0);var sides=Set.empty[String]
      var pairIdentity: Option[String] = None
      (0 until 2).foreach{_=>
        require(actual.hasNext,"Missing SJE leg")
        val v=actual.next();require(v.size==(if(agencyUnattributed)12 else 11)+(if(r.size>8)1 else 0),"Actual control record width")
        val expectedId=if(agencyUnattributed && StablePartyIdentity.unresolved(r(4)))
          StablePartyIdentity.opaque(StablePartyIdentity.AgencyUnattributedNamespace,v(11)) else r(4)
        require(v(1)==r(1) && v(2)==expectedId && pairIdentity.forall(_==v(2)),"SJE source/identity mismatch")
        if(r.size>8)require(v(12)==r(8),"SJE contract assignment mismatch")
        pairIdentity=Some(v(2))
        val side=v(5);require(Set("D","O")(side) && !sides(side),"Expected canonical debit/offset sides");sides+=side
        val money=BigDecimal(v(4));require(money==(if(side=="D")BigDecimal(r(6)) else -BigDecimal(r(6))));amount+=money
        val formatter=if(r(3)=="PO")poDate else apaDate
        require(LocalDate.parse(v(3),formatter).toString==r(5),"SJE date mismatch")
        require(v(10)==expectedPeriod(r(7),granularity),"SJE posting period mismatch")
        val rule = r.lift(9).map { tag =>
          val kind = PilotFinancialDomains.byTag(tag)
          require(kind.family == r(3), "Pilot source event does not match its declared adapter")
          kind.ruleSet -> kind.ruleId
        }.getOrElse(sourceRules(r(3)))
        require(v(7)==rule._1 && v(8)==rule._2 && decode(v(9),"RULE1:")=="1","Rule/version mismatch")
        if(r(3)!="REV")require(decode(v(6),"DOC1:")==r(2),"Source document mismatch")
      }
      require(amount==0 && sides==Set("D","O"));pairs+=1
    }
    require(!actual.hasNext,"Unexpected SJE output")
    pairs
  }
  def financial(input:File,output:File,out:File,chunk:Int,granularity:String="monthly",sortDelivery:String="file"):Unit=
    financial(input,output,out,chunk,granularity,sortDelivery,false)

  private def financial(input:File,output:File,out:File,chunk:Int,granularity:String,
                        sortDelivery:String,agencyUnattributed:Boolean):Unit={
    require(Set("monthly","annual")(granularity),s"Unsupported period granularity: $granularity")
    require(Set("file","stream")(sortDelivery),s"Unsupported financial sort delivery: $sortDelivery")
    val c=PhaseTwoCorpus.config(new File(input,"config.csv"));require(!out.exists() && out.mkdirs())
    val calibration=new File(input,"annual_calibration.csv")
    val budgets=new PhaseTwoCalibration.Budgets(c,Option(calibration).filter(_.isFile))
    val sourceFamilies=Map("Payment Sys"->"EXP","Revenue Sys"->"REV","PO Sys"->"PO")
    val nominal=scala.collection.mutable.Map.empty[(Int,String),(Long,BigDecimal)]
    val metrics=writer(out,"sort_metrics.csv",CorpusExternalSort.header)
    try {
    val expectedRaw=new File(out,"expected.csv");val ep=new PrintWriter(expectedRaw,"UTF-8")
    var expected=0L
    val contractFile=new File(input,"contract_assignments.csv")
    val assignments=if(agencyUnattributed && contractFile.isFile)Some(new Input(contractFile,"contract_assignment",true))else None
    val remitters=if(agencyUnattributed)SyntheticRemitterAssignments.open(input)else None
    try {
      assignments.foreach(in=>require(in.header==Vector("source_locator","contract_id")))
      ConnectedViewsCheck.scan(new File(input,"source_lineage.csv")){r=>
        val entity=if(r("family")=="REV")remitters.map(_.next(r)).getOrElse(r("entity_id"))else r("entity_id")
        val fields=Vector(CorpusExternalSort.key(r("locator")),r("locator"),r("event_id"),r("family"),
          entity,r("effective_date"),r("amount"),r("posting_period"))
        val contract=assignments.map { in =>
          val assignment=in.next().getOrElse(throw new IllegalArgumentException("Missing contract assignment"))
          require(assignment.size==2 && assignment.head==r("locator") && StablePartyIdentity.hasCommonShape(assignment(1)),
            "Contract assignment out of source-lineage order")
          assignment(1)
        }
        val domain = PilotFinancialDomains.byTag.get(r("generation_class")).map(_.tag)
        require(domain.isEmpty || contract.nonEmpty, "Pilot source rules require prepared contracts")
        row(ep,(fields++contract.toVector++domain.toVector):_*);expected+=1
      }
      assignments.foreach(in=>require(in.next().isEmpty,"Unexpected additional contract assignments"))
      remitters.foreach(_.requireComplete())
    }finally {
      remitters.foreach(_.close())
      assignments.foreach(_.close())
      close(ep)
    }
    val actualRaw=new File(out,"actual.csv");val ap=new PrintWriter(actualRaw,"UTF-8");var actual=0L
    val unattributed=scala.collection.mutable.Map.empty[(Int,String,String,String,String),(Long,BigDecimal)]
    val agencyIds=scala.collection.mutable.Map.empty[String,String]
    try { (c.first to c.last).foreach { fy=>
      val yy=(fy%100).formatted("%02d");val dir=new File(output,"FY"+yy)
      var complete=0;ConnectedViewsCheck.scan(new File(dir,"metrics/run_manifest.csv")){r=>require(r("status")=="complete");complete+=1};require(complete>0)
      val in=new Input(new File(dir,s"SortedJEFY${yy}merged.csv"),"movement",false)
      try {var n=in.next();while(n.nonEmpty){val r=n.get;require(r.size==39)
        val family=sourceFamilies.getOrElse(r(6),throw new IllegalArgumentException(s"Unknown synthetic source system: ${r(6)}"))
        require(r(18)=="USD",s"Unsupported currency for synthetic annual envelope: ${r(18)}")
        if(r(31)=="D"){
          val key=(fy,family)
          val (rows,amount)=nominal.getOrElse(key,(0L,BigDecimal(0)))
          nominal(key)=(rows+1,amount+BigDecimal(r(25)))
        }
        val fields=Vector(CorpusExternalSort.key(r(35)),r(35),r(0),r(24),r(25),r(31),r(7),r(29),r(30),r(34),r(22))
        if(agencyUnattributed && r(0)==agencyIds.getOrElseUpdate(r(12),
          StablePartyIdentity.opaque(StablePartyIdentity.AgencyUnattributedNamespace,r(12)))) {
          val key=(fy,r(12),r(6),r(18),r(31))
          val (rows,amount)=unattributed.getOrElse(key,(0L,BigDecimal(0)))
          unattributed(key)=(rows+1,amount+BigDecimal(r(25)))
        }
        val controls=if(agencyUnattributed)fields :+ r(12) else fields
        row(ap,(if(assignments.nonEmpty)controls :+ r(1) else controls):_*);actual+=1;n=in.next()
      }}finally in.close()
    } }finally close(ap)
    val envelopeView=writer(out,"generation_balance_controls.csv",Seq("relationship_id","fiscal_year","family",
      "currency","basis","expected_source","nominal_rows","expected_amount","actual_amount","delta","status"))
    var envelopeFailures=0
    try {
      (c.first to c.last).foreach { year =>
        Seq("EXP","REV","PO").foreach { family =>
          val expected=BigDecimal(budgets.total(year,family))/100
          val (rows,actual)=nominal.getOrElse((year,family),(0L,BigDecimal(0)))
          val delta=actual-expected
          if(delta!=0)envelopeFailures+=1
          val expectedSource=if(budgets.calibrated && family!="PO")"annual_calibration.csv"else"config.csv"
          row(envelopeView,"phase2_annual_nominal_envelope_v1",year,family,"USD","signed_nominal_sje",
            expectedSource,rows,expected,actual,delta,if(delta==0)"PASS"else"FAIL")
        }
      }
    } finally close(envelopeView)
    require(envelopeFailures==0,s"$envelopeFailures synthetic annual envelopes failed; see generation_balance_controls.csv")
    val es=new File(out,"expected_sorted.csv");val as=new File(out,"actual_sorted.csv")
    val pairs=if(sortDelivery=="stream"){
      val e=CorpusExternalSort.openStream(expectedRaw,es,chunk,metrics)
      try {
        val a=CorpusExternalSort.openStream(actualRaw,as,chunk,metrics)
        try {
          val checked=verifyPairs(e,a,granularity,agencyUnattributed)
          e.finish();a.finish();checked
        }finally a.close()
      }finally e.close()
    }else{
      CorpusExternalSort(expectedRaw,es,chunk,metrics);CorpusExternalSort(actualRaw,as,chunk,metrics)
      val e=new Input(es,"expected",false);val a=new Input(as,"actual",false)
      def rows(in:Input):Iterator[Vector[String]]=Iterator.continually(in.next()).takeWhile(_.nonEmpty).map(_.get)
      try verifyPairs(rows(e),rows(a),granularity,agencyUnattributed)finally {e.close();a.close()}
    }
    require(pairs==expected && actual==2*expected && expected==cardinality(input,"financial_sources"))
    val p=writer(out,"financial_checks.csv",Seq("check","expected","actual","status"))
    try {row(p,"source_pairs_balanced_lineage_date_rule",expected,pairs,"PASS");row(p,"sje_rows",expected*2,actual,"PASS")}finally close(p)
    if(agencyUnattributed) {
      val totals=writer(out,"unattributed_control_totals.csv",
        Seq("fiscal_year","agency","source_system","currency","direction","rows","amount"))
      try unattributed.toVector.sortBy(_._1).foreach { case ((year,agency,system,currency,direction),(rows,amount)) =>
        row(totals,year,agency,system,currency,direction,rows,amount)
      } finally close(totals)
    }
    Files.write(new File(out,"FINANCIAL_CHECK_COMPLETE").toPath,"PASS\n".getBytes("UTF-8"))
    }finally close(metrics)
  }
  def main(args:Array[String]):Unit={
    val p=LedgerApp.parseArgs(args)
    val input=new File(p("input"))
    p.getOrElse("mode","sources") match {
      case "financial" => financial(input,new File(p("output")),new File(p("out")),p.getOrElse("chunk","100000").toInt,
        p.getOrElse("periodGranularity","monthly"),p.getOrElse("sortDelivery","file"),p.get("agencyUnattributed").contains("true"))
      case "inline-financial" => SourcePairReceipts.finishCorpus(input,new File(p("output")),new File(p("out")))
      case "verify-inputs" =>
        p.get("years").foreach { selected =>
          val c=PhaseTwoCorpus.config(new File(input,"config.csv"))
          val generated=(c.first to c.last).map(year=>f"${year%100}%02d").mkString(",")
          require(selected==generated,s"Corpus years must match generated years: $generated")
        }
        verifyFinancialInputs(input)
      case "sources" => sources(input,new File(p("out")),p("cutoff"))
      case mode => throw new IllegalArgumentException(s"Unsupported PhaseTwoCheck mode: $mode")
    }
  }
  def verifyFinancialInputs(input: File): Unit = {
    require(new File(input, "GENERATION_COMPLETE").isFile, "Synthetic generation is incomplete")
    val withContracts = new File(input, "contract_inputs").isDirectory
    val configFile = new File(input, "config.csv")
    val pilotDomains = configFile.isFile && PhaseTwoCorpus.config(configFile).pilotFinancialDomains
    val remitterReady = SyntheticRemitterAssignments.Ready
    val withRemitters = new File(input, remitterReady).isFile
    val required = Set("VendorMaster.csv", "VAAccountingRules.csv", "aRefAgencyCSV.txt", "aRefFundCSV.txt",
      "aRefObjectCSV.txt", "aRefProgramCSV.txt", "aRefSourceCSV.txt", "synthetic_assignments.csv", "source_lineage.csv") ++
      (if (withContracts) Set("contract_assignments.csv", "ContractDimension.csv") else Set.empty[String]) ++
      (if (withRemitters) Set(remitterReady, "RemitterDimension.csv", "remitter_assignments.csv") else Set.empty[String]) ++
      (if (pilotDomains) Set("EmployeePaymentParty.csv", "range_references.tsv") else Set.empty[String]) ++
      (if (new File(input, SourcePairReceipts.Ready).isFile) Set(SourcePairReceipts.Ready) else Set.empty[String])
    require(!withRemitters || withContracts, "Remitter posting requires prepared contracts")
    val rawDirectories = Vector("VARawFiles", "VAPOData") ++
      (if (withContracts) Vector("contract_inputs") else Vector.empty[String]) ++
      (if (withRemitters) Vector("remitter_inputs") else Vector.empty[String]) ++
      (if (pilotDomains) Vector("range_references") else Vector.empty[String])
    val raw = rawDirectories.flatMap { name =>
      val root = new File(input, name).toPath
      val walk = java.nio.file.Files.walk(root)
      try {
        import scala.collection.JavaConverters._
        walk.iterator().asScala.filter(p => java.nio.file.Files.isRegularFile(p))
          .map(p => input.toPath.relativize(p).toString.replace(File.separatorChar, '/')).toVector
      } finally walk.close()
    }
    val pending = scala.collection.mutable.Set.empty[String] ++ (required ++ raw)
    ConnectedViewsCheck.scan(new File(input, "manifest.csv")) { record =>
      val path = record("path")
      require(path != remitterReady || withRemitters, "Missing remitter posting receipt")
      if (required(path) || rawDirectories.exists(dir => path.startsWith(dir + "/"))) {
        require(pending.remove(path), s"Duplicate or unexpected prepared input: $path")
        val file = new File(input, path)
        require(file.isFile && file.length() == record("bytes").toLong &&
          ComponentPilot.sha(file) == record("sha256"), s"Prepared input hash mismatch: $path")
      }
    }
    require(raw.nonEmpty && pending.isEmpty, s"Missing prepared input manifest entries: ${pending.toVector.sorted.mkString(", ")}")
    println(s"PASS synthetic financial inputs files=${required.size + raw.size}")
  }
}
