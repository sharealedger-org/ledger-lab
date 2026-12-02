package org.universalledger.foundation.va.corpus

import java.io._
import java.nio.charset.StandardCharsets
import java.nio.file.{Files,StandardCopyOption}
import java.security.{DigestInputStream,DigestOutputStream,MessageDigest}
import org.universalledger.foundation.va.ledger.{LedgerApp,ReportingRecordBytes,ReportingSupport,SortEngine,SortedJEInputs}
import scala.collection.mutable

/** Explicit reporting-order materialization. Financial files and their fields remain unchanged. */
object ReportingSort {
  import ReportingSupport._
  private def hex(d:MessageDigest):String=d.digest().map(b=>f"${b&255}%02x").mkString
  def sortFile(source:File,target:File,kind:String,chunk:Int,fan:Int,metrics:PrintWriter,preserveOrigin:Boolean=false,maxRecordBytes:Int=1048576):Unit={
    require(Set("movement","balance","opening","vendor","contract","synthetic_assignment")(kind) && chunk>0 && chunk<=200000 && fan>=2 && fan<=16)
    require(maxRecordBytes>0)
    val dimension=Set("vendor","contract","synthetic_assignment")(kind)
    val start=System.nanoTime();val size=source.length();val modified=source.lastModified()
    val work=new File(target.getPath+".sort");require(!target.exists() && work.mkdirs())
    val sha=MessageDigest.getInstance("SHA-256")
    val in=new BufferedReader(new InputStreamReader(new DigestInputStream(
      ReportingRecordBytes.bounded(new FileInputStream(source),maxRecordBytes,source),sha),StandardCharsets.UTF_8),1048576)
    val spec=Seq(SortEngine.SortField("reporting_tuple",0,"CH","A"))
    val buffer=mutable.ArrayBuffer[String]();val runs=mutable.ArrayBuffer[String]()
    var rows=0L;var header="";var spills=0;var levels=0;var idColumn=0
    var bufferedBytes=0L
    val byteCap=64L*1024*1024   // matches SharedJournalSort / CorpusExternalSort pattern
    def flush():Unit=if(buffer.nonEmpty){
      require(runs.size<100000,"Sort run allowance exceeded")
      runs+=SortEngine.spillChunk(SortEngine.sortChunk(buffer,spec),work.getPath,spills)
      spills+=1;buffer.clear();bufferedBytes=0
    }
    try {
      if(kind!="movement"){
        header=in.readLine();require(header!=null)
        val fields=IdentityAudit.strict(header).getOrElse(throw new IllegalArgumentException(s"Invalid header: $source"))
          .reverse.dropWhile(_.isEmpty).reverse.map(_.stripPrefix("\uFEFF"))
        if(dimension) {
          idColumn=fields.indexOf(if(kind=="vendor")"instID" else "vendor_id")
          require(idColumn>=0,s"Missing dimension vendor ID: $source")
        } else require(fields==ledgerHeader,"Ledger header mismatch")
      }
      var line=in.readLine()
      while(line!=null){
        require(line.nonEmpty,"Empty reporting row")
        val r=if(dimension) IdentityAudit.strict(line).getOrElse(throw new IllegalArgumentException(s"Invalid dimension record: $source")) else line.split(",",-1).toVector
        if(!dimension) require(r.size==(if(kind=="movement")39 else 30) || (kind!="movement" && r.size==31 && r.last.isEmpty),"Canonical width")
        else require(r.size>idColumn && r(idColumn).nonEmpty,"Missing dimension vendor ID")
        val sortKey=if(dimension) r(idColumn).map(c=>f"${c.toInt}%04x").mkString+"\u0000" else reportingKey(r,kind)
        val rowBytes=sortKey.length.toLong+(if(preserveOrigin)rows.toString.length+1 else 0)+line.length+2
        rows+=1
        if(buffer.nonEmpty && bufferedBytes+rowBytes>byteCap)flush()
        buffer+=sortKey+","+(if(preserveOrigin) rows.toString+"," else "")+line
        bufferedBytes+=rowBytes
        if(buffer.size==chunk)flush()
        line=in.readLine()
      }
    }finally in.close()
    val inputHash=hex(sha);require(source.length()==size && source.lastModified()==modified,"Sort input changed")
    flush();var current=runs.toVector
    while(current.size>1){
      current=current.grouped(fan).zipWithIndex.map{case(group,index)=>
        val merged=new File(work,s"merge_${levels}_$index.csv")
        SortEngine.mergeSpills(group,merged.getPath,spec)
        group.foreach(p=>require(new File(p).delete()))
        merged.getPath
      }.toVector;levels+=1
    }
    val outputDigest=MessageDigest.getInstance("SHA-256")
    val out=new PrintWriter(new BufferedWriter(new OutputStreamWriter(new DigestOutputStream(new FileOutputStream(target),outputDigest),StandardCharsets.UTF_8),1048576))
    val originDigest=MessageDigest.getInstance("SHA-256")
    val originFile=new File(target.getPath+".origin")
    val origin=if(preserveOrigin) new DataOutputStream(new BufferedOutputStream(new DigestOutputStream(new FileOutputStream(originFile),originDigest),1048576)) else null
    var written=0L;var previous=""
    try {
      if(kind!="movement")out.println(header)
      current.foreach{path=>
        val reader=new BufferedReader(new InputStreamReader(new FileInputStream(path),StandardCharsets.UTF_8),1048576)
        try {var line=reader.readLine();while(line!=null){
          val at=line.indexOf(',');require(at>0);val key=line.substring(0,at)
          require(key>=previous,"Reporting sort order");previous=key
          val payload=line.substring(at+1)
          if(preserveOrigin) {
            val split=payload.indexOf(',');require(split>0)
            val ordinal=payload.substring(0,split).toLong
            require(ordinal>0 && ordinal<=rows)
            origin.writeLong(ordinal)
            out.println(payload.substring(split+1))
          } else out.println(payload)
          written+=1;line=reader.readLine()
        }}finally reader.close()
        require(new File(path).delete())
      }
    }finally { IdentityAudit.close(out); if(origin!=null)origin.close() }
    require(rows==written && target.length()==size,"Sort row/byte conservation failed")
    if(preserveOrigin) require(originFile.length()==rows*8, "Origin sidecar cardinality mismatch")
    require(work.delete())
    if(kind=="movement") ReportingRowIndex.write(target)
    row(metrics,source.getCanonicalPath,target.getParentFile.getName+"/"+target.getName,kind,rows,size,inputHash,hex(outputDigest),spills,levels,chunk,fan,(System.nanoTime()-start)/1e9,
      if(preserveOrigin) originFile.length().toString else "",if(preserveOrigin) hex(originDigest) else "")
    println(s"RESULT reporting_sort kind=$kind rows=$rows spills=$spills levels=$levels bytes=$size file=${target.getName}")
  }
  def prepare(dirs:Vector[File],out:File,chunk:Int=100000,fan:Int=16,preserveOrigin:Boolean=false):Unit={
    val attempt=new File(out.getPath+".attempt");require(!out.exists() && !attempt.exists() && attempt.mkdirs())
    val metrics=writer(attempt,"sort_manifest.csv",Seq("source","output","kind","rows","bytes","source_sha256","sorted_sha256","spills","merge_levels","chunk_rows","fan_in","elapsed_seconds","origin_bytes","origin_sha256"))
    try dirs.foreach{dir=>
      var complete=0
      ConnectedViewsCheck.scan(new File(dir,"metrics/run_manifest.csv")){r=>require(r("status")=="complete");complete+=1};require(complete>0)
      val files=Option(dir.listFiles()).getOrElse(Array.empty[File]).toVector
      val journal=files.filter(_.getName.matches("SortedJEFY[0-9]{2}merged\\.csv"));val ledger=files.filter(_.getName.matches("LDGR[0-9]{4}\\.csv"))
      require(journal.size==1 && ledger.size==1)
      val year=journal.head.getName.substring(10,12);val target=new File(attempt,"FY"+year);require(target.mkdirs())
      Vector(journal.head->"movement",ledger.head->"balance").foreach{case(f,k)=>sortFile(f,new File(target,f.getName),k,chunk,fan,metrics,preserveOrigin)}
      val meta=new File(target,"metrics");meta.mkdirs()
      val manifest=writer(meta,"run_manifest.csv",Seq("run_id","experiment_id","status","source"))
      try row(manifest,out.getName,"report-order-materialization-not-canonical-state","complete",dir.getCanonicalPath)finally IdentityAudit.close(manifest)
    }finally IdentityAudit.close(metrics)
    Files.write(new File(attempt,"SORT_COMPLETE").toPath,"literal_vendor_and_financial_dimensions_v1\n".getBytes(StandardCharsets.UTF_8))
    Files.move(attempt.toPath,out.toPath,StandardCopyOption.ATOMIC_MOVE)
  }
  private def linkPreparedYear(prepared: File, target: File, sources: Map[File, String],
                               metrics: PrintWriter): Unit = {
    require(new File(prepared, "SORT_COMPLETE").isFile, s"Incomplete reporting sort: $prepared")
    val manifest = new Input(new File(prepared, "sort_manifest.csv"), "sort_manifest", true)
    val seen = mutable.Set.empty[File]
    try {
      require(manifest.header == workerManifest)
      Iterator.continually(manifest.next()).takeWhile(_.nonEmpty).map(_.get).foreach { record =>
        val source = new File(record(0)).getCanonicalFile
        val relative = s"INPUT00000/${source.getName}"
        val committed = sources.keysIterator.find { file =>
          file.getName == source.getName && Files.isSameFile(file.toPath, source.toPath)
        }.getOrElse(throw new IllegalArgumentException(s"Unexpected prepared reporting input: $source"))
        require(sources(committed) == record(2) && seen.add(committed) && record(1) == relative,
          s"Invalid prepared reporting input: $source")
        val sorted = new File(prepared, relative)
        val origin = new File(sorted.getPath + ".origin")
        require(sorted.isFile && sorted.length() == record(4).toLong &&
          origin.isFile && origin.length() == record(12).toLong, s"Incomplete reporting files: $sorted")
        val linked = new File(target, source.getName)
        Files.createLink(linked.toPath, sorted.toPath)
        Files.createLink(new File(linked.getPath + ".origin").toPath, origin.toPath)
        row(metrics, record.updated(1, s"${target.getName}/${linked.getName}"): _*)
      }
      require(seen.toSet == sources.keySet, s"Missing prepared reporting inputs: $prepared")
    } finally manifest.close()
  }

  private val workerManifest = Seq("source","output","kind","rows","bytes","source_sha256","sorted_sha256",
    "spills","merge_levels","chunk_rows","fan_in","elapsed_seconds","origin_bytes","origin_sha256")

  def prepareWorkers(dirs:Vector[File],opening:Vector[File],dimensions:Vector[(String,File)],out:File,chunk:Int,fan:Int,
                     maxRecordBytes:Int=1048576,prepared:Vector[File]=Vector.empty):Unit={
    val canonical=dirs.map(_.getCanonicalFile)
    require(canonical.nonEmpty && canonical.distinct.size==canonical.size && canonical.forall(_.isDirectory))
    require(prepared.isEmpty || (prepared.size == canonical.size &&
      prepared.map(_.getCanonicalFile).distinct.size == prepared.size))
    val attempt=new File(out.getPath+".attempt");require(!out.exists() && !attempt.exists() && attempt.mkdirs())
    val all=canonical.flatMap { dir =>
      var complete=0
      ConnectedViewsCheck.scan(new File(dir,"metrics/run_manifest.csv")){r=>require(r("status")=="complete");complete+=1}
      require(complete>0)
      Option(dir.listFiles()).getOrElse(Array.empty[File]).filter(_.isFile).toVector
    }
    val movement=SortedJEInputs.oneRead(all.filter(f=>f.getName.startsWith("SortedJE") && f.getName.endsWith(".csv"))).map(_.getCanonicalFile)
    val balance=all.filter(_.getName.matches("LDGR[0-9]{4}\\.csv")).map(_.getCanonicalFile)
    val opens=opening.map(_.getCanonicalFile)
    val dims=dimensions.map {case(kind,file)=>kind->file.getCanonicalFile}
    require(dims.map(_._1).distinct.size==dims.size && dims.forall(x=>Set("vendor","contract","synthetic_assignment")(x._1)))
    val selected=(movement.map(_->"movement") ++ balance.map(_->"balance") ++ opens.map(_->"opening") ++ dims.map {case(k,f)=>f->k}).toVector
    require(movement.nonEmpty && balance.nonEmpty && selected.map(_._1).distinct.size==selected.size && selected.forall(_._1.isFile))
    val metrics=writer(attempt,"sort_manifest.csv",workerManifest)
    try {
      canonical.zipWithIndex.foreach { case(dir,i) =>
        val target=new File(attempt,f"INPUT$i%05d");require(target.mkdirs())
        val files = selected.filter { case(file,kind)=>Set("movement","balance")(kind) && file.getParentFile==dir }
        if (prepared.nonEmpty) linkPreparedYear(prepared(i), target, files.toMap, metrics)
        else files.foreach { case(file,kind)=>
          sortFile(file,new File(target,file.getName),kind,chunk,fan,metrics,true,maxRecordBytes)
        }
      }
      if(opens.nonEmpty) {
        val target=new File(attempt,"OPENING");require(target.mkdirs())
        opens.zipWithIndex.foreach {case(file,i)=>sortFile(file,new File(target,f"opening_$i%05d.csv"),"opening",chunk,fan,metrics,true,maxRecordBytes)}
      }
      if(dims.nonEmpty) {
        val target=new File(attempt,"DIMENSIONS");require(target.mkdirs())
        dims.foreach {case(kind,file)=>sortFile(file,new File(target,kind+".csv"),kind,chunk,fan,metrics,true,maxRecordBytes)}
      }
    } finally IdentityAudit.close(metrics)
    Files.write(new File(attempt,"SORT_COMPLETE").toPath,"literal_vendor_and_financial_dimensions_with_origin_v1\n".getBytes(StandardCharsets.UTF_8))
    Files.move(attempt.toPath,out.toPath,StandardCopyOption.ATOMIC_MOVE)
  }
  def main(args:Array[String]):Unit={
    val p=LedgerApp.parseArgs(args);val dirs=p("inPaths").split(",").toVector.map(new File(_))
    val out=new File(p("out"));val chunk=p.getOrElse("chunk","100000").toInt;val fan=p.getOrElse("fanIn","16").toInt
    if(p.getOrElse("workerMode","false").toBoolean)
      prepareWorkers(dirs,p.getOrElse("openingFiles","").split(",").filter(_.nonEmpty).toVector.map(new File(_)),
        Vector("vendorMaster"->"vendor","contractDimensions"->"contract","syntheticAssignments"->"synthetic_assignment")
          .flatMap {case(arg,kind)=>p.get(arg).map(path=>kind->new File(path))},out,chunk,fan,
        p.getOrElse("maxRecordBytes","1048576").toInt,
        p.getOrElse("preparedPaths","").split(",").filter(_.nonEmpty).toVector.map(new File(_)))
    else prepare(dirs,out,chunk,fan,p.getOrElse("preserveOrigin","false").toBoolean)
  }
}
