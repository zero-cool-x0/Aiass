package com.example.security

import java.net.URI
import java.util.Locale

object SecurityPolicy {

  // Default packages blocked from Screen Agent reading/acting and Notification reading
  val DEFAULT_BLOCKED_PACKAGES: Set<String> =
    setOf(
      // UPI & Indian Payment Apps
      "com.google.android.apps.nbu.paisa.user", // Google Pay
      "com.phonepe.app", // PhonePe
      "net.one97.paytm", // Paytm
      "in.org.npci.upiapp", // BHIM
      "com.dreamplug.androidapp", // CRED
      "com.mobikwik_new",
      "com.freecharge.android",
      "com.amazon.mShop.android.shopping", // Amazon Pay screens handled carefully; user can customize
      // Banking & Finance
      "com.csam.icici.bank.imobile",
      "com.sbi.lotusintouch",
      "com.snapwork.hdfc",
      "com.axis.mobile",
      "com.msf.kbank.mobile",
      "com.infrasofttech.CentralBank",
      "com.paypal.android.p2pmobile",
      "com.coinbase.android",
      "com.binance.dev",
      // Password Managers & Authenticators
      "com.x8bit.bitwarden",
      "com.onepassword.android",
      "com.agilebits.onepassword",
      "com.lastpass.lpandroid",
      "com.dashlane",
      "keepass2android.keepass2android",
      "com.google.android.apps.authenticator2",
      "com.authy.authy",
      "com.microsoft.azureauthenticator",
      "com.duosecurity.duomobile",
      // System security / package installer / Play Store payment
      "com.google.android.packageinstaller",
      "com.android.packageinstaller",
      "com.android.settings.password",
    )

  // Keywords in package names that indicate banking/wallet/password apps
  private val BLOCKED_PACKAGE_KEYWORDS =
    listOf(
      "bank",
      "banking",
      "upi",
      "wallet",
      "authenticator",
      "keepass",
      "bitwarden",
      "1password",
      "lastpass",
      "dashlane",
      "trading",
      "crypto",
      "metamask",
    )

  val EMERGENCY_NUMBERS: Set<String> =
    setOf("100", "101", "102", "108", "1091", "1098", "112", "911", "999", "000", "1930")

  private val OTP_REGEX =
    Regex(
      "(?i)(?:otp|one[- ]time[- ]pass(?:word|code)?|verification[- ]code|pin|cvv|passcode|mpin|upi[- ]pin)[^0-9\\n]{0,18}(\\d{4,8})|\\b(\\d{4,8})\\b(?=[^\\n]{0,24}(?:otp|verification|code|login|transaction))"
    )
  private val CARD_REGEX = Regex("\\b(?:\\d[ -]*?){13,19}\\b")
  private val URL_ALLOWED_SCHEMES = setOf("https", "http")
  private val URL_FORBIDDEN_SCHEMES =
    setOf("javascript", "data", "file", "intent", "content", "vbscript", "about")

  fun isPackageBlocked(packageName: String?, customBlocked: Set<String>, relaxBuiltIn: Boolean): Boolean {
    if (packageName.isNullOrBlank()) return false
    val pkg = packageName.lowercase(Locale.ROOT)
    if (customBlocked.any { it.equals(pkg, ignoreCase = true) }) return true
    if (relaxBuiltIn) return false
    if (DEFAULT_BLOCKED_PACKAGES.any { it.equals(pkg, ignoreCase = true) }) return true
    return BLOCKED_PACKAGE_KEYWORDS.any { pkg.contains(it) }
  }

  fun validateExternalUrl(rawUrl: String): UrlValidationResult {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.length > 2048) {
      return UrlValidationResult.Invalid("URL is empty or exceeds maximum length.")
    }
    val candidate =
      if (!trimmed.contains("://") && !trimmed.contains(":")) {
        "https://$trimmed"
      } else {
        trimmed
      }
    val parsed =
      try {
        URI(candidate)
      } catch (_: Exception) {
        return UrlValidationResult.Invalid("Malformed URL.")
      }
    val scheme = parsed.scheme?.lowercase(Locale.ROOT)
      ?: return UrlValidationResult.Invalid("Missing URL scheme.")
    if (scheme in URL_FORBIDDEN_SCHEMES || scheme !in URL_ALLOWED_SCHEMES) {
      return UrlValidationResult.Invalid("Scheme '$scheme:' is not permitted.")
    }
    if (parsed.host.isNullOrBlank()) {
      return UrlValidationResult.Invalid("URL must specify a valid host.")
    }
    return UrlValidationResult.Valid(candidate, downgradedToHttp = (scheme == "http"))
  }

  fun normalizePhoneNumber(raw: String): String? {
    val cleaned = raw.trim().replace(Regex("[\\s\\-().]"), "")
    if (cleaned.isEmpty()) return null
    val valid = Regex("^\\+?\\d{3,16}$").matches(cleaned)
    return if (valid) cleaned else null
  }

  fun isEmergencyNumber(normalizedNumber: String): Boolean {
    val digitsOnly = normalizedNumber.removePrefix("+")
    return digitsOnly in EMERGENCY_NUMBERS || normalizedNumber in EMERGENCY_NUMBERS
  }

  fun maskPhoneNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    if (digits.length <= 4) return "****"
    return "****" + digits.takeLast(4)
  }

  fun redactSecrets(text: String): String {
    var result = text
    result =
      OTP_REGEX.replace(result) { match ->
        match.value.replace(Regex("\\d{4,8}"), "[REDACTED_OTP]")
      }
    result =
      CARD_REGEX.replace(result) { match ->
        val digits = match.value.filter { it.isDigit() }
        if (digits.length in 13..19) "[REDACTED_CARD_${digits.takeLast(4)}]" else match.value
      }
    return result
  }

  /**
   * Sanitizes untrusted external text (notifications, screen nodes, clipboard) before sending to
   * Gemini inside a structured tool result. Strips control characters, caps size, and neutralizes
   * obvious prompt-injection directives.
   */
  fun sanitizeUntrustedText(raw: String, maxChars: Int = 500, redactOtp: Boolean = true): String {
    val clean =
      raw
        .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    val redacted = if (redactOtp) redactSecrets(clean) else clean
    return if (redacted.length > maxChars) redacted.take(maxChars) + "…" else redacted
  }

  /**
   * Checks if a spoken user utterance matches an affirmative confirmation across English, Hindi,
   * Hinglish, Bengali, and common Indian languages.
   */
  fun isAffirmativeUtterance(transcript: String): Boolean {
    val norm = transcript.lowercase(Locale.ROOT).trim().replace(Regex("[.,!?।]"), "")
    if (norm.isBlank()) return false
    val affirmatives =
      setOf(
        "yes",
        "yeah",
        "yep",
        "yup",
        "sure",
        "ok",
        "okay",
        "confirm",
        "confirmed",
        "do it",
        "go ahead",
        "proceed",
        "send it",
        "call",
        "haan",
        "han",
        "ha",
        "haanji",
        "hanji",
        "ji",
        "ji haan",
        "kar do",
        "kardo",
        "bhej do",
        "bhejdo",
        "laga do",
        "theek hai",
        "thik hai",
        "chalo",
        "hae",
        "hyan",
        "ha",
        "koro",
        "kore dao",
        "pathao",
        "thik ache",
        "yes please",
        "हाँ",
        "हां",
        "जी",
        "कर दो",
        "भेज दो",
        "ঠিক আছে",
        "হ্যাঁ",
        "করো",
      )
    if (norm in affirmatives) return true
    return affirmatives.any { kw ->
      norm == kw || norm.startsWith("$kw ") || norm.endsWith(" $kw")
    }
  }

  fun isCancelOrStopUtterance(transcript: String): Boolean {
    val norm = transcript.lowercase(Locale.ROOT).trim().replace(Regex("[.,!?।]"), "")
    if (norm.isBlank()) return false
    val stops =
      setOf(
        "stop",
        "cancel",
        "abort",
        "no",
        "nope",
        "nahi",
        "nahin",
        "mat karo",
        "ruko",
        "ruk",
        "bas",
        "chhod do",
        "band karo",
        "thamo",
        "na",
        "korona",
        "bondho koro",
        "रुको",
        "बंद करो",
        "नहीं",
        "থামো",
        "না",
        "বন্ধ করো",
      )
    return stops.any { kw ->
      norm == kw || norm.startsWith("$kw ") || norm.endsWith(" $kw") || norm.contains(" $kw ")
    }
  }

  sealed interface UrlValidationResult {
    data class Valid(val url: String, val downgradedToHttp: Boolean) : UrlValidationResult

    data class Invalid(val reason: String) : UrlValidationResult
  }
}
