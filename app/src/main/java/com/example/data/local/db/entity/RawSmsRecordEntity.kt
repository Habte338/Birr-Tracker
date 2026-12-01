package com.example.data.local.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.RawSmsRecord

@Entity(
  tableName = "raw_sms_records",
  indices = [
    Index(value = ["contentHash"], unique = true),
    Index(value = ["parseStatus"]),
    Index(value = ["receivedAt"]),
  ],
)
data class RawSmsRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val senderAddress: String,
  val body: String,
  val receivedAt: Long,
  val contentHash: String,
  val parseStatus: RawSmsParseStatus,
  val parseError: String? = null,
  val parsedTransactionId: Long? = null,
  val parserVersion: Int = 1,
  val confidenceLabel: String? = null,
) {
  fun toDomain(): RawSmsRecord =
    RawSmsRecord(
      id = id,
      senderAddress = senderAddress,
      body = body,
      receivedAt = receivedAt,
      contentHash = contentHash,
      parseStatus = parseStatus,
      parseError = parseError,
      parsedTransactionId = parsedTransactionId,
      parserVersion = parserVersion,
      confidenceLabel = confidenceLabel,
    )

  companion object {
    fun fromDomain(record: RawSmsRecord): RawSmsRecordEntity =
      RawSmsRecordEntity(
        id = record.id,
        senderAddress = record.senderAddress,
        body = record.body,
        receivedAt = record.receivedAt,
        contentHash = record.contentHash,
        parseStatus = record.parseStatus,
        parseError = record.parseError,
        parsedTransactionId = record.parsedTransactionId,
        parserVersion = record.parserVersion,
        confidenceLabel = record.confidenceLabel,
      )
  }
}
