package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto

import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.CourtAppearanceEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ChargeEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.util.CourtAppearanceUtils.Companion.getDateToBeFixed
import java.time.LocalDate
import java.time.LocalTime
import java.util.*

data class LegacyCourtAppearance(
  val lifetimeUuid: UUID,
  val courtCaseUuid: String,
  val prisonerId: String,
  val nomisOutcomeCode: String?,
  val courtCode: String,
  val appearanceDate: LocalDate,
  val appearanceTime: LocalTime,
  val charges: List<LegacyCharge>,
  val nextCourtAppearance: LegacyNextCourtAppearance?,
  val appearanceTypeUuid: UUID?,
  val nomisAppearanceTypeCode: String,
  val comments: String?,
  val dateToBeFixed: Boolean,
) {
  companion object {

    fun from(courtAppearanceEntity: CourtAppearanceEntity, appearanceTypeUuid: UUID, nomisAppearanceTypeCode: String, appearanceTime: LocalTime): LegacyCourtAppearance = LegacyCourtAppearance(
      courtAppearanceEntity.appearanceUuid,
      courtAppearanceEntity.courtCase.caseUniqueIdentifier,
      courtAppearanceEntity.courtCase.prisonerId,
      courtAppearanceEntity.legacyData?.nomisOutcomeCode ?: courtAppearanceEntity.appearanceOutcome?.nomisCode,
      courtAppearanceEntity.courtCode,
      courtAppearanceEntity.appearanceDate,
      appearanceTime,
      courtAppearanceEntity.appearanceCharges.filter { it.charge!!.statusId != ChargeEntityStatus.DELETED }.map { appearanceCharge -> LegacyCharge.from(appearanceCharge.charge!!) },
      courtAppearanceEntity.nextCourtAppearance?.let { LegacyNextCourtAppearance.from(it) },
      appearanceTypeUuid,
      nomisAppearanceTypeCode,
      courtAppearanceEntity.legacyData?.comments,
      getDateToBeFixed(courtAppearanceEntity),
    )
  }
}
