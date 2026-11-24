package com.example.domain.model

enum class TransactionType {
  INCOME,
  EXPENSE,
  TRANSFER_OUT,
  TRANSFER_IN,
  OWN_ACCOUNT_TRANSFER,
}

enum class TransactionSubtype {
  P2P_TRANSFER,
  PACKAGE_PURCHASE,
  BILL_PAYMENT,
  MERCHANT,
  OTHER,
}

/**
 * Ready for Phase 4 (Voice entry) and manual edits without breaking Phase 1 schema.
 */
enum class TransactionSource {
  SMS,
  VOICE,
  MANUAL,
}

enum class SenderType {
  TELEBIRR,
  BOA,
  CBE,
  CUSTOM,
}

enum class ParseConfidence {
  HIGH,
  MEDIUM,
  LOW,
}

enum class RawSmsParseStatus {
  PENDING,
  PARSED,
  LOW_CONFIDENCE,
  UNPARSED,
  IGNORED_OTP_OR_PROMO,
  DUPLICATE,
}

enum class RuleMatchType {
  KEYWORD,
  COUNTERPARTY_EXACT,
  BILLER,
  SENDER,
}

enum class LoanDirection(val label: String, val shortLabel: String) {
  LENT("Money I Lent", "Lent"),
  BORROWED("Money I Borrowed", "Borrowed"),
}
