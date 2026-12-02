package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.person

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.assertj.core.api.Assertions
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.config.HmppsRemandAndSentencingApiExceptionHandler
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import java.time.format.DateTimeFormatter

class GetPersonNextCourtAppearanceTests : IntegrationTestBase() {

  @Test
  fun `get person next court appearance`() {
    val (_, createdCourtCase) = createCourtCase()
    val courtAppearance = createdCourtCase.appearances.first()
    val nextCourtAppearance = courtAppearance.nextCourtAppearance!!
    webTestClient.get()
      .uri("/person/${createdCourtCase.prisonerId}/next-court-appearance")
      .headers { it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__COURT_APPEARANCE__RO")) }
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("$.caseReference")
      .isEqualTo(courtAppearance.courtCaseReference!!)
      .jsonPath("$.courtCode")
      .isEqualTo(nextCourtAppearance.courtCode)
      .jsonPath("$.appearanceType.appearanceTypeUuid")
      .isEqualTo(nextCourtAppearance.appearanceTypeUuid.toString())
      .jsonPath("$.courtAppearanceSubType.appearanceSubtypeUuid")
      .isEqualTo(nextCourtAppearance.courtAppearanceSubtypeUuid.toString())
      .jsonPath("$.dateTime")
      .isEqualTo(nextCourtAppearance.appearanceDate.atTime(nextCourtAppearance.appearanceTime).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
  }

  @Test
  fun `return 404 when there are no next court appearances in the future`() {
    val exceptionHandlerLogger = LoggerFactory.getLogger(HmppsRemandAndSentencingApiExceptionHandler::class.java) as ch.qos.logback.classic.Logger
    val logAppender = ListAppender<ILoggingEvent>().apply { start() }
    exceptionHandlerLogger.addAppender(logAppender)
    val (_, createdCourtCase) = createCourtCase(
      createCourtCase = DpsDataCreator.dpsCreateCourtCase(
        appearances = listOf(
          DpsDataCreator.dpsCreateNonSentencedCourtAppearance(nextCourtAppearance = null),
        ),
      ),
    )
    webTestClient.get()
      .uri("/person/${createdCourtCase.prisonerId}/next-court-appearance")
      .headers { it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__COURT_APPEARANCE__RO")) }
      .exchange()
      .expectStatus()
      .isNotFound

    Assertions.assertThat(logAppender.list)
      .anyMatch { it.level == Level.WARN && it.message.contains("Entity not found exception:") }
    Assertions.assertThat(logAppender.list)
      .noneMatch { it.level == Level.ERROR }
    exceptionHandlerLogger.detachAppender(logAppender)
  }

  @Test
  fun `no token results in unauthorized`() {
    val (_, createdCourtCase) = createCourtCase()
    webTestClient.get()
      .uri("/person/${createdCourtCase.prisonerId}/next-court-appearance")
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `token with incorrect role is forbidden`() {
    val (_, createdCourtCase) = createCourtCase()
    webTestClient.get()
      .uri("/person/${createdCourtCase.prisonerId}/next-court-appearance")
      .headers {
        it.authToken(roles = listOf("ROLE_OTHER_FUNCTION"))
      }
      .exchange()
      .expectStatus()
      .isForbidden
  }
}
