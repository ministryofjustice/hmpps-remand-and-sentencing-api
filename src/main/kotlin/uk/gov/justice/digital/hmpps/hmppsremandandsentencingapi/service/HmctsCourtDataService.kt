package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service

import jakarta.persistence.EntityNotFoundException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.CourtDataIngestionApiClient
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.DocumentManagementApiClient
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.DocumentManagementApiDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtCharge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtHearing
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsCourtResult
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.HmctsResultKeys
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.client.dto.PrisonSearchDetails
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.AggravatingFactor
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.AppearanceType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.Charge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.ChargeOutcome
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtAppearanceOutcome
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.NextCourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.PeriodLength
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.Sentence
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.UploadedDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.courtappearanceschedule.DeleteCourtAppearanceStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.hmctsresultcode.HmctsResultCode
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.sentencetypes.SentenceTypeDetails
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.event.EventSource
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.AggravatingFactorStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.PeriodLengthType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ReferenceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.SentenceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.SentenceTypeClassification
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.externalapi.PrisonSearchService
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.wordingparser.HmctsMonetaryValueWordingParser
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.wordingparser.HmctsOffenceDateWordingParser
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.wordingparser.HmctsSuspendedSentenceOffenceCodeWordingParser
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.wordingparser.OffenceDates
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util.Constants
import java.time.LocalDate
import java.time.LocalTime
import java.time.Period
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.collections.isNotEmpty

@Component
class HmctsCourtDataService(
  val prisonerSearchService: PrisonSearchService,
  val courtDataIngestionApi: CourtDataIngestionApiClient,
  val documentService: DocumentManagementApiClient,
  val hmctsResultCodeService: HmctsResultCodeService,
  val appearanceOutcomeService: AppearanceOutcomeService,
  val sentenceTypeService: SentenceTypeService,
  val aggravatingFactorsService: AggravatingFactorsService,
) {

  fun getCourtAppearanceFromHmctsHearingId(courtHearingId: UUID, prisonerNumber: String): CourtAppearance {
    val hearing = courtDataIngestionApi.getCourtHearing(courtHearingId, prisonerNumber)
    return getCourtAppearance(hearing, prisonerNumber)
  }

  private fun getCourtAppearance(hearing: HmctsCourtHearing, prisonerNumber: String): CourtAppearance {
    val prisoner = prisonerSearchService.getPrisoner(prisonerNumber) ?: throw EntityNotFoundException("No prisoner found for  $prisonerNumber")
    val documents = documentService.getDocumentsByIds(hearing.documents.map { it.documentId.toString() })
      .filter { it.duplicateOf == null }
    val resultCodes = hmctsResultCodeService.getAllByStatus(listOf(ReferenceEntityStatus.ACTIVE))
    val aggravatingFactors = aggravatingFactorsService.getAllByStatuses(listOf(AggravatingFactorStatus.ACTIVE))
    val anyConviction = hearing.charges.any { it.convictionDate != null }
    var charges = hearing.charges.mapNotNull { mapCharge(it, prisoner, resultCodes, aggravatingFactors, anyConviction) }

    charges = setFirstSentencedChargeToForthwith(charges)

    val appearanceOutcome = appearanceOutcome(charges)
    val periodLengths = overallPeriodLengths(hearing)

    return CourtAppearance(
      appearanceUuid = UUID.randomUUID(),
      outcome = appearanceOutcome,
      courtCode = hearing.courtCode ?: Constants.nilUUID.toString(),
      courtCaseReference = hearing.caseReferences.firstOrNull(),
      criminalAppealOfficeReference = null,
      appearanceDate = hearing.hearingDate,
      warrantType = mapWarrantType(hearing),
      nextCourtAppearance = mapNextCourtAppearance(hearing),
      charges = charges,
      overallConvictionDate = overallConvictionDate(charges),
      legacyData = null,
      documents = mapDocuments(hearing, documents),
      source = EventSource.DPS,
      deleteStatus = DeleteCourtAppearanceStatus.SUPPORTED,
      periodLengths = periodLengths,
      hmctsCourtHearingId = hearing.hearingId,
    )
  }

  private fun overallConvictionDate(charges: List<Charge>): LocalDate? {
    val convictionDates = charges.mapNotNull { it.sentence?.convictionDate }.distinct()
    if (convictionDates.size == 1) {
      return convictionDates.first()
    }
    return null
  }

  private fun setFirstSentencedChargeToForthwith(charges: List<Charge>): List<Charge> {
    val firstConcurrentCharge = charges.find { it.sentence?.sentenceServeType == "CONCURRENT" }
    return charges.map {
      if (it == firstConcurrentCharge) {
        it.copy(
          sentence = it.sentence!!.copy(
            sentenceServeType = "FORTHWITH",
          ),
        )
      } else {
        it
      }
    }
  }

  private fun mapDocuments(hearing: HmctsCourtHearing, documents: List<DocumentManagementApiDocument>) = hearing.documents.mapNotNull {
    documents.find { document -> document.documentUuid == it.documentId }
      ?.let { document ->
        UploadedDocument(
          it.documentId,
          mapDocumentType(it.documentType),
          document.documentFilename,
        )
      }
  }

  /*
   * We can populate the overall outcome of a hearing if:
   * 1. All charges have a RaS outcome.
   * AND EITHER:
   * 2. All outcomes of the most important type (See OUTCOME_TYPE_IMPORTANCE_ORDER), are the same.
   * OR
   * 3. If there is a sentencing outcome, in which case find the outcome most important by SENTENCING_OUTCOME_IMPORTANCE_ORDER
   */
  private fun appearanceOutcome(charges: List<Charge>): CourtAppearanceOutcome? {
    val chargeOutcomes = charges.mapNotNull { it.outcome }
    if (chargeOutcomes.size != charges.size) return null
    val mostImportantOutcomesMapped = chargeOutcomes.groupBy { it.outcomeType }
    val mostImportantOutcomeIds = OUTCOME_TYPE_IMPORTANCE_ORDER.firstNotNullOfOrNull { key ->
      mostImportantOutcomesMapped[key]?.takeIf { it.isNotEmpty() }
    }?.map { it.outcomeUuid }

    val overallChargeOutcomeId = if (mostImportantOutcomeIds?.distinct()?.size == 1) {
      mostImportantOutcomeIds.first()
    } else if (mostImportantOutcomesMapped.containsKey("SENTENCING")) {
      SENTENCING_OUTCOME_IMPORTANCE_ORDER.find { outcomeId ->
        mostImportantOutcomeIds!!.contains(outcomeId)
      }
    } else {
      null
    }

    return if (overallChargeOutcomeId != null) {
      // All charge outcomes the same and non-null, find matching appearance outcome.
      val appearanceOutcomes = appearanceOutcomeService.getAllByStatus(listOf(ReferenceEntityStatus.ACTIVE))
      appearanceOutcomes.find { it.relatedChargeOutcomeUuid == overallChargeOutcomeId }
    } else {
      null
    }
  }

  private fun overallPeriodLengths(hearing: HmctsCourtHearing): List<PeriodLength> {
    val overallLengthResult = hearing.charges.firstNotNullOfOrNull { charge -> charge.results.firstNotNullOfOrNull { result -> result.findValue(HmctsResultKeys.TOTAL_CUSTODIAL_PERIOD) } }
    return if (overallLengthResult != null) {
      val overallDuration = HmctsDurationParts.parseDuration(overallLengthResult)
      listOf(
        PeriodLength(
          years = overallDuration.years,
          months = overallDuration.months,
          weeks = overallDuration.weeks,
          days = overallDuration.days,
          periodOrder = "years,months,weeks,days",
          periodLengthType = PeriodLengthType.OVERALL_SENTENCE_LENGTH,
          legacyData = null,
          periodLengthUuid = UUID.randomUUID(),
        ),
      )
    } else {
      emptyList()
    }
  }

  private fun mapNextCourtAppearance(hearing: HmctsCourtHearing): NextCourtAppearance? {
    val nextHearings = hearing.charges.flatMap { it.results.mapNotNull { result -> result.nextHearing } }.distinct()
    if (nextHearings.isEmpty()) {
      return null
    }
    if (nextHearings.size > 1) {
      return blankNextCourtAppearance()
    }
    val nextAppearance = nextHearings.first()
    if (nextAppearance.hearingDate == null) {
      return blankNextCourtAppearance()
    }
    return NextCourtAppearance(
      appearanceDate = nextAppearance.hearingDate.toLocalDate(),
      appearanceTime = nextAppearance.hearingDate.toLocalTime(),
      courtCode = nextAppearance.hmppsCourtId ?: Constants.nilUUID.toString(),
      appearanceType = AppearanceType(
        appearanceTypeUuid = Constants.nilUUID,
        description = "Unknown appearance type",
        displayOrder = 1,
        hasSubtypes = false,
      ),
      futureSkeletonAppearanceUuid = Constants.nilUUID,
      courtAppearanceSubType = null,
      hmctsCourtHearingId = nextAppearance.hearingId,
    )
  }

  private fun mapCharge(
    charge: HmctsCourtCharge,
    prisoner: PrisonSearchDetails,
    resultCodes: List<HmctsResultCode>,
    aggravatingFactors: List<AggravatingFactor>,
    anyConviction: Boolean,
  ): Charge? {
    if (charge.results.isEmpty()) return null
    val resultsWithMapping = charge.results.filter { result -> resultCodes.find { result.code == it.resultCode } != null }
    val resultsWithMostImportantMapping = findMostImportantMappingResults(resultCodes, resultsWithMapping)
    val factors = aggravatingFactors.filter { factor -> charge.results.find { it.code == factor.code } != null }
    val findingOfDomesticAbuse = charge.results.any { it.code == FINDING_OF_DOMESTIC_ABUSE_RESULT_CODE }
    val sentenceResultCode = if (resultsWithMostImportantMapping?.size == 1) {
      val resultCode = resultsWithMostImportantMapping.first().code
      if (resultCode == "RI" && anyConviction) {
        null
      } else {
        resultCodes.find { it.resultCode == resultCode }
      }
    } else {
      null
    }
    val sentence = mapSentence(charge, prisoner, resultsWithMostImportantMapping, sentenceResultCode)
    val outcome = sentenceResultCode?.outcome
    val offenceCode = if (sentence != null && SUSPENDED_SENTENCE_OUTCOME_UUID == outcome?.outcomeUuid) {
      HmctsSuspendedSentenceOffenceCodeWordingParser(charge.wording).parseSuspendedSentenceOffenceCode() ?: charge.code
    } else {
      charge.code
    }
    val value = if (Constants.monetaryValueOffences.contains(offenceCode)) {
      HmctsMonetaryValueWordingParser(charge.wording).parseMonetaryValue()
    } else {
      null
    }
    val wordingOffenceDates = HmctsOffenceDateWordingParser(charge.wording).parseOffenceDates()
    val offenceDates = if (isDiscrepancyWithWordingAndStructuredOffenceDates(charge, wordingOffenceDates)) {
      null
    } else {
      OffenceDates(charge.startDate, charge.endDate)
    }
    return Charge(
      chargeUuid = UUID.randomUUID(),
      offenceCode = offenceCode,
      offenceStartDate = offenceDates?.startDate,
      offenceEndDate = offenceDates?.endDate,
      outcome = outcome,
      aggravatingFactors = factors,
      sentence = sentence,
      legacyData = null,
      mergedFromCase = null,
      createdAt = ZonedDateTime.now(),
      findingOfDomesticAbuse = if (sentence == null || !findingOfDomesticAbuse) null else true,
      hmctsChargeId = charge.chargeId,
      value = value,
    )
  }

  private fun isDiscrepancyWithWordingAndStructuredOffenceDates(
    charge: HmctsCourtCharge,
    wordingOffenceDates: OffenceDates?,
  ): Boolean {
    // Unable to parse offence dates from wording, use structured data.
    if (wordingOffenceDates == null) {
      return false
    }

    // Wording and structured data match
    if (wordingOffenceDates.startDate == charge.startDate && wordingOffenceDates.endDate == charge.endDate) {
      return false
    }

    // Special cases where one data set has the same start date and end date, but only one data present in other.
    if (charge.startDate == charge.endDate && charge.startDate == wordingOffenceDates.startDate && wordingOffenceDates.endDate == null) {
      return false
    }
    if (wordingOffenceDates.startDate == wordingOffenceDates.endDate && wordingOffenceDates.startDate == charge.startDate && charge.endDate == null) {
      return false
    }

    return true
  }

  private fun findMostImportantMappingResults(
    resultCodes: List<HmctsResultCode>,
    resultsWithMapping: List<HmctsCourtResult>,
  ): List<HmctsCourtResult>? {
    val grouped = resultsWithMapping.groupBy { result -> resultCodes.find { it.resultCode == result.code }?.outcome?.outcomeType }
    return OUTCOME_TYPE_IMPORTANCE_ORDER.firstNotNullOfOrNull { key ->
      grouped[key]?.takeIf { it.isNotEmpty() }
    }
  }

  private fun mapSentence(
    charge: HmctsCourtCharge,
    prisoner: PrisonSearchDetails,
    resultsWithMapping: List<HmctsCourtResult>?,
    hmctsResultCode: HmctsResultCode?,
  ): Sentence? {
    val outcome: ChargeOutcome? = hmctsResultCode?.outcome

    if (resultsWithMapping?.size != 1 || outcome == null || outcome.outcomeType != "SENTENCING") {
      return null
    }

    val result = resultsWithMapping[0]
    val consecutive = result.findValue(HmctsResultKeys.CONSECUTIVE_TO_OFFENCE) != null

    if (!result.hasAnySentencingKey()) {
      return null
    }

    var expectedClassification: SentenceTypeClassification? = null
    val sentenceTypes = if (charge.convictionDate == null) {
      emptyList()
    } else {
      expectedClassification = hmctsResultCode.sentenceTypeClassification
      val convictionDate = charge.convictionDate
      val age = Period.between(prisoner.dateOfBirth, convictionDate).years
      val offenceDate = charge.endDate ?: charge.startDate
      sentenceTypeService.search(
        age,
        convictionDate,
        listOf(ReferenceEntityStatus.ACTIVE),
        offenceDate,
        outcome.outcomeUuid,
      ).filter {
        val classificationMatches = expectedClassification == null || expectedClassification == it.classification
        val ora =
          expectedClassification != SentenceTypeClassification.STANDARD ||
            it.description.contains("ORA") != offenceDate.isBefore(
              ORA_DATE,
            )
        val edsStsMatch: Boolean = if (expectedClassification == SentenceTypeClassification.EXTENDED) doesSentenceTypeMatchEDSorSTS(it, result) else true
        return@filter classificationMatches && ora && edsStsMatch
      }
    }

    val sentenceType = if (sentenceTypes.size != 1) {
      null
    } else {
      sentenceTypeService.findByUuid(sentenceTypes.first().sentenceTypeUuid)
    }

    log.debug("Found sentence types: ${sentenceTypes.size}, ${sentenceTypes.joinToString(", ") { it.description }}")

    val periods = mutableListOf<PeriodLength>()
    periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.IMPRISONMENT_PERIOD, PeriodLengthType.SENTENCE_LENGTH))
    if (periods.isEmpty()) {
      periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.CUSTODIAL_PERIOD, PeriodLengthType.SENTENCE_LENGTH))
    }
    if (!result.findValue(HmctsResultKeys.LESSER_TERM_IMPOSED).isNullOrEmpty()) {
      periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.LESSER_TERM_IMPOSED, PeriodLengthType.SENTENCE_LENGTH))
    } else {
      periods.addIfNotNull(
        periodLengthFromResult(
          result,
          HmctsResultKeys.ORIGINAL_CUSTODY_TERM,
          PeriodLengthType.SENTENCE_LENGTH,
        ),
      )
    }
    periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.PERIOD_OF_DETENTION_AND_TRAINING, PeriodLengthType.TERM_LENGTH))
    periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.APPROPRIATE_CUSTODIAL_TERM, PeriodLengthType.CUSTODIAL_TERM))
    periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.EXTENSION_PERIOD, PeriodLengthType.LICENCE_PERIOD))
    periods.addIfNotNull(periodLengthFromResult(result, HmctsResultKeys.MINIMUM_TERM, PeriodLengthType.TARIFF_LENGTH))

    if (expectedClassification == SentenceTypeClassification.SOPC) {
      periods.addIfNotNull(sopcYearLicensePeriodLength())
    }

    return Sentence(
      sentenceUuid = UUID.randomUUID(),
      chargeNumber = "-1",
      periodLengths = periods,
      consecutiveToSentenceUuid = null,
      sentenceServeType = if (consecutive) "CONSECUTIVE" else "CONCURRENT",
      sentenceType = sentenceType,
      convictionDate = charge.convictionDate,
      fineAmount = null,
      legacyData = null,
      hasRecall = false,
      status = SentenceEntityStatus.ACTIVE,
    )
  }

  fun doesSentenceTypeMatchEDSorSTS(sentenceType: SentenceTypeDetails, result: HmctsCourtResult): Boolean = if (EDS_RESULT_CODES.contains(result.code)) {
    EDS_SENTENCE_TYPES.contains(sentenceType.sentenceTypeUuid)
  } else if (STS_RESULT_CODES.contains(result.code)) {
    STS_SENTENCE_TYPES.contains(sentenceType.sentenceTypeUuid)
  } else {
    true
  }

  private fun mapDocumentType(documentType: String): String = if (documentType == "PRISON_COURT_REGISTER") {
    "PRISON_COURT_REGISTER"
  } else {
    "HMCTS_WARRANT"
  }

  private fun mapWarrantType(hearing: HmctsCourtHearing): String = if (hearing.documents.any { it.documentType == "SENTENCING_WARRANT" }) {
    "SENTENCING"
  } else {
    "NON_SENTENCING"
  }

  private fun periodLengthFromResult(result: HmctsCourtResult, key: HmctsResultKeys, periodLengthType: PeriodLengthType): PeriodLength? {
    val periodValue = result.findValue(key)
    if (periodValue.isNullOrEmpty()) {
      return null
    }
    return HmctsDurationParts.parseDuration(periodValue).toPeriodLength(periodLengthType)
  }

  private fun sopcYearLicensePeriodLength() = PeriodLength(
    years = 1,
    months = null,
    weeks = null,
    days = null,
    periodOrder = "years,months,weeks,days",
    periodLengthType = PeriodLengthType.LICENCE_PERIOD,
    legacyData = null,
    periodLengthUuid = UUID.randomUUID(),
  )

  companion object {
    private const val FINDING_OF_DOMESTIC_ABUSE_RESULT_CODE = "FODA"
    private val EDS_RESULT_CODES = listOf("EXTDVSU", "EXTDVS", "EXTIVS")
    private val EDS_SENTENCE_TYPES = listOf(
      UUID.fromString("0da58738-2db6-4fba-8f65-438284019756"),
      UUID.fromString("18d5af6d-2fa7-4166-a4c9-8381a1e3c7e0"),
      UUID.fromString("f1ddc9d6-3c2e-419a-b54d-4e05c92a0f55"),
    )
    private val STS_RESULT_CODES = listOf("STSDY", "STSI")
    private val STS_SENTENCE_TYPES = listOf(
      UUID.fromString("b14be497-e9fe-4b67-913b-91b6c27a57c4"),
      UUID.fromString("0e822fe7-80dd-4c5d-b477-33b7109058c9"),
    )
    private val SUSPENDED_SENTENCE_OUTCOME_UUID = UUID.fromString("8a5c4f7d-8e9c-4c1b-9f8e-2f4a3a6d0b21")
    val ORA_DATE = LocalDate.of(2015, 2, 1)
    private val log = LoggerFactory.getLogger(this::class.java)
    val OUTCOME_TYPE_IMPORTANCE_ORDER = listOf(
      "SENTENCING",
      "REMAND",
      "NON_CUSTODIAL",
    )
    val SENTENCING_OUTCOME_IMPORTANCE_ORDER = listOf(
      UUID.fromString("f17328cf-ceaa-43c2-930a-26cf74480e18"),
      UUID.fromString("3a1d8f72-7b2e-4f5c-8d4a-6c9e1b7f2d03"),
      UUID.fromString("8a5c4f7d-8e9c-4c1b-9f8e-2f4a3a6d0b21"),
      UUID.fromString("cc7efcbd-88a1-4cfd-99aa-8e8eacc8e8cb"),
      UUID.fromString("0460ad51-04ea-402a-a249-b152b052a385"),
    )

    /*
      Blank next court appearance indicates that there is a next court appearance, but date/time/location can't be found.
     */
    fun blankNextCourtAppearance(): NextCourtAppearance = NextCourtAppearance(
      appearanceDate = LocalDate.MIN,
      appearanceTime = LocalTime.MIN,
      courtCode = Constants.nilUUID.toString(),
      appearanceType = AppearanceType(
        appearanceTypeUuid = Constants.nilUUID,
        description = "Unknown appearance type",
        displayOrder = 1,
        hasSubtypes = false,
      ),
      futureSkeletonAppearanceUuid = Constants.nilUUID,
      courtAppearanceSubType = null,
      hmctsCourtHearingId = null,
    )
  }
}

fun <T> MutableList<T>.addIfNotNull(item: T?) {
  item?.let(::add)
}
