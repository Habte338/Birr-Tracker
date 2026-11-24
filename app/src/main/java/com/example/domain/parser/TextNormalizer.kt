package com.example.domain.parser

import java.security.MessageDigest

object TextNormalizer {

  private val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
  private val multiWhitespaceRegex = Regex("""[ \t\r\n]+""")
  private val missingSpaceAfterPeriodRegex = Regex("""(?<=[a-z0-9])\.(?=[A-Z])""")
  private val spaceBeforeCommaRegex = Regex("""\s+,""")
  private val missingSpaceAfterCommaRegex = Regex(""",(?=[A-Za-z])""")
  private val greetingNameRegex =
    Regex(
      """^Dear\s+(?:Mr\.?|Mrs\.?|Ms\.?|Dr\.?\s+)?([A-Za-z][A-Za-z .'-]{1,40}?)(?=\s*,|\s+You\s+have|\s+your\s+account|\s*$)""",
      RegexOption.IGNORE_CASE,
    )

  private val completedTxVerbs =
    listOf(
      "you have received",
      "you have transferred",
      "you have successfully transferred",
      "you have paid",
      "has been credited",
      "has been debited",
      "was debited",
      "was credited",
      "credited with",
      "debited with",
      "credited by",
      "debited by",
      "withdrawn",
      "deposited",
      "successfully paid",
    )

  private val otpOrPromoMarkers =
    listOf(
      "otp",
      "one-time password",
      "one time password",
      "verification code",
      "security code",
      "do not share",
      "expires in",
      "secret code",
      "pin is",
      "promotion",
      "win a ",
      "special offer",
      "survey",
      "feedback only",
    )

  /**
   * Normalizes messy SMS formatting (line breaks mid-sentence, double spaces, missing space after
   * periods like `9,314.17.To`, and spaces before commas like `Authority , Bill`) while keeping
   * URLs intact.
   */
  fun normalize(raw: String): String {
    if (raw.isBlank()) return ""

    val preservedUrls = mutableListOf<String>()
    val withPlaceholders =
      urlRegex.replace(raw.replace("\r\n", "\n").replace('\r', '\n')) { match ->
        val cleanUrl = match.value.trimEnd('.', ',', ';')
        val trailing = match.value.removePrefix(cleanUrl)
        val index = preservedUrls.size
        preservedUrls += cleanUrl
        " __URL_${index}__$trailing"
      }

    var text = multiWhitespaceRegex.replace(withPlaceholders, " ").trim()
    text = spaceBeforeCommaRegex.replace(text, ",")
    text = missingSpaceAfterCommaRegex.replace(text, ", ")
    text = missingSpaceAfterPeriodRegex.replace(text, ". ")
    text = multiWhitespaceRegex.replace(text, " ").trim()

    preservedUrls.forEachIndexed { index, url ->
      text = text.replace("__URL_${index}__", url)
    }
    return text.trim()
  }

  fun extractGreetingName(normalized: String): String? {
    val rawCandidate = greetingNameRegex.find(normalized)?.groupValues?.getOrNull(1)?.trim() ?: return null
    val cleaned =
      rawCandidate
        .replace(Regex("""^(?:Mr|Mrs|Ms|Dr)\.?\s+""", RegexOption.IGNORE_CASE), "")
        .trimEnd(',', '.', ' ')
    return cleaned.takeIf { it.isNotBlank() && !it.equals("Customer", ignoreCase = true) }
  }

  fun isOtpOrPromo(normalized: String): Boolean {
    val lower = normalized.lowercase()
    val hasCompletedTxVerb = completedTxVerbs.any { lower.contains(it) }
    if (hasCompletedTxVerb) return false
    return otpOrPromoMarkers.any { lower.contains(it) }
  }

  fun normalizePhoneLast9(phone: String?): String? {
    if (phone.isNullOrBlank()) return null
    val digits = phone.filter { it.isDigit() }
    return when {
      digits.length >= 9 -> digits.takeLast(9)
      digits.isNotEmpty() -> digits
      else -> null
    }
  }

  fun sha256(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }
}
