package org.universalledger.foundation.va.corpus

import org.scalatest.funsuite.AnyFunSuite

class MilmLanguageSpec extends AnyFunSuite {
  test("reads a proposed context from a Responses API message after a reasoning item") {
    val response = """{"output":[{"type":"reasoning"},{"type":"message","content":[
      {"type":"output_text","text":"{\"explanation\":\"The fixture contains synthetic receipts.\",\"choices\":[{\"event\":\"REVENUE_RECEIPT\",\"year\":\"\",\"unknown\":\"ignored\"},{\"event\":\"TAX_SETTLEMENT\"},{}]}"}
    ]}]}"""
    val interpretation = MilmLanguage.decode(response)
    assert(interpretation.explanation == "The fixture contains synthetic receipts.")
    assert(interpretation.choices == Vector(Map("event" -> "REVENUE_RECEIPT"), Map("event" -> "TAX_SETTLEMENT")))
  }

  test("a refused response does not produce an applicable context") {
    intercept[IllegalStateException] {
      MilmLanguage.decode("""{"output":[{"type":"message","content":[{"type":"refusal","refusal":"Unavailable"}]}]}""")
    }
  }
  test("exhausted credits and ordinary rate limits have different messages") {
    val exhausted = """{"error":{"code":"credit_balance_exhausted","message":"provider detail"}}"""
    assert(MilmLanguage.apiError(429, exhausted).contains("credits are exhausted"))
    assert(!MilmLanguage.apiError(429, exhausted).contains("provider detail"))
    assert(MilmLanguage.apiError(429, """{"error":{"code":"rate_limit_exceeded"}}""").contains("rate-limited"))
  }
  test("changing topics can drop an old party while retaining the comparison year") {
    val current = Map("event" -> "REVENUE_RECEIPT", "year" -> "2036", "party" -> "v1")
    val next = MilmLanguage.applyChoice(current, Map("event" -> "EXPENSE_PAYMENT", "party" -> "__clear__"))
    assert(next == Map("event" -> "EXPENSE_PAYMENT", "year" -> "2036"))
  }

  test("decodes cited history steps separately from proposed filters") {
    val response = """{"output":[{"type":"message","content":[
      {"type":"output_text","text":"{\"explanation\":\"Compare with step 1.\",\"choices\":[],\"usedHistory\":[1,1,2]}"}
    ]}]}"""
    val interpretation = MilmLanguage.decode(response)
    assert(interpretation.usedHistory == Vector(1, 2))
    assert(interpretation.choices.isEmpty)
  }
}
