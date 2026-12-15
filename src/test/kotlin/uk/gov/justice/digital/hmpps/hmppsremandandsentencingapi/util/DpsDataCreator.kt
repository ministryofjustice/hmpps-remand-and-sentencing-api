package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.util

import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.AggravatingFactor
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCharge
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateFineAmount
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateImmigrationDetention
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateNextCourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreatePeriodLength
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateRecall
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateSentence
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.UploadedDocument
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.appearanceoutcome.CreateAppearanceOutcome
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.batch.BatchUpsertCourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.batch.BatchUpsertCourtCases
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.chargeoutcome.CreateChargeOutcome
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.courtappearanceschedule.UpdateCourtAppearanceSchedule
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.hmctsresultcode.CreateHmctsResultCode
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.sentencetypes.CreateSentenceType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ImmigrationDetentionNoLongerOfInterestType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ImmigrationDetentionRecordType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.PeriodLengthType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.RecallType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.RecallType.FTR_14
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ReferenceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.SentenceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.SentenceTypeClassification
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.ChargeLegacyData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.CourtAppearanceLegacyData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.PeriodLengthLegacyData
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

class DpsDataCreator {
  companion object Factory {
    const val DEFAULT_PRISONER_ID = "PRI123"
    fun dpsCreateCourtCase(
      prisonerId: String = DEFAULT_PRISONER_ID,
      appearances: List<CreateCourtAppearance> = listOf(dpsCreateCourtAppearance()),
      prisonId: String = "PRISON1",
    ): CreateCourtCase = CreateCourtCase(prisonerId, prisonId, appearances, null)

    fun dpsCreatePeriodLength(
      periodLengthUuid: UUID = UUID.randomUUID(),
      years: Int? = 1,
      months: Int? = null,
      weeks: Int? = null,
      days: Int? = null,
      periodOrder: String = "years",
      type: PeriodLengthType = PeriodLengthType.OVERALL_SENTENCE_LENGTH,
      prisonId: String = "PRISON1",
      legacyData: PeriodLengthLegacyData? = null,
    ): CreatePeriodLength = CreatePeriodLength(periodLengthUuid, years, months, weeks, days, periodOrder, type, prisonId, legacyData)

    fun dpsCreateNextCourtAppearance(
      appearanceDate: LocalDate = LocalDate.now().plusDays(2),
      appearanceTime: LocalTime? = LocalTime.of(10, 15, 0, 0),
      courtCode: String = "COURT1",
      appearanceTypeUuid: UUID = UUID.fromString("63e8fce0-033c-46ad-9edf-391b802d547a"),
      prisonId: String = "PRISON1",
      courtAppearanceSubtypeUuid: UUID? = UUID.fromString("3f1c9e42-7c8a-4c1e-9a5d-2f6b8d1a9e73"),
      hmctsHearingId: UUID? = UUID.fromString("b4633d51-2d33-4d29-87d4-ac086665f838"),
    ): CreateNextCourtAppearance = CreateNextCourtAppearance(appearanceDate, appearanceTime, courtCode, appearanceTypeUuid, prisonId, courtAppearanceSubtypeUuid, hmctsHearingId)

    fun dpsCreateCourtAppearance(
      courtCaseUuid: String? = null,
      appearanceUUID: UUID = UUID.randomUUID(),
      outcomeUuid: UUID = UUID.fromString("62412083-9892-48c9-bf01-7864af4a8b3c"),
      courtCode: String = "COURT1",
      courtCaseReference: String? = "GH123456789",
      criminalAppealOfficeReference: String? = null,
      appearanceDate: LocalDate = LocalDate.now(),
      warrantType: String = "SENTENCING",
      nextCourtAppearance: CreateNextCourtAppearance? = dpsCreateNextCourtAppearance(),
      charges: List<CreateCharge> = listOf(dpsCreateCharge()),
      overallConvictionDate: LocalDate? = LocalDate.now().minusDays(7),
      legacyData: CourtAppearanceLegacyData? = null,
      prisonId: String = "PRISON1",
      documents: List<UploadedDocument> = listOf(dpsCreateUploadedDocument()),
      periodLengths: List<CreatePeriodLength>? = listOf(dpsCreatePeriodLength()),
      hmctsCourtHearingId: UUID? = UUID.fromString("ebd29fb1-7d45-4462-9091-27ccf883ac11"),
    ): CreateCourtAppearance = CreateCourtAppearance(
      courtCaseUuid,
      appearanceUUID,
      outcomeUuid,
      courtCode,
      courtCaseReference,
      criminalAppealOfficeReference,
      appearanceDate,
      warrantType,
      nextCourtAppearance,
      charges,
      overallConvictionDate,
      legacyData,
      prisonId,
      documents,
      periodLengths,
      hmctsCourtHearingId,
    )

    fun dpsCreateNonSentencedCourtCase(
      prisonerId: String = DEFAULT_PRISONER_ID,
      appearances: List<CreateCourtAppearance> = listOf(dpsCreateNonSentencedCourtAppearance()),
      prisonId: String = "PRISON1",
    ): CreateCourtCase = dpsCreateCourtCase(prisonerId, appearances, prisonId)

    fun dpsCreateNonSentencedCourtAppearance(
      courtCaseUuid: String? = null,
      appearanceUUID: UUID = UUID.randomUUID(),
      outcomeUuid: UUID = UUID.fromString("2f585681-7b1a-44fb-a0cb-f9a4b1d9cda8"),
      courtCode: String = "COURT1",
      courtCaseReference: String? = "GH123456789",
      criminalAppealOfficeReference: String? = null,
      appearanceDate: LocalDate = LocalDate.now(),
      warrantType: String = "NON_SENTENCING",
      nextCourtAppearance: CreateNextCourtAppearance? = dpsCreateNextCourtAppearance(),
      charges: List<CreateCharge> = listOf(dpsCreateNonSentencedCharge()),
      legacyData: CourtAppearanceLegacyData? = null,
      prisonId: String = "PRISON1",
      documents: List<UploadedDocument> = listOf(dpsCreateUploadedDocument()),
    ): CreateCourtAppearance = dpsCreateCourtAppearance(
      courtCaseUuid,
      appearanceUUID,
      outcomeUuid,
      courtCode,
      courtCaseReference,
      criminalAppealOfficeReference,
      appearanceDate,
      warrantType,
      nextCourtAppearance,
      charges,
      null,
      legacyData,
      prisonId,
      documents,
      null,
    )

    fun dpsCreateNonSentencedCharge(
      appearanceUuid: UUID? = null,
      chargeUuid: UUID = UUID.randomUUID(),
      offenceCode: String = "OFF123",
      offenceStartDate: LocalDate = LocalDate.now(),
      offenceEndDate: LocalDate? = null,
      outcomeUuid: UUID? = UUID.fromString("315280e5-d53e-43b3-8ba6-44da25676ce2"),
      legacyData: ChargeLegacyData? = null,
      prisonId: String = "PRISON1",
      replacedChargeUuid: UUID? = null,
      createChargeOrder: Int? = null,
    ): CreateCharge = dpsCreateCharge(
      appearanceUuid, chargeUuid, offenceCode, offenceStartDate, offenceEndDate, outcomeUuid, null, null, legacyData, prisonId, replacedChargeUuid, createChargeOrder,
    )
    fun dpsCreateCharge(
      appearanceUuid: UUID? = null,
      chargeUuid: UUID = UUID.randomUUID(),
      offenceCode: String = "OFF123",
      offenceStartDate: LocalDate = LocalDate.now(),
      offenceEndDate: LocalDate? = null,
      outcomeUuid: UUID? = UUID.fromString("f17328cf-ceaa-43c2-930a-26cf74480e18"),
      findingOfDomesticAbuse: Boolean? = null,
      sentence: CreateSentence? = dpsCreateSentence(),
      legacyData: ChargeLegacyData? = null,
      prisonId: String = "PRISON1",
      replacedChargeUuid: UUID? = null,
      createChargeOrder: Int? = null,
      aggravatingFactors: List<AggravatingFactor> = listOf(AggravatingFactor(code = "OATC", title = "Offence Aggravated by Terrorist Connection", description = "Offence Aggravated by Terrorist Connection", displayOrder = 10)),
      hmctsChargeId: UUID? = UUID.fromString("48a3b2d1-5a5a-4233-a5ef-a27882a4436b"),
      chargeValue: BigDecimal? = null,
    ): CreateCharge = CreateCharge(
      appearanceUuid,
      chargeUuid,
      offenceCode,
      offenceStartDate,
      offenceEndDate,
      outcomeUuid,
      findingOfDomesticAbuse,
      sentence,
      legacyData,
      prisonId,
      replacedChargeUuid,
      createChargeOrder,
      hmctsChargeId,
      aggravatingFactors,
      chargeValue,
    )

    fun dpsCreateSentence(
      sentenceUuid: UUID? = UUID.randomUUID(),
      chargeNumber: String = "1",
      periodLengths: List<CreatePeriodLength> = listOf(dpsCreatePeriodLength(type = PeriodLengthType.SENTENCE_LENGTH)),
      sentenceServeType: String = "FORTHWITH",
      consecutiveToSentenceUuid: UUID? = null,
      sentenceTypeId: UUID? = UUID.fromString("1104e683-5467-4340-b961-ff53672c4f39"),
      convictionDate: LocalDate? = LocalDate.now().minusDays(7),
      fineAmount: CreateFineAmount? = null,
      prisonId: String = "PRISON1",
      status: SentenceEntityStatus? = null,
      reason: String? = null,
    ): CreateSentence = CreateSentence(
      sentenceUuid!!,
      chargeNumber,
      periodLengths,
      sentenceServeType,
      consecutiveToSentenceUuid,
      sentenceTypeId,
      convictionDate,
      fineAmount,
      prisonId,
      status,
      reason,
    )

    fun dpsCreateRecall(
      prisonerId: String = DpsDataCreator.DEFAULT_PRISONER_ID,
      revocationDate: LocalDate = LocalDate.of(2024, 1, 2),
      returnToCustodyDate: LocalDate? = LocalDate.of(2024, 2, 3),
      inPrisonOnRevocationDate: Boolean? = null,
      recallTypeCode: RecallType = FTR_14,
      createdByUsername: String = "user001",
      createdByPrison: String = "PRISON1",
      sentenceIds: List<UUID> = listOf(UUID.randomUUID()),
      calculationRequestId: Int? = null,
    ): CreateRecall = CreateRecall(
      prisonerId,
      revocationDate,
      returnToCustodyDate,
      inPrisonOnRevocationDate,
      recallTypeCode,
      createdByUsername,
      createdByPrison,
      sentenceIds,
      calculationRequestId = calculationRequestId,
    )

    fun dpsCreateUploadedDocument(
      documentUuid: UUID = UUID.randomUUID(),
      documentType: String = "REMAND_WARRANT",
      documentName: String = "document.pdf",
    ): UploadedDocument = UploadedDocument(documentUuid, documentType, documentName)

    fun dpsCreateImmigrationDetention(
      prisonerId: String = DEFAULT_PRISONER_ID,
      immigrationDetentionRecordType: ImmigrationDetentionRecordType = ImmigrationDetentionRecordType.IS91,
      recordDate: LocalDate = LocalDate.of(2021, 1, 1),
      homeOfficeReferenceNumber: String? = null,
      noLongerOfInterestReason: ImmigrationDetentionNoLongerOfInterestType? = null,
      noLongerOfInterestComment: String? = null,
      createdByUsername: String = "aUser",
      createdByPrison: String = "PRI",
      appearanceOutcomeUuid: UUID = UUID.fromString("5c670576-ffbf-4005-8d54-4aeba7bf1a22"),
      courtAppearanceUuid: UUID? = null,
    ): CreateImmigrationDetention = CreateImmigrationDetention(
      prisonerId, appearanceOutcomeUuid, immigrationDetentionRecordType, recordDate, homeOfficeReferenceNumber, noLongerOfInterestReason, noLongerOfInterestComment, createdByUsername, createdByPrison, courtAppearanceUuid,
    )

    fun createChargeOutcome(
      outcomeUuid: UUID? = null,
      outcomeName: String = "A Charge outcome",
      nomisCode: String = "56",
      outcomeType: String = "REMAND",
      displayOrder: Int = 50,
      dispositionCode: String = "INTERIM",
      hmctsCode: String? = null,
      status: ReferenceEntityStatus = ReferenceEntityStatus.ACTIVE,
    ): CreateChargeOutcome = CreateChargeOutcome(
      outcomeUuid,
      outcomeName,
      nomisCode,
      outcomeType,
      displayOrder,
      dispositionCode,
      hmctsCode,
      status,
    )

    fun createHmctsResultCode(
      resultUuid: UUID? = null,
      resultName: String = "Test result",
      resultCode: String = "XYZ",
      outcomeUuid: UUID = UUID.fromString("75af661d-df31-4f1f-b8d6-f0c490a0b87d"), // Default to immigration outcome, which won't have a hmcts result code.
      status: ReferenceEntityStatus = ReferenceEntityStatus.ACTIVE,
      sentenceTypeClassification: SentenceTypeClassification? = SentenceTypeClassification.STANDARD,
    ): CreateHmctsResultCode = CreateHmctsResultCode(
      resultUuid,
      resultName,
      resultCode,
      outcomeUuid,
      status,
      sentenceTypeClassification,
    )

    fun createAppearanceOutcome(
      outcomeUuid: UUID? = null,
      outcomeName: String = "An appearance outcome",
      nomisCode: String = "56",
      outcomeType: String = "REMAND",
      warrantType: String = "NON_SENTENCING",
      displayOrder: Int = 50,
      relatedChargeOutcomeUuid: UUID = UUID.fromString("315280e5-d53e-43b3-8ba6-44da25676ce2"),
      isSubList: Boolean = false,
      dispositionCode: String = "INTERIM",
      status: ReferenceEntityStatus = ReferenceEntityStatus.ACTIVE,
    ): CreateAppearanceOutcome = CreateAppearanceOutcome(
      outcomeUuid,
      outcomeName,
      nomisCode,
      outcomeType,
      warrantType,
      displayOrder,
      relatedChargeOutcomeUuid,
      isSubList,
      dispositionCode,
      status,
    )

    fun createSentenceType(
      sentenceTypeUuid: UUID? = UUID.randomUUID(),
      description: String? = "A Sentence Type description",
      minAgeInclusive: Int? = null,
      maxAgeExclusive: Int? = null,
      minDateInclusive: LocalDate? = null,
      maxDateExclusive: LocalDate? = null,
      minOffenceDateInclusive: LocalDate? = null,
      maxOffenceDateExclusive: LocalDate? = null,
      classification: SentenceTypeClassification? = SentenceTypeClassification.STANDARD,
      hintText: String? = null,
      nomisCjaCode: String? = "56",
      nomisSentenceCalcType: String? = "2020",
      displayOrder: Int? = 50,
      status: ReferenceEntityStatus? = ReferenceEntityStatus.ACTIVE,
      isRecallable: Boolean? = true,
    ): CreateSentenceType = CreateSentenceType(
      sentenceTypeUuid,
      description,
      minAgeInclusive,
      maxAgeExclusive,
      minDateInclusive,
      maxDateExclusive,
      minOffenceDateInclusive,
      maxOffenceDateExclusive,
      classification,
      hintText,
      nomisCjaCode,
      nomisSentenceCalcType,
      displayOrder,
      status,
      isRecallable,
    )

    fun updateCourtAppearanceSchedule(
      courtCode: String = "COURT2",
      reasonCode: String = "PS",
      start: LocalDateTime = LocalDateTime.now().plusDays(3).withHour(11).withMinute(30).truncatedTo(
        ChronoUnit.MINUTES,
      ),
      comments: String? = "Some comments",
      prisonCode: String = "PRISON",
    ): UpdateCourtAppearanceSchedule = UpdateCourtAppearanceSchedule(
      courtCode,
      reasonCode,
      start,
      comments,
      prisonCode,
    )

    fun batchUpsertCourtCase(
      prisonerId: String = DEFAULT_PRISONER_ID,
      prisonId: String = "PRISON1",
      courtCaseUuid: String = UUID.randomUUID().toString(),
      appearances: List<CreateCourtAppearance> = listOf(dpsCreateNonSentencedCourtAppearance()),
    ): BatchUpsertCourtCase = BatchUpsertCourtCase(prisonerId, prisonId, courtCaseUuid, appearances, null)

    fun batchUpsertCourtCases(courtCases: List<BatchUpsertCourtCase> = listOf(batchUpsertCourtCase())): BatchUpsertCourtCases = BatchUpsertCourtCases(courtCases)
  }
}
