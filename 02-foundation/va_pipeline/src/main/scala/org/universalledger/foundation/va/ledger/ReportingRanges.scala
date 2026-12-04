package org.universalledger.foundation.va.ledger

import java.io._
import java.nio.charset.StandardCharsets.UTF_8
import java.security.{DigestInputStream, MessageDigest}
import java.util.zip.GZIPInputStream
import org.apache.commons.csv.{CSVFormat, CSVParser}
import org.universalledger.foundation.va.corpus.ReportingRowIndex
import scala.collection.JavaConverters._

/** Declared preparation pass and seekable contiguous vendor partitions. */
object ReportingRanges {
  import ReportingSupport._
  case class Range(path: String, kind: String, worker: Int, lower: String, upper: String,
    start: Long, end: Long, first: Long, rows: Long, digest: String, fullRows: Long, fullBytes: Long, fullHash: String,
    source: String, sourceHash: String, originDigest: String)
  val columns = Vector("path","kind","worker","lower","upper","start","end","first_record","rows","range_sha256","full_rows","full_bytes","full_sha256","source","source_sha256","origin_range_sha256")
  def hex(md: MessageDigest): String = md.digest().map(b => f"${b & 255}%02x").mkString
  def fileHash(file: File): String = {
    val md=MessageDigest.getInstance("SHA-256")
    val in=new DigestInputStream(new BufferedInputStream(new FileInputStream(file),65536),md)
    val buffer=new Array[Byte](65536)
    try { while(in.read(buffer)!= -1)() } finally in.close()
    hex(md)
  }
  def load(file: File): Vector[Range] = {
    val in = new Input(file,"range_index",true)
    try {
      require(in.header == columns)
      Iterator.continually(in.next()).takeWhile(_.nonEmpty).map(_.get).map(r =>
        Range(r(0),r(1),r(2).toInt,r(3),r(4),r(5).toLong,r(6).toLong,r(7).toLong,r(8).toLong,r(9),r(10).toLong,r(11).toLong,r(12),r(13),r(14),r(15))).toVector
    } finally in.close()
  }
  private def vendor(line: String, literal: Boolean, idColumn: Int): String = {
    if(literal || (idColumn==0 && !line.startsWith("\""))) line.takeWhile(_ != ',')
    else { val p=CSVParser.parse(line,CSVFormat.DEFAULT);try p.iterator().next().get(idColumn) finally p.close() }
  }
  // Binary search probes the row containing mid; lo and hi stay on row boundaries.
  // If rowIndex is supplied, the initial lo is advanced to the nearest sampled position
  // <= target, reducing the search range from the full file to at most samplePeriod rows.
  private def boundary(f: RandomAccessFile, data: Long, target: String, literal: Boolean, idColumn: Int, limit: Int, file: File,
                       rowIndex: Option[Array[(String, Long)]] = None): Long = {
    if(target.isEmpty) return data
    var lo=data;var hi=f.length()
    rowIndex.foreach { tree =>
      val jump = ReportingRowIndex.search(tree, target)
      if (jump > lo && jump < hi) lo = jump
    }
    while(lo<hi) {
      val mid=lo+(hi-lo)/2; var pos=mid; var found=false
      while(pos>lo && !found) {
        val from=math.max(lo,pos-4096);val b=new Array[Byte]((pos-from).toInt)
        f.seek(from);f.readFully(b);var i=b.length-1
        while(i>=0 && b(i)!=10)i-=1
        if(i>=0){pos=from+i+1;found=true}else {pos=from;ReportingRecordBytes.check(mid-pos,limit,file)}
      }
      f.seek(pos);val bytes=new ByteArrayOutputStream();var c=f.read()
      while(c != -1 && c != 10){ReportingRecordBytes.check(bytes.size().toLong+1,limit,file);bytes.write(c);c=f.read()}
      val id=vendor(new String(bytes.toByteArray,UTF_8).stripSuffix("\r"),literal,idColumn)
      if(id<target)lo=f.getFilePointer else hi=pos
    }
    lo
  }
  def prepare(parent: File, output: File, cuts: Vector[String], origins: Map[String, ReportingOrigins.Origin], maxRecordBytes:Int=1048576): Unit = {
    require(maxRecordBytes>0)
    require(cuts.forall(_.nonEmpty) && cuts.zip(cuts.drop(1)).forall { case (a,b) => a <= b } && !output.exists())
    val workers=cuts.size+1
    val in=new Input(parent,"parent_manifest",true);val out=new PrintWriter(output,"UTF-8")
    try {
      require(in.header==Vector("kind","path","rows","bytes","sha256"));out.println(csv(columns))
      var next=in.next()
      while(next.nonEmpty) {
        val r=next.get;val kind=r(0);val file=new File(r(1))
        if(Set("movement","balance","opening","vendor","contract","synthetic_assignment")(kind)) {
          val originalModified=file.lastModified();require(file.length()==r(3).toLong)
          val raf=new RandomAccessFile(file,"r")
          val data=try {
            var idColumn=0
            if(kind!="movement") {
              var c=raf.read();var size=0L
              while(c != -1 && c != 10) { size+=1;ReportingRecordBytes.check(size,maxRecordBytes,file);c=raf.read() }
              require(c==10,"Reporting header must be LF terminated")
              val parsed=new Input(file,kind,true,false,maxRecordBytes)
              try {
                idColumn=parsed.header.indexOf(if(kind=="vendor")"instID" else if(Set("contract","synthetic_assignment")(kind))"vendor_id" else ledgerHeader.head)
                require(idColumn>=0,"Missing vendor field")
              } finally parsed.close()
            }
            val start=raf.getFilePointer
            val rowIndex = if(kind=="movement") ReportingRowIndex.load(file) else None
            Vector(start) ++ cuts.map(boundary(raf,start,_,Set("movement","balance","opening")(kind),idColumn,maxRecordBytes,file,rowIndex)) ++ Vector(file.length())
          } finally raf.close()
          require(data.sliding(2).forall(x=>x(0)<=x(1)))
          val stream=ReportingRecordBytes.bounded(new BufferedInputStream(new FileInputStream(file),1048576),maxRecordBytes,file)
          val full=MessageDigest.getInstance("SHA-256");val buffer=new Array[Byte](1048576)
          var left=data.head
          while(left>0){val n=stream.read(buffer,0,math.min(left,buffer.length).toInt);require(n>0);full.update(buffer,0,n);left-=n}
          var total=0L
          val results=try { (0 until workers).map { worker =>
            val hash=MessageDigest.getInstance("SHA-256");var remaining=data(worker+1)-data(worker);var rows=0L;var last=10
            while(remaining>0) {
              val n=stream.read(buffer,0,math.min(remaining,buffer.length).toInt);require(n>0)
              full.update(buffer,0,n);hash.update(buffer,0,n);var i=0
              while(i<n){if(buffer(i)==10)rows+=1;i+=1};last=buffer(n-1);remaining-=n
            }
            require(last==10,"Range preparation requires LF-terminated physical records")
            val result=(worker,total+1,rows,hex(hash));total+=rows;result
          }} finally stream.close()
          val fullHash=hex(full)
          require(total==r(2).toLong && fullHash==r(4),s"Accepted source changed: $file")
          require(file.lastModified()==originalModified && file.length()==r(3).toLong)
          val origin=origins.get(file.getCanonicalPath)
          val originHashes=origin.map { o =>
            require(o.rows==total && o.bytes==file.length())
            val input=new BufferedInputStream(new FileInputStream(file.getPath+".origin"),1048576)
            val complete=MessageDigest.getInstance("SHA-256")
            try {
              val hashes=results.map { case(_,_,rows,_) =>
                val part=MessageDigest.getInstance("SHA-256")
                var remaining=rows*8
                while(remaining>0) {
                  val n=input.read(buffer,0,math.min(remaining,buffer.length).toInt);require(n>0)
                  complete.update(buffer,0,n);part.update(buffer,0,n);remaining-=n
                }
                hex(part)
              }
              require(input.read()== -1 && hex(complete)==o.sidecarHash, s"Origin sidecar checksum mismatch: $file")
              hashes
            } finally input.close()
          }.getOrElse(Vector.fill(workers)(""))
          results.foreach { case(w,first,rows,hash)=> row(out,file.getCanonicalPath,kind,w,if(w==0)"" else cuts(w-1),if(w==workers-1)"" else cuts(w),data(w),data(w+1),first,rows,hash,total,file.length(),fullHash,
            origin.map(_.source).getOrElse(file.getCanonicalPath),origin.map(_.sourceHash).getOrElse(fullHash),originHashes(w)) }
          out.flush();println(s"RANGES kind=$kind rows=$total path=$file")
        }
        next=in.next()
      }
    } finally {in.close();out.flush();val bad=out.checkError();out.close();require(!bad)}
  }
  final class RangedInput(file: File,kind: String,r: Range,maxRecordBytes:Int=1048576) extends Input(file,kind,kind!="movement",Set("movement","balance","opening")(kind),maxRecordBytes) {
    require(file.getCanonicalPath==r.path && file.length()==r.fullBytes)
    private val modified=file.lastModified();private val source=new FileInputStream(file);source.getChannel.position(r.start)
    private var remaining=r.end-r.start
    private val bounded=new InputStream {
      override def read(): Int = {val a=new Array[Byte](1);if(read(a,0,1)<0)-1 else a(0)&255}
      override def read(a:Array[Byte],off:Int,len:Int):Int=if(remaining==0)-1 else {val n=source.read(a,off,math.min(remaining,len).toInt);require(n>0);remaining-=n;n}
      override def close():Unit=source.close()
    }
    private val digest=MessageDigest.getInstance("SHA-256")
    private val reader=new BufferedReader(new InputStreamReader(new DigestInputStream(
      ReportingRecordBytes.bounded(new BufferedInputStream(bounded,1048576),maxRecordBytes,file),digest),UTF_8),1048576)
    private val literal=Set("movement","balance","opening")(kind)
    private val idColumn=if(kind=="vendor")header.indexOf("instID") else if(Set("contract","synthetic_assignment")(kind))header.indexOf("vendor_id") else 0
    require(idColumn>=0)
    private val parser=if(literal)null else new CSVParser(reader,CSVFormat.DEFAULT)
    private val records=if(parser==null)null else parser.iterator()
    private val origin = if(r.originDigest.nonEmpty) {
      val f=new RandomAccessFile(file.getPath+".origin","r")
      require(f.length()==r.fullRows*8)
      f.seek((r.first-1)*8);f
    } else null
    private val originHash=MessageDigest.getInstance("SHA-256")
    private var currentOrdinal=0L
    override def sourcePath:String=r.source
    override def ordinal:Long=if(origin==null) r.first+count-1 else currentOrdinal
    override def manifestBytes:Long=r.end-r.start
    override def next():Option[Vector[String]] = {
      val result=if(literal){val line=reader.readLine();if(line==null)None else {require(line.nonEmpty);Some(line.split(",",-1).toVector)}}
        else if(records.hasNext)Some(records.next().iterator().asScala.toVector)else None
      result.foreach { values =>
        val id=values(idColumn);require((r.lower.isEmpty || id>=r.lower) && (r.upper.isEmpty || id<r.upper));count+=1
        if(origin!=null) {
          val bytes=new Array[Byte](8);origin.readFully(bytes);originHash.update(bytes)
          currentOrdinal=java.nio.ByteBuffer.wrap(bytes).getLong
          require(currentOrdinal>0 && currentOrdinal<=r.fullRows,"Invalid original ordinal")
        }
      }
      if(result.isEmpty)require(count==r.rows && file.length()==r.fullBytes && file.lastModified()==modified)
      result
    }
    override def hash:String={val actual=hex(digest);require(count==r.rows && actual==r.digest,s"Range checksum mismatch: $file worker=${r.worker}")
      if(origin!=null)require(hex(originHash)==r.originDigest,s"Origin range checksum mismatch: $file worker=${r.worker}")
      actual}
    override def close():Unit={if(origin!=null)origin.close();if(parser!=null)parser.close()else reader.close();super.close()}
  }
  def chooseCuts(parent: File, workers: Int,maxRecordBytes:Int=1048576): Vector[String] = {
    require(workers>0 && maxRecordBytes>0)
    if(workers==1)return Vector.empty
    val manifest=new Input(parent,"parent_manifest",true)
    val candidates=try {
      require(manifest.header==Vector("kind","path","rows","bytes","sha256"))
      Iterator.continually(manifest.next()).takeWhile(_.nonEmpty).map(_.get)
        .filter(r=>Set("movement","balance","opening","vendor","contract","synthetic_assignment")(r(0)) && r(2).toLong>0).toVector
    } finally manifest.close()
    if(candidates.isEmpty)return Vector.fill(workers-1)("\uffff")
    val selected=candidates.maxBy(_(2).toLong);val count=selected(2).toLong
    val kind=selected(0);val literal=Set("movement","balance","opening")(kind)
    val input=new Input(new File(selected(1)),kind,kind!="movement",literal,maxRecordBytes)
    val idColumn=if(kind=="vendor")input.header.indexOf("instID") else if(Set("contract","synthetic_assignment")(kind))input.header.indexOf("vendor_id") else 0
    require(idColumn>=0)
    val cuts=Vector.newBuilder[String];var previous="";var firstId="";var lastCut=""
    try {
      var r=input.next()
      while(r.nonEmpty) {
        val id=r.get(idColumn);require(id.nonEmpty && id>=previous,"Unsorted literal vendor input");previous=id
        if(firstId.isEmpty) { firstId = id; lastCut = id }
        val targetIndex = cuts.result().size + 1
        if (targetIndex < workers) {
          val targetThreshold = (BigInt(count) * targetIndex / workers).toLong.max(1L)
          if (input.count >= targetThreshold && id > lastCut) {
            cuts += id
            lastCut = id
          }
        }
        r=input.next()
      }
      val res = cuts.result()
      if (res.size < workers - 1) {
        val needed = (workers - 1) - res.size
        res ++ (1 to needed).map(i => "\uffff" * i)
      } else res
    } finally input.close()
  }
  def main(args:Array[String]):Unit={
    val p=LedgerApp.parseArgs(args);val parent=new File(p("parentManifest"));val limit=p.getOrElse("maxRecordBytes","1048576").toInt
    require(p.contains("workers") != p.contains("cuts"),"Specify workers or cuts")
    val cuts=p.get("cuts").map(_.split(",",-1).toVector).getOrElse(chooseCuts(parent,p("workers").toInt,limit))
    prepare(parent,new File(p("out")),cuts,ReportingOrigins.load(new File(p("sorted"))),limit)
  }
}
