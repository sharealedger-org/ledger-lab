package org.universalledger.foundation.va.ledger

import java.io._
import java.nio.file.Files
import java.security.MessageDigest
import scala.collection.mutable

/** Vendor-disjoint analytical outputs -> unchanged public report contract. */
object ReportingPartitionCombine {
  import ReportingSupport._
  val vendorNames=Vector("movement_history","balance_history","reconciliation","relationships","vendor_activity",
    "aim_movements","aim_balances","aim_combined","aim_by_vendor","aim_tuples","aim_residuals",
    "vendor_temporal_cuts","vendor_attribute_totals",
    "synthetic_conservation","synthetic_vendor_coverage","analysis_packets","coverage","dimension_attributes",
    "aggregate_nodes","aggregate_links")
  val globals=Vector("cross_vendor_totals"->6,"vendor_temporal_summary"->13,"vendor_attribute_summary"->10)
  def source(dir:File,name:String):File={val f=new File(dir,name+".csv");if(f.isFile)f else {val g=new File(dir,name+".csv.gz");require(g.isFile,s"Missing view $dir/$name");g}}
  def scan(file:File)(f:Vector[String]=>Unit):Vector[String]={val in=new Input(file,"combine",true);try {var r=in.next();while(r.nonEmpty){require(r.get.size==in.header.size);f(r.get);r=in.next()};in.header}finally in.close()}
  def combine(workers:Vector[File],index:File,parent:File,out:File,fanIn:Int=16,maxRecordBytes:Int=1048576):Unit={
    require(workers.nonEmpty && workers.map(_.getCanonicalPath).distinct.size==workers.size && !out.exists() && out.mkdirs())
    require(fanIn>=2 && fanIn<=128 && maxRecordBytes>0)
    workers.foreach(w=>require(new File(w,"REPORT_COMPLETE").isFile))
    val ranges=ReportingRanges.load(index);require(ranges.nonEmpty)
    val indexHash=ReportingRanges.fileHash(index)
    workers.zipWithIndex.foreach { case(w,i) =>
      var rows=0
      val header=scan(new File(w,"worker_identity.csv")) { r =>
        require(r.size==2 && r(0)==i.toString && r(1)==indexHash,"Wrong or duplicate worker identity")
        rows+=1
      }
      require(header==Vector("worker","range_index_sha256") && rows==1,"Missing worker identity")
    }
    val groups=ranges.groupBy(r=>(r.kind,r.path))
    require(groups.forall {case(_,r)=>
      val s=r.sortBy(_.worker)
      s.map(_.worker)==workers.indices.toVector && s.head.lower.isEmpty && s.last.upper.isEmpty && s.head.first==1 &&
        s.forall(x=>x.rows>=0 && x.start>=0 && x.end>=x.start && x.fullRows==s.head.fullRows &&
          x.fullBytes==s.head.fullBytes && x.fullHash==s.head.fullHash && x.source==s.head.source &&
          x.sourceHash==s.head.sourceHash) &&
        s.zip(s.drop(1)).forall {case(a,b)=>a.end==b.start && a.first+a.rows==b.first &&
          a.upper.nonEmpty && a.upper==b.lower && (a.lower.isEmpty || a.lower<=a.upper)} &&
        s.map(_.rows).sum==s.head.fullRows && s.last.end==s.head.fullBytes
    },"Invalid or incomplete range index")
    val bounds=groups.values.head.sortBy(_.worker).map(r=>(r.lower,r.upper))
    require(groups.values.forall(_.sortBy(_.worker).map(r=>(r.lower,r.upper))==bounds),"Inconsistent worker bounds")
    val indexed=ranges.map(r=>(r.kind,r.path)->r).toMap
    val receipts=workers.map { w=> val m=mutable.HashMap[(String,String),Vector[String]]();scan(new File(w,"input_manifest.csv")){r=>require(!m.contains((r(0),r(1))));m((r(0),r(1)))=r};m.toMap }
    val sharedBytes=receipts.head.values.filter(r=>Set("reference","synthetic_history","synthetic_expectations")(r(0)))
      .foldLeft(BigInt(0))((n,r)=>n+BigInt(r(3)))
    val derivedLimit=(BigInt(maxRecordBytes)*8+sharedBytes*8+1048576).min(BigInt(Int.MaxValue)).toInt
    val manifest=writer(out,"input_manifest.csv",Vector("kind","path","rows","bytes","sha256"))
    val seen=mutable.HashSet[(String,String)]()
    val selected=mutable.ArrayBuffer[Vector[String]]()
    try { scan(parent){r=>
      val key=(r(0),r(1));require(seen.add(key));val actual=receipts.map(m=>m.getOrElse(key,throw new IllegalArgumentException(s"Missing worker input $key")))
      if(indexed.contains(key)){
        val rs=ranges.filter(x=>(x.kind,x.path)==key).sortBy(_.worker)
        actual.zip(rs).foreach{case(a,b)=>require(a(2).toLong==b.rows && a(3).toLong==b.end-b.start && a(4)==b.digest,s"Range receipt mismatch $key")}
        val p=rs.head;require(r(2).toLong==p.fullRows && r(3).toLong==p.fullBytes && r(4)==p.fullHash)
      }else require(actual.forall(_==r),s"Shared input differs $key")
      if(indexed.contains(key)) {
        val p=ranges.find(x=>(x.kind,x.path)==key).get
        val original=new File(p.source)
        val source=new Input(original,p.kind,p.kind!="movement",Set("movement","balance","opening")(p.kind),maxRecordBytes)
        val size=original.length();val modified=original.lastModified()
        try {
          while(source.next().nonEmpty)()
          require(source.count==p.fullRows && size==p.fullBytes && source.hash==p.sourceHash &&
            original.length()==size && original.lastModified()==modified,s"Original input changed: $original")
        } finally source.close()
        selected+=Vector(p.kind,p.source,p.fullRows.toString,p.fullBytes.toString,p.sourceHash)
      } else manifest.println(csv(r))
    }
    selected.sortBy(r=>(r(0),r(1))).foreach(r=>manifest.println(csv(r)))
    }finally{manifest.flush();val bad=manifest.checkError();manifest.close();require(!bad)}
    require(receipts.forall(_.keySet==seen.toSet));require(indexed.keySet.subsetOf(seen.toSet))
    val synthetic=new File(workers.head,"synthetic_view_config.csv").isFile
    val syntheticVendor=Set("vendor_temporal_cuts","vendor_attribute_totals","synthetic_conservation","synthetic_vendor_coverage")
    vendorNames.filter(name=>synthetic || !syntheticVendor(name)).foreach{name=>
      var output:PrintWriter=null;var header=Vector.empty[String];var previous="";var count=0L
      try workers.zipWithIndex.foreach{case(w,i)=>
        val selected=ranges.filter(_.worker==i).head
        val file=source(w,name);val stream=new FileInputStream(file)
        val decoded=if(file.getName.endsWith(".gz"))new java.util.zip.GZIPInputStream(stream,65536)else stream
        val in=new BufferedReader(new InputStreamReader(ReportingRecordBytes.bounded(decoded,derivedLimit,file),"UTF-8"),1048576)
        try{
          val h=in.readLine();require(h!=null)
          if(output==null){header=h.split(",",-1).toVector;require(header.head=="vendor_id");output=writer(out,name+".csv",header)}else require(h==csv(header))
          var line=in.readLine()
          while(line!=null){require(line.nonEmpty)
            val id=if(!line.startsWith("\""))line.takeWhile(_!=',')else {val p=org.apache.commons.csv.CSVParser.parse(line,org.apache.commons.csv.CSVFormat.DEFAULT);try p.iterator().next().get(0)finally p.close()}
            require(id>=previous,s"Vendor order mismatch $name")
            require((selected.lower.isEmpty || id>=selected.lower) && (selected.upper.isEmpty || id<selected.upper))
            previous=id;output.println(line);count+=1;line=in.readLine()
          }
        }finally in.close()
      }finally if(output!=null){output.flush();val bad=output.checkError();output.close();require(!bad)}
      println(s"COMBINED view=$name rows=$count")
    }
    globals.filter {case(name,_)=>synthetic || name=="cross_vendor_totals"}.foreach{case(name,keys)=>
      val sums=new ReportingSums(new File(out,name+"_combine_partials"),10000,fanIn,true,33554432)
      var header=Vector.empty[String]
      workers.foreach{w=>val in=new Input(source(w,name),"combine",true);try{
        if(header.isEmpty)header=in.header else require(header==in.header)
        var r=in.next();while(r.nonEmpty){require(r.get.size==header.size);sums.add(r.get.take(keys),r.get.drop(keys).map(BigDecimal(_)):_*);r=in.next()}
      }finally in.close()}
      val output=writer(out,name+".csv",header)
      try sums.foreach((k,v)=>output.println(csv(k++v)))finally{output.flush();val bad=output.checkError();output.close();sums.close();require(!bad)}
    }
    // aim_by_agency and aim_summary are cross-vendor sums. Vendor ranges are disjoint, so amount, vendor_count and row_count add.
    // agency_count is a distinct count and does NOT add (one agency spans vendors in several workers). It is rebuilt from the
    // combined aim_by_agency: one row per (fy, event, nigp_class, agency_code), the same set aim_summary counted per worker.
    def sumView(name:String,keys:Int,finish:(Vector[String],Vector[BigDecimal])=>Vector[String]):Unit={
      val sums=new ReportingSums(new File(out,name+"_combine_partials"),10000,fanIn,true,33554432)
      var header=Vector.empty[String]
      workers.foreach{w=>val in=new Input(source(w,name),"combine",true);try{
        if(header.isEmpty)header=in.header else require(header==in.header)
        var r=in.next();while(r.nonEmpty){require(r.get.size==header.size);sums.add(r.get.take(keys),r.get.drop(keys).map(BigDecimal(_)):_*);r=in.next()}
      }finally in.close()}
      val output=writer(out,name+".csv",header)
      try sums.foreach((k,v)=>output.println(csv(finish(k,v))))finally{output.flush();val bad=output.checkError();output.close();sums.close();require(!bad)}
    }
    val agenciesPerCell=mutable.HashMap[Vector[String],Long]()
    // keys: fiscal_year, event, nigp_class, agency_code, agency_name; values: total_amount, vendor_count, row_count
    sumView("aim_by_agency",5,(k,v)=>{val c=k.take(3);agenciesPerCell(c)=agenciesPerCell.getOrElse(c,0L)+1;k++v.map(_.toString)})
    // keys: fiscal_year, event, nigp_class; values: total_amount, vendor_count, agency_count (worker value, discarded), row_count
    sumView("aim_summary",3,(k,v)=>k++Vector(v(0).toString,v(1).toString,agenciesPerCell.getOrElse(k,0L).toString,v(3).toString))

    (Vector("reference_attributes") ++ (if(synthetic)Vector("synthetic_validation","synthetic_view_config") else Vector.empty)).foreach{name=>
      def hash(f:File):String={val in=new Input(f,"shared",true);try{while(in.next().nonEmpty)();in.hash}finally in.close()}
      val files=workers.map(source(_,name));val expected=hash(files.head);require(files.tail.forall(f=>hash(f)==expected),s"Shared output differs $name")
      Files.copy(files.head.toPath,new File(out,name+".csv").toPath)
    }
    if(synthetic) {
    val metrics=mutable.LinkedHashMap[String,BigDecimal]()
    workers.foreach{w=>scan(new File(w,"synthetic_metrics.csv")){r=>
      val value=BigDecimal(r(1));val key=r(0)
      if(key.startsWith("peak_"))metrics(key)=metrics.getOrElse(key,BigDecimal(0)).max(value)
      else if(key=="ckb_input_partitions")()
      else if(key=="partial_capacity_keys"){require(!metrics.contains(key)||metrics(key)==value);metrics(key)=value}
      else metrics(key)=metrics.getOrElse(key,BigDecimal(0))+value
    }}
    metrics("ckb_input_partitions")=BigDecimal(ranges.filter(r=>Set("movement","balance","opening")(r.kind) && r.rows>0).map(_.path).distinct.size)
    val m=writer(out,"synthetic_metrics.csv",Vector("metric","value"));try metrics.foreach{case(k,v)=>row(m,k,v)}finally m.close()
    }
    Files.write(new File(out,"EXTRACT_COMPLETE").toPath,"vendor_ranges\n".getBytes("UTF-8"))
    Files.write(new File(out,"REPORT_COMPLETE").toPath,"PASS\n".getBytes("UTF-8"))
  }
  def main(args:Array[String]):Unit={val p=LedgerApp.parseArgs(args);combine(p("workers").split(",").map(new File(_)).toVector,new File(p("rangeIndex")),new File(p("parentManifest")),new File(p("outPath")),p.getOrElse("mergeFanIn","16").toInt,p.getOrElse("maxRecordBytes","1048576").toInt)}
}
