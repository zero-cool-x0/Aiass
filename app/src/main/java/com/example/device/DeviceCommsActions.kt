package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.access.ArushiAccessibilityBridge
import com.example.security.SecurityPolicy
import com.example.service.ReminderReceiver
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.delay

class DeviceCommsActions(
  private val context: Context,
  private val sys: DeviceSystemActions,
) {

  fun openApp(appName: String, customAllowlist: Map<String, String>): ToolExecResult {
    val resolved =
      AppAllowlist.resolve(context, appName, customAllowlist)
        ?: return ToolExecResult(
          false,
          "openApp",
          "'$appName' is not in the allowlisted apps. You can add it in Capabilities.",
          "NOT_ALLOWLISTED",
        )
    if (resolved.launchIntent != null) {
      return sys.launchIntentSafe("openApp", resolved.launchIntent, "${resolved.canonicalName} opened.")
    }
    // System Settings special fallback
    if (resolved.canonicalName.equals("Settings", ignoreCase = true)) {
      return sys.launchIntentSafe("openApp", Intent(Settings.ACTION_SETTINGS), "Settings opened.")
    }
    return ToolExecResult(
      false,
      "openApp",
      "${resolved.canonicalName} is not installed on this device.",
      "NOT_INSTALLED",
      extra = mapOf("packageName" to resolved.packageName),
    )
  }

  fun openWhatsApp(preferredPkg: String): ToolExecResult {
    val pm = context.packageManager
    val candidates =
      when (preferredPkg) {
        "com.whatsapp.w4b" -> listOf("com.whatsapp.w4b", "com.whatsapp")
        "com.whatsapp" -> listOf("com.whatsapp", "com.whatsapp.w4b")
        else -> listOf("com.whatsapp", "com.whatsapp.w4b")
      }
    val installed = candidates.filter { AppAllowlist.isPackageInstalled(pm, it) }
    if (installed.isEmpty()) {
      return ToolExecResult(false, "openWhatsApp", "WhatsApp is not installed.", "NOT_INSTALLED")
    }
    if (installed.size > 1 && preferredPkg.isBlank()) {
      return ToolExecResult(
        false,
        "openWhatsApp",
        "Both WhatsApp and WhatsApp Business are installed. Ask the user which one they prefer.",
        "MULTIPLE_MATCHES",
        extra =
          mapOf(
            "matches" to
              listOf(
                mapOf("label" to "WhatsApp", "package" to "com.whatsapp"),
                mapOf("label" to "WhatsApp Business", "package" to "com.whatsapp.w4b"),
              )
          ),
      )
    }
    val pkg = installed.first()
    val launch = pm.getLaunchIntentForPackage(pkg)
      ?: return ToolExecResult(false, "openWhatsApp", "Cannot launch WhatsApp.", "LAUNCH_FAILED")
    return sys.launchIntentSafe("openWhatsApp", launch, "WhatsApp opened.")
  }

  fun openUrl(rawUrl: String): ToolExecResult {
    return when (val v = SecurityPolicy.validateExternalUrl(rawUrl)) {
      is SecurityPolicy.UrlValidationResult.Invalid ->
        ToolExecResult(false, "openUrl", v.reason, "INVALID_URL")
      is SecurityPolicy.UrlValidationResult.Valid -> {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(v.url))
        sys.launchIntentSafe(
          "openUrl",
          intent,
          if (v.downgradedToHttp) "Opened HTTP link (unencrypted)." else "Opened URL in browser.",
        )
      }
    }
  }

  fun webSearch(query: String): ToolExecResult {
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    val url = "https://www.google.com/search?q=$encoded"
    return sys.launchIntentSafe("webSearch", Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Opened web search for '$query'.")
  }

  fun openSettingsPage(page: String): ToolExecResult {
    val action =
      when (page.lowercase(Locale.ROOT)) {
        "wifi" -> Settings.ACTION_WIFI_SETTINGS
        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
        "display" -> Settings.ACTION_DISPLAY_SETTINGS
        "sound" -> Settings.ACTION_SOUND_SETTINGS
        "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        "apps" -> Settings.ACTION_APPLICATION_SETTINGS
        "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
        "notifications" ->
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Settings.ACTION_APP_NOTIFICATION_SETTINGS
          else Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
        "date" -> Settings.ACTION_DATE_SETTINGS
        "language" -> Settings.ACTION_LOCALE_SETTINGS
        "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
        "hotspot" -> Settings.ACTION_WIRELESS_SETTINGS
        "security" -> Settings.ACTION_SECURITY_SETTINGS
        "about" -> Settings.ACTION_DEVICE_INFO_SETTINGS
        else -> return ToolExecResult(false, "openSettingsPage", "Unknown settings page '$page'.", "INVALID_ARGS")
      }
    val intent =
      Intent(action).apply {
        if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      }
    return sys.launchIntentSafe("openSettingsPage", intent, "Opened $page settings.")
  }

  @SuppressLint("MissingPermission")
  fun dialOrCallNumber(rawNumber: String, directCall: Boolean): ToolExecResult {
    val normalized =
      SecurityPolicy.normalizePhoneNumber(rawNumber)
        ?: return ToolExecResult(false, "makeCall", "Invalid phone number.", "INVALID_PHONE_NUMBER")

    val isEmergency = SecurityPolicy.isEmergencyNumber(normalized)
    if (directCall && !isEmergency) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        // Fall back honestly to dialer if CALL_PHONE isn't granted
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(normalized)}"))
        return sys.launchIntentSafe(
          "makeCall",
          dialIntent,
          "Opened dialer with ${SecurityPolicy.maskPhoneNumber(normalized)} (direct call permission not granted).",
        )
      }
      val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(normalized)}"))
      return sys.launchIntentSafe(
        "makeCall",
        callIntent,
        "Calling ${SecurityPolicy.maskPhoneNumber(normalized)} now.",
      )
    }

    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(normalized)}"))
    return sys.launchIntentSafe(
      "makeCall",
      dialIntent,
      "Opened dialer with ${SecurityPolicy.maskPhoneNumber(normalized)} ready.",
    )
  }

  @SuppressLint("MissingPermission")
  fun handlePhoneCallAction(action: String): ToolExecResult {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
      return ToolExecResult(false, action, "Call control requires Android 8.0 or newer.", "UNSUPPORTED_ON_THIS_ANDROID_VERSION")
    }
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) {
      return ToolExecResult(
        false,
        action,
        "Answer Phone Calls permission is required.",
        "PERMISSION_REQUIRED",
        "ANSWER_PHONE_CALLS",
      )
    }
    val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    return try {
      when (action) {
        "answerCall" -> {
          @Suppress("DEPRECATION")
          tm.acceptRingingCall()
          ToolExecResult(true, action, "Answered incoming call.")
        }
        "rejectCall", "endCall" -> {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            val ended = tm.endCall()
            if (ended) ToolExecResult(true, action, "Call ended.")
            else ToolExecResult(false, action, "No active call to end.", "NO_ACTIVE_CALL")
          } else {
            ToolExecResult(false, action, "Ending calls requires Android 9 or newer.", "UNSUPPORTED_ON_THIS_ANDROID_VERSION")
          }
        }
        else -> ToolExecResult(false, action, "Unknown call action.", "INVALID_ARGS")
      }
    } catch (e: Exception) {
      ToolExecResult(false, action, e.message ?: "Call control failed.", "EXECUTION_FAILED")
    }
  }

  @SuppressLint("MissingPermission")
  fun getRecentCalls(limit: Int): ToolExecResult {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) {
      return ToolExecResult(
        false,
        "getRecentCalls",
        "Call log permission is needed to read recent calls.",
        "PERMISSION_REQUIRED",
        "READ_CALL_LOG",
      )
    }
    val items = mutableListOf<Map<String, String>>()
    val cap = limit.coerceIn(1, 10)
    try {
      context.contentResolver
        .query(
          CallLog.Calls.CONTENT_URI,
          arrayOf(
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
          ),
          null,
          null,
          "${CallLog.Calls.DATE} DESC",
        )
        ?.use { c ->
          val nameIdx = c.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
          val numIdx = c.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
          val typeIdx = c.getColumnIndexOrThrow(CallLog.Calls.TYPE)
          val dateIdx = c.getColumnIndexOrThrow(CallLog.Calls.DATE)
          val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
          while (c.moveToNext() && items.size < cap) {
            val name = c.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: "Unknown"
            val masked = SecurityPolicy.maskPhoneNumber(c.getString(numIdx).orEmpty())
            val type =
              when (c.getInt(typeIdx)) {
                CallLog.Calls.INCOMING_TYPE -> "incoming"
                CallLog.Calls.OUTGOING_TYPE -> "outgoing"
                CallLog.Calls.MISSED_TYPE -> "missed"
                else -> "other"
              }
            val whenStr = fmt.format(c.getLong(dateIdx))
            items.add(mapOf("name" to name, "number" to masked, "type" to type, "time" to whenStr))
          }
        }
      return ToolExecResult(
        true,
        "getRecentCalls",
        "Found ${items.size} recent call(s).",
        extra = mapOf("calls" to items),
      )
    } catch (e: Exception) {
      return ToolExecResult(false, "getRecentCalls", e.message ?: "Failed reading call log.", "EXECUTION_FAILED")
    }
  }

  fun composeSms(normalizedNumber: String, body: String): ToolExecResult {
    val intent =
      Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(normalizedNumber)}")).apply {
        putExtra("sms_body", body)
      }
    return sys.launchIntentSafe(
      "composeSms",
      intent,
      "Opened Messages with SMS draft ready to send.",
    )
  }

  fun sendSmsDirect(normalizedNumber: String, body: String, directSmsEnabled: Boolean): ToolExecResult {
    if (!directSmsEnabled) {
      return ToolExecResult(
        false,
        "sendSmsDirect",
        "Direct SMS is turned off in Capabilities. Enable it there or use composeSms instead.",
        "DIRECT_SMS_DISABLED",
      )
    }
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) {
      return ToolExecResult(
        false,
        "sendSmsDirect",
        "SEND_SMS permission is required for direct SMS.",
        "PERMISSION_REQUIRED",
        "SEND_SMS",
      )
    }
    return try {
      val smsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          context.getSystemService(SmsManager::class.java)
        } else {
          @Suppress("DEPRECATION") SmsManager.getDefault()
        }
      val parts = smsManager.divideMessage(body)
      smsManager.sendMultipartTextMessage(normalizedNumber, null, parts, null, null)
      ToolExecResult(
        true,
        "sendSmsDirect",
        "SMS sent to ${SecurityPolicy.maskPhoneNumber(normalizedNumber)}.",
      )
    } catch (e: Exception) {
      ToolExecResult(false, "sendSmsDirect", e.message ?: "Failed to send SMS.", "EXECUTION_FAILED")
    }
  }

  fun composeWhatsAppMessage(normalizedNumber: String, text: String, preferredPkg: String): ToolExecResult {
    val pm = context.packageManager
    val pkg =
      when {
        preferredPkg.isNotBlank() && AppAllowlist.isPackageInstalled(pm, preferredPkg) -> preferredPkg
        AppAllowlist.isPackageInstalled(pm, "com.whatsapp") -> "com.whatsapp"
        AppAllowlist.isPackageInstalled(pm, "com.whatsapp.w4b") -> "com.whatsapp.w4b"
        else -> null
      } ?: return ToolExecResult(false, "composeWhatsAppMessage", "WhatsApp is not installed.", "NOT_INSTALLED")

    val digits = normalizedNumber.filter { it.isDigit() }
    val encoded = URLEncoder.encode(text, "UTF-8")
    val uri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=$encoded")
    val intent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage(pkg)
      }
    return sys.launchIntentSafe(
      "composeWhatsAppMessage",
      intent,
      "Opened WhatsApp chat with your message ready. Tap send to deliver it.",
    )
  }

  suspend fun sendWhatsAppMessageAuto(
    normalizedNumber: String,
    text: String,
    preferredPkg: String,
  ): ToolExecResult {
    if (!ArushiAccessibilityBridge.isAccessibilityEnabled(context)) {
      return ToolExecResult(
        false,
        "sendWhatsAppMessageAuto",
        "Accessibility screen control is required for auto-sending WhatsApp messages.",
        "ACCESSIBILITY_NOT_ENABLED",
      )
    }
    val openRes = composeWhatsAppMessage(normalizedNumber, text, preferredPkg)
    if (!openRes.success) return openRes

    delay(1600)
    if (ArushiAccessibilityBridge.cancelRequested) {
      return ToolExecResult(false, "sendWhatsAppMessageAuto", "Cancelled before sending.", "USER_CANCELLED")
    }
    val tapped = ArushiAccessibilityBridge.findAndTap("Send")
    return if (tapped.first) {
      ToolExecResult(true, "sendWhatsAppMessageAuto", "WhatsApp message sent.")
    } else {
      ToolExecResult(
        false,
        "sendWhatsAppMessageAuto",
        "Opened WhatsApp chat, but couldn't tap Send automatically (${tapped.second}). Please tap Send manually.",
        "SEND_BUTTON_NOT_FOUND",
      )
    }
  }

  fun composeEmail(to: String, subject: String, body: String): ToolExecResult {
    val intent =
      Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(to)}")).apply {
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
      }
    return sys.launchIntentSafe("composeEmail", intent, "Opened email composer.")
  }

  fun shareText(text: String): ToolExecResult {
    val send =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
      }
    val chooser = Intent.createChooser(send, "Share via")
    return sys.launchIntentSafe("shareText", chooser, "Opened share sheet.")
  }

  fun setAlarm(hour: Int, minute: Int, label: String?, days: List<Int>?): ToolExecResult {
    val intent =
      Intent(AlarmClock.ACTION_SET_ALARM).apply {
        putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
        putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
        if (!label.isNullOrBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
        if (!days.isNullOrEmpty()) putExtra(AlarmClock.EXTRA_DAYS, ArrayList(days))
        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
      }
    return sys.launchIntentSafe(
      "setAlarm",
      intent,
      String.format(Locale.US, "Alarm set for %02d:%02d%s.", hour.coerceIn(0, 23), minute.coerceIn(0, 59), if (!label.isNullOrBlank()) " ($label)" else ""),
    )
  }

  fun setTimer(seconds: Int, label: String?): ToolExecResult {
    val intent =
      Intent(AlarmClock.ACTION_SET_TIMER).apply {
        putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
        if (!label.isNullOrBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
      }
    return sys.launchIntentSafe("setTimer", intent, "Timer started for ${seconds.coerceAtLeast(1)} seconds.")
  }

  fun showAlarms(): ToolExecResult {
    return sys.launchIntentSafe("showAlarms", Intent(AlarmClock.ACTION_SHOW_ALARMS), "Opened alarms.")
  }

  fun createCalendarEvent(
    title: String,
    startMs: Long,
    endMs: Long,
    location: String?,
    notes: String?,
  ): ToolExecResult {
    val intent =
      Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, title)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
        if (!location.isNullOrBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, location)
        if (!notes.isNullOrBlank()) putExtra(CalendarContract.Events.DESCRIPTION, notes)
      }
    return sys.launchIntentSafe("createCalendarEvent", intent, "Opened Calendar with '$title' prefilled.")
  }

  fun scheduleReminder(text: String, triggerAtMs: Long): ToolExecResult {
    if (triggerAtMs <= System.currentTimeMillis()) {
      return ToolExecResult(false, "scheduleReminder", "Reminder time must be in the future.", "INVALID_TIME")
    }
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val reqId = (System.currentTimeMillis() % 100000).toInt()
    val intent =
      Intent(context, ReminderReceiver::class.java).apply {
        putExtra(ReminderReceiver.EXTRA_REMINDER_TEXT, text)
        putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reqId)
      }
    val pending =
      PendingIntent.getBroadcast(
        context,
        reqId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val canExact =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms()
      else true

    return try {
      if (canExact) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
        ToolExecResult(true, "scheduleReminder", "Reminder scheduled: '$text'.")
      } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
        ToolExecResult(
          true,
          "scheduleReminder",
          "Reminder scheduled (inexact timing since exact alarms aren't enabled): '$text'.",
        )
      }
    } catch (e: Exception) {
      ToolExecResult(false, "scheduleReminder", e.message ?: "Failed to schedule reminder.", "EXECUTION_FAILED")
    }
  }

  fun playMusic(query: String, app: String?): ToolExecResult {
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    val pm = context.packageManager
    val targetApp = app?.lowercase(Locale.ROOT)
    if (targetApp == "spotify" && AppAllowlist.isPackageInstalled(pm, "com.spotify.music")) {
      val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded")).apply {
          setPackage("com.spotify.music")
        }
      return sys.launchIntentSafe("playMusic", intent, "Opened Spotify search for '$query'.")
    }
    if ((targetApp == "youtube" || targetApp == "youtube music") &&
      AppAllowlist.isPackageInstalled(pm, "com.google.android.apps.youtube.music")
    ) {
      val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=$encoded")).apply {
          setPackage("com.google.android.apps.youtube.music")
        }
      return sys.launchIntentSafe("playMusic", intent, "Opened YouTube Music for '$query'.")
    }
    val searchIntent =
      Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
        putExtra(SearchManager.QUERY, query)
      }
    return sys.launchIntentSafe("playMusic", searchIntent, "Requested music playback for '$query'.")
  }

  fun playYouTube(query: String): ToolExecResult {
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    val url = "https://www.youtube.com/results?search_query=$encoded"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    if (AppAllowlist.isPackageInstalled(context.packageManager, "com.google.android.youtube")) {
      intent.setPackage("com.google.android.youtube")
    }
    return sys.launchIntentSafe("playYouTube", intent, "Opened YouTube for '$query'.")
  }

  fun openMaps(query: String): ToolExecResult {
    val uri = Uri.parse("geo:0,0?q=${Uri.encode(query.trim())}")
    val intent = Intent(Intent.ACTION_VIEW, uri)
    if (AppAllowlist.isPackageInstalled(context.packageManager, "com.google.android.apps.maps")) {
      intent.setPackage("com.google.android.apps.maps")
    }
    return sys.launchIntentSafe("openMaps", intent, "Opened Maps for '$query'.")
  }

  fun startNavigation(destination: String, mode: String?): ToolExecResult {
    val modeCode =
      when (mode?.lowercase(Locale.ROOT)) {
        "walking", "walk" -> "w"
        "bike", "bicycling", "cycling" -> "b"
        "two_wheeler", "motorcycle" -> "l"
        else -> "d"
      }
    val uri = Uri.parse("google.navigation:q=${Uri.encode(destination.trim())}&mode=$modeCode")
    val intent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage("com.google.android.apps.maps")
      }
    val res = sys.launchIntentSafe("startNavigation", intent, "Started navigation to '$destination'.")
    if (!res.success) {
      return openMaps(destination)
    }
    return res
  }
}
