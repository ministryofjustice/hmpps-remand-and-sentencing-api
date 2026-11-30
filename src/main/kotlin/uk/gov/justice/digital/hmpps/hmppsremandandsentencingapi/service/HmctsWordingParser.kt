package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service

import java.math.BigDecimal

class HmctsWordingParser(
  val wording: String,
) {

  fun parseSuspendedSentenceOffenceCode(): String? = SUSPENDED_SENTENCE_OFFENCE_CODE_REGEX.find(wording)?.groupValues?.get(1)
  fun parseMonetaryValue(): BigDecimal? = MONEY_REGEX.find(wording)
    ?.groupValues
    ?.drop(1)
    ?.firstOrNull { it.isNotBlank() }
    ?.replace(",", "")
    ?.toBigDecimalOrNull()

  companion object {
    val SUSPENDED_SENTENCE_OFFENCE_CODE_REGEX = Regex("""Original code\s*:\s*([A-Z]{2}\d+)""")
    private const val MONEY =
      """(?:GBP\s*|£\s*|Â£\s*)?(\d+(?:,\d{3})*(?:\.\d{1,2})?)(?!\d|[.,]\d)"""

    private val MONEY_REGEX = Regex(
      """
            (?ix)
            (?:
                value\s+of\s+$MONEY |
                valued\s+at\s+$MONEY |
                worth\s+$MONEY |
                amounting\s+to\s+$MONEY |
                value\s+$MONEY |
                total\s+of\s+$MONEY |
                totalling\s+$MONEY |
                price\s+of\s+$MONEY |
                $MONEY\s+worth
            )
      """.trimIndent().replace("\n", ""),
    )
  }
}
