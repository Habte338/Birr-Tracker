package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.EqubContribution
import com.example.domain.model.EqubFrequency
import com.example.domain.model.EqubGroup
import com.example.domain.model.Money
import java.math.BigDecimal

@Entity(
  tableName = "equb_groups",
  indices = [
    Index(value = ["isArchived"]),
    Index(value = ["nextDueMillis"]),
  ],
)
data class EqubGroupEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val contributionAmount: BigDecimal,
  val currency: String = Money.DEFAULT_CURRENCY,
  val memberCount: Int,
  val payoutTurn: Int,
  val frequency: EqubFrequency = EqubFrequency.MONTHLY,
  val nextDueMillis: Long,
  val startMillis: Long = System.currentTimeMillis(),
  val hasReceivedPayout: Boolean = false,
  val payoutReceivedMillis: Long? = null,
  val isArchived: Boolean = false,
  val notes: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  fun toDomain(): EqubGroup =
    EqubGroup(
      id = id,
      name = name,
      contributionAmount = contributionAmount,
      currency = currency,
      memberCount = memberCount,
      payoutTurn = payoutTurn,
      frequency = frequency,
      nextDueMillis = nextDueMillis,
      startMillis = startMillis,
      hasReceivedPayout = hasReceivedPayout,
      payoutReceivedMillis = payoutReceivedMillis,
      isArchived = isArchived,
      notes = notes,
      createdAtMillis = createdAtMillis,
    )

  companion object {
    fun fromDomain(group: EqubGroup): EqubGroupEntity =
      EqubGroupEntity(
        id = group.id,
        name = group.name,
        contributionAmount = group.contributionAmount,
        currency = group.currency,
        memberCount = group.memberCount,
        payoutTurn = group.payoutTurn,
        frequency = group.frequency,
        nextDueMillis = group.nextDueMillis,
        startMillis = group.startMillis,
        hasReceivedPayout = group.hasReceivedPayout,
        payoutReceivedMillis = group.payoutReceivedMillis,
        isArchived = group.isArchived,
        notes = group.notes,
        createdAtMillis = group.createdAtMillis,
      )
  }
}

@Entity(
  tableName = "equb_contributions",
  foreignKeys = [
    ForeignKey(
      entity = EqubGroupEntity::class,
      parentColumns = ["id"],
      childColumns = ["equbId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [
    Index(value = ["equbId"]),
    Index(value = ["paidAtMillis"]),
  ],
)
data class EqubContributionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val equbId: Long,
  val roundNumber: Int,
  val amount: BigDecimal,
  val paidAtMillis: Long = System.currentTimeMillis(),
  val isPayoutReceived: Boolean = false,
  val notes: String? = null,
) {
  fun toDomain(): EqubContribution =
    EqubContribution(
      id = id,
      equbId = equbId,
      roundNumber = roundNumber,
      amount = amount,
      paidAtMillis = paidAtMillis,
      isPayoutReceived = isPayoutReceived,
      notes = notes,
    )

  companion object {
    fun fromDomain(contribution: EqubContribution): EqubContributionEntity =
      EqubContributionEntity(
        id = contribution.id,
        equbId = contribution.equbId,
        roundNumber = contribution.roundNumber,
        amount = contribution.amount,
        paidAtMillis = contribution.paidAtMillis,
        isPayoutReceived = contribution.isPayoutReceived,
        notes = contribution.notes,
      )
  }
}
