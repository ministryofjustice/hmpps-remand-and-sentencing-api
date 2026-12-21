package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.courtcase

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.AppealOutcome
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.dpsCreateCharge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.dpsCreateCourtAppearance
import java.util.UUID

class HasSentenceVariedChargeOutcomeTests : IntegrationTestBase() {

  @Test
  fun `should return true when multiple hearings same charge has one hearing charge set to sentence varied outcome`() {
    val createdCase = arrange("APPEAL", AppealOutcome.SENTENCE_VARIED.outcomeUuid)

    actAssert(createdCase, true)
  }

  @Test
  fun `should return false when multiple hearings same charge has one hearing not set to APPEAL`() {
    val createdCase = arrange("SENTENCING", AppealOutcome.SENTENCE_VARIED.outcomeUuid)

    actAssert(createdCase, false)
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(
    strings = [
      "019dab54-5e29-717a-ba48-1d6017b69af0",
      "019dabb4-c632-7789-b18a-63915157510c",
      "019daf9f-942d-7be3-b3f0-f4620bb7a8c8",
    ],
  )
  fun `should return false when multiple hearings same charge has one hearing charge outcome not set to Sentence Varied`(uuid: String) {
    val outcomeUuid = AppealOutcome.fromUuid(UUID.fromString(uuid))!!
    val createdCase = arrange("APPEAL", outcomeUuid.outcomeUuid)

    actAssert(createdCase, false)
  }

  @Test
  fun `should return false when a different charge has no sentence varied outcome`() {
    val createdCase = arrange("APPEAL", AppealOutcome.SENTENCE_VARIED.outcomeUuid)

    actAssert(createdCase, false, UNKNOWN_CHARGE_UUID)
  }

  @Test
  fun `should return false when the court case is deleted`() {
    val createdCase = arrange("APPEAL", AppealOutcome.SENTENCE_VARIED.outcomeUuid)
    val courtCase = courtCaseRepository.findByCaseUniqueIdentifier(createdCase.first)!!
    courtCase.delete("SOME_USER")
    courtCaseRepository.save(courtCase)

    actAssert(createdCase, false)
  }

  @Test
  fun `should return false when the court appearance is deleted`() {
    val createdCase = arrange("APPEAL", AppealOutcome.SENTENCE_VARIED.outcomeUuid)
    val appealAppearance = courtAppearanceRepository.findByAppearanceUuid(createdCase.second.appearances.first().appearanceUuid)!!
    appealAppearance.delete("SOME_USER")
    courtAppearanceRepository.save(appealAppearance)

    actAssert(createdCase, false)
  }

  @Test
  fun `should return false when the charge is deleted`() {
    val createdCase = arrange("APPEAL", AppealOutcome.SENTENCE_VARIED.outcomeUuid)
    val charges = chargeRepository.findByChargeUuid(UUID.fromString(CHARGE_UUID))
    charges.forEach { it.delete("SOME_USER") }
    chargeRepository.saveAll(charges)

    actAssert(createdCase, false)
  }

  @Test
  fun `should return 403 access denied`() {
    webTestClient
      .get()
      .uri("/court-case/$UNKNOWN_CASE_UUID/charge/$CHARGE_UUID/sentence-varied")
      .headers {
        it.authToken(roles = listOf("ROLE_ACCESS_DENIED"))
      }
      .exchange()
      .expectStatus()
      .isForbidden
  }

  private fun arrange(warrantType: String, outcomeUuid: UUID, chargeUuid: UUID = UUID.fromString(CHARGE_UUID)): Pair<String, CreateCourtCase> {
    val appealHearingWithChargeSentenceVariedOutcome = dpsCreateCourtAppearance(
      charges = listOf(
        dpsCreateCharge(
          chargeUuid = chargeUuid,
          outcomeUuid = outcomeUuid,
        ),
      ),
      warrantType = warrantType,
    )
    val sentencingHearingWithCharge = dpsCreateCourtAppearance(
      charges = listOf(
        dpsCreateCharge(
          chargeUuid = chargeUuid,
        ),
      ),
    )
    val createdCase = createCourtCase(
      createCourtCase =
      DpsDataCreator.dpsCreateCourtCase(
        appearances = listOf(
          appealHearingWithChargeSentenceVariedOutcome,
          sentencingHearingWithCharge,
        ),
      ),
    )
    return createdCase
  }

  private fun actAssert(createdCase: Pair<String, CreateCourtCase>, expected: Boolean, chargeUuid: String = CHARGE_UUID) {
    webTestClient
      .get()
      .uri("/court-case/${createdCase.first}/charge/$chargeUuid/sentence-varied")
      .headers {
        it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI"))
      }
      .exchange()
      .expectStatus()
      .isOk
      .expectBody()
      .jsonPath("$")
      .isEqualTo(expected)
  }

  private companion object {
    const val CHARGE_UUID = "20d6c0fb-de5f-4c4f-af0a-85345c77524f"
    const val UNKNOWN_CHARGE_UUID = "30d6c0fb-de5f-4c4f-af0a-95345c77524b"
    const val UNKNOWN_CASE_UUID = "40d6c0fb-de5f-4c4f-af0a-95345c77524b"
  }
}
