package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.enum

import java.util.UUID

enum class AppealOutcome(val outcomeUuid: UUID, val nomisCode: String) {
  APPEAL_DISMISSED(UUID.fromString("019dab54-5e29-717a-ba48-1d6017b69af0"), "3045"),
  APPEAL_PENDING(UUID.fromString("019dabb4-c632-7789-b18a-63915157510c"), "3044"),
  SENTENCE_VARIED(UUID.fromString("019daf9e-0d4d-7afb-b2ac-2af9d378f223"), "1046"),
  SENTENCE_QUASHED(UUID.fromString("019daf9f-942d-7be3-b3f0-f4620bb7a8c8"), "2068"),
  ;

  companion object {
    fun fromUuid(uuid: UUID): AppealOutcome? = entries.find { it.outcomeUuid == uuid }
  }
}
