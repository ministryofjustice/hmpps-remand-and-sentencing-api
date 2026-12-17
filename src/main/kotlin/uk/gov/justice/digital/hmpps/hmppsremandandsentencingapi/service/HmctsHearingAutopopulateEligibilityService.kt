package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service

import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.CourtDataIngestionApiClient
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtHearing
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.config.FeaturesConfig
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.ExistingCaseReferenceAndId
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HmctsAutopopulateFeature
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HmctsAutopopulateFeatureType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.HmctsHearingAutopopulateEligibility
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository.CourtCaseRepository
import java.time.LocalDate
import java.util.UUID

@Component
class HmctsHearingAutopopulateEligibilityService(
  val courtDataIngestionApi: CourtDataIngestionApiClient,
  val courtCaseService: CourtCaseService,
  val courtCaseRepository: CourtCaseRepository,
  val featuresConfig: FeaturesConfig,
) {
  @Transactional(readOnly = true)
  fun areHmctsHearingsEligibleForAutopopulate(hmctsHearingIdPair: List<HmctsHearingIdPair>): List<HmctsHearingAutopopulateEligibility> = hmctsHearingIdPair.map {
    val hearing = courtDataIngestionApi.getCourtHearing(it.hearingId, it.prisonerNumber)
    isHmctsHearingEligibleForAutopopulate(hearing, it.prisonerNumber)
  }

  @Transactional(readOnly = true)
  fun isHmctsHearingEligibleForAutopopulate(hearing: HmctsCourtHearing, prisonerNumber: String): HmctsHearingAutopopulateEligibility {
    val hasWarrantAndPcr = hearing.documents.any { it.isWarrant() } && hearing.documents.any { it.isPcr() }

    val cases = hearing.caseReferences.mapNotNull { courtCaseRepository.findCourtCasesByPrisonerAndCourtCaseReference(prisonerNumber, "%$it%").maxByOrNull { it.appearances.maxOf { it.appearanceDate } } }
    val casesWithHearings = cases.mapNotNull { courtCaseService.getCourtCaseByUuid(it.caseUniqueIdentifier)?.record }
    var caseIdentifiers = casesWithHearings.filter { it.latestAppearance?.courtCaseReference != null }.map { ExistingCaseReferenceAndId(it.latestAppearance!!.courtCaseReference!!, it.courtCaseUuid) }
    val anyHearingOnSameDate = casesWithHearings.any { case -> case.appearances.any { it.appearanceDate == hearing.hearingDate } }

    if (!hasWarrantAndPcr) {
      return HmctsHearingAutopopulateEligibility(
        prisonerNumber = prisonerNumber,
        hearingId = hearing.hearingId,
        cases = caseIdentifiers,
        features = emptyList(),
        hasBeenCompleted = false,
        hasWarrantAndPcr = false,
      )
    }

    val anyRemandWarrant = hearing.documents.any { it.isRemandWarrant() }
    val anySentencingWarrant = hearing.documents.any { it.isSentenceWarrant() }
    val mixedWarrants = anyRemandWarrant && anySentencingWarrant
    if (mixedWarrants) {
      return HmctsHearingAutopopulateEligibility(
        prisonerNumber = prisonerNumber,
        hearingId = hearing.hearingId,
        cases = caseIdentifiers,
        listOf(HmctsAutopopulateFeature(HmctsAutopopulateFeatureType.MIXED_WARRANTS, false)),
      )
    }

    if (hearing.caseReferences.size > 1) {
      return HmctsHearingAutopopulateEligibility(
        prisonerNumber = prisonerNumber,
        hearingId = hearing.hearingId,
        cases = caseIdentifiers,
        listOf(HmctsAutopopulateFeature(HmctsAutopopulateFeatureType.MULTIPLE_CASE_REFERENCES, false)),
      )
    }

    if (anyHearingOnSameDate) {
      return HmctsHearingAutopopulateEligibility(
        prisonerNumber = prisonerNumber,
        hearingId = hearing.hearingId,
        cases = caseIdentifiers,
        features = listOf(),
        hasBeenCompleted = true,
      )
    }

    val features = mutableListOf<HmctsAutopopulateFeature>()

    if (hearing.isRemandHearing()) {
      features.add(HmctsAutopopulateFeature(HmctsAutopopulateFeatureType.REMAND_WARRANT, true))
    } else if (hearing.isSentenceHearing()) {
      features.add(
        HmctsAutopopulateFeature(
          HmctsAutopopulateFeatureType.SENTENCING_WARRANT,
          featuresConfig.hmctsWarrantThingToDo.sentencingEnabled,
        ),
      )
    }
    if (casesWithHearings.isNotEmpty()) {
      val hearingCharges = hearing.charges.map {
        ChargeIdentifier(
          it.code,
          it.startDate,
          it.endDate,
        )
      }
      val caseWithMatchingCharges = casesWithHearings.find { findMatchingCharges(hearingCharges, it) }
      if (caseWithMatchingCharges != null) {
        caseIdentifiers = caseIdentifiers.filter { it.caseUniqueIdentifier == caseWithMatchingCharges.courtCaseUuid }
        features.add(
          HmctsAutopopulateFeature(
            HmctsAutopopulateFeatureType.EXISTING_CASE_MATCHING_CHARGES,
            if (hearing.isRemandHearing()) featuresConfig.hmctsWarrantThingToDo.repeatRemandHearingEnabled else false,
          ),
        )
      } else {
        features.add(
          HmctsAutopopulateFeature(
            HmctsAutopopulateFeatureType.EXISTING_CASE_DIFFERENT_CHARGES,
            if (hearing.isRemandHearing()) featuresConfig.hmctsWarrantThingToDo.repeatRemandHearingEnabled else false,
          ),
        )
      }
    }

    return HmctsHearingAutopopulateEligibility(
      prisonerNumber = prisonerNumber,
      hearingId = hearing.hearingId,
      cases = caseIdentifiers,
      features,
    )
  }

  private fun findMatchingCharges(
    hearingCharges: List<ChargeIdentifier>,
    case: CourtCase,
  ): Boolean {
    val existingCharges = case.latestAppearance?.charges?.map {
      ChargeIdentifier(
        it.offenceCode,
        it.offenceStartDate ?: LocalDate.MIN,
        it.offenceEndDate,
      )
    } ?: emptyList()

    return hearingCharges.groupingBy { it }.eachCount() ==
      existingCharges.groupingBy { it }.eachCount()
  }
}

data class HmctsHearingIdPair(
  val prisonerNumber: String,
  val hearingId: UUID,
)

data class ChargeIdentifier(
  val offenceCode: String,
  val startDate: LocalDate,
  val endDate: LocalDate?,
)
