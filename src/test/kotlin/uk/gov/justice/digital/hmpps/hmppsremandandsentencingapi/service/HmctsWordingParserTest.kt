package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.math.BigDecimal
import java.util.stream.Stream

class HmctsWordingParserTest {

  @ParameterizedTest
  @MethodSource("offenceCodeCases")
  fun `should extract offence code from wording`(
    wording: String,
    expectedOffenceCode: String,
  ) {
    assertThat(
      HmctsWordingParser(wording).parseSuspendedSentenceOffenceCode(),
    ).isEqualTo(expectedOffenceCode)
  }

  @ParameterizedTest
  @MethodSource("invalidCases")
  fun `should return null when offence code cannot be found`(wording: String) {
    assertThat(
      HmctsWordingParser(wording).parseSuspendedSentenceOffenceCode(),
    ).isNull()
  }

  @ParameterizedTest
  @MethodSource("monetaryValueCases")
  fun `should extract monetary value from wording`(
    wording: String,
    expectedValue: BigDecimal,
  ) {
    assertThat(
      HmctsWordingParser(wording).parseMonetaryValue(),
    ).isEqualByComparingTo(expectedValue)
  }

  @ParameterizedTest
  @MethodSource("invalidMonetaryValueCases")
  fun `should return null when monetary value cannot be found`(wording: String) {
    assertThat(
      HmctsWordingParser(wording).parseMonetaryValue(),
    ).isNull()
  }

  companion object {
    @JvmStatic
    fun offenceCodeCases(): Stream<Arguments> = Stream.of(
      Arguments.of(
        "Activation of a suspended sentence order. Original CaseURN: 46XY1096323, Original code : MD71530, Original details: On 02/02/2023",
        "MD71530",
      ),
      Arguments.of(
        "Activation of a suspended sentence order. Original CaseURN: 47CC0742326, Original code : TH68010,",
        "TH68010",
      ),
      Arguments.of(
        "Activation of a suspended sentence order. Original code : OF61102,",
        "OF61102",
      ),
    )

    @JvmStatic
    fun invalidCases(): Stream<String> = Stream.of(
      "",
      "Activation of a suspended sentence order.",
      "Original code : INVALID",
      "Original Code : MD71530",
    )

    @JvmStatic
    fun monetaryValueCases(): Stream<Arguments> = Stream.of(
      Arguments.of(
        "The goods were to the value of £123.45",
        BigDecimal("123.45"),
      ),
      Arguments.of(
        "Property valued at GBP 250.00",
        BigDecimal("250.00"),
      ),
      Arguments.of(
        "Items amounting to Â£1,234.56",
        BigDecimal("1234.56"),
      ),
      Arguments.of(
        "The defendant caused damage worth 99.99",
        BigDecimal("99.99"),
      ),
      Arguments.of(
        "£50.00 worth of stolen goods",
        BigDecimal("50.00"),
      ),
      Arguments.of(
        "Goods with a value 75.00",
        BigDecimal("75.00"),
      ),
      Arguments.of(
        "Property with a total of GBP 500.00",
        BigDecimal("500.00"),
      ),
      Arguments.of(
        "Items totalling 1000.00",
        BigDecimal("1000.00"),
      ),
      Arguments.of(
        "Goods with a price of £19.99",
        BigDecimal("19.99"),
      ),
      Arguments.of(
        "Goods with a price of £19.9",
        BigDecimal("19.90"),
      ),
    )

    @JvmStatic
    fun invalidMonetaryValueCases(): Stream<String> = Stream.of(
      "",
      "The goods were valuable",
      "The value is unknown",
      "Worth mentioning",
      "Price of something",
      "Amounting to nothing",
      "The value of GBP",
      "Worth £",
    )
  }
}
