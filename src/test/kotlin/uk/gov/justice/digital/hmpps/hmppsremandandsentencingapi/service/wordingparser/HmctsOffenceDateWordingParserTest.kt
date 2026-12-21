package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.wordingparser

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.LocalDate
import java.util.stream.Stream

class HmctsOffenceDateWordingParserTest {

  @ParameterizedTest
  @MethodSource("offenceDateCases")
  fun `should extract offence dates from wording`(
    wording: String,
    expectedDates: OffenceDates,
  ) {
    assertThat(
      HmctsOffenceDateWordingParser(wording)
        .parseOffenceDates(),
    ).isEqualTo(expectedDates)
  }

  @ParameterizedTest
  @MethodSource("invalidOffenceDateCases")
  fun `should return null when offence dates cannot be found`(
    wording: String,
  ) {
    assertThat(
      HmctsOffenceDateWordingParser(wording)
        .parseOffenceDates(),
    ).isNull()
  }

  companion object {

    @JvmStatic
    fun offenceDateCases(): Stream<Arguments> = Stream.of(
      Arguments.of(
        "On 20/11/2026 at ISAMBARD BRUNEL ROAD, PORTSMOUTH",
        OffenceDates(
          LocalDate.of(2026, 11, 20),
          null,
        ),
      ),
      Arguments.of(
        "Between 18/04/2026 and 18/09/2026 at GILLINGHAM pursued a course of conduct",
        OffenceDates(
          LocalDate.of(2026, 4, 18),
          LocalDate.of(2026, 9, 18),
        ),
      ),
      Arguments.of(
        "Between the 9th day of February 2024 and the 6th day of September 2024 was concerned in the supplying",
        OffenceDates(
          LocalDate.of(2024, 2, 9),
          LocalDate.of(2024, 9, 6),
        ),
      ),
      Arguments.of(
        "On or in 13 Nov 2026 at within the Jurisdiction of the CCC",
        OffenceDates(
          LocalDate.of(2026, 11, 13),
          null,
        ),
      ),
      Arguments.of(
        "On 26th March 2026 at Aylesbury, having entered as a trespasser",
        OffenceDates(
          LocalDate.of(2026, 3, 26),
          null,
        ),
      ),
      Arguments.of(
        "On the 5th day of October 2024 attempted to murder Billy Bob.",
        OffenceDates(
          LocalDate.of(2024, 10, 5),
          null,
        ),
      ),
      Arguments.of(
        "Between the 1st day of November 2025 and 13th October 2026 at Bristol",
        OffenceDates(
          LocalDate.of(2025, 11, 1),
          LocalDate.of(2026, 10, 13),
        ),
      ),
      Arguments.of(
        "Between 01/01/2023 and 27/06/2026 at Kent repeatedly or continuously engaged in behaviour",
        OffenceDates(
          LocalDate.of(2023, 1, 1),
          LocalDate.of(2026, 6, 27),
        ),
      ),
      Arguments.of(
        "On or in 12 Nov 2026 at within the Jurisdiction of the CCC having been arrested by a constable for breaking  a bail condition, namely tagged curfew unavailable for installation, being a person released on 16/11/2026 by Cambridge Crown Court being under a duty to surrender into the custody of a court.",
        OffenceDates(
          LocalDate.of(2026, 11, 12),
          null,
        ),
      ),
    )

    @JvmStatic
    fun invalidOffenceDateCases(): Stream<String> = Stream.of(
      "",
      "No offence date is recorded",
      "At Bristol the defendant committed an offence",
      "Sometime during the year",
      "On a date unknown",
      "The offence occurred recently",
    )
  }
}
