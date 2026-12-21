package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.hmctscourtdata

import org.assertj.core.api.Assertions
import org.awaitility.kotlin.await
import org.awaitility.kotlin.matches
import org.awaitility.kotlin.untilCallTo
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.DocumentManagementApiDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourHearingDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtCharge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtHearing
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtResult
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsNextCourtHearing
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.PrisonSearchDetails
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.wiremock.CourtDataIngestionApiExtension
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.wiremock.DocumentManagementApiExtension
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.wiremock.PrisonSearchExtension
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository.HmctsDataOverrideRepository
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.DEFAULT_PRISONER_ID
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.dpsCreateCharge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator.Factory.dpsCreateCourtAppearance
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class HmctsCourtDataOverrideTest : IntegrationTestBase() {
  @Autowired
  private lateinit var hmctsDataOverrideRepository: HmctsDataOverrideRepository

  @BeforeEach
  fun setUp() {
    DocumentManagementApiExtension.documentManagementApi.stubGetDocumentsFromIds(
      listOf(
        DocumentManagementApiDocument(
          DOCUMENT_ID,
          documentFilename = "warrant.pdf",
        ),
      ),
    )
    PrisonSearchExtension.prisonSearch.stubPrisonSearchDetails(
      DEFAULT_PRISONER_ID,
      PrisonSearchDetails(
        "KMI",
        "Kirkham (HMP)",
        ADULT_DOB,
      ),
    )
  }

  @Test
  fun `Overrides are created when data is different`() {
    val hmctsCourtHearing = HMCTS_REMAND_HEARING
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearing(
      hmctsCourtHearing,
      DEFAULT_PRISONER_ID,
    )

    createCourtCase(
      DpsDataCreator.dpsCreateCourtCase(
        prisonerId = DEFAULT_PRISONER_ID,
        appearances = listOf(
          dpsCreateCourtAppearance(
            hmctsCourtHearingId = hmctsCourtHearing.hearingId,
            appearanceDate = HMCTS_REMAND_HEARING.hearingDate,
            charges = listOf(
              dpsCreateCharge(
                hmctsChargeId = HMCTS_REMANDED_CHARGE.chargeId,
                chargeValue = BigDecimal("500.00"),
              ),
            ),
          ),
        ),
      ),
    )

    await untilCallTo {
      hmctsDataOverrideRepository.findByHmctsId(hmctsCourtHearing.hearingId.toString())
    } matches { it?.isNotEmpty() == true }

    await untilCallTo {
      hmctsDataOverrideRepository.findByHmctsId(HMCTS_REMANDED_CHARGE.chargeId.toString())
    } matches { it?.isNotEmpty() == true }

    val hearingOverrides = hmctsDataOverrideRepository.findByHmctsId(hmctsCourtHearing.hearingId.toString())
    val appearanceDateOverride = hearingOverrides.find { it.field == "appearanceDate" }
    Assertions.assertThat(appearanceDateOverride).isNull()
    val courtCodeOverride = hearingOverrides.find { it.field == "courtCode" }
    Assertions.assertThat(courtCodeOverride).isNotNull
    val nextCourtAppearanceOverride = hearingOverrides.find { it.field == "nextCourtAppearance.courtCode" }
    Assertions.assertThat(nextCourtAppearanceOverride).isNotNull
    val chargeOverrides = hmctsDataOverrideRepository.findByHmctsId(HMCTS_REMANDED_CHARGE.chargeId.toString())
    val sentenceTypeOverride = chargeOverrides.find { it.field == "charges.sentence.sentenceType" }
    Assertions.assertThat(sentenceTypeOverride).isNotNull
    val valueOverride = chargeOverrides.find { it.field == "charges.value" }
    Assertions.assertThat(valueOverride).isNull()
    val chargeNumberOverride = chargeOverrides.find { it.field == "charges.sentence.chargeNumber" }
    Assertions.assertThat(chargeNumberOverride?.hmctsValue).isNull()
  }

  @Test
  fun `Case is still created when override failes`() {
    val hmctsCourtHearing = HMCTS_REMAND_HEARING
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearingError(
      hmctsCourtHearing,
      DEFAULT_PRISONER_ID,
    )

    val (_, createdCourtCase) = createCourtCase(
      DpsDataCreator.dpsCreateCourtCase(
        prisonerId = DEFAULT_PRISONER_ID,
        appearances = listOf(
          dpsCreateCourtAppearance(
            hmctsCourtHearingId = hmctsCourtHearing.hearingId,
            appearanceDate = HMCTS_REMAND_HEARING.hearingDate,
            charges = listOf(
              dpsCreateCharge(
                hmctsChargeId = HMCTS_REMANDED_CHARGE.chargeId,
              ),
            ),
          ),
        ),
      ),
    )
    Assertions.assertThat(createdCourtCase).isNotNull
  }

  companion object {
    val HMCTS_HEARING_ID = UUID.randomUUID()
    val DOCUMENT_ID = UUID.randomUUID()
    val COURT_REGISTER_ID = UUID.randomUUID().toString()
    val HMCTS_REMANDED_RESULT = HmctsCourtResult(
      code = "RI",
      description = "Remand in custody",
      keyValuePairs = emptyList(),
      nextHearing = HmctsNextCourtHearing(
        courtName = "Central London County Court",
        hmctsCourtId = UUID.randomUUID(),
        hmppsCourtId = UUID.randomUUID().toString(),
        hearingDate = LocalDateTime.of(2026, 8, 15, 10, 0),
        hearingId = UUID.randomUUID(),
      ),
    )

    val HMCTS_REMANDED_CHARGE = HmctsCourtCharge(
      chargeId = UUID.randomUUID(),
      listingNumber = 1,
      offenceLegislation = "Contrary to section 1(1) and 7 of the Theft Act 1968.",
      pleaDate = LocalDate.of(2026, 8, 15),
      pleaValue = "NOT_GUILTY",
      startDate = LocalDate.of(2026, 6, 15),
      endDate = LocalDate.of(2026, 7, 15),
      title = "Theft from the person of another",
      wording = "Between 15/6/2026 and 15/7/2026 commited Theft from a shop value of £500",
      code = "TH68010",
      convictionDate = null,
      results = listOf(HMCTS_REMANDED_RESULT),
    )
    val HMCTS_REMAND_HEARING = HmctsCourtHearing(
      hearingId = HMCTS_HEARING_ID,
      courtName = "My court",
      courtCode = COURT_REGISTER_ID,
      courtId = UUID.randomUUID(),
      hearingDate = LocalDate.of(2026, 1, 1),
      caseReferences = listOf("ABC123", "EFG456"),
      hearingType = "First hearing",
      documents = listOf(
        HmctsCourHearingDocument(
          "REMAND_WARRANT",
          DOCUMENT_ID,
        ),
      ),
      charges = listOf(
        HMCTS_REMANDED_CHARGE,
      ),
    )
    val ADULT_DOB = LocalDate.of(1991, 1, 1)
  }
}
