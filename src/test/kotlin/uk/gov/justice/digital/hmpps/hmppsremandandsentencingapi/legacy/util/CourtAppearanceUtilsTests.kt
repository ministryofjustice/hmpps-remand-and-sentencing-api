package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.util

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.AppearanceOutcomeEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.AppearanceTypeEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.CourtAppearanceEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.CourtCaseEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.NextCourtAppearanceEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.appearancetype.AppearanceTypeCodes
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.CourtAppearanceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.CourtCaseEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ReferenceEntityStatus
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

class CourtAppearanceUtilsTest {

  private fun buildCourtAppearance(
    warrantType: String = "NON_SENTENCING",
    appearanceOutcome: AppearanceOutcomeEntity? = buildAppearanceOutcome(),
    nextCourtAppearance: NextCourtAppearanceEntity? = null,
    statusId: CourtAppearanceEntityStatus = CourtAppearanceEntityStatus.ACTIVE,
  ): CourtAppearanceEntity = CourtAppearanceEntity(
    id = 1,
    appearanceUuid = UUID.randomUUID(),
    courtCode = "LEEDMC",
    appearanceDate = LocalDate.of(2026, 1, 15),
    warrantType = warrantType,
    statusId = statusId,
    createdAt = ZonedDateTime.now(),
    createdBy = "TEST_USER",
    courtCaseReference = null,
    overallConvictionDate = null,
    createdPrison = "P1",
    courtCase = CourtCaseEntity(caseUniqueIdentifier = UUID.randomUUID().toString(), prisonerId = "PR1", createdBy = "TEST_USER", statusId = CourtCaseEntityStatus.ACTIVE),
    appearanceOutcome = appearanceOutcome,
    nextCourtAppearance = nextCourtAppearance,
  )

  private fun buildAppearanceOutcome(
    dispositionCode: String = "INTERIM",
    outcomeType: String = "REMAND",
    warrantType: String = "NON_SENTENCING",
  ): AppearanceOutcomeEntity = AppearanceOutcomeEntity(
    id = 1,
    outcomeUuid = UUID.randomUUID(),
    outcomeName = "Test Outcome",
    nomisCode = "1001",
    outcomeType = outcomeType,
    displayOrder = 1,
    relatedChargeOutcomeUuid = UUID.randomUUID(),
    isSubList = false,
    dispositionCode = dispositionCode,
    status = ReferenceEntityStatus.ACTIVE,
    warrantType = warrantType,
  )

  private fun buildNextCourtAppearance(
    futureAppearanceStatus: CourtAppearanceEntityStatus,
  ): NextCourtAppearanceEntity = NextCourtAppearanceEntity(
    id = 1,
    appearanceDate = LocalDate.of(2026, 2, 15),
    appearanceTime = null,
    courtCode = "LEEDMC",
    appearanceType = AppearanceTypeEntity(appearanceTypeUuid = UUID.randomUUID(), description = "appearance type", displayOrder = 1, status = ReferenceEntityStatus.ACTIVE, nomisToDpsMappingCodes = AppearanceTypeCodes(listOf()), dpsToNomisMappingCode = "1"),
    courtAppearanceSubtype = null,
    futureSkeletonAppearance = buildCourtAppearance(statusId = futureAppearanceStatus),
  )

  @Nested
  inner class GetDateToBeFixed {

    @ParameterizedTest
    @ValueSource(strings = ["REMAND", "NON_CUSTODIAL"])
    fun `returns true when warrant is NON_SENTENCING, outcome is INTERIM with valid outcomeType, and no next appearance exists`(
      outcomeType: String,
    ) {
      val appearance = buildCourtAppearance(
        warrantType = "NON_SENTENCING",
        appearanceOutcome = buildAppearanceOutcome(
          dispositionCode = "INTERIM",
          outcomeType = outcomeType,
        ),
        nextCourtAppearance = null,
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isTrue()
    }

    @Test
    fun `returns true when next court appearance exists but its future skeleton appearance is DELETED`() {
      val appearance = buildCourtAppearance(
        warrantType = "NON_SENTENCING",
        appearanceOutcome = buildAppearanceOutcome(
          dispositionCode = "INTERIM",
          outcomeType = "REMAND",
        ),
        nextCourtAppearance = buildNextCourtAppearance(
          futureAppearanceStatus = CourtAppearanceEntityStatus.DELETED,
        ),
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isTrue()
    }

    @Test
    fun `returns false when next court appearance has an active future skeleton appearance`() {
      val appearance = buildCourtAppearance(
        warrantType = "NON_SENTENCING",
        appearanceOutcome = buildAppearanceOutcome(
          dispositionCode = "INTERIM",
          outcomeType = "REMAND",
        ),
        nextCourtAppearance = buildNextCourtAppearance(
          futureAppearanceStatus = CourtAppearanceEntityStatus.ACTIVE,
        ),
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isFalse()
    }

    @Test
    fun `returns false when warrantType is not NON_SENTENCING`() {
      val appearance = buildCourtAppearance(
        warrantType = "SENTENCING",
        appearanceOutcome = buildAppearanceOutcome(
          dispositionCode = "FINAL",
          outcomeType = "SENTENCING",
        ),
        nextCourtAppearance = null,
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isFalse()
    }

    @Test
    fun `returns false when appearanceOutcome is null`() {
      val appearance = buildCourtAppearance(
        warrantType = "NON_SENTENCING",
        appearanceOutcome = null,
        nextCourtAppearance = null,
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isFalse()
    }

    @Test
    fun `returns false when dispositionCode is not INTERIM`() {
      val appearance = buildCourtAppearance(
        warrantType = "NON_SENTENCING",
        appearanceOutcome = buildAppearanceOutcome(
          dispositionCode = "FINAL",
          outcomeType = "REMAND",
        ),
        nextCourtAppearance = null,
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isFalse()
    }

    @Test
    fun `returns false when outcomeType is not REMAND or NON_CUSTODIAL`() {
      val appearance = buildCourtAppearance(
        warrantType = "NON_SENTENCING",
        appearanceOutcome = buildAppearanceOutcome(
          dispositionCode = "INTERIM",
          outcomeType = "IMMIGRATION",
        ),
        nextCourtAppearance = null,
      )

      assertThat(CourtAppearanceUtils.getDateToBeFixed(appearance)).isFalse()
    }
  }
}
