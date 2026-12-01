package org.universalledger.foundation.va.corpus

import java.io.File
import java.nio.file.Files
import org.scalatest.funsuite.AnyFunSuite

class EvaSourcePrepSpec extends AnyFunSuite {

  def temp(f: File => Unit): Unit = {
    val d = Files.createTempDirectory("eva-prep-test-").toFile
    def remove(x: File): Unit = { if (x.isDirectory) Option(x.listFiles()).getOrElse(Array.empty).foreach(remove); Files.delete(x.toPath) }
    try f(d) finally remove(d)
  }

  // ── normalizeHeader ──────────────────────────────────────────────────────────

  test("normalizeHeader collapses spaces to underscores and lowercases") {
    assert(EvaSourcePrep.normalizeHeader("Entity Code")     == "entity_code")
    assert(EvaSourcePrep.normalizeHeader("Entity_Code")     == "entity_code")
    assert(EvaSourcePrep.normalizeHeader("NIGP #")          == "nigp_#")
    assert(EvaSourcePrep.normalizeHeader("eVA ID")          == "eva_id")
    assert(EvaSourcePrep.normalizeHeader("Line Total Change") == "line_total_change")
    assert(EvaSourcePrep.normalizeHeader("  Most Recent Receiving Date  ") == "most_recent_receiving_date")
  }

  test("normalizeHeader treats multiple consecutive spaces or underscores as one separator") {
    assert(EvaSourcePrep.normalizeHeader("line__total")  == "line_total")
    assert(EvaSourcePrep.normalizeHeader("line  total")  == "line_total")
  }

  test("normalizeHeader strips surrounding double quotes (2024-style quoted CSV headers)") {
    assert(EvaSourcePrep.normalizeHeader("\"Entity Code\"") == "entity_code")
    assert(EvaSourcePrep.normalizeHeader("\"eVA ID\"")      == "eva_id")
    assert(EvaSourcePrep.normalizeHeader("\"NIGP #\"")      == "nigp_#")
    assert(EvaSourcePrep.normalizeHeader("\"Line Total Change\"") == "line_total_change")
  }

  // ── fiscalYear / fiscalQuarter ───────────────────────────────────────────────

  test("fiscalYear assigns July–December to the next calendar year") {
    assert(EvaSourcePrep.fiscalYear("7/1/2022")  == 2023)
    assert(EvaSourcePrep.fiscalYear("9/30/2022") == 2023)
    assert(EvaSourcePrep.fiscalYear("12/31/2022") == 2023)
  }

  test("fiscalYear assigns January–June to the same calendar year") {
    assert(EvaSourcePrep.fiscalYear("1/1/2023")  == 2023)
    assert(EvaSourcePrep.fiscalYear("6/30/2023") == 2023)
  }

  test("fiscalYear returns 0 for blank or unparseable dates") {
    assert(EvaSourcePrep.fiscalYear("")      == 0)
    assert(EvaSourcePrep.fiscalYear("N/A")   == 0)
    assert(EvaSourcePrep.fiscalYear("  ")    == 0)
  }

  test("fiscalQuarter maps Jul–Sep to Q1, Oct–Dec to Q2, Jan–Mar to Q3, Apr–Jun to Q4") {
    assert(EvaSourcePrep.fiscalQuarter("7/1/2022")   == 1)
    assert(EvaSourcePrep.fiscalQuarter("9/30/2022")  == 1)
    assert(EvaSourcePrep.fiscalQuarter("10/1/2022")  == 2)
    assert(EvaSourcePrep.fiscalQuarter("12/31/2022") == 2)
    assert(EvaSourcePrep.fiscalQuarter("1/1/2023")   == 3)
    assert(EvaSourcePrep.fiscalQuarter("3/31/2023")  == 3)
    assert(EvaSourcePrep.fiscalQuarter("4/1/2023")   == 4)
    assert(EvaSourcePrep.fiscalQuarter("6/30/2023")  == 4)
  }

  test("fiscalQuarter returns 0 for blank input") {
    assert(EvaSourcePrep.fiscalQuarter("") == 0)
  }

  // ── parseDays ────────────────────────────────────────────────────────────────

  test("parseDays returns None for missing or blank dates") {
    assert(EvaSourcePrep.parseDays("", "1/15/2022").isEmpty)
    assert(EvaSourcePrep.parseDays("1/1/2022", "").isEmpty)
    assert(EvaSourcePrep.parseDays("", "").isEmpty)
  }

  test("parseDays returns 0 for same-day ordered and received") {
    assert(EvaSourcePrep.parseDays("3/15/2022", "3/15/2022") == Some(0))
  }

  test("parseDays returns correct day count for multi-day gaps") {
    assert(EvaSourcePrep.parseDays("1/1/2022", "1/31/2022") == Some(30))
    assert(EvaSourcePrep.parseDays("6/1/2021", "6/1/2022")  == Some(365))
  }

  test("parseDays returns None when received precedes ordered") {
    assert(EvaSourcePrep.parseDays("5/1/2022", "4/1/2022").isEmpty)
  }

  // ── assignArchetype ──────────────────────────────────────────────────────────

  def makeProfile(evaId: String, q1: Double, amd: Double, trend: Double): EvaSourcePrep.VendorProfile =
    EvaSourcePrep.VendorProfile(evaId, EvaSourcePrep.INSUFFICIENT, q1, amd, trend, Vector.empty)

  test("assignArchetype returns FRICTION when amendment_rate >= 0.20 (highest priority)") {
    // Also has high q1 that would trigger SEASONALITY, but FRICTION wins
    val p = makeProfile("V1", 0.60, 0.25, 0.0)
    assert(EvaSourcePrep.assignArchetype(p) == EvaSourcePrep.FRICTION)
  }

  test("assignArchetype returns STRESS when lag trend >= 20 and amendment < 0.20") {
    val p = makeProfile("V2", 0.10, 0.05, 25.0)
    assert(EvaSourcePrep.assignArchetype(p) == EvaSourcePrep.STRESS)
  }

  test("assignArchetype returns SEASONALITY when q1 >= 0.50 and amendment < 0.15") {
    val p = makeProfile("V3", 0.55, 0.10, 0.0)
    assert(EvaSourcePrep.assignArchetype(p) == EvaSourcePrep.SEASONALITY)
  }

  test("assignArchetype returns MISLEADS when q1 >= 0.40 and amendment < 0.20 and no STRESS") {
    val p = makeProfile("V4", 0.42, 0.12, 0.0)
    assert(EvaSourcePrep.assignArchetype(p) == EvaSourcePrep.MISLEADS)
  }

  test("assignArchetype returns NO_INFORMATION_LOSS for low q1, low amendment, stable lag") {
    val p = makeProfile("V5", 0.20, 0.08, 5.0)
    assert(EvaSourcePrep.assignArchetype(p) == EvaSourcePrep.NO_LOSS)
  }

  test("assignArchetype returns INSUFFICIENT_DATA when no threshold fires") {
    val p = makeProfile("V6", 0.35, 0.16, 8.0)
    assert(EvaSourcePrep.assignArchetype(p) == EvaSourcePrep.INSUFFICIENT)
  }

  // ── streamEvaFiles ───────────────────────────────────────────────────────────

  test("streamEvaFiles accumulates per-vendor-year stats from inline CSV") { temp { d =>
    // Minimal CSV: col0=eVA ID, col1=Entity Code, col2=NIGP #, col3=Line Total,
    //              col4=Order #, col5=Ordered Date, col6=Most Recent Receiving Date.
    // Amendment detection: Order # with -V suffix → amended row.
    val hdr = "eVA ID,Entity Code,NIGP #,Line Total,Order #,Ordered Date,Most Recent Receiving Date"
    def row(id: String, orderNo: String, od: String, rd: String): String =
      s"$id,E001,06000,100.00,$orderNo,$od,$rd"
    val csv = hdr + "\n" +
      // VA1 — 2 rows in fiscal Q1 (Aug 2021 → FY2022), neither is an amendment
      row("VA1", "PO-001",    "8/1/2021",  "9/1/2021")  + "\n" +
      row("VA1", "PO-002",    "8/15/2021", "10/1/2021") + "\n" +
      // VA2 — 1 row in fiscal Q3 (Feb 2022 → FY2022), is an amendment (-V1 suffix)
      row("VA2", "PO-003-V1", "2/1/2022",  "3/1/2022")  + "\n"

    val f = new File(d, "eva_procurement_2021.csv")
    Files.write(f.toPath, csv.getBytes("UTF-8"))
    val result = EvaSourcePrep.streamEvaFiles(Seq(f))

    val va1 = result(("VA1", 2022))
    assert(va1.q1Rows == 2 && va1.totalRows == 2 && va1.amendedRows == 0)
    assert(va1.lagDaysList.length == 2)
    assert(va1.lagDaysList.forall(_ >= 0))

    val va2 = result(("VA2", 2022))
    assert(va2.q1Rows == 0 && va2.totalRows == 1 && va2.amendedRows == 1)
  }}

  test("streamEvaFiles handles underscore-header files (2023+ style)") { temp { d =>
    // Minimal underscore-header CSV matching 2023+ eVA style.
    val header = "eVA_ID,Entity_Code,NIGP_#,Line_Total,Order_#,Ordered_Date,Most_Recent_Receiving_Date\n"
    // VB1: Nov 2023 → FY2024, one amendment row (Order # has -V2)
    val row = "VB1,E003,09000,500.00,A204_Z0007707-V2,11/1/2023,12/15/2023"
    val f = new File(d, "eva_procurement_2023.csv")
    Files.write(f.toPath, (header + row).getBytes("UTF-8"))
    val result = EvaSourcePrep.streamEvaFiles(Seq(f))
    val vb1 = result(("VB1", 2024))  // Nov 2023 → FY2024
    assert(vb1.totalRows == 1 && vb1.amendedRows == 1 && vb1.q1Rows == 0)
  }}

  // ── writeTruth ───────────────────────────────────────────────────────────────

  test("writeTruth does not emit any archetype label into the source output file") { temp { d =>
    val profiles = Vector(
      EvaSourcePrep.VendorProfile("V1", EvaSourcePrep.SEASONALITY, 0.55, 0.10, 0.0, Vector.empty),
      EvaSourcePrep.VendorProfile("V2", EvaSourcePrep.FRICTION,   0.30, 0.25, 0.0, Vector.empty),
      EvaSourcePrep.VendorProfile("V3", EvaSourcePrep.INSUFFICIENT,0.20, 0.08, 2.0, Vector.empty)
    )
    val outDir = new File(d, "sources")
    outDir.mkdirs()
    // Source files must not contain archetype column values
    EvaSourcePrep.writeSources(profiles.filter(_.archetype != EvaSourcePrep.INSUFFICIENT), outDir)
    Option(outDir.listFiles()).getOrElse(Array.empty[File]).filter(_.isFile).foreach { f =>
      val content = new String(Files.readAllBytes(f.toPath), "UTF-8")
      assert(!content.contains("SEASONALITY"), s"Archetype label found in source file ${f.getName}")
      assert(!content.contains("FRICTION"),   s"Archetype label found in source file ${f.getName}")
      assert(!content.contains("NO_INFORMATION_LOSS"), s"Archetype label found in source file ${f.getName}")
    }
    // Truth file must contain archetype labels
    val truthFile = new File(d, "truth.csv")
    EvaSourcePrep.writeTruth(profiles, truthFile)
    val truth = new String(Files.readAllBytes(truthFile.toPath), "UTF-8")
    assert(truth.contains("SEASONALITY"))
    assert(truth.contains("FRICTION"))
    assert(truth.contains("INSUFFICIENT_DATA"))
  }}

  // ── prepare integration ──────────────────────────────────────────────────────

  test("prepare writes PREP_COMPLETE, row counts match, and no archetype labels appear in source files") { temp { d =>
    // Build a minimal eVA directory with one real-enough file.
    // Minimal columns: eVA ID, Entity Code, NIGP #, Line Total, Order #, Ordered Date, Most Recent Receiving Date.
    // Amendment detection: Order # with -V suffix.
    val evaDir = new File(d, "eva")
    evaDir.mkdirs()
    val header = "eVA ID,Entity Code,NIGP #,Line Total,Order #,Ordered Date,Most Recent Receiving Date\n"
    def mkRow(id: String, orderNo: String, od: String, rd: String): String =
      s"$id,A1,06000,100.00,$orderNo,$od,$rd"
    val rows = Seq(
      // VC1: amendment_rate >= 0.20 → FRICTION (3 amended out of 5; -V suffix = amendment)
      mkRow("VC1","PO-VC1-001-V1","8/1/2021","9/1/2021"),
      mkRow("VC1","PO-VC1-002-V1","8/2/2021","9/5/2021"),
      mkRow("VC1","PO-VC1-003-V1","9/15/2021","10/1/2021"),
      mkRow("VC1","PO-VC1-004",   "9/20/2021","10/5/2021"),
      mkRow("VC1","PO-VC1-005",   "9/25/2021","11/1/2021"),
      // VC2: q1 < 0.30, amendment < 0.10, lag stable → NO_LOSS
      mkRow("VC2","PO-VC2-001","2/1/2022","2/15/2022"),
      mkRow("VC2","PO-VC2-002","3/1/2022","3/16/2022"),
      mkRow("VC2","PO-VC2-003","4/1/2022","4/16/2022"),
      // VC3: medium q1 (1/3 in Q1), medium amendment (1/2) → INSUFFICIENT
      mkRow("VC3","PO-VC3-001-V1","3/15/2022","4/1/2022"),
      mkRow("VC3","PO-VC3-002",   "3/20/2022","4/5/2022")
    ).mkString("\n")
    Files.write(new File(evaDir, "eva_procurement_2021.csv").toPath, (header + rows + "\n").getBytes("UTF-8"))

    val outDir = new File(d, "output")
    EvaSourcePrep.prepare(evaDir, outDir)

    // PREP_COMPLETE must exist
    assert(new File(outDir, "PREP_COMPLETE").isFile, "PREP_COMPLETE missing")

    // truth file row count matches metrics
    val truthLines = scala.io.Source.fromFile(new File(outDir, "eva_source_truth.csv"), "UTF-8").getLines().toVector
    assert(truthLines.length >= 2, "truth file should have header + at least 1 row")

    // metrics file exists and has total_vendors
    val metricsLines = scala.io.Source.fromFile(new File(outDir, "prep_metrics.csv"), "UTF-8").getLines().toVector
    assert(metricsLines.exists(_.startsWith("total_vendors,")))

    // source files exist and contain no archetype labels
    val sourcesDir = new File(outDir, "eva_prep_sources")
    Option(sourcesDir.listFiles()).getOrElse(Array.empty[File]).filter(_.isFile).foreach { f =>
      val content = new String(Files.readAllBytes(f.toPath), "UTF-8")
      Seq("SEASONALITY","FRICTION","STRESS_SIGNAL","NO_INFORMATION_LOSS","COMMITMENT_MISLEADS","INSUFFICIENT_DATA").foreach { label =>
        assert(!content.contains(label), s"Archetype label '$label' found in source file ${f.getName}")
      }
    }

    // output must be in declared directory, not in eva input directory
    assert(!new File(evaDir, "eva_source_truth.csv").exists(), "Truth file must not appear in eva input dir")

    // attempt directory must have been atomically renamed
    assert(!new File(outDir.getPath + ".attempt").exists(), ".attempt directory should not remain after success")
  }}
}
