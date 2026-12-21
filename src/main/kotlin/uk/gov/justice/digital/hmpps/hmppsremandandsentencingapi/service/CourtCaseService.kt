package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service

import jakarta.persistence.EntityNotFoundException
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtCaseCountNumbers
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtCases
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.SentencedCharges
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.UpdateCourtCaseStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.batch.BatchUpsertCourtCases
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.paged.PagedCourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.paged.SearchCourtCasesPage
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.person.PeopleStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.person.PersonCourtCaseCount
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.person.PersonStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.unconfirmedsentencefix.UnconfirmedCourtCases
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.validate.CourtCaseValidationDate
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.CourtCaseHierarchyData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.EventMetadata
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.EventType
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.RecordResponse
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.RecordResponseWithDocumentUpdates
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.domain.util.EventMetadataCreator
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.error.ImmutableCourtCaseException
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.CourtAppearanceEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.CourtCaseEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.audit.CourtCaseHistoryEntity
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.AppealOutcome
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.ChangeSource
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.CourtAppearanceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.CourtCaseEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.PagedCourtCaseOrderBy
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.SentenceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository.CourtCaseRepository
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository.audit.CourtCaseHistoryRepository
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.legacy.CourtCaseReferenceService
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

@Service
class CourtCaseService(
  private val courtCaseRepository: CourtCaseRepository,
  private val courtAppearanceService: CourtAppearanceService,
  private val serviceUserService: ServiceUserService,
  private val fixManyChargesToSentenceService: FixManyChargesToSentenceService,
  private val courtCaseHistoryRepository: CourtCaseHistoryRepository,
  private val courtCaseReferenceService: CourtCaseReferenceService,
) {

  @Transactional
  fun putCourtCase(createCourtCase: CreateCourtCase, caseUniqueIdentifier: String): RecordResponseWithDocumentUpdates<CourtCaseEntity> {
    val (courtCase, eventsToEmit) = upsertCourtCase(CourtCaseEntity.from(createCourtCase, serviceUserService.getUsername(), caseUniqueIdentifier), createCourtCase.prisonerId)
    val (savedCourtCase, appearanceEventsToEmit, documentUpdates) = saveCourtCaseAppearances(courtCase, createCourtCase)
    eventsToEmit.addAll(appearanceEventsToEmit)
    courtCaseReferenceService.updateCourtCaseEntity(courtCase).takeIf { it.hasUpdated }?.let {
      eventsToEmit.add(
        EventMetadataCreator.courtCaseEventMetadata(it.prisonerId, it.courtCaseId, EventType.LEGACY_COURT_CASE_REFERENCES_UPDATED),
      )
    }
    return RecordResponseWithDocumentUpdates(
      savedCourtCase,
      eventsToEmit,
      documentUpdates,
    )
  }

  private fun upsertCourtCase(courtCaseEntity: CourtCaseEntity, prisonerId: String): RecordResponse<CourtCaseEntity> {
    val eventsToEmit = mutableSetOf<EventMetadata>()
    var eventType = EventType.COURT_CASE_UPDATED
    val storedCourtCase = courtCaseRepository.findByCaseUniqueIdentifier(courtCaseEntity.caseUniqueIdentifier) ?: courtCaseRepository.save(courtCaseEntity).also { eventType = EventType.COURT_CASE_INSERTED }
    if (prisonerId != storedCourtCase.prisonerId) {
      throw ImmutableCourtCaseException("Cannot change prisoner id in a court case")
    }
    eventsToEmit.add(
      EventMetadataCreator.courtCaseEventMetadata(
        storedCourtCase.prisonerId,
        storedCourtCase.caseUniqueIdentifier,
        eventType,
      ),
    )
    return RecordResponse(storedCourtCase, eventsToEmit)
  }

  @Transactional
  fun updateCourtCaseStatus(courtCaseUuid: String, updateCourtCaseStatus: UpdateCourtCaseStatus): Set<EventMetadata> {
    val courtCase = courtCaseRepository.findByCaseUniqueIdentifier(courtCaseUuid)
      ?: throw EntityNotFoundException("No court case found at $courtCaseUuid")
    require(updateCourtCaseStatus.status == CourtCaseEntityStatus.ACTIVE || updateCourtCaseStatus.status == CourtCaseEntityStatus.INACTIVE) {
      "Court case status can only be set to ACTIVE or INACTIVE via this endpoint"
    }
    if (courtCase.statusId == CourtCaseEntityStatus.DELETED || courtCase.statusId == CourtCaseEntityStatus.MERGED) {
      throw ImmutableCourtCaseException("Cannot change status of a court case with status ${courtCase.statusId}")
    }
    courtCase.statusId = updateCourtCaseStatus.status
    courtCase.reason = if (updateCourtCaseStatus.status == CourtCaseEntityStatus.ACTIVE) null else updateCourtCaseStatus.reason
    courtCase.updatedAt = ZonedDateTime.now()
    courtCase.updatedBy = serviceUserService.getUsername()
    courtCaseHistoryRepository.save(CourtCaseHistoryEntity.from(courtCase, ChangeSource.DPS))
    return setOf(
      EventMetadataCreator.courtCaseEventMetadata(courtCase.prisonerId, courtCase.caseUniqueIdentifier, EventType.COURT_CASE_UPDATED),
    )
  }

  @Transactional
  fun createCourtCase(createCourtCase: CreateCourtCase): RecordResponseWithDocumentUpdates<CourtCaseEntity> {
    val courtCase = courtCaseRepository.save(CourtCaseEntity.from(createCourtCase, serviceUserService.getUsername()))
    val (savedCourtCase, eventsToEmit, documentUpdates) = saveCourtCaseAppearances(courtCase, createCourtCase)
    eventsToEmit.add(
      EventMetadataCreator.courtCaseEventMetadata(
        savedCourtCase.prisonerId,
        savedCourtCase.caseUniqueIdentifier,
        EventType.COURT_CASE_INSERTED,
      ),
    )
    courtCaseReferenceService.updateCourtCaseEntity(courtCase).takeIf { it.hasUpdated }?.let {
      eventsToEmit.add(
        EventMetadataCreator.courtCaseEventMetadata(it.prisonerId, it.courtCaseId, EventType.LEGACY_COURT_CASE_REFERENCES_UPDATED),
      )
    }
    return RecordResponseWithDocumentUpdates(
      savedCourtCase,
      eventsToEmit,
      documentUpdates,
    )
  }

  private fun saveCourtCaseAppearances(
    courtCase: CourtCaseEntity,
    createCourtCase: CreateCourtCase,
  ): RecordResponseWithDocumentUpdates<CourtCaseEntity> {
    val toDeleteAppearances =
      courtCase.appearances.filter { existingCourtAppearance -> createCourtCase.appearances.none { it.appearanceUuid == existingCourtAppearance.appearanceUuid } }
    val eventsToEmit = toDeleteAppearances.flatMap { courtAppearanceService.deleteCourtAppearance(it).eventsToEmit }.toMutableSet()
    val upsertedCourtAppearances = upsertCourtAppearances(courtCase, createCourtCase.appearances)
    eventsToEmit.addAll(upsertedCourtAppearances.flatMap { it.eventsToEmit })
    return RecordResponseWithDocumentUpdates(courtCase, eventsToEmit, upsertedCourtAppearances.flatMap { it.documentUpdates })
  }

  private fun upsertCourtAppearances(
    courtCase: CourtCaseEntity,
    toUpsertAppearances: List<CreateCourtAppearance>,
  ): List<RecordResponseWithDocumentUpdates<CourtAppearanceEntity>> {
    val appearanceRecords =
      toUpsertAppearances.map {
        courtAppearanceService.createCourtAppearance(
          it,
          courtCase,
          CourtCaseHierarchyData(courtCase.prisonerId, courtCase.caseUniqueIdentifier, it.appearanceUuid),
        )
      }
    val appearances = appearanceRecords.map { it.record }.toSet()
    courtCase.latestCourtAppearance = CourtAppearanceEntity.getLatestCourtAppearance(appearances)
    courtCase.appearances.addAll(appearances)
    return appearanceRecords
  }

  fun handleUpdatingLatestCourtAppearanceInCourtCase(courtCase: CourtCaseEntity, courtAppearance: CourtAppearanceEntity, performedByUser: String) {
    val existingLatestCourtAppearance = courtCase.latestCourtAppearance
    val newLatestCourAppearance = CourtAppearanceEntity.getLatestCourtAppearance(courtCase.appearances + courtAppearance)
    if (existingLatestCourtAppearance?.id != newLatestCourAppearance?.id) {
      courtCase.latestCourtAppearance = newLatestCourAppearance
      courtCase.updatedAt = ZonedDateTime.now()
      courtCase.updatedBy = performedByUser
      courtCaseHistoryRepository.save(CourtCaseHistoryEntity.from(courtCase, ChangeSource.NOMIS))
    }
  }

  @Transactional
  fun pagedSearchCourtCases(
    prisonerId: String,
    pageable: Pageable,
    pagedCourtCaseOrderBy: PagedCourtCaseOrderBy,
    appearanceDateFrom: LocalDate,
    appearanceDateTo: LocalDate,
    bookingId: String,
    isPrisonerReadOnly: Boolean,
  ): RecordResponse<SearchCourtCasesPage> {
    val courtCaseRows = courtCaseRepository.searchCourtCases(
      prisonerId,
      pageable.pageSize,
      pageable.offset,
      pagedCourtCaseOrderBy,
      CourtAppearanceEntityStatus.ACTIVE,
      CourtCaseEntityStatus.DELETED,
      appearanceDateFrom,
      appearanceDateTo,
      bookingId,
    )
    val manyChargesToSentenceCourtCaseIds =
      courtCaseRows.filter { it.sentenceStatus == SentenceEntityStatus.MANY_CHARGES_DATA_FIX }.map { it.courtCaseId }.toSet()
    val eventsToEmit = if (isPrisonerReadOnly) mutableSetOf() else fixManyChargesToSentenceService.fixCourtCasesById(manyChargesToSentenceCourtCaseIds)
    val toReturnCourtCases = if (eventsToEmit.isEmpty()) {
      courtCaseRows
    } else {
      courtCaseRepository.searchCourtCases(
        prisonerId,
        pageable.pageSize,
        pageable.offset,
        pagedCourtCaseOrderBy,
        CourtAppearanceEntityStatus.ACTIVE,
        CourtCaseEntityStatus.DELETED,
        appearanceDateFrom,
        appearanceDateTo,
        bookingId,
      )
    }
    val count = courtCaseRepository.countCourtCasesForSearch(prisonerId, bookingId, appearanceDateFrom, appearanceDateTo)
    val totalCount = courtCaseRepository.countCourtCasesByPrisoner(prisonerId)
    val courtCaseMap = toReturnCourtCases.groupBy { it.courtCaseId }
    val appearanceDateCompareTo = when (pagedCourtCaseOrderBy) {
      PagedCourtCaseOrderBy.STATUS_APPEARANCE_DATE_DESC -> compareBy<PagedCourtCase> { it.courtCaseStatus }.thenComparing(
        compareByDescending { it.latestCourtAppearance.warrantDate },
      ).thenComparing { it.latestCourtAppearance.charges.all { charge -> charge.sentence?.hasRecall == false } }

      PagedCourtCaseOrderBy.APPEARANCE_DATE_ASC -> compareBy<PagedCourtCase> { it.latestCourtAppearance.warrantDate }.thenComparing { it.latestCourtAppearance.charges.all { charge -> charge.sentence?.hasRecall == false } }
      PagedCourtCaseOrderBy.APPEARANCE_DATE_DESC -> compareByDescending<PagedCourtCase> { it.latestCourtAppearance.warrantDate }.thenComparing { it.latestCourtAppearance.charges.all { charge -> charge.sentence?.hasRecall == false } }
    }
    val pagedCourtCases = courtCaseMap.values.map { PagedCourtCase.from(it) }
      .sortedWith(appearanceDateCompareTo).toMutableList()
    val anyConsecutiveToFixes = eventsToEmit.any { it.hasUnconfirmedConsecutiveToFix == true }
    return RecordResponse(SearchCourtCasesPage(pagedCourtCases, pageable, count, totalCount, anyConsecutiveToFixes), eventsToEmit)
  }

  @Transactional
  fun getCourtCaseByUuid(courtCaseUUID: String): RecordResponse<CourtCase>? = courtCaseRepository.findByCaseUniqueIdentifier(courtCaseUUID)?.let {
    val eventsToEmit = fixManyChargesToSentenceService.fixCourtCaseSentences(listOf(it))
    RecordResponse(CourtCase.from(it), eventsToEmit)
  }

  @Transactional
  fun getLatestAppearanceByCourtCaseUuid(courtCaseUUID: String): RecordResponse<CourtAppearance>? = courtCaseRepository.findByCaseUniqueIdentifier(courtCaseUUID)?.let {
    val eventsToEmit = fixManyChargesToSentenceService.fixCourtCaseSentences(listOf(it))
    RecordResponse(CourtAppearance.from(it.latestCourtAppearance!!), eventsToEmit)
  }

  @Transactional
  fun getSentencedCourtCases(prisonerId: String): RecordResponse<CourtCases> = courtCaseRepository.findSentencedCourtCasesByPrisonerId(prisonerId).let {
    val eventsToEmit = fixManyChargesToSentenceService.fixCourtCaseSentences(it)
    RecordResponse(CourtCases.from(it), eventsToEmit)
  }

  @Transactional(readOnly = true)
  fun getAllCountNumbers(courtCaseUuid: String): CourtCaseCountNumbers = CourtCaseCountNumbers.from(courtCaseRepository.findSentenceCountNumbers(courtCaseUuid))

  @Transactional(readOnly = true)
  fun getLatestOffenceDateForCourtCase(
    courtCaseUuid: String,
    appearanceUuidToExclude: String?,
  ): LocalDate? = if (appearanceUuidToExclude == null) {
    courtCaseRepository.findLatestOffenceDate(courtCaseUuid)
  } else {
    courtCaseRepository.findLatestOffenceDateExcludingAppearance(
      courtCaseUuid,
      UUID.fromString(appearanceUuidToExclude),
    )
  }

  @Transactional(readOnly = true)
  fun getValidationDates(
    courtCaseUuid: String,
    appearanceUuidToExclude: UUID,
  ): CourtCaseValidationDate = courtCaseRepository.findValidationDates(courtCaseUuid, appearanceUuidToExclude)

  @Transactional
  fun getSentencedCharges(courtCaseUuid: String, sentenceStatuses: List<SentenceEntityStatus>): RecordResponse<SentencedCharges>? = courtCaseRepository.findSentencedCourtCase(courtCaseUuid)?.let { courtCaseEntity ->
    val eventsToEmit = fixManyChargesToSentenceService.fixCourtCaseSentences(courtCaseEntity)
    RecordResponse(SentencedCharges.from(courtCaseEntity.appearances.flatMap { it.appearanceCharges }.map { it.charge!! }, sentenceStatuses), eventsToEmit)
  }

  @Transactional(readOnly = true)
  fun getCourtCaseCount(prisonerId: String, bookingId: String): PersonCourtCaseCount = courtCaseRepository.countCourtCasesForBooking(prisonerId, bookingId)

  @Transactional(readOnly = true)
  fun getUnconfirmedSentenceFixCourtCases(prisonerId: String): UnconfirmedCourtCases = UnconfirmedCourtCases.from(courtCaseRepository.findUnconfirmedSentenceFixCourtCases(prisonerId))

  @Transactional(readOnly = true)
  fun getUnconfirmedSentenceFixCourtCasesByUuids(courtCaseUuids: List<String>): UnconfirmedCourtCases = UnconfirmedCourtCases.from(courtCaseRepository.findUnconfirmedSentenceFixCourtCasesByUuids(courtCaseUuids))

  @Transactional(readOnly = true)
  fun isOnRemand(prisonerId: String): Boolean = courtCaseRepository.anyPrisonerHasActiveCaseWithLatestRemandOutcome(setOf(prisonerId))

  @Transactional(readOnly = true)
  fun isCurrentlyOnRecall(prisonerId: String): Boolean = courtCaseRepository.anyPrisonerHasActiveCaseWithSentenceOnLatestRecall(setOf(prisonerId))

  @Transactional(readOnly = true)
  fun getPeopleStatus(prisonerIds: Set<String>): PeopleStatus {
    val onRecall = courtCaseRepository.findPrisonerIdsActiveCasesWithSentenceOnLatestRecall(prisonerIds)
    val onRemand = courtCaseRepository.findPrisonerIdsActiveCaseWithLatestRemandOutcome(prisonerIds)
    return PeopleStatus(
      prisonerIds.associateWith { PersonStatus(isOnRemand = it in onRemand, isCurrentlyOnRecall = it in onRecall) },
    )
  }

  fun hasSentenceVariedChargeOutcome(courtCaseUuid: String, chargeUuid: String): Boolean = courtCaseRepository.hasChargeOutcomeOnAppeal(courtCaseUuid, UUID.fromString(chargeUuid), AppealOutcome.SENTENCE_VARIED.outcomeUuid)

  @Transactional
  fun batchUpsertCourtCases(batchUpsertCourtCases: BatchUpsertCourtCases): List<RecordResponseWithDocumentUpdates<CourtCaseEntity>> = batchUpsertCourtCases.courtCases.map { batchUpsertCourtCase ->
    val (storedCourtCase, eventsToEmit) = upsertCourtCase(CourtCaseEntity.from(batchUpsertCourtCase, serviceUserService.getUsername()), batchUpsertCourtCase.prisonerId)
    val upsertedCourtAppearances = upsertCourtAppearances(storedCourtCase, batchUpsertCourtCase.appearances)
    eventsToEmit.addAll(upsertedCourtAppearances.flatMap { it.eventsToEmit })
    courtCaseReferenceService.updateCourtCaseEntity(storedCourtCase).takeIf { it.hasUpdated }?.let {
      eventsToEmit.add(
        EventMetadataCreator.courtCaseEventMetadata(it.prisonerId, it.courtCaseId, EventType.LEGACY_COURT_CASE_REFERENCES_UPDATED),
      )
    }
    RecordResponseWithDocumentUpdates(storedCourtCase, eventsToEmit, upsertedCourtAppearances.flatMap { it.documentUpdates })
  }
}
