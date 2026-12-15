package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.batch

import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.controller.dto.CreateCourtAppearance
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.legacy.controller.dto.CourtCaseLegacyData

data class BatchUpsertCourtCase(
  val prisonerId: String,
  val prisonId: String,
  val courtCaseUuid: String,
  val appearances: List<CreateCourtAppearance>,
  val legacyData: CourtCaseLegacyData?,
)
