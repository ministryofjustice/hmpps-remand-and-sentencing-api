package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.persistence.EntityNotFoundException
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CourtCaseCountNumbers
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtCase
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtCaseResponse
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.LatestOffenceDate
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.SentencedCharges
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.UpdateCourtCaseStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.batch.BatchUpsertCourtCases
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.paged.SearchCourtCasesPage
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.recall.RecallableCourtCasesResponse
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.unconfirmedsentencefix.UnconfirmedCourtCases
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.validate.CourtCaseValidationDate
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.PagedCourtCaseOrderBy
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum.SentenceEntityStatus
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.CourtCaseLegacyData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.RefreshCaseReferences
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.CourtCaseData
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.CourtCaseService
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.DpsDomainEventService
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.HmctsCourtDataOverrideService
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.RecallService
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.UploadedDocumentService
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.service.legacy.CourtCaseReferenceService
import java.time.LocalDate
import java.util.UUID

@RestController
@RequestMapping(produces = [MediaType.APPLICATION_JSON_VALUE])
@Tag(name = "court-case-controller", description = "Court case")
class CourtCaseController(
  private val courtCaseService: CourtCaseService,
  private val dpsDomainEventService: DpsDomainEventService,
  private val recallService: RecallService,
  private val uploadedDocumentService: UploadedDocumentService,
  private val courtCaseReferenceService: CourtCaseReferenceService,
  private val hmctsCourtDataOverrideService: HmctsCourtDataOverrideService,
) {

  @PostMapping("/court-case")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Create Court case",
    description = "This endpoint will create a court case",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "201", description = "Returns court case UUID"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  @ResponseStatus(HttpStatus.CREATED)
  fun createCourtCase(@RequestBody createCourtCase: CreateCourtCase): CreateCourtCaseResponse {
    val (courtCase, eventsToEmit, documentUpdates) = courtCaseService.createCourtCase(createCourtCase)
    dpsDomainEventService.emitEvents(eventsToEmit)
    uploadedDocumentService.updateDocumentMetadata(documentUpdates)
    hmctsCourtDataOverrideService.checkForOverridenDataFromHmctsNewCourtCase(CourtCaseData(courtCase.caseUniqueIdentifier, courtCase.prisonerId))
    return CreateCourtCaseResponse.from(courtCase.caseUniqueIdentifier, createCourtCase)
  }

  @PutMapping("/court-case/{courtCaseUuid}")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Create Court case",
    description = "This endpoint will create a court case",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "201", description = "Returns court case UUID"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  @ResponseStatus(HttpStatus.OK)
  fun putCourtCase(@RequestBody createCourtCase: CreateCourtCase, @PathVariable courtCaseUuid: String): CreateCourtCaseResponse {
    val (courtCase, eventsToEmit, documentUpdates) = courtCaseService.putCourtCase(createCourtCase, courtCaseUuid)
    dpsDomainEventService.emitEvents(eventsToEmit)
    uploadedDocumentService.updateDocumentMetadata(documentUpdates)
    hmctsCourtDataOverrideService.checkForOverridenDataFromHmctsNewCourtCase(CourtCaseData(courtCase.caseUniqueIdentifier, courtCase.prisonerId))
    return CreateCourtCaseResponse.from(courtCaseUuid, createCourtCase)
  }

  @PutMapping("/court-case/{courtCaseUuid}/status")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Update court case status",
    description = "This endpoint marks a court case as active or inactive",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "204", description = "Status updated"),
      ApiResponse(responseCode = "400", description = "Bad request, e.g. status is not ACTIVE/INACTIVE or the court case is DELETED/MERGED"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
      ApiResponse(responseCode = "404", description = "Not found if no court case at uuid"),
    ],
  )
  @ResponseStatus(HttpStatus.NO_CONTENT)
  fun updateCourtCaseStatus(@RequestBody updateCourtCaseStatus: UpdateCourtCaseStatus, @PathVariable courtCaseUuid: String) {
    val eventsToEmit = courtCaseService.updateCourtCaseStatus(courtCaseUuid, updateCourtCaseStatus)
    dpsDomainEventService.emitEvents(eventsToEmit)
  }

  @GetMapping("/court-case/paged/search")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI', 'ROLE_REMAND_AND_SENTENCING__CCRD__RO')")
  @Operation(
    summary = "Retrieve all court cases for person (where each court case has at least one appearance in the past)",
    description = "This endpoint will retrieve all court cases for a person (where each court case has at least one appearance in the past - i.e. there exists a latest court appearance)",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns court cases"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  @ResponseStatus(HttpStatus.OK)
  fun pagedSearchCourtCases(
    @RequestParam("prisonerId") prisonerId: String,
    pageable: Pageable,
    @RequestParam("pagedCourtCaseOrderBy", defaultValue = "STATUS_APPEARANCE_DATE_DESC") pagedCourtCaseOrderBy: PagedCourtCaseOrderBy,
    @RequestParam("appearanceDateFrom", defaultValue = "0001-01-01") appearanceDateFrom: LocalDate,
    @RequestParam("appearanceDateTo", defaultValue = "9999-12-31") appearanceDateTo: LocalDate,
    @RequestParam(value = "bookingId", defaultValue = "") bookingId: String,
    @RequestParam(value = "isPrisonerReadOnly", defaultValue = "false") isPrisonerReadOnly: Boolean,
  ): SearchCourtCasesPage = courtCaseService.pagedSearchCourtCases(prisonerId, pageable, pagedCourtCaseOrderBy, appearanceDateFrom, appearanceDateTo, bookingId, isPrisonerReadOnly).let { (pageCourtCase, eventsToEmit) ->
    dpsDomainEventService.emitEvents(eventsToEmit)
    pageCourtCase
  }

  @GetMapping("/court-case/{prisonerId}/recallable-court-cases")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_SENTENCING__RECORD_RECALL_RW')")
  @Operation(
    summary = "Retrieve recallable court cases for a prisoner",
    description = "This endpoint returns filtered court cases optimised for recall processing workflows. Only includes ACTIVE cases that have at least one sentence on an active appearance.",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns recallable court cases"),
      ApiResponse(responseCode = "400", description = "Bad request - invalid prisoner ID format or query parameters"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
      ApiResponse(responseCode = "404", description = "Prisoner not found in system"),
    ],
  )
  @ResponseStatus(HttpStatus.OK)
  fun getRecallableCourtCases(
    @PathVariable prisonerId: String,
    @RequestParam(defaultValue = "false") mergeDuplicateCourtCases: Boolean,
  ): RecallableCourtCasesResponse = recallService.getRecallableCourtCases(prisonerId, mergeDuplicateCourtCases).let { (recallCourtCases, eventsToEmit) ->
    dpsDomainEventService.emitEvents(eventsToEmit)
    recallCourtCases
  }

  @GetMapping("\${court.case.getByIdPath}")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Retrieve court case details",
    description = "This endpoint will retrieve court case details",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns court case details"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
      ApiResponse(responseCode = "404", description = "Not found if no court case at uuid"),
    ],
  )
  fun getCourtCaseDetails(@PathVariable courtCaseUuid: String): CourtCase = courtCaseService.getCourtCaseByUuid(courtCaseUuid)?.let { (courtCase, eventsToEmit) ->
    dpsDomainEventService.emitEvents(eventsToEmit)
    courtCase
  } ?: throw EntityNotFoundException("No court case found at $courtCaseUuid")

  @GetMapping("/court-case/{courtCaseUuid}/latest-appearance")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Retrieve latest court appearance of court case",
    description = "This endpoint will retrieve latest court appearance of court case",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns latest appearance details"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
      ApiResponse(responseCode = "404", description = "Not found if no court case at uuid"),
    ],
  )
  fun getLatestAppearanceDetails(@PathVariable courtCaseUuid: String): CourtAppearance = courtCaseService.getLatestAppearanceByCourtCaseUuid(courtCaseUuid)?.let { (courtAppearance, eventsToEmit) ->
    dpsDomainEventService.emitEvents(eventsToEmit)
    courtAppearance
  } ?: throw EntityNotFoundException("No court case found at $courtCaseUuid")

  @PutMapping("/court-case/{courtCaseUuid}/case-references/refresh")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING_COURT_CASE_RW')")
  @Operation(
    summary = "Refresh case references",
    description = "This endpoint will refresh case references",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "204", description = "No content"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  fun refreshCaseReferences(@RequestBody courtCaseLegacyData: CourtCaseLegacyData, @PathVariable courtCaseUuid: String): ResponseEntity<Void> {
    courtCaseReferenceService.refreshCaseReferences(RefreshCaseReferences(courtCaseLegacyData.caseReferences, null), courtCaseUuid)
    return ResponseEntity.noContent().build()
  }

  @GetMapping("/court-case/{courtCaseUuid}/count-numbers")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Retrieve count numbers for case",
    description = "This endpoint will retrieve all unique count numbers for a case",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns all count numbers"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  fun getAllCountNumbers(@PathVariable courtCaseUuid: String): CourtCaseCountNumbers = courtCaseService.getAllCountNumbers(courtCaseUuid)

  @GetMapping("/court-case/{courtCaseUuid}/latest-offence-date")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Retrieve the latest offence date for a court case (checks both offence start and end dates)",
    description = """
      This endpoint returns the most recent offence start or end date across all appearances and charges for a given court case.     
      Optionally, the result can exclude offences tied to a specific court appearance, used when editing a court appearance in the UI (the latest version of the offence dates are in the UI session).
      """,
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns the latest offence date"),
      ApiResponse(responseCode = "204", description = "No offence dates found"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  fun getLatestOffenceDate(
    @PathVariable courtCaseUuid: String,
    @RequestParam(required = false) appearanceUuidToExclude: String?,
  ): LatestOffenceDate = LatestOffenceDate(
    courtCaseService.getLatestOffenceDateForCourtCase(courtCaseUuid, appearanceUuidToExclude),
  )

  @GetMapping("/court-case/{courtCaseUuid}/validation-dates")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Retrieve all dates to be used in validation",
    description = """
      This endpoint returns the most recent offence start or end date across all appearances and charges for a given court case.  
      This endpoint also returns the latest remand appearance date for a given court case.
      Optionally, the result can exclude offences tied to a specific court appearance, used when editing a court appearance in the UI (the latest version of the offence dates are in the UI session).
      """,
  )
  fun getValidationDates(
    @PathVariable courtCaseUuid: String,
    @RequestParam appearanceUuidToExclude: UUID,
  ): CourtCaseValidationDate = courtCaseService.getValidationDates(courtCaseUuid, appearanceUuidToExclude)

  @GetMapping("/court-case/{courtCaseUuid}/sentenced-charges")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Retrieve all sentenced charges",
    description = "This endpoint returns all active sentenced charges",
  )
  fun getSentencedCharges(@PathVariable courtCaseUuid: String, @RequestParam(required = false, defaultValue = "ACTIVE") sentenceStatuses: List<SentenceEntityStatus>): SentencedCharges = courtCaseService.getSentencedCharges(courtCaseUuid, sentenceStatuses)?.let { (sentencedCharges, eventsToEmit) ->
    dpsDomainEventService.emitEvents(eventsToEmit)
    sentencedCharges
  } ?: throw EntityNotFoundException("No court case found at $courtCaseUuid")

  @GetMapping("/court-case/multiple/unconfirmed-sentence-fix-court-cases")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "retrieve unconfirmed sentence fix court cases for court case UUIDS",
    description = "This endpoint will retrieve unconfirmed sentence fix court cases for court case UUIDs",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns unconfirmed sentence fix court cases for court case uuids"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  fun getUnconfirmedSentenceFixCourtCasesByUuids(@RequestParam courtCaseUuids: List<String>): UnconfirmedCourtCases = courtCaseService.getUnconfirmedSentenceFixCourtCasesByUuids(courtCaseUuids)

  @GetMapping("/court-case/{courtCaseUuid}/charge/{chargeUuid}/sentence-varied")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "determines whether the charge has a sentence varied outcome on an appeal hearing",
    description = "This endpoint with will return a boolean to indicate whether the charge has a sentence varied outcome on an appeal hearing",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns true or false to indicate whether the charge has a sentence varied outcome on an appeal hearing"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
      ApiResponse(responseCode = "400", description = "Invalid path parameters"),
    ],
  )
  fun hasSentenceVariedChargeOutcome(@PathVariable courtCaseUuid: String, @PathVariable chargeUuid: String): Boolean = courtCaseService.hasSentenceVariedChargeOutcome(courtCaseUuid, chargeUuid)

  @PutMapping("/court-case/batch")
  @PreAuthorize("hasAnyRole('ROLE_REMAND_AND_SENTENCING__REMAND_AND_SENTENCING_UI')")
  @Operation(
    summary = "Upsert court cases",
    description = "This endpoint will upsert multiple court cases at once. If the court case already exists it will create the appearances that are within the appearances field and keep all the existing court appearances that are already in the court case",
  )
  @ApiResponses(
    value = [
      ApiResponse(responseCode = "200", description = "Returns court case UUID"),
      ApiResponse(responseCode = "401", description = "Unauthorised, requires a valid Oauth2 token"),
      ApiResponse(responseCode = "403", description = "Forbidden, requires an appropriate role"),
    ],
  )
  @ResponseStatus(HttpStatus.OK)
  fun batchCreateCourtCases(@RequestBody batchUpsertCourtCases: BatchUpsertCourtCases) {
    val courtCaseRecords = courtCaseService.batchUpsertCourtCases(batchUpsertCourtCases)
    dpsDomainEventService.emitEvents(courtCaseRecords.flatMap { it.eventsToEmit }.toSet())
    uploadedDocumentService.updateDocumentMetadata(courtCaseRecords.flatMap { it.documentUpdates })
    hmctsCourtDataOverrideService.checkForOverridenDataFromHmctsNewCourtCases(courtCaseRecords.map { CourtCaseData(it.record.caseUniqueIdentifier, it.record.prisonerId) })
  }
}
