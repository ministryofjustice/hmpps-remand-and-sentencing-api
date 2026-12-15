package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.batch

data class BatchUpsertCourtCases(
  val courtCases: List<BatchUpsertCourtCase>,
)
