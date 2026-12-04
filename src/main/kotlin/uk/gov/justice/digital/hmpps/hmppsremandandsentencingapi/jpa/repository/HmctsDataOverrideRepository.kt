package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.repository

import org.springframework.data.repository.CrudRepository
import uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity.HmctsDataOverrideEntity
import java.util.*

interface HmctsDataOverrideRepository : CrudRepository<HmctsDataOverrideEntity, Int> {
  fun findByCourtAppearanceUuid(courtAppearanceId: UUID): HmctsDataOverrideEntity?
  fun findByHmctsId(hmctsId: String): List<HmctsDataOverrideEntity>
}
