package com.example.data.local.db

import androidx.room.TypeConverter
import com.example.domain.model.EqubFrequency
import com.example.domain.model.LoanDirection
import com.example.domain.model.ParseConfidence
import com.example.domain.model.RawSmsParseStatus
import com.example.domain.model.RecurringFrequency
import com.example.domain.model.RuleMatchType
import com.example.domain.model.SenderType
import com.example.domain.model.TransactionSource
import com.example.domain.model.TransactionSubtype
import com.example.domain.model.TransactionType
import java.math.BigDecimal

/**
 * Stores [BigDecimal] values as normalized decimal TEXT (never Double/Float) so ETB amounts and
 * fractional fees retain exact precision in SQLite/SQLCipher.
 */
class Converters {
  @TypeConverter
  fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()

  @TypeConverter
  fun toBigDecimal(value: String?): BigDecimal? = value?.toBigDecimalOrNull()

  @TypeConverter fun fromTransactionType(v: TransactionType): String = v.name

  @TypeConverter fun toTransactionType(v: String): TransactionType = TransactionType.valueOf(v)

  @TypeConverter fun fromTransactionSubtype(v: TransactionSubtype): String = v.name

  @TypeConverter
  fun toTransactionSubtype(v: String): TransactionSubtype = TransactionSubtype.valueOf(v)

  @TypeConverter fun fromTransactionSource(v: TransactionSource): String = v.name

  @TypeConverter
  fun toTransactionSource(v: String): TransactionSource = TransactionSource.valueOf(v)

  @TypeConverter fun fromSenderType(v: SenderType): String = v.name

  @TypeConverter fun toSenderType(v: String): SenderType = SenderType.valueOf(v)

  @TypeConverter fun fromParseConfidence(v: ParseConfidence): String = v.name

  @TypeConverter fun toParseConfidence(v: String): ParseConfidence = ParseConfidence.valueOf(v)

  @TypeConverter fun fromRawSmsParseStatus(v: RawSmsParseStatus): String = v.name

  @TypeConverter
  fun toRawSmsParseStatus(v: String): RawSmsParseStatus = RawSmsParseStatus.valueOf(v)

  @TypeConverter fun fromRuleMatchType(v: RuleMatchType): String = v.name

  @TypeConverter fun toRuleMatchType(v: String): RuleMatchType = RuleMatchType.valueOf(v)

  @TypeConverter fun fromLoanDirection(v: LoanDirection): String = v.name

  @TypeConverter fun toLoanDirection(v: String): LoanDirection = LoanDirection.valueOf(v)

  @TypeConverter fun fromEqubFrequency(v: EqubFrequency): String = v.name

  @TypeConverter fun toEqubFrequency(v: String): EqubFrequency = EqubFrequency.valueOf(v)

  @TypeConverter fun fromRecurringFrequency(v: RecurringFrequency): String = v.name

  @TypeConverter fun toRecurringFrequency(v: String): RecurringFrequency = RecurringFrequency.valueOf(v)
}
