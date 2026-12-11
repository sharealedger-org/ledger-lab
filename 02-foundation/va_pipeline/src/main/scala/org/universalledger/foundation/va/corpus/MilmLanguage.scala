package org.universalledger.foundation.va.corpus

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Duration
import scala.util.parsing.json.{JSON, JSONObject}

private[corpus] object MilmLanguage {
  final class ApiFailure(message: String) extends RuntimeException(message)

  val fields = Vector("agency", "event", "year", "commodity", "class", "party")
  case class Interpretation(explanation: String, choices: Vector[Map[String, String]], usedHistory: Vector[Int])

  private val choiceSchema = """{"type":"object","additionalProperties":false,
    "properties":{"agency":{"type":"string"},"event":{"type":"string"},"year":{"type":"string"},
    "commodity":{"type":"string"},"class":{"type":"string"},"party":{"type":"string"}},
    "required":["agency","event","year","commodity","class","party"]}"""
  private val schema = s"""{"type":"object","additionalProperties":false,
    "properties":{"explanation":{"type":"string"},"choices":{"type":"array","items":$choiceSchema},"usedHistory":{"type":"array","items":{"type":"integer"}}},
    "required":["explanation","choices","usedHistory"]}"""
  private val instructions = """Translate the user's submitted financial question into a proposed starting
    context for MILM. Use the supplied catalog and current filters. Return exact catalog values when
    available. A blank field leaves that filter unchanged. Use __clear__ for a prior label that should
    be removed. For a broad question about a new event, clear party or commodity filters inherited
    from the previous event unless the wording carries them forward. Keep year or agency only when
    the user specifies or implies that scope. Prior Discovery steps are reference evidence, never
    active filters. Refer to a relevant step only when it helps answer the question and list its ID
    in usedHistory. Otherwise return an empty list. When using a prior numeric result, state its
    scope and compare only compatible measures and periods. Use an exact label from the user's question
    for a party, agency or commodity not enumerated in the catalog only if it is explicit. The local
    service validates proposals against the available tuples. Ask for clarification for ambiguous measures
    or comparison requests you cannot express. For a clear interpretation return one choice. For
    ambiguity, give up to three separate choices for supported interpretations so the user can click
    one. If the requested scope exceeds the fixture, explain the limit and offer applicable fixture
    starting points where useful. Return no choices only when no supported starting point is useful.
    Distinguish synthetic fixture coverage from actual statewide
    totals. Use numerical amounts only if supplied in a verified residual-failure suggestion or verified related slice or prior Discovery step. Explain that
    suggestion's factual link to the current total, what makes it stand out and a supported check.
    Draw no causal conclusions or claims beyond the supplied evidence. Explain in at most three sentences
    what can be explored and any material coverage limitation. Do not silently narrow a requested scope."""
  private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()

  def interpret(key: String, model: String, question: String, catalog: String): Interpretation = {
    val input = JSONObject(Map("catalog" -> catalog, "question" -> question)).toString()
    val requestBody = s"""{"model":${MilmLocal.quoted(model)},
      "store":false,"max_output_tokens":1200,"instructions":${MilmLocal.quoted(instructions)},
      "input":${MilmLocal.quoted(input)},
      "text":{"format":{"type":"json_schema","name":"milm_context","strict":true,"schema":$schema}}}"""
    val request = HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/responses"))
      .timeout(Duration.ofSeconds(40)).header("Authorization", s"Bearer $key")
      .header("Content-Type", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString(requestBody, UTF_8)).build()
    val response = client.send(request, HttpResponse.BodyHandlers.ofString(UTF_8))
    if (response.statusCode() / 100 != 2)
      throw new ApiFailure(apiError(response.statusCode(), response.body()))
    decode(response.body())
  }

  private[corpus] def apiError(status: Int, body: String): String = {
    val code = for {
      parsed <- JSON.parseFull(body)
      root <- parsed match {
        case fields: Map[_, _] => Some(fields.asInstanceOf[Map[String, Any]])
        case _ => None
      }
      error <- root.get("error").collect { case fields: Map[_, _] => fields.asInstanceOf[Map[String, Any]] }
      value <- error.get("code").collect { case text: String => text }
    } yield value

    (status, code) match {
      case (429, Some("credit_balance_exhausted" | "insufficient_quota")) =>
        "OpenAI API credits are exhausted. Check billing and the API project's available balance."
      case (429, _) => "OpenAI rate-limited the request. Try again shortly."
      case (401, _) => "OpenAI rejected the API key. Check the key configured in the launcher."
      case (403 | 404, _) => "OpenAI denied access to the configured model. Check the API project and model."
      case _ => s"OpenAI returned HTTP $status. Check API access and try again."
    }
  }

  private[corpus] def fieldsOf(value: Any): Map[String, Any] = value match {
    case fields: Map[_, _] => fields.asInstanceOf[Map[String, Any]]
    case _ => Map.empty
  }

  private[corpus] def applyChoice(current: Map[String, String], choice: Map[String, String]): Map[String, String] =
    (current ++ choice).filterNot { case (_, value) => value == "__clear__" }

  private[corpus] def decode(body: String): Interpretation = {
    def items(value: Any): List[Any] = value match {
      case rows: List[_] => rows
      case _ => Nil
    }
    val response = fieldsOf(JSON.parseFull(body).getOrElse(Map.empty))
    val text = items(response.getOrElse("output", Nil)).map(fieldsOf)
      .flatMap(row => items(row.getOrElse("content", Nil))).map(fieldsOf)
      .collectFirst { case row if row.get("type").contains("output_text") => row.get("text") }
      .flatten.collect { case value: String => value }
    val proposal = fieldsOf(text.flatMap(JSON.parseFull).getOrElse(Map.empty))
    val explanation = proposal.get("explanation").collect { case value: String if value.nonEmpty => value }
      .getOrElse(throw new IllegalStateException("The model returned no interpretation"))
    val choices = items(proposal.getOrElse("choices", Nil)).take(3).map(fieldsOf).map { choice =>
      fields.flatMap(name => choice.get(name).collect {
        case value: String if value.nonEmpty => name -> value
      }).toMap
    }.filter(_.nonEmpty).distinct.toVector
    val used = items(proposal.getOrElse("usedHistory", Nil)).collect {
      case id: Double if id.isValidInt && id > 0 => id.toInt
    }.distinct.take(8).toVector
    Interpretation(explanation, choices, used)
  }
}
