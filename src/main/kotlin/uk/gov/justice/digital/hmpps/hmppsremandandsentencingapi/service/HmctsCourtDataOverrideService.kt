package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service

import jakarta.transaction.Transactional
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.Charge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.PeriodLength
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.HmctsDataOverrideEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.HmctsDataType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.PeriodLengthType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository.CourtCaseRepository
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository.HmctsDataOverrideRepository
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.Constants
import java.util.UUID

@Component
class HmctsCourtDataOverrideService(
  private val courtCaseRepository: CourtCaseRepository,
  private val courtAppearanceService: CourtAppearanceService,
  private val hmctsCourtDataService: HmctsCourtDataService,
  private val hmctsDataOverrideRepository: HmctsDataOverrideRepository,
) {

  @Transactional
  @Async
  fun checkForOverridenDataFromHmctsNewCourtCases(courtCases: List<CourtCaseData>) {
    courtCases.forEach { courtCaseData ->
      checkCourtCase(courtCaseData)
    }
  }

  @Transactional
  @Async
  fun checkForOverridenDataFromHmctsNewCourtCase(courtCaseData: CourtCaseData) {
    checkCourtCase(courtCaseData)
  }

  private fun checkCourtCase(courtCaseData: CourtCaseData) {
    val latestCourtAppearance = courtCaseRepository.findByCaseUniqueIdentifier(courtCaseData.courtCaseUuid)?.latestCourtAppearance
    if (latestCourtAppearance?.hmctsCourtHearingId != null) {
      checkForOverridenDataFromHmcts(latestCourtAppearance.appearanceUuid, latestCourtAppearance.hmctsCourtHearingId!!, courtCaseData.prisonerId)
    }
  }

  private fun checkForOverridenDataFromHmcts(appearanceId: UUID, hmctsCourtHearingId: UUID, prisonerId: String) {
    val existingOverride = hmctsDataOverrideRepository.findByCourtAppearanceUuid(appearanceId)
    if (existingOverride != null) return
    val storedAppearance = courtAppearanceService.findAppearanceByUuid(appearanceId)!!.record
    val hmctsAppearance = hmctsCourtDataService.getCourtAppearanceFromHmctsHearingId(hmctsCourtHearingId, prisonerId)

    val hearingOverrides = compareHearing(hmctsAppearance, storedAppearance)
    val chargeOverrides = compareCharges(hmctsAppearance, storedAppearance)
    val nextCourtHearingOverrides = compareNextCourtHearing(hmctsAppearance, storedAppearance)

    val overrides = hearingOverrides +
      chargeOverrides +
      nextCourtHearingOverrides
    if (overrides.isNotEmpty()) {
      hmctsDataOverrideRepository.saveAll(overrides)
    }
  }

  private fun compareHearing(
    hmctsAppearance: CourtAppearance,
    storedAppearance: CourtAppearance,
  ): List<HmctsDataOverrideEntity> {
    val overrides = mutableListOf<HmctsDataOverrideEntity>()
    fun addOverride(field: String, hmctsValue: String?, hmppsValue: String?) {
      overrides.add(
        HmctsDataOverrideEntity(
          dataType = HmctsDataType.HEARING,
          courtAppearanceUuid = storedAppearance.appearanceUuid,
          hmppsId = storedAppearance.appearanceUuid.toString(),
          hmctsId = hmctsAppearance.hmctsCourtHearingId.toString(),
          field = field,
          hmctsValue = hmctsValue,
          hmppsValue = hmppsValue,
        ),
      )
    }
    fun compareField(field: String, hmctsValue: Any?, hmppsValue: Any?) {
      if (hmctsValue != hmppsValue) {
        addOverride(field, hmctsValue?.toString(), hmppsValue?.toString())
      }
    }
    compareField("courtCode", hmctsAppearance.courtCode, storedAppearance.courtCode)
    compareField("appearanceDate", hmctsAppearance.appearanceDate, storedAppearance.appearanceDate)
    compareField("courtCaseReference", hmctsAppearance.courtCaseReference, storedAppearance.courtCaseReference)
    compareField("outcome.outcomeUuid", hmctsAppearance.outcome?.outcomeUuid, storedAppearance.outcome?.outcomeUuid)

    return overrides
  }

  private fun compareCharges(
    hmctsAppearance: CourtAppearance,
    storedAppearance: CourtAppearance,
  ): List<HmctsDataOverrideEntity> {
    val overrides = mutableListOf<HmctsDataOverrideEntity>()
    val matchedStoredChargeIds = mutableSetOf<UUID>()
    val storedChargesByHmctsId = storedAppearance.charges.filter { it.hmctsChargeId != null }.associateBy { it.hmctsChargeId }
    hmctsAppearance.charges.forEach { hmctsCharge ->
      val storedCharge = storedChargesByHmctsId[hmctsCharge.hmctsChargeId]
      if (storedCharge != null) {
        compareCharge(storedAppearance, overrides, hmctsCharge, storedCharge)
        matchedStoredChargeIds.add(storedCharge.chargeUuid)
      } else {
        overrides.add(
          HmctsDataOverrideEntity(
            dataType = HmctsDataType.CHARGE,
            courtAppearanceUuid = storedAppearance.appearanceUuid,
            hmppsId = null,
            hmctsId = hmctsCharge.hmctsChargeId.toString(),
            field = "charges",
            hmctsValue = hmctsCharge.hmctsChargeId.toString(),
            hmppsValue = null,
          ),
        )
      }
    }
    storedAppearance.charges
      .filter { it.chargeUuid !in matchedStoredChargeIds }
      .forEach { storedCharge ->
        overrides.add(
          HmctsDataOverrideEntity(
            dataType = HmctsDataType.CHARGE,
            hmppsId = storedCharge.chargeUuid.toString(),
            courtAppearanceUuid = storedAppearance.appearanceUuid,
            hmctsId = null,
            field = "charges",
            hmctsValue = null,
            hmppsValue = storedCharge.chargeUuid.toString(),
          ),
        )
      }
    return overrides
  }
  private fun compareCharge(
    storedAppearance: CourtAppearance,
    overrides: MutableList<HmctsDataOverrideEntity>,
    hmctsCharge: Charge,
    storedCharge: Charge,
  ) {
    fun addOverride(field: String, hmctsValue: String?, hmppsValue: String?) {
      overrides.add(
        HmctsDataOverrideEntity(
          dataType = HmctsDataType.CHARGE,
          courtAppearanceUuid = storedAppearance.appearanceUuid,
          hmppsId = storedCharge.chargeUuid.toString(),
          hmctsId = hmctsCharge.hmctsChargeId?.toString(),
          field = field,
          hmctsValue = hmctsValue,
          hmppsValue = hmppsValue,
        ),
      )
    }

    fun compareField(
      field: String,
      hmctsValue: Any?,
      hmppsValue: Any?,
    ) {
      if (hmctsValue != hmppsValue) {
        addOverride(
          field,
          hmctsValue?.toString(),
          hmppsValue?.toString(),
        )
      }
    }

    compareField(
      "charges.outcome.outcomeUuid",
      hmctsCharge.outcome?.outcomeUuid,
      storedCharge.outcome?.outcomeUuid,
    )

    compareField(
      "charges.offenceCode",
      hmctsCharge.offenceCode,
      storedCharge.offenceCode,
    )

    compareField(
      "charges.offenceStartDate",
      hmctsCharge.offenceStartDate,
      storedCharge.offenceStartDate,
    )

    compareField(
      "charges.offenceEndDate",
      hmctsCharge.offenceEndDate,
      storedCharge.offenceEndDate,
    )

    compareField(
      "charges.findingOfDomesticAbuse",
      hmctsCharge.findingOfDomesticAbuse,
      storedCharge.findingOfDomesticAbuse,
    )

    val valueSame = (hmctsCharge.value == null && storedCharge.value == null) || hmctsCharge.value?.compareTo(storedCharge.value) == 0
    if (!valueSame) {
      addOverride(
        "charges.value",
        hmctsCharge.value?.toString(),
        storedCharge.value?.toString(),
      )
    }

    val hmctsAggravatingFactors =
      hmctsCharge.aggravatingFactors
        .map { it.code }
        .toSet()

    val storedAggravatingFactors =
      storedCharge.aggravatingFactors
        .map { it.code }
        .toSet()

    compareField(
      "charges.aggravatingFactors",
      hmctsAggravatingFactors,
      storedAggravatingFactors,
    )

    if (!(hmctsCharge.sentence?.chargeNumber == "-1" && storedCharge.sentence?.chargeNumber == "-1")) {
      compareField(
        "charges.sentence.chargeNumber",
        hmctsCharge.sentence?.chargeNumber?.takeUnless { it == "-1" },
        storedCharge.sentence?.chargeNumber,
      )
    }

    val hmctsPeriodLengths =
      hmctsCharge.sentence?.periodLengths
        ?.map { PeriodLengthComparison.fromPeriodLength(it) }
        ?.toSet()

    val storedPeriodLengths =
      storedCharge.sentence?.periodLengths
        ?.map { PeriodLengthComparison.fromPeriodLength(it) }
        ?.toSet()

    compareField(
      "charges.sentence.periodLengths",
      hmctsPeriodLengths,
      storedPeriodLengths,
    )

    compareField(
      "charges.sentence.sentenceServeType",
      hmctsCharge.sentence?.sentenceServeType,
      storedCharge.sentence?.sentenceServeType,
    )

    compareField(
      "charges.sentence.sentenceType",
      hmctsCharge.sentence?.sentenceType?.sentenceTypeUuid,
      storedCharge.sentence?.sentenceType?.sentenceTypeUuid,
    )

    compareField(
      "charges.sentence.convictionDate",
      hmctsCharge.sentence?.convictionDate,
      storedCharge.sentence?.convictionDate,
    )

    compareField(
      "charges.sentence.consecutiveToSentenceUuid",
      hmctsCharge.sentence?.consecutiveToSentenceUuid,
      storedCharge.sentence?.consecutiveToSentenceUuid,
    )
  }
}

private fun compareNextCourtHearing(
  hmctsAppearance: CourtAppearance,
  storedAppearance: CourtAppearance,
): List<HmctsDataOverrideEntity> {
  val overrides = mutableListOf<HmctsDataOverrideEntity>()

  fun addOverride(field: String, hmctsValue: String?, hmppsValue: String?) {
    overrides.add(
      HmctsDataOverrideEntity(
        dataType = HmctsDataType.NEXT_APPEARANCE,
        courtAppearanceUuid = storedAppearance.appearanceUuid,
        hmppsId = storedAppearance.appearanceUuid.toString(),
        hmctsId = hmctsAppearance.hmctsCourtHearingId.toString(),
        field = field,
        hmctsValue = hmctsValue,
        hmppsValue = hmppsValue,
      ),
    )
  }

  fun compareField(
    field: String,
    hmctsValue: Any?,
    hmppsValue: Any?,
  ) {
    if (hmctsValue != hmppsValue) {
      addOverride(
        field,
        hmctsValue?.toString(),
        hmppsValue?.toString(),
      )
    }
  }

  if (hmctsAppearance.nextCourtAppearance == HmctsCourtDataService.blankNextCourtAppearance()) {
    compareField(
      "nextCourtAppearance",
      null,
      storedAppearance.nextCourtAppearance,
    )
  } else {
    compareField(
      "nextCourtAppearance.courtCode",
      hmctsAppearance.nextCourtAppearance?.courtCode,
      storedAppearance.nextCourtAppearance?.courtCode,
    )

    compareField(
      "nextCourtAppearance.appearanceDate",
      hmctsAppearance.nextCourtAppearance?.appearanceDate,
      storedAppearance.nextCourtAppearance?.appearanceDate,
    )

    compareField(
      "nextCourtAppearance.appearanceTime",
      hmctsAppearance.nextCourtAppearance?.appearanceTime,
      storedAppearance.nextCourtAppearance?.appearanceTime,
    )

    val hmctsNextAppearanceType =
      hmctsAppearance.nextCourtAppearance
        ?.appearanceType
        ?.appearanceTypeUuid
        ?.takeUnless { it == Constants.nilUUID }

    compareField(
      "nextCourtAppearance.appearanceType.appearanceTypeUuid",
      hmctsNextAppearanceType,
      storedAppearance.nextCourtAppearance?.appearanceType?.appearanceTypeUuid,
    )
  }

  return overrides
}

/*
  Add comparison class so that database ids of period length not compared.
 */
data class PeriodLengthComparison(
  val years: Int?,
  val months: Int?,
  val weeks: Int?,
  val days: Int?,
  val periodLengthType: PeriodLengthType,
) {
  companion object {
    fun fromPeriodLength(periodLength: PeriodLength): PeriodLengthComparison = PeriodLengthComparison(
      years = periodLength.years,
      months = periodLength.months,
      weeks = periodLength.weeks,
      days = periodLength.days,
      periodLengthType = periodLength.periodLengthType,
    )
  }
}

data class CourtCaseData(
  val courtCaseUuid: String,
  val prisonerId: String,
)
