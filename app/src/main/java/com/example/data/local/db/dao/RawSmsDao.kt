package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.db.entity.RawSmsRecordEntity
import com.example.domain.model.RawSmsParseStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RawSmsDao {
  @Query("SELECT * FROM raw_sms_records ORDER BY receivedAt DESC")
  fun observeAll(): Flow<List<RawSmsRecordEntity>>

  @Query("SELECT * FROM raw_sms_records ORDER BY id ASC")
  suspend fun getAllRecords(): List<RawSmsRecordEntity>

  @Query(
    """
    SELECT * FROM raw_sms_records
    WHERE parseStatus IN ('UNPARSED', 'LOW_CONFIDENCE')
    ORDER BY receivedAt DESC
    """
  )
  fun observeNeedsReview(): Flow<List<RawSmsRecordEntity>>

  @Query("SELECT COUNT(*) FROM raw_sms_records")
  suspend fun count(): Int

  @Query("SELECT * FROM raw_sms_records WHERE contentHash = :contentHash LIMIT 1")
  suspend fun findByContentHash(contentHash: String): RawSmsRecordEntity?

  @Query("SELECT * FROM raw_sms_records WHERE id = :id LIMIT 1")
  suspend fun findById(id: Long): RawSmsRecordEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(record: RawSmsRecordEntity): Long

  @Query(
    """
    UPDATE raw_sms_records
    SET parseStatus = :status,
        parseError = :error,
        parsedTransactionId = :transactionId,
        parserVersion = :parserVersion,
        confidenceLabel = :confidenceLabel
    WHERE id = :id
    """
  )
  suspend fun updateParseOutcome(
    id: Long,
    status: RawSmsParseStatus,
    error: String?,
    transactionId: Long?,
    parserVersion: Int = 1,
    confidenceLabel: String? = null,
  )
}
