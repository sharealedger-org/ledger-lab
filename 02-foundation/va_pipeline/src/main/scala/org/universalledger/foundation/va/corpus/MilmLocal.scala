package org.universalledger.foundation.va.corpus

import java.io.IOException
import java.net.{InetSocketAddress, URLDecoder}
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path, Paths}
import java.util.Locale
import com.sun.net.httpserver.{HttpExchange, HttpServer}
import org.apache.commons.csv.{CSVFormat, CSVParser, CSVRecord}
import scala.collection.JavaConverters._
import scala.util.control.NonFatal

/** Local interpretation of a bounded, published CCP fixture. */
object MilmLocal {
  import MilmSession._
  import MilmTupleIndex._

  private val dimensions = Vector(
    "agency" -> AgencyName, "event" -> Event, "year" -> FiscalYear,
    "commodity" -> NigpCode, "class" -> NigpClass, "party" -> VendorId
  )
  private val context = BoundContext()

  private[corpus] def quoted(value: String): String = "\"" + value.flatMap {
    case '"' => "\\\""
    case '\\' => "\\\\"
    case c if c < ' ' => f"\\u${c.toInt}%04x"
    case c => c.toString
  } + "\""

  private def obj(fields: (String, String)*): String =
    fields.map { case (key, value) => quoted(key) + ":" + value }.mkString("{", ",", "}")

  private def array(values: Iterable[String]): String = values.mkString("[", ",", "]")
  private def amount(value: BigDecimal): String = quoted(value.bigDecimal.toPlainString)
  private def searchText(value: String): String =
    value.toLowerCase(Locale.ROOT).replace('_', ' ').trim

  private def csv[A](path: Path)(read: CSVRecord => A): Vector[A] = {
    val parser = CSVParser.parse(path.toFile, UTF_8, CSVFormat.RFC4180.withFirstRecordAsHeader())
    try parser.iterator.asScala.map(read).toVector
    finally parser.close()
  }

  private case class Evidence(partition: String, line: Long, party: String, year: Int,
                              event: String, agency: String, commodity: String, fund: String,
                              contract: String, value: BigDecimal, count: Long, currency: String) {
    def json: String = obj(
      "partition" -> quoted(partition), "record" -> line.toString, "party" -> quoted(party),
      "year" -> year.toString, "event" -> quoted(event), "agency" -> quoted(agency),
      "commodity" -> quoted(commodity), "fund" -> quoted(fund), "contract" -> quoted(contract),
      "amount" -> amount(value), "sourceRows" -> count.toString
    )
  }

  private class Fixture(root: Path) {
    require(Files.size(root.resolve("reporting_partitions.tsv")) <= 4096, "Partition catalog exceeds fixture limit")
    require(new String(Files.readAllBytes(root.resolve("REPORT_COMPLETE")), UTF_8).trim == "PASS",
      "Fixture requires a passing report receipt")
    private val partitions = Files.readAllLines(root.resolve("reporting_partitions.tsv"), UTF_8).asScala.toVector.map { row =>
      val fields = row.split("\t", -1)
      require(fields.length == 2 && fields(0).matches("[0-9]+") && fields(1) == s"partitions/${fields(0)}",
        "Unexpected partition catalog entry")
      fields(0) -> root.resolve(fields(1))
    }
    require(partitions.nonEmpty && partitions.size <= 16 && partitions.map(_._1).distinct.size == partitions.size,
      "Expected 1–16 distinct fixture partitions")
    private val files = partitions.flatMap { case (_, dir) =>
      Vector("aim_tuples.csv", "aim_residuals.csv", "relationships.csv").map(dir.resolve(_))
    }
    require(files.map(Files.size(_)).sum <= 32L * 1024 * 1024, "CSV inputs exceed the 32 MiB prototype limit")

    private val tuples = partitions.flatMap { case (_, dir) =>
      csv(dir.resolve("aim_tuples.csv")) { row =>
        TupleObservation(row.get("vendor_id"), row.get("fiscal_year").toInt, row.get("event"),
          row.get("agency_name"), row.get("nigp_code"), row.get("nigp_class"), BigDecimal(row.get("total_amount")))
      }
    }
    private val residuals = partitions.flatMap { case (_, dir) =>
      csv(dir.resolve("aim_residuals.csv")) { row =>
        (row.get("vendor_id"), row.get("fiscal_year").toInt) -> BigDecimal(row.get("residual"))
      }
    }.toMap
    private val observations = MilmResidualJoin.annotate(tuples, residuals)
    private val index = new Index(tuples.groupBy(o => (o.nigpClass, o.event, o.agencyName)).map {
      case (key @ (cls, event, agency), rows) =>
        key -> CellDistribution(cls, event, agency, rows.size, rows.map(_.amount).sorted)
    })
    private val evidence = partitions.flatMap { case (id, dir) =>
      csv(dir.resolve("relationships.csv")) { row =>
        Evidence(id, row.getRecordNumber, row.get("vendor_id"), row.get("fiscal_year").toInt,
          row.get("event"), row.get("agency_description"), row.get("commodity"), row.get("fund"),
          row.get("contract_id"), BigDecimal(row.get("amount")), row.get("rows").toLong, row.get("currency"))
      }
    }.filter(_.value >= 0)
    require(evidence.nonEmpty && evidence.forall(_.currency == "USD"), "This prototype requires USD evidence")

    private case class Related(dimension: String, value: String, total: BigDecimal)

    private def related(current: Map[String, String]): Vector[Related] = {
      if (!current.contains("party")) return Vector.empty
      dimensions.filter { case (name, _) => name != "party" && current.contains(name) }
        .flatMap { case (name, dimension) =>
          val scope = BoundContext(dimensions.collect {
            case (key, dim) if key != name && current.contains(key) => dim -> current(key)
          }.toMap)
          observations.iterator.filter(scope.matches).toVector.groupBy(context.valueOf(dimension, _))
            .iterator.collect {
              case (value, rows) if value.nonEmpty && value != current(name) =>
                Related(name, value, rows.map(_.amount).sum)
            }.toVector.sortBy(row => (-row.total, row.value)).take(2)
        }
    }

    private def discovery(current: Map[String, String]): Vector[String] = {
      if (!current.contains("event")) return Vector.empty
      def select(filters: Map[String, String]): Vector[TupleObservation] = {
        val scope = BoundContext(dimensions.collect { case (name, dim) if filters.contains(name) => dim -> filters(name) }.toMap)
        observations.filter(scope.matches)
      }
      val active = select(current)
      if (active.isEmpty) return Vector.empty

      def answer(label: String, value: BigDecimal): String = obj("label" -> quoted(label), "amount" -> amount(value))
      def question(kind: String, dimension: String, text: String, reason: String,
                   support: Int, rows: Vector[String]): String =
        obj("kind" -> quoted(kind), "dimension" -> quoted(dimension), "question" -> quoted(text),
          "reason" -> quoted(reason), "support" -> support.toString, "rows" -> array(rows))

      val breakdown = dimensions.filterNot { case (name, _) => current.contains(name) }.flatMap { case (name, dim) =>
        val splits = active.groupBy(context.valueOf(dim, _)).toVector
          .filter(_._1.nonEmpty).map { case (value, rows) => value -> rows.map(_.amount).sum }
          .sortBy { case (value, total) => (-total, value) }
        if (splits.size < 2) None
        else Some(question("Break down", name, s"Which ${dimensionName(name)} values contribute most?",
          s"${splits.size} values vary within your current labels. The breakdown reveals concentration.",
          active.size, splits.take(5).map { case (value, total) => answer(value, total) }))
      }.take(1)

      val compare = related(current).headOption.map { row =>
        question("Compare", row.dimension,
          s"How does the current total compare with ${dimensionName(row.dimension)} ${row.value}?",
          "Hold the other labels fixed and change one dimension.", active.size,
          Vector(answer(current(row.dimension), active.map(_.amount).sum), answer(row.value, row.total)))
      }

      val benchmark = current.get("party").flatMap { _ =>
        val history = select(current - "year")
        val driver = active.maxBy(index.score(_).residualFailureScore)
        val position = history.indexOf(driver)
        val peers = if (position >= 0) history.patch(position, Nil, 1) else history
        if (peers.size < 2) None
        else {
          val middle = peers.map(_.amount).sorted
          val median = (middle((middle.size - 1) / 2) + middle(middle.size / 2)) / 2
          Some(question("Change reference group", "party", "Is the unusual amount large for this party's own history?",
            "Compare the highest-scoring tuple with the other tuples for this party under the same labels, across retained years.",
            peers.size, Vector(answer("Highest-scoring tuple", driver.amount), answer("Median of other party tuples", median))))
        }
      }

      val keys = active.iterator.map(o => (o.vendorId, o.fiscalYear, o.event, o.agencyName, o.nigpCode)).toSet
      val supported = evidence.filter(e => keys((e.party, e.year, e.event, e.agency, e.commodity)))
      val trace = if (supported.isEmpty) None else Some(question("Trace evidence", "",
        "Which supporting relationships account for the largest amounts?",
        "Inspect the largest contributing rows with their partition and record references.", supported.size, Vector.empty))

      Vector(trace, benchmark, compare).flatten ++ breakdown
    }

    private def dimensionName(name: String): String = name match {
      case "year" => "fiscal year"
      case "commodity" => "commodity code"
      case "class" => "commodity class"
      case "party" => "party"
      case other => other
    }

    private def priorSteps(serialized: String): Vector[(Int, String)] = {
      import MilmLanguage.fieldsOf
      import scala.util.parsing.json.JSON
      val entries = JSON.parseFull(serialized).collect { case items: List[_] => items }.getOrElse(Nil)
      entries.take(8).map(fieldsOf).flatMap { entry =>
        val scope = fieldsOf(entry.getOrElse("scope", Map.empty)).collect {
          case (name, value: String) if MilmLanguage.fields.contains(name) => name -> value
        }
        val context = BoundContext(dimensions.collect {
          case (key, dimension) if scope.contains(key) => dimension -> scope(key)
        }.toMap)
        val selected = observations.filter(context.matches)
        for {
          id <- entry.get("id").collect { case value: Double if value.isValidInt && value > 0 => value.toInt }
          if scope.contains("event") && selected.nonEmpty
        } yield {
          val kind = entry.get("kind").collect { case value: String => value }
          val dimension = entry.get("dimension").collect { case value: String => value }
          val finding = kind.toVector.flatMap { name =>
            discovery(scope).find(answer => JSON.parseFull(answer).map(fieldsOf).exists(row =>
              row.get("kind").contains(name) && row.get("dimension") == dimension))
          }.mkString(" ")
          id -> (s"Step $id: confirmed scope ${scope.toVector.sorted.mkString(", ")}; " +
            s"total USD ${selected.map(_.amount).sum}, ${selected.size} tuples. $finding")
        }
      }.toVector
    }

    def interpret(params: Map[String, String], key: String, model: String): String = {
      val current = params.filter { case (name, _) => MilmLanguage.fields.contains(name) }
      val catalog = dimensions.map { case (name, dim) =>
        val values = observations.iterator.map(context.valueOf(dim, _)).filter(_.nonEmpty).toSet.toVector.sorted
        s"$name: " + (if (values.size <= 30) values.mkString(", ") else s"${values.size} distinct labels")
      }.mkString("\n")
      val suggestion = for {
        name <- params.get("suggestedDimension")
        dimension <- dimensions.collectFirst { case (key, dim) if key == name => dim }
        value <- params.get("suggestedValue")
        if !current.contains(name)
        confirmed = BoundContext(dimensions.flatMap { case (key, dim) => current.get(key).map(dim -> _) }.toMap)
        selected = observations.filter(confirmed.bind(dimension, value).matches)
        if selected.nonEmpty
        driver = selected.iterator.map(index.score).maxBy(_.residualFailureScore)
      } yield s"\nVerified residual-failure suggestion in current scope: $name=$value. Slice total USD ${selected.map(_.amount).sum}, " +
        s"${selected.size} tuples. Driving tuple USD ${driver.obs.amount}, fixture comparison median USD ${driver.cellMedian} " +
        s"for the same event, agency and commodity class. Amount difference USD ${driver.amountResidual}, " +
        s"accounting residual USD ${driver.obs.residual.abs}, rarity multiplier ${driver.rarityPenalty + 1}, " +
        s"Residual-failure score ${driver.residualFailureScore}. Supporting relationships for this slice can be inspected."
      val steps = priorSteps(params.getOrElse("trail", "[]"))
      val promptContext = "Synthetic Virginia-style CCP fixture only, USD, FY2036 and FY2037, one cutoff. " +
        "Amounts are published debit-side tuples.\n" + catalog +
        "\nCurrent confirmed selections: " + current.toVector.sorted.mkString(", ")+ suggestion.getOrElse("") +
        "\nVerified related slices, changing only the listed dimension: " +
        related(current).map(row => s"${row.dimension}=${row.value}, USD ${row.total}").mkString("; ") +
        "\nPrior Discovery steps for reference only: " + steps.map(_._2).mkString("\n") +
        (if (params.contains("followUp")) "\nThis is a next-step request. Explain what to look at after the current selection or suggested label. Do not repeat a label that is already selected or just restate the supplied suggestion." else "")
      val result = MilmLanguage.interpret(key, model, params("q"), promptContext)
      val suggested = for { name <- params.get("suggestedDimension"); value <- params.get("suggestedValue") }
        yield name -> value
      val unchanged = if (params.contains("followUp")) current ++ suggested else current
      val available = result.choices.map(_.filter { case (name, value) => !current.get(name).contains(value) })
        .filter(proposed => proposed.exists { case (name, value) => !unchanged.get(name).contains(value) })
        .distinct.filter { proposed =>
          val merged = MilmLanguage.applyChoice(current, proposed)
          val combined = BoundContext(dimensions.flatMap { case (name, dim) => merged.get(name).map(dim -> _) }.toMap)
          merged != current && observations.exists(combined.matches)
        }
      val questionScope = if (available.size == 1) MilmLanguage.applyChoice(current, available.head) else current
      obj("explanation" -> quoted(result.explanation),
        "usedHistory" -> array(result.usedHistory.filter(id => steps.exists(_._1 == id)).map(_.toString)),
        "questions" -> array(discovery(questionScope)),
        "questionScope" -> obj(questionScope.toVector.sorted.map { case (name, value) => name -> quoted(value) }: _*),
        "choices" -> array(available.map(choice => obj(choice.toVector.sorted.map {
          case (name, value) => name -> quoted(value)
        }: _*))))
    }

    def response(params: Map[String, String]): String = {
      val bindings = dimensions.flatMap { case (name, dim) => params.get(name).map(dim -> _) }
      val selection = BoundContext(bindings.toMap)
      val active = observations.filter(selection.matches)
      val query = searchText(params.getOrElse("q", ""))
      val tokens = query.split("[^a-z0-9]+").filter(_.nonEmpty).toSet --
        Set("show", "me", "the", "for", "in", "of", "and", "about", "please", "find", "what", "by", "fy")
      val session = bindings.foldLeft(MilmSession.open(index, active)) {
        case (current, (dim, value)) => current.bind(dim, value)
      }
      val ranked = dimensions.collect { case (name, dim) if !selection.isBound(dim) =>
        val groups = active.groupBy(row => context.valueOf(dim, row))
        val candidates = if (query.isEmpty) {
          session.completeWithResidual(dim).filter(_.value.nonEmpty).take(5).map { candidate =>
            val driver = groups(candidate.value).iterator.map(index.score).maxBy(_.residualFailureScore)
            label(name, candidate.value, candidate.observationCount, candidate.totalAmount, Some(driver))
          }
        } else {
          groups.iterator.filter { case (value, _) =>
            val searchable = searchText(value)
            searchable.nonEmpty && (searchable.contains(query) || tokens.exists(t =>
              (t.length >= 2 || tokens.size == 1) && searchable.contains(t)))
          }.toVector.sortBy { case (value, _) => (!searchText(value).startsWith(query), value) }
            .take(5).map { case (value, rows) => label(name, value, rows.size, rows.map(_.amount).sum, None) }
        }
        obj("dimension" -> quoted(name), "labels" -> array(candidates))
      }

      var detail = Vector.empty[Evidence]
      if (params.contains("evidence") && bindings.nonEmpty) {
        val keys = active.map(o => (o.vendorId, o.fiscalYear, o.event, o.agencyName, o.nigpCode)).toSet
        detail = evidence.filter(e => keys.contains((e.party, e.year, e.event, e.agency, e.commodity)))
        if (params.get("evidence").contains("largest")) detail = detail.sortBy(row => (-row.value, row.partition, row.line))
      }
      val total = active.map(_.amount).sum
      val detailTotal = detail.map(_.value).sum
      val metrics = active.groupBy(_.event).toVector.sortBy(_._1).map { case (event, rows) =>
        obj("event" -> quoted(event), "amount" -> amount(rows.map(_.amount).sum), "count" -> rows.size.toString)
      }
      obj("groups" -> array(ranked), "metrics" -> array(metrics), "count" -> active.size.toString,
        "partitionCount" -> partitions.size.toString,
        "questions" -> array(if (query.isEmpty) discovery(params.filter { case (name, _) => MilmLanguage.fields.contains(name) }) else Vector.empty),
        "related" -> array(related(params).map(row => obj("dimension" -> quoted(row.dimension),
          "value" -> quoted(row.value), "amount" -> amount(row.total)))),
        "evidence" -> array(detail.take(40).map(_.json)), "evidenceCount" -> detail.size.toString,
        "detailTotal" -> amount(detailTotal), "ties" -> (detail.nonEmpty && total == detailTotal).toString)
    }

    private def label(dimension: String, value: String, count: Int, total: BigDecimal,
                      driver: Option[TupleAnomalyScore]): String =
      obj("dimension" -> quoted(dimension), "value" -> quoted(value), "count" -> count.toString,
        "amount" -> amount(total), "score" -> driver.map(row => amount(row.residualFailureScore)).getOrElse("null"),
        "driver" -> driver.map { row =>
          obj("tupleAmount" -> amount(row.obs.amount), "median" -> amount(row.cellMedian),
            "distance" -> amount(row.amountResidual), "residual" -> amount(row.obs.residual.abs),
            "rarityMultiplier" -> (row.rarityPenalty + 1).toString)
        }.getOrElse("null"))
  }

  private def parseForm(raw: String): Map[String, String] =
    raw.split("&").filter(_.contains("=")).map { part =>
      val pair = part.split("=", 2)
      URLDecoder.decode(pair(0), "UTF-8") -> URLDecoder.decode(pair(1), "UTF-8")
    }.toMap

  def main(args: Array[String]): Unit = {
    require(args.length == 3, "Usage: MilmLocal <fixture> <web directory> <port>")
    val fixture = new Fixture(Paths.get(args(0)))
    val web = Paths.get(args(1))
    val server = HttpServer.create(new InetSocketAddress("127.0.0.1", args(2).toInt), 0)
    val assets = Map("/" -> ("index.html", "text/html"), "/app.js" -> ("app.js", "text/javascript"),
      "/style.css" -> ("style.css", "text/css")).map { case (url, (file, kind)) =>
      url -> (kind, Files.readAllBytes(web.resolve(file)))
    }
    val apiKey = sys.env.get("OPENAI_API_KEY").filter(_.nonEmpty)
    val model = sys.env.getOrElse("MILM_OPENAI_MODEL", "gpt-6.2-astra")
    server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4))
    server.createContext("/", (exchange: HttpExchange) => {
      def send(status: Int, contentType: String, body: Array[Byte]): Unit = {
        exchange.getResponseHeaders.set("Content-Type", contentType + "; charset=utf-8")
        exchange.getResponseHeaders.set("Cache-Control", "no-store")
        try {
          exchange.sendResponseHeaders(status, body.length.toLong)
          exchange.getResponseBody.write(body)
        } catch {
          case _: IOException =>
            // Live label searches can be canceled before the browser reads the response.
            // The exchange is closed by the handler.
        }
      }
      try {
        val path = exchange.getRequestURI.getPath
        val raw = Option(exchange.getRequestURI.getRawQuery).getOrElse("")
        if (path == "/api/language") {
          val origin = Option(exchange.getRequestHeaders.getFirst("Origin"))
          val expected = s"http://127.0.0.1:${server.getAddress.getPort}"
          val methodOk = exchange.getRequestMethod == "POST" &&
            exchange.getRequestHeaders.getFirst("X-MILM-Request") == "interpret"
          if (!methodOk || !origin.contains(expected)) send(403, "text/plain", "Submit from the local MILM page".getBytes(UTF_8))
          else apiKey match {
            case None => send(503, "text/plain", "Start MILM with OPENAI_API_KEY to ask the model".getBytes(UTF_8))
            case Some(key) =>
              val body = exchange.getRequestBody.readNBytes(12001)
              if (body.length > 12000) send(413, "text/plain", "Question is too long".getBytes(UTF_8))
              else {
                val params = parseForm(new String(body, UTF_8))
                if (params.get("q").forall(_.trim.isEmpty)) send(400, "text/plain", "Enter a question".getBytes(UTF_8))
                else try send(200, "application/json", fixture.interpret(params, key, model).getBytes(UTF_8))
                catch {
                  case error: MilmLanguage.ApiFailure => send(502, "text/plain", error.getMessage.getBytes(UTF_8))
                  case NonFatal(_) => send(502, "text/plain", "The model could not return an interpretation. Check API access and try again.".getBytes(UTF_8))
                }
              }
          }
        } else if (exchange.getRequestMethod != "GET") send(405, "text/plain", "GET required".getBytes(UTF_8))
        else if (raw.length > 3000) send(414, "text/plain", "Selection is too long".getBytes(UTF_8))
        else if (path == "/api/session") {
          val params = parseForm(raw)
          send(200, "application/json", fixture.response(params).getBytes(UTF_8))
        } else assets.get(path) match {
          case Some((kind, bytes)) => send(200, kind, bytes)
          case None => send(404, "text/plain", "Not found".getBytes(UTF_8))
        }
      } catch {
        case NonFatal(error) =>
          System.err.println(error)
          send(500, "text/plain", "Could not read the fixture selection".getBytes(UTF_8))
      } finally exchange.close()
    })
    server.start()
    println(s"MILM discovery at http://127.0.0.1:${server.getAddress.getPort}/")
  }
}
