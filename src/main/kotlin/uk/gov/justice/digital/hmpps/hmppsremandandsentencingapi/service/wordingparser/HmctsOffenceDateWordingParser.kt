package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.wordingparser

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

class HmctsOffenceDateWordingParser(
  val wording: String,
) {

  fun parseOffenceDates(): OffenceDates? {
    val relevantText = wording
      .substringBefore(".")
      .substringBefore(",")
    val dates = datePatterns
      .flatMap { regex -> regex.findAll(relevantText).toList() }
      .sortedBy { it.range.first }
      .mapNotNull { parseDate(it.value) }

    if (dates.isNotEmpty()) {
      return OffenceDates(dates[0], dates.getOrNull(1))
    }
    return null
  }

  private fun parseDate(rawDate: String): LocalDate? {
    val cleaned = rawDate
      .replace(
        Regex("""(\d{1,2})(st|nd|rd|th)"""),
        "$1",
      )
      .replace(" day of ", " ")
      .trim()

    return formatters.firstNotNullOfOrNull { formatter ->
      runCatching {
        LocalDate.parse(cleaned, formatter)
      }.getOrNull()
    }
  }

  companion object {
    private val datePatterns = listOf(
      // 20/11/2026
      Regex("""\b\d{1,2}/\d{1,2}/\d{4}\b"""),

      // 13 Nov 2026
      Regex("""\b\d{1,2}\s+[A-Za-z]{3}\s+\d{4}\b"""),

      // 26th March 2026
      Regex("""\b\d{1,2}(?:st|nd|rd|th)\s+[A-Za-z]+\s+\d{4}\b"""),

      // 5th day of October 2024
      Regex("""\b\d{1,2}(?:st|nd|rd|th)\s+day\s+of\s+[A-Za-z]+\s+\d{4}\b"""),
    )
  }

  private val formatters = listOf(
    DateTimeFormatter.ofPattern("d/M/yyyy"),

    DateTimeFormatterBuilder()
      .parseCaseInsensitive()
      .appendPattern("d MMM yyyy")
      .toFormatter(Locale.UK),

    DateTimeFormatterBuilder()
      .parseCaseInsensitive()
      .appendPattern("d MMMM yyyy")
      .toFormatter(Locale.UK),
  )
}

data class OffenceDates(val startDate: LocalDate, val endDate: LocalDate?)
