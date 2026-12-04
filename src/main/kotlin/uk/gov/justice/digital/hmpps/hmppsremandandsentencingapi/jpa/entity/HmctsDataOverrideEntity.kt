package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.jpa.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "hmcts_data_override")
data class HmctsDataOverrideEntity(
  @Id
  @Column
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  val id: Int = 0,

  @Column
  val courtAppearanceUuid: UUID,

  @Column
  @Enumerated(EnumType.STRING)
  val dataType: HmctsDataType,

  @Column
  val field: String,

  @Column
  val hmppsId: String?,

  @Column
  val hmctsId: String?,

  @Column
  val hmctsValue: String?,

  @Column
  val hmppsValue: String?,
)

enum class HmctsDataType {
  HEARING,
  CHARGE,
  NEXT_APPEARANCE,
}
