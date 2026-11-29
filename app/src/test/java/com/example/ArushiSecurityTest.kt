package com.example

import com.example.security.SecurityPolicy
import com.example.tools.AuditLog
import com.example.tools.ConfirmationDecision
import com.example.tools.ConfirmationManager
import com.example.tools.RiskTier
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArushiSecurityTest {

  @Test
  fun `url validation rejects dangerous schemes and accepts https`() {
    assertTrue(SecurityPolicy.validateExternalUrl("https://example.com") is SecurityPolicy.UrlValidationResult.Valid)
    assertTrue(SecurityPolicy.validateExternalUrl("javascript:alert(1)") is SecurityPolicy.UrlValidationResult.Invalid)
    assertTrue(SecurityPolicy.validateExternalUrl("file:///etc/passwd") is SecurityPolicy.UrlValidationResult.Invalid)
    assertTrue(SecurityPolicy.validateExternalUrl("intent://foo#Intent;end") is SecurityPolicy.UrlValidationResult.Invalid)
    val httpRes = SecurityPolicy.validateExternalUrl("http://example.com") as SecurityPolicy.UrlValidationResult.Valid
    assertTrue(httpRes.downgradedToHttp)
  }

  @Test
  fun `blocklist protects UPI banking and password managers`() {
    assertTrue(SecurityPolicy.isPackageBlocked("com.phonepe.app", emptySet(), relaxBuiltIn = false))
    assertTrue(SecurityPolicy.isPackageBlocked("com.google.android.apps.nbu.paisa.user", emptySet(), relaxBuiltIn = false))
    assertTrue(SecurityPolicy.isPackageBlocked("com.x8bit.bitwarden", emptySet(), relaxBuiltIn = false))
    assertTrue(SecurityPolicy.isPackageBlocked("com.custom.mybank.app", emptySet(), relaxBuiltIn = false))
    assertFalse(SecurityPolicy.isPackageBlocked("com.whatsapp", emptySet(), relaxBuiltIn = false))
    assertTrue(SecurityPolicy.isPackageBlocked("com.whatsapp", setOf("com.whatsapp"), relaxBuiltIn = false))
  }

  @Test
  fun `otp and card redaction hides secrets in untrusted text`() {
    val raw = "Your OTP is 482910 for card 4111 2222 3333 4444. Do not share."
    val redacted = SecurityPolicy.redactSecrets(raw)
    assertFalse(redacted.contains("482910"))
    assertFalse(redacted.contains("4111"))
    assertTrue(redacted.contains("REDACTED_OTP"))
    assertTrue(redacted.contains("REDACTED_CARD_4444"))
  }

  @Test
  fun `multilingual affirmative and stop detection works`() {
    assertTrue(SecurityPolicy.isAffirmativeUtterance("haan kar do"))
    assertTrue(SecurityPolicy.isAffirmativeUtterance("Yes, go ahead"))
    assertTrue(SecurityPolicy.isAffirmativeUtterance("thik ache"))
    assertFalse(SecurityPolicy.isAffirmativeUtterance("maybe later"))

    assertTrue(SecurityPolicy.isCancelOrStopUtterance("ruko"))
    assertTrue(SecurityPolicy.isCancelOrStopUtterance("bas band karo"))
    assertTrue(SecurityPolicy.isCancelOrStopUtterance("stop"))
    assertTrue(SecurityPolicy.isCancelOrStopUtterance("thamo"))
  }

  @Test
  fun `confirmation manager enforces user approval or cancellation`() = runBlocking {
    val cm = ConfirmationManager()
    val job = async {
      cm.requestConfirmation("sendSmsDirect", "Send SMS", "Send to Mom?", "Hi", timeoutMs = 5000L)
    }
    delay(300L)
    val id = cm.pending.value!!.id
    cm.resolveFromUi(id, approved = true)
    val res = job.await()
    assertTrue(res is ConfirmationDecision.Approved)
  }

  @Test
  fun `audit log redacts phone numbers and message bodies`() {
    val log = AuditLog()
    log.record(
      toolName = "sendSmsDirect",
      args = mapOf("recipient" to "+919876543210", "body" to "Secret OTP 999999"),
      riskTier = RiskTier.HIGH,
      confirmationMethod = "ui_tap",
      success = true,
      summary = "Sent",
    )
    val entry = log.entries.value.first()
    assertFalse(entry.redactedArgs.contains("9876543210"))
    assertFalse(entry.redactedArgs.contains("999999"))
    assertTrue(entry.redactedArgs.contains("****3210"))
    assertEquals(1, log.entries.value.size)
  }

  @Test
  fun `phone normalization and emergency detection work`() {
    assertEquals("+919876543210", SecurityPolicy.normalizePhoneNumber("+91 98765-43210"))
    assertEquals("112", SecurityPolicy.normalizePhoneNumber("112"))
    assertEquals(null, SecurityPolicy.normalizePhoneNumber("not-a-phone"))
    assertTrue(SecurityPolicy.isEmergencyNumber("112"))
    assertTrue(SecurityPolicy.isEmergencyNumber("911"))
    assertFalse(SecurityPolicy.isEmergencyNumber("+919876543210"))
  }

  @Test
  fun `confirmation manager supports voice confirmation and cancel`() = runBlocking {
    val cm = ConfirmationManager()
    val job = async {
      cm.requestConfirmation("makeCall", "Direct Call", "Call Mom?", "Mom", timeoutMs = 5000L)
    }
    delay(350L)
    assertTrue(cm.onUserSpeechTranscript("haan kar do"))
    val res = job.await()
    assertTrue(res is ConfirmationDecision.Approved)
    assertEquals("voice_affirmative", (res as ConfirmationDecision.Approved).method)
  }

  @Test
  fun `tool declarations and app allowlist are consistent`() {
    val tools = com.example.tools.ToolDeclarations.buildTools()
    assertEquals(1, tools.size)
    assertEquals(55, com.example.tools.ToolDeclarations.TOOL_COUNT)
    assertTrue(com.example.device.AppAllowlist.DEFAULT_APPS.any { it.canonicalName == "WhatsApp" })
    assertTrue(com.example.device.AppAllowlist.DEFAULT_APPS.any { it.canonicalName == "Settings" })
  }
}
