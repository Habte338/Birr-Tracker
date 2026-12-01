package com.example.domain.model

import java.security.MessageDigest
import java.util.UUID

object SyncIds {

  fun sanitizeDocId(raw: String, prefix: String = "doc"): String {
    val cleaned = raw.trim().replace(Regex("""[^a-zA-Z0-9_\-:.]"""), "_").take(120)
    return if (cleaned.isNotBlank()) cleaned else "${prefix}_${sha256Short(raw)}"
  }

  fun categorySyncId(name: String): String {
    val slug =
      name.trim().lowercase()
        .replace(Regex("""[^a-z0-9]+"""), "_")
        .trim('_')
        .take(48)
    val suffix = sha256Short(name.trim().lowercase()).take(8)
    return if (slug.isNotEmpty()) "cat_${slug}_$suffix" else "cat_$suffix"
  }

  fun ruleSyncId(matchType: RuleMatchType, pattern: String): String {
    val norm = "${matchType.name}:${pattern.trim().lowercase()}"
    return "rule_${matchType.name.lowercase()}_${sha256Short(norm)}"
  }

  fun accountSyncId(accountKey: String): String =
    sanitizeDocId(accountKey.trim().uppercase(), prefix = "acc")

  fun transactionSyncId(dedupeHash: String): String =
    sanitizeDocId(dedupeHash.trim(), prefix = "tx")

  fun budgetSyncId(yearMonth: String, categorySyncId: String): String =
    sanitizeDocId("${yearMonth.trim()}_$categorySyncId", prefix = "bgt")

  fun newLoanSyncId(): String = "loan_${UUID.randomUUID().toString().replace("-", "").take(20)}"

  private fun sha256Short(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.take(12).joinToString("") { "%02x".format(it) }
  }
}
