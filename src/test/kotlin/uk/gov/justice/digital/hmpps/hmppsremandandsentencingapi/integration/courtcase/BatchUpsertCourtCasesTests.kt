package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.courtcase

import com.fasterxml.jackson.databind.node.ObjectNode
import org.assertj.core.api.Assertions
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.event.HmppsMessage
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import java.time.LocalDate
import java.util.UUID

class BatchUpsertCourtCasesTests : IntegrationTestBase() {

  @Test
  fun `create a new appearance in existing court case and whole new court case with a new court appearance`() {
    val sentencedAppearance = DpsDataCreator.dpsCreateCourtAppearance(appearanceDate = LocalDate.now().minusMonths(1), nextCourtAppearance = null)
    val (existingCourtCaseUuid, existingCourtCase) = createCourtCase(DpsDataCreator.dpsCreateCourtCase(appearances = listOf(sentencedAppearance)))
    val existingCharge = existingCourtCase.appearances.first().charges.first()
    val appealCharge = existingCharge.copy(sentence = null, outcomeUuid = UUID.fromString("019daf9f-942d-7be3-b3f0-f4620bb7a8c8"))
    val appealCourtAppearance = DpsDataCreator.dpsCreateCourtAppearance(outcomeUuid = UUID.fromString("019daf9f-942d-72fe-bc0a-2d504d86a942"), nextCourtAppearance = null, charges = listOf(appealCharge))
    val remandCourtAppearance = DpsDataCreator.dpsCreateNonSentencedCourtAppearance(nextCourtAppearance = null)
    val existingBatchCourtCase = DpsDataCreator.batchUpsertCourtCase(prisonerId = existingCourtCase.prisonerId, prisonId = existingCourtCase.prisonId, courtCaseUuid = existingCourtCaseUuid, appearances = listOf(appealCourtAppearance))
    val newBatchCourtCase = DpsDataCreator.batchUpsertCourtCase(prisonerId = existingCourtCase.prisonerId, prisonId = existingCourtCase.prisonId, appearances = listOf(remandCourtAppearance))
    val batchCourtCases = DpsDataCreator.batchUpsertCourtCases(courtCases = listOf(existingBatchCourtCase, newBatchCourtCase))
    webTestClient
      .put()
      .uri("/court-case/batch")
      .bodyValue(batchCourtCases)
      .headers {
        it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI"))
        it.contentType = MediaType.APPLICATION_JSON
      }
      .exchange()
      .expectStatus()
      .isNoContent

    val messages = getMessages(8)
    Assertions.assertThat(messages).allMatch { it.additionalInformation.get("source").asText() == "DPS" }

    assertEventsEmitted(messages, existingCourtCaseUuid, appealCourtAppearance.appearanceUuid.toString(), "court-case.updated")
    assertEventsEmitted(messages, newBatchCourtCase.courtCaseUuid, remandCourtAppearance.appearanceUuid.toString(), "court-case.inserted")

    webTestClient
      .get()
      .uri {
        it.path("/court-case/paged/search")
          .queryParam("prisonerId", existingCourtCase.prisonerId)
          .build()
      }
      .headers {
        it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI"))
      }
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("$.content[?(@.courtCaseUuid == '$existingCourtCaseUuid')].latestCourtAppearance.charges[?(@.chargeUuid == '${existingCharge.chargeUuid}')].outcome.outcomeUuid")
      .isEqualTo(appealCharge.outcomeUuid.toString())
      .jsonPath("$.content[?(@.courtCaseUuid == '${newBatchCourtCase.courtCaseUuid}')]")
      .exists()
      .jsonPath("$.content[?(@.courtCaseUuid == '${newBatchCourtCase.courtCaseUuid}')].latestCourtAppearance.appearanceUuid")
      .isEqualTo(remandCourtAppearance.appearanceUuid.toString())
  }

  private fun assertEventsEmitted(messages: List<HmppsMessage<ObjectNode>>, courtCaseUuid: String, courtAppearanceUuid: String, courtCaseEventType: String) {
    Assertions.assertThat(messages).anyMatch { message -> message.eventType == courtCaseEventType && message.additionalInformation.get("courtCaseId").asText() == courtCaseUuid }
    Assertions.assertThat(messages).anyMatch { message -> message.eventType == "court-appearance.inserted" && message.additionalInformation.get("courtCaseId").asText() == courtCaseUuid && message.additionalInformation.get("courtAppearanceId").asText() == courtAppearanceUuid }
  }

  @Test
  fun `cannot edit prisoner id of a court case`() {
    val (existingCourtCaseUuid, existingCourtCase) = createCourtCase()
    val existingBatchCourtCase = DpsDataCreator.batchUpsertCourtCase(prisonerId = "ADIFFERENTPRISONERID", prisonId = existingCourtCase.prisonId, courtCaseUuid = existingCourtCaseUuid)
    val batchCourtCases = DpsDataCreator.batchUpsertCourtCases(courtCases = listOf(existingBatchCourtCase))
    webTestClient
      .put()
      .uri("/court-case/batch")
      .bodyValue(batchCourtCases)
      .headers {
        it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI"))
        it.contentType = MediaType.APPLICATION_JSON
      }
      .exchange()
      .expectStatus()
      .isBadRequest
  }

  @Test
  fun `no token results in unauthorized`() {
    val batchCourtCases = DpsDataCreator.batchUpsertCourtCases()
    webTestClient
      .put()
      .uri("/court-case/batch")
      .bodyValue(batchCourtCases)
      .headers {
        it.contentType = MediaType.APPLICATION_JSON
      }
      .exchange()
      .expectStatus()
      .isUnauthorized
  }

  @Test
  fun `token with incorrect role is forbidden`() {
    val batchCourtCases = DpsDataCreator.batchUpsertCourtCases()
    webTestClient
      .put()
      .uri("/court-case/batch")
      .bodyValue(batchCourtCases)
      .headers {
        it.authToken(roles = listOf("ROLE_OTHER_FUNCTION"))
        it.contentType = MediaType.APPLICATION_JSON
      }
      .exchange()
      .expectStatus()
      .isForbidden
  }
}
