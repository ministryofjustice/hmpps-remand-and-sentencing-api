package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.thingstodo

import org.assertj.core.api.Assertions
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourHearingDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtHearing
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HearingThingsToDoData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HearingThingsToDoWarrantType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.ThingToDo
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.ThingToDoType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.ThingsToDo
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.IntegrationTestBase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.legacy.util.DataCreator
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration.wiremock.CourtDataIngestionApiExtension
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.CaseReferenceLegacyData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.DpsDataCreator
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import java.util.stream.Stream
import kotlin.collections.map
import kotlin.collections.orEmpty

class ThingsToDoTest : IntegrationTestBase() {

  @ParameterizedTest(name = "Things to do {0}")
  @MethodSource("thingsToDoArguments")
  fun `Test get things to do`(testMessage: String, hearings: List<HmctsCourtHearing>, createCourtAppearance: (ThingsToDoTest.() -> String)?, expectedHearingData: List<HearingThingsToDoData>?) {
    CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearingsByPrisoner(
      PRISONER_ID,
      hearings,
    )
    val createdCourtCase = createCourtAppearance?.invoke(this)

    val response = webTestClient
      .get()
      .uri("/things-to-do/prisoner/$PRISONER_ID")
      .headers {
        it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING_SENTENCE_RO"))
        it.contentType = MediaType.APPLICATION_JSON
      }
      .exchange()
      .expectStatus().isOk
      .returnResult(ThingsToDo::class.java)
      .responseBody.blockFirst()!!

    val expectedThingsToDo = ThingsToDo(
      prisonerId = PRISONER_ID,
      thingsToDo = expectedHearingData.orEmpty().map {
        ThingToDo(
          type = ThingToDoType.NEW_WARRANT,
          hearingThingsToDoData = it.copy(
            courtCaseUuid = if (it.courtCaseUuid != null) createdCourtCase else null,
          ),
        )
      },
    )
    Assertions.assertThat(response).isEqualTo(expectedThingsToDo)
  }

  @Nested
  inner class FeatureToggleTests {
    @Nested
    @TestPropertySource(
      properties = [
        "features.hmctsWarrantThingToDo.multipleNotificationsEnabled=false",
      ],
    )
    inner class MultipleNotificationsTests {

      @Test
      fun `Multiple things to do not supported if feature toggle disabled`() {
        CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearingsByPrisoner(
          PRISONER_ID,
          listOf(REMAND_HEARING, SENTENCING_HEARING),
        )
        val response = webTestClient
          .get()
          .uri("/things-to-do/prisoner/$PRISONER_ID")
          .headers {
            it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING_SENTENCE_RO"))
            it.contentType = MediaType.APPLICATION_JSON
          }
          .exchange()
          .expectStatus().isOk
          .returnResult(ThingsToDo::class.java)
          .responseBody.blockFirst()!!

        Assertions.assertThat(response).isEqualTo(
          ThingsToDo(
            prisonerId = PRISONER_ID,
            thingsToDo = emptyList(),
          ),
        )
      }

      @Test
      fun `Single things to do supported if feature toggle disabled`() {
        CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearingsByPrisoner(
          PRISONER_ID,
          listOf(REMAND_HEARING),
        )
        val response = webTestClient
          .get()
          .uri("/things-to-do/prisoner/$PRISONER_ID")
          .headers {
            it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING_SENTENCE_RO"))
            it.contentType = MediaType.APPLICATION_JSON
          }
          .exchange()
          .expectStatus().isOk
          .returnResult(ThingsToDo::class.java)
          .responseBody.blockFirst()!!

        Assertions.assertThat(response).isEqualTo(
          ThingsToDo(
            prisonerId = PRISONER_ID,
            thingsToDo = listOf(
              ThingToDo(
                ThingToDoType.NEW_WARRANT,
                HearingThingsToDoData(
                  hearingId = HMCTS_HEARING_ID,
                  courtCaseReference = "ABC123",
                  hearingDate = LocalDate.of(2026, 1, 1),
                  hearingType = "First hearing",
                  warrantType = HearingThingsToDoWarrantType.REMAND,
                  courtCaseUuid = null,
                ),

              ),
            ),
          ),
        )
      }
    }

    @Nested
    @TestPropertySource(
      properties = [
        "features.hmctsWarrantThingToDo.sentencingEnabled=false",
      ],
    )
    inner class SentencingWarrantNotificationsTests {

      @Test
      fun `Sentencing warrant things to do not supported if feature toggle disabled`() {
        CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearingsByPrisoner(
          PRISONER_ID,
          listOf(SENTENCING_HEARING),
        )
        val response = webTestClient
          .get()
          .uri("/things-to-do/prisoner/$PRISONER_ID")
          .headers {
            it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING_SENTENCE_RO"))
            it.contentType = MediaType.APPLICATION_JSON
          }
          .exchange()
          .expectStatus().isOk
          .returnResult(ThingsToDo::class.java)
          .responseBody.blockFirst()!!

        Assertions.assertThat(response).isEqualTo(
          ThingsToDo(
            prisonerId = PRISONER_ID,
            thingsToDo = emptyList(),
          ),
        )
      }
    }

    @Nested
    @TestPropertySource(
      properties = [
        "features.hmctsWarrantThingToDo.repeatRemandHearingEnabled=false",
      ],
    )
    inner class RepeatRemandWarrantNotificationsTests {

      @Test
      fun `Repeat remand things to do not supported if feature toggle disabled`() {
        CourtDataIngestionApiExtension.courtDataIngestionApi.stubCourtHearingsByPrisoner(
          PRISONER_ID,
          listOf(REMAND_HEARING),
        )
        createCourtCase(
          DpsDataCreator.dpsCreateCourtCase(
            prisonerId = PRISONER_ID,
            appearances = listOf(
              DpsDataCreator.dpsCreateCourtAppearance(
                courtCaseReference = REMAND_HEARING.caseReferences[0],
              ),
            ),
          ),
        )

        val response = webTestClient
          .get()
          .uri("/things-to-do/prisoner/$PRISONER_ID")
          .headers {
            it.authToken(roles = listOf("ROLE_REMAND_AND_SENTENCING_SENTENCE_RO"))
            it.contentType = MediaType.APPLICATION_JSON
          }
          .exchange()
          .expectStatus().isOk
          .returnResult(ThingsToDo::class.java)
          .responseBody.blockFirst()!!

        Assertions.assertThat(response).isEqualTo(
          ThingsToDo(
            prisonerId = PRISONER_ID,
            thingsToDo = emptyList(),
          ),
        )
      }
    }
  }

  companion object {
    val HMCTS_HEARING_ID = UUID.randomUUID()
    val DOCUMENT_ID = UUID.randomUUID()
    val PRISONER_ID = "ABC123"
    val SENTENCING_WARRANT = HmctsCourHearingDocument(
      "SENTENCING_WARRANT",
      DOCUMENT_ID,
    )
    val REMAND_WARRANT = HmctsCourHearingDocument(
      "REMAND_WARRANT",
      DOCUMENT_ID,
    )
    val PCR_DOCUMENT = HmctsCourHearingDocument(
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
      documents = listOf(SENTENCING_WARRANT, PCR_DOCUMENT),
    )
    val REMAND_HEARING = HEARING.copy(
      documents = listOf(REMAND_WARRANT, PCR_DOCUMENT),
    )

    @JvmStatic
    fun thingsToDoArguments(): Stream<Arguments> = Stream.of(
      Arguments.of(
        "No existing court cases with remand warrant give a thing to do",
        listOf(REMAND_HEARING),
        null,
        listOf(
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 1, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.REMAND,
            courtCaseUuid = null,
          ),
        ),
      ),
      Arguments.of(
        "No existing court cases with remand warrant and multiple case reference gives no thing to do",
        listOf(
          REMAND_HEARING.copy(
            caseReferences = listOf("ABC123", "DEF456"),
          ),
        ),
        null,
        null,
      ),
      Arguments.of(
        "No existing court cases with sentencing warrant give sentencing thing to do",
        listOf(SENTENCING_HEARING),
        null,
        listOf(
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 1, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.SENTENCING,
            courtCaseUuid = null,
          ),
        ),
      ),
      Arguments.of(
        "No existing court cases with pcr only document gives no thing to do",
        listOf(
          HEARING.copy(
            documents = listOf(
              REMAND_WARRANT.copy(
                documentType = "PRISON_COURT_REGISTER",
              ),
            ),
          ),
        ),
        null,
        null,
      ),
      Arguments.of(
        "Existing court case with same reference with remand warrant gives thing to do with case reference",
        listOf(REMAND_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = REMAND_HEARING.caseReferences[0],
                ),
              ),
            ),
          ).first
        },
        listOf(
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 1, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.REMAND,
            courtCaseUuid = "EXISTING ID",
          ),
        ),
      ),
      Arguments.of(
        "Existing court case with same reference with sentencing warrant gives no thing to do",
        listOf(SENTENCING_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = SENTENCING_HEARING.caseReferences[0],
                ),
              ),
            ),
          ).first
        },
        null,
      ),
      Arguments.of(
        "Existing court case with different reference with remand warrant gives thing to do",
        listOf(REMAND_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = "OTHERCASEREF123",

                ),
              ),
            ),
          ).first
        },
        listOf(
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 1, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.REMAND,
            courtCaseUuid = null,
          ),
        ),
      ),
      Arguments.of(
        "No court case with multiple hearings give multiple things to do",
        listOf(REMAND_HEARING, SENTENCING_HEARING.copy(hearingDate = LocalDate.of(2026, 6, 1))),
        null,
        listOf(
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 6, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.SENTENCING,
            courtCaseUuid = null,
          ),
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 1, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.REMAND,
            courtCaseUuid = null,
          ),
        ),
      ),
      Arguments.of(
        "No PCR on hearing results in no thing to do",
        listOf(REMAND_HEARING.copy(documents = REMAND_HEARING.documents.filterNot { it.isPcr() })),
        null,
        null,
      ),
      Arguments.of(
        "Existing court case with appearance on hearing date gives no thing to do",
        listOf(REMAND_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = REMAND_HEARING.caseReferences[0],
                  appearanceDate = REMAND_HEARING.hearingDate,
                ),
              ),
            ),
          ).first
        },
        null,
      ),
      Arguments.of(
        "Existing court case with future appearance on hearing date gives thing to do",
        listOf(REMAND_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = REMAND_HEARING.caseReferences[0],
                  appearanceDate = REMAND_HEARING.hearingDate.minusDays(10),
                  nextCourtAppearance = DpsDataCreator.dpsCreateNextCourtAppearance(
                    appearanceDate = REMAND_HEARING.hearingDate,
                  ),
                ),
              ),
            ),
          ).first
        },
        listOf(
          HearingThingsToDoData(
            hearingId = HMCTS_HEARING_ID,
            courtCaseReference = "ABC123",
            hearingDate = LocalDate.of(2026, 1, 1),
            hearingType = "First hearing",
            warrantType = HearingThingsToDoWarrantType.REMAND,
            courtCaseUuid = "EXISTING ID",
          ),
        ),
      ),
      Arguments.of(
        "Existing court case with lower case reference with sentencing warrant gives no thing to do",
        listOf(SENTENCING_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = SENTENCING_HEARING.caseReferences[0].lowercase(),
                ),
              ),
            ),
          ).first
        },
        null,
      ),
      Arguments.of(
        "Existing court case with partial case reference match with sentencing warrant gives no thing to do",
        listOf(SENTENCING_HEARING),
        { test: ThingsToDoTest ->
          test.createCourtCase(
            DpsDataCreator.dpsCreateCourtCase(
              prisonerId = PRISONER_ID,
              appearances = listOf(
                DpsDataCreator.dpsCreateCourtAppearance(
                  courtCaseReference = SENTENCING_HEARING.caseReferences[0] + "/1",
                ),
              ),
            ),
          ).first
        },
        null,
      ),
      Arguments.of(
        "Existing legacy court case with sentencing warrant gives no thing to do",
        listOf(SENTENCING_HEARING),
        { test: ThingsToDoTest ->

          val caseId = test.createLegacyCourtCase(
            DataCreator.legacyCreateCourtCase(
              prisonerId = PRISONER_ID,
              bookingId = null,
              legacyData = DataCreator.courtCaseLegacyData(caseReferences = mutableListOf(CaseReferenceLegacyData(offenderCaseReference = SENTENCING_HEARING.caseReferences[0], updatedDate = LocalDateTime.now()))),
            ),
          ).first
          test.createLegacyCourtAppearance(
            existingCourtCaseUuid = caseId,
          )
          caseId
        },
        null,
      ),

      Arguments.of(
        "No existing court cases with pcr sentencing and remand warrant document gives no thing to do",
        listOf(
          HEARING.copy(
            documents = listOf(
              REMAND_WARRANT,
              PCR_DOCUMENT,
              SENTENCING_WARRANT,
            ),
          ),
        ),
        null,
        null,
      ),
    )
  }
}
