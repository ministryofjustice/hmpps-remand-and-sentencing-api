package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.courtappearance

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.CourtAppearanceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.dpsCreateCourtAppearance
import java.time.LocalDate
import java.util.UUID

class AddMissedHearingTests : IntegrationTestBase() {

  private val interimChargeOutcome = UUID.fromString("315280e5-d53e-43b3-8ba6-44da25676ce2")
  private val otherChargeOutcome = UUID.fromString("f17328cf-ceaa-43c2-930a-26cf74480e18")
  private val remandAppearanceOutcome = UUID.fromString("2f585681-7b1a-44fb-a0cb-f9a4b1d9cda8")

  private val interimCharge = DpsDataCreator.dpsCreateCharge(outcomeUuid = interimChargeOutcome, sentence = null)

  private val earlierHearing = dpsCreateCourtAppearance(
    appearanceDate = LocalDate.now().minusDays(30),
    warrantType = "NON_SENTENCING",
    outcomeUuid = remandAppearanceOutcome,
    charges = listOf(interimCharge),
    nextCourtAppearance = null,
    periodLengths = null,
  )

  private val existingHearing = dpsCreateCourtAppearance(
    appearanceDate = LocalDate.now().minusDays(5),
    warrantType = "NON_SENTENCING",
    outcomeUuid = remandAppearanceOutcome,
    charges = listOf(interimCharge),
    nextCourtAppearance = DpsDataCreator.dpsCreateNextCourtAppearance(appearanceDate = LocalDate.now().plusDays(2)),
    periodLengths = null,
  )

  @Test
  fun `should leave existing hearing and next appearance untouched when adding missed hearing with new uuid and no next court appearance`() {
    val (courtCaseUuid) = createCourtCase(DpsDataCreator.dpsCreateCourtCase(appearances = listOf(earlierHearing, existingHearing)))
    val skeleton = courtAppearanceRepository.findByCourtCaseCaseUniqueIdentifierAndStatusId(
      courtCaseUuid,
      CourtAppearanceEntityStatus.FUTURE,
    )

    // Added between the earlierHearing and existingHearing
    val missedHearing = dpsCreateCourtAppearance(
      courtCaseUuid = courtCaseUuid,
      appearanceDate = LocalDate.now().minusDays(15),
      warrantType = "NON_SENTENCING",
      outcomeUuid = remandAppearanceOutcome,
      charges = listOf(interimCharge.copy(outcomeUuid = otherChargeOutcome)),
      nextCourtAppearance = null,
      periodLengths = null,
    )

    // Act
    putCourtAppearance(missedHearing.appearanceUuid, missedHearing).expectStatus().isOk

    val futureAppearances = courtAppearanceRepository.findAll()
      .filter { it.courtCase.caseUniqueIdentifier == courtCaseUuid && it.statusId == CourtAppearanceEntityStatus.FUTURE }
    assertThat(futureAppearances).hasSize(1)
    assertThat(futureAppearances.single().appearanceUuid).isEqualTo(skeleton.appearanceUuid)

    webTestClient.get().uri("/court-case/$courtCaseUuid")
      .headers { it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI")) }
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.appearances.length()").isEqualTo(3) // earlierHearing, existingHearing, missedHearing
      .jsonPath("$.appearances.[?(@.appearanceUuid == '${existingHearing.appearanceUuid}')].nextCourtAppearance.appearanceDate")
      .isEqualTo(LocalDate.now().plusDays(2).toString())
      .jsonPath("$.appearances.[?(@.appearanceUuid == '${existingHearing.appearanceUuid}')].charges.[?(@.chargeUuid == '${interimCharge.chargeUuid}')].outcome.outcomeUuid")
      .isEqualTo(interimChargeOutcome.toString())
      .jsonPath("$.appearances.[?(@.appearanceUuid == '${missedHearing.appearanceUuid}')].charges.[?(@.chargeUuid == '${interimCharge.chargeUuid}')].outcome.outcomeUuid")
      .isEqualTo(otherChargeOutcome.toString())
      .jsonPath("$.appearances.[?(@.appearanceUuid == '${missedHearing.appearanceUuid}')].nextCourtAppearance[0]")
      .isEmpty()

    webTestClient.get().uri("/court-case/$courtCaseUuid/latest-appearance")
      .headers { it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI")) }
      .exchange()
      .expectStatus().isOk
      .expectBody()
      .jsonPath("$.appearanceUuid").isEqualTo(existingHearing.appearanceUuid.toString())
  }
}
