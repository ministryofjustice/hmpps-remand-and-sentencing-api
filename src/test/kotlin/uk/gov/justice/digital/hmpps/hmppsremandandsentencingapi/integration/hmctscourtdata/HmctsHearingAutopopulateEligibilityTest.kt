package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.hmctscourtdata

import org.assertj.core.api.Assertions
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourHearingDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtCharge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtHearing
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.typeReference
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.ExistingCaseReferenceAndId
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HmctsAutopopulateFeature
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HmctsAutopopulateFeatureType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HmctsHearingAutopopulateEligibility
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.wiremock.CourtDataIngestionApiExtension
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.HmctsHearingIdPair
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.dpsCreateCharge
import java.time.LocalDate
import java.util.UUID

class HmctsHearingAutopopulateEligibilityTest : IntegrationTestBase() {

  @Test
  fun `Test multiple hearings are eligible for autopopulate`() {
    val prisonerOne = "ABCD123"
    val caseReferenceOne = "CASE123"
    val caseReferenceTwo = "CASEXYZ"
    val prisonerOneHearingOne = REMAND_HEARING.copy(hearingId = UUID.randomUUID(), caseReferences = listOf(caseReferenceOne))
    val prisonerOneHearingTwo = SENTENCING_HEARING.copy(hearingId = UUID.randomUUID(), caseReferences = listOf("CASE345", "CASE678"))
    val prisonerTwo = "ABCD456"
    val prisonerTwoHearingOne = REMAND_HEARING.copy(hearingId = UUID.randomUUID())
    val prisonerTwoHearingTwo = SENTENCING_HEARING.copy(hearingId = UUID.randomUUID())
    val offenceDate: LocalDate = LocalDate.of(2021, 1, 1)
    val offenceCode = "CODE123"
    val prisonerTwoHearingThree = REMAND_HEARING.copy(
      hearingId = UUID.randomUUID(),
      caseReferences = listOf(caseReferenceTwo),
      charges = listOf(
        REMAND_CHARGE.copy(
          startDate = offenceDate,
          code = offenceCode,
        ),
      ),
    )
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearing(
      prisonerOneHearingOne,
      prisonerOne,
    )
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearing(
      prisonerOneHearingTwo,
      prisonerOne,
    )
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearing(
      prisonerTwoHearingOne,
      prisonerTwo,
    )
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearing(
      prisonerTwoHearingTwo,
      prisonerTwo,
    )
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearing(
      prisonerTwoHearingThree,
      prisonerTwo,
    )
    val (courtCasePrisonerOneId, _) = createCourtCase(
      DpsDataCreator.dpsCreateCourtCase(
        prisonerId = prisonerOne,
        appearances = listOf(
          DpsDataCreator.dpsCreateCourtAppearance(
            courtCaseReference = caseReferenceOne,
          ),
        ),
      ),
    )
    val (courtCasePrisonerTwoId, _) = createCourtCase(
      DpsDataCreator.dpsCreateCourtCase(
        prisonerId = prisonerTwo,
        appearances = listOf(
          DpsDataCreator.dpsCreateCourtAppearance(
            courtCaseReference = caseReferenceTwo,
            charges = listOf(
              dpsCreateCharge(
                offenceStartDate = offenceDate,
                offenceCode = offenceCode,
              ),
            ),
          ),
        ),
      ),
    )

    val response = webTestClient
      .post()
      .uri("/hmcts-court-data/hearing-autopopulate-eligibility")
      .bodyValue(
        listOf(
          HmctsHearingIdPair(prisonerOne, prisonerOneHearingOne.hearingId),
          HmctsHearingIdPair(prisonerOne, prisonerOneHearingTwo.hearingId),
          HmctsHearingIdPair(prisonerTwo, prisonerTwoHearingOne.hearingId),
          HmctsHearingIdPair(prisonerTwo, prisonerTwoHearingTwo.hearingId),
          HmctsHearingIdPair(prisonerTwo, prisonerTwoHearingThree.hearingId),
        ),
      )
      .headers {
        it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING_SENTENCE_RO"))
        it.contentType = MediaType.APPLICATION_JSON
      }
      .exchange()
      .expectStatus().isOk
      .expectBody(typeReference<List<HmctsHearingAutopopulateEligibility>>())
      .returnResult().responseBody!!

    Assertions.assertThat(response).isEqualTo(
      listOf(
        HmctsHearingAutopopulateEligibility(
          prisonerOne,
          prisonerOneHearingOne.hearingId,
          cases = listOf(ExistingCaseReferenceAndId(caseReferenceOne, courtCasePrisonerOneId)),
          features = listOf(
            HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.REMAND_WARRANT, enabled = true),
            HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.EXISTING_CASE_DIFFERENT_CHARGES, enabled = true),
          ),
          hasWarrantAndPcr = true,
          hasBeenCompleted = false,
        ),
        HmctsHearingAutopopulateEligibility(
          prisonerOne,
          prisonerOneHearingTwo.hearingId,
          cases = emptyList(),
          features = listOf(HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.MULTIPLE_CASE_REFERENCES, enabled = false)),
          hasWarrantAndPcr = true,
          hasBeenCompleted = false,
        ),
        HmctsHearingAutopopulateEligibility(
          prisonerTwo,
          prisonerTwoHearingOne.hearingId,
          cases = emptyList(),
          features = listOf(HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.REMAND_WARRANT, enabled = true)),
          hasWarrantAndPcr = true,
          hasBeenCompleted = false,
        ),
        HmctsHearingAutopopulateEligibility(
          prisonerTwo,
          prisonerTwoHearingTwo.hearingId,
          cases = emptyList(),
          features = listOf(HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.SENTENCING_WARRANT, enabled = true)),
          hasWarrantAndPcr = true,
          hasBeenCompleted = false,
        ),
        HmctsHearingAutopopulateEligibility(
          prisonerTwo,
          prisonerTwoHearingThree.hearingId,
          cases = listOf(ExistingCaseReferenceAndId(caseReferenceTwo, courtCasePrisonerTwoId)),
          features = listOf(
            HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.REMAND_WARRANT, enabled = true),
            HmctsAutopopulateFeature(type = HmctsAutopopulateFeatureType.EXISTING_CASE_MATCHING_CHARGES, enabled = true),
          ),
          hasWarrantAndPcr = true,
          hasBeenCompleted = false,
        ),
      ),
    )
  }

  companion object {
    val HMCTS_HEARING_ID = UUID.randomUUID()
    val DOCUMENT_ID = UUID.randomUUID()
    val SENTENCING_WARRANT = HmctsCourHearingDocument(
      "SENTENCING_WARRANT",
      DOCUMENT_ID,
    )
    val REMAND_WARRANT = HmctsCourHearingDocument(
      "REMAND_WARRANT",
      DOCUMENT_ID,
    )
    val PCR = HmctsCourHearingDocument(
      "PRISON_COURT_REGISTER",
      DOCUMENT_ID,
    )
    val HEARING = HmctsCourtHearing(
      hearingId = HMCTS_HEARING_ID,
      courtName = "My court",
      courtId = UUID.randomUUID(),
      hearingDate = LocalDate.of(2026, 1, 1),
      caseReferences = listOf("ABC123"),
      hearingType = "First hearing",
      documents = emptyList(),
    )
    val SENTENCING_HEARING = HEARING.copy(
      documents = listOf(SENTENCING_WARRANT, PCR),
    )
    val REMAND_HEARING = HEARING.copy(
      documents = listOf(REMAND_WARRANT, PCR),
    )
    val REMAND_CHARGE = HmctsCourtCharge(
      chargeId = UUID.randomUUID(),
      listingNumber = null,
      offenceLegislation = null,
      code = "null",
      pleaDate = null,
      pleaValue = null,
      startDate = LocalDate.now(),
      endDate = null,
      title = "Title",
      wording = "Wording",
      convictionDate = null,
      results = emptyList(),
    )
  }
}
