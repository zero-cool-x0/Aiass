package com.example.tools

import com.example.security.SecurityPolicy
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RiskTier {
  LOW,
  MEDIUM,
  HIGH,
  BLOCKED,
}

data class AuditEntry(
  val id: Long,
  val timestampMs: Long,
  val formattedTime: String,
  val toolName: String,
  val redactedArgs: String,
  val riskTier: RiskTier,
  val confirmationMethod: String,
  val success: Boolean,
  val summary: String,
)

class AuditLog(private val maxEntries: Int = 150) {
  private val _entries = MutableStateFlow<List<AuditEntry>>(emptyList())
  val entries: StateFlow<List<AuditEntry>> = _entries.asStateFlow()

  private var nextId = 1L
  private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

  fun record(
    toolName: String,
    args: Map<String, Any?>,
    riskTier: RiskTier,
    confirmationMethod: String,
    success: Boolean,
    summary: String,
  ) {
    val now = System.currentTimeMillis()
    val entry =
      AuditEntry(
        id = nextId++,
        timestampMs = now,
        formattedTime = timeFormat.format(Date(now)),
        toolName = toolName,
        redactedArgs = redactArgs(args),
        riskTier = riskTier,
        confirmationMethod = confirmationMethod,
        success = success,
        summary = SecurityPolicy.redactSecrets(summary).take(140),
      )
    _entries.update { current ->
      val updated = listOf(entry) + current
      if (updated.size > maxEntries) updated.take(maxEntries) else updated
    }
  }

  fun clear() {
    _entries.value = emptyList()
  }

  private fun redactArgs(args: Map<String, Any?>): String {
    if (args.isEmpty()) return "{}"
    return args.entries.joinToString(prefix = "{", postfix = "}") { (k, v) ->
      val keyLower = k.lowercase(Locale.ROOT)
      val safeVal =
        when {
          v == null -> "null"
          keyLower.contains("phone") ||
            keyLower.contains("number") ||
            keyLower.contains("recipient") ||
            keyLower == "to" ->
            if (v.toString().any { it.isDigit() }) SecurityPolicy.maskPhoneNumber(v.toString())
            else v.toString().take(24)
          keyLower.contains("body") || keyLower.contains("text") || keyLower.contains("message") ->
            "[text:${v.toString().length}ch]"
          else -> SecurityPolicy.redactSecrets(v.toString()).take(48)
        }
      "$k=$safeVal"
    }
  }
}
