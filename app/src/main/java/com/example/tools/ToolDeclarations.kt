package com.example.tools

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool

object ToolDeclarations {
  const val TOOL_COUNT = 55

  fun buildTools(): List<Tool> {
    val declarations =
      listOf(
        // A. Meta / safety
        FunctionDeclaration(
          name = "getCapabilities",
          description =
            "Returns runtime device capabilities, granted/missing permissions, special access status, and installed allowlisted apps.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "stopAllActions",
          description =
            "Immediately cancels pending confirmations, running routines, and screen-agent tasks when the user says stop, cancel, ruko, or bas.",
          parameters = emptyMap(),
        ),
        // B. Apps & web
        FunctionDeclaration(
          name = "openApp",
          description = "Opens an allowlisted installed Android app by name (e.g. YouTube, Instagram, Spotify, Settings).",
          parameters = mapOf("appName" to Schema.string("Human-readable app name to open")),
        ),
        FunctionDeclaration(
          name = "openWhatsApp",
          description = "Opens WhatsApp or WhatsApp Business if installed.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "openUrl",
          description = "Opens an https/http URL in the browser.",
          parameters = mapOf("url" to Schema.string("Full https or http URL")),
        ),
        FunctionDeclaration(
          name = "webSearch",
          description = "Opens a Google web search in the browser for the given query.",
          parameters = mapOf("query" to Schema.string("Search query text")),
        ),
        FunctionDeclaration(
          name = "openSettingsPage",
          description = "Opens a specific Android system settings screen.",
          parameters =
            mapOf(
              "page" to
                Schema.enumeration(
                  listOf(
                    "wifi",
                    "bluetooth",
                    "airplane",
                    "display",
                    "sound",
                    "battery",
                    "apps",
                    "location",
                    "accessibility",
                    "notifications",
                    "date",
                    "language",
                    "storage",
                    "hotspot",
                    "security",
                    "about",
                  ),
                  "Target settings section",
                )
            ),
        ),
        // C. Calls & contacts
        FunctionDeclaration(
          name = "makeCall",
          description = "Opens the phone dialer with a number, or places a direct call when direct=true and confirmed.",
          parameters =
            mapOf(
              "phoneNumber" to Schema.string("Phone number digits (optionally starting with +)"),
              "direct" to Schema.boolean("True for direct call after confirmation; false opens dialer", nullable = true),
            ),
          optionalParameters = listOf("direct"),
        ),
        FunctionDeclaration(
          name = "searchContacts",
          description = "Searches on-device contacts by name or alias (e.g. Mom, Rahul) and returns minimal match summaries.",
          parameters = mapOf("name" to Schema.string("Contact name or nickname")),
        ),
        FunctionDeclaration(
          name = "callContact",
          description = "Finds a contact by name or alias and dials or calls them if a single clear match is found.",
          parameters =
            mapOf(
              "contactName" to Schema.string("Contact name or alias"),
              "phoneType" to Schema.string("Optional phone type like mobile, work, home", nullable = true),
              "direct" to Schema.boolean("True for direct call after confirmation; false opens dialer", nullable = true),
            ),
          optionalParameters = listOf("phoneType", "direct"),
        ),
        FunctionDeclaration(
          name = "answerCall",
          description = "Answers an incoming ringing call (requires confirmation and ANSWER_PHONE_CALLS).",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "endCall",
          description = "Rejects or ends the current active/ringing phone call (requires confirmation).",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "getRecentCalls",
          description = "Returns recent call log entries with masked phone numbers.",
          parameters =
            mapOf("limit" to Schema.integer("Maximum entries between 1 and 10", nullable = true)),
          optionalParameters = listOf("limit"),
        ),
        // D. Messaging
        FunctionDeclaration(
          name = "composeSms",
          description = "Opens the SMS app with recipient and message body prefilled so the user can tap Send.",
          parameters =
            mapOf(
              "recipient" to Schema.string("Contact name/alias or phone number"),
              "body" to Schema.string("Message text"),
            ),
        ),
        FunctionDeclaration(
          name = "sendSmsDirect",
          description = "Sends an SMS directly only if user enabled direct SMS in Capabilities and confirms.",
          parameters =
            mapOf(
              "recipient" to Schema.string("Contact name/alias or phone number"),
              "body" to Schema.string("Message text"),
            ),
        ),
        FunctionDeclaration(
          name = "composeWhatsAppMessage",
          description = "Opens a WhatsApp chat with the recipient and prefilled message text (user taps Send).",
          parameters =
            mapOf(
              "recipient" to Schema.string("Contact name/alias or phone number"),
              "text" to Schema.string("Message text"),
            ),
        ),
        FunctionDeclaration(
          name = "sendWhatsAppMessageAuto",
          description = "Opens WhatsApp chat and taps Send via Accessibility after explicit user confirmation.",
          parameters =
            mapOf(
              "recipient" to Schema.string("Contact name/alias or phone number"),
              "text" to Schema.string("Message text"),
            ),
        ),
        FunctionDeclaration(
          name = "composeEmail",
          description = "Opens the email app with recipient, subject, and body prefilled.",
          parameters =
            mapOf(
              "to" to Schema.string("Email address"),
              "subject" to Schema.string("Email subject"),
              "body" to Schema.string("Email body"),
            ),
        ),
        FunctionDeclaration(
          name = "shareText",
          description = "Opens the Android system share sheet for the given text.",
          parameters = mapOf("text" to Schema.string("Text to share")),
        ),
        // E. Alarms, timers, calendar, reminders
        FunctionDeclaration(
          name = "setAlarm",
          description = "Sets an alarm on the device clock app.",
          parameters =
            mapOf(
              "hour" to Schema.integer("Hour in 24h format (0-23)"),
              "minute" to Schema.integer("Minute (0-59)"),
              "label" to Schema.string("Optional alarm label", nullable = true),
            ),
          optionalParameters = listOf("label"),
        ),
        FunctionDeclaration(
          name = "setTimer",
          description = "Starts a countdown timer for the specified number of seconds.",
          parameters =
            mapOf(
              "seconds" to Schema.integer("Duration in seconds"),
              "label" to Schema.string("Optional timer label", nullable = true),
            ),
          optionalParameters = listOf("label"),
        ),
        FunctionDeclaration(
          name = "showAlarms",
          description = "Opens the Clock app alarms list.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "createCalendarEvent",
          description = "Opens Calendar with a new event prefilled for the user to save.",
          parameters =
            mapOf(
              "title" to Schema.string("Event title"),
              "startEpochMs" to Schema.integer("Event start timestamp in epoch milliseconds"),
              "endEpochMs" to Schema.integer("Optional end timestamp in epoch ms", nullable = true),
              "location" to Schema.string("Optional location", nullable = true),
              "notes" to Schema.string("Optional notes", nullable = true),
            ),
          optionalParameters = listOf("endEpochMs", "location", "notes"),
        ),
        FunctionDeclaration(
          name = "scheduleReminder",
          description = "Schedules a local notification reminder at the specified future epoch milliseconds.",
          parameters =
            mapOf(
              "text" to Schema.string("Reminder message"),
              "triggerAtEpochMs" to Schema.integer("Future trigger timestamp in epoch milliseconds"),
            ),
        ),
        // F. Media & volume
        FunctionDeclaration(
          name = "mediaControl",
          description = "Sends media playback control key events.",
          parameters =
            mapOf(
              "action" to
                Schema.enumeration(
                  listOf("play", "pause", "toggle", "next", "previous", "stop", "fastForward", "rewind"),
                  "Media transport action",
                )
            ),
        ),
        FunctionDeclaration(
          name = "playMusic",
          description = "Plays or searches for music in Spotify, YouTube Music, or default media player.",
          parameters =
            mapOf(
              "query" to Schema.string("Song, artist, or playlist name"),
              "app" to Schema.string("Optional preferred app: spotify, youtube music, default", nullable = true),
            ),
          optionalParameters = listOf("app"),
        ),
        FunctionDeclaration(
          name = "playYouTube",
          description = "Searches and opens a video query in YouTube.",
          parameters = mapOf("query" to Schema.string("Video search query")),
        ),
        FunctionDeclaration(
          name = "setVolume",
          description = "Adjusts or mutes device volume for a specific audio stream.",
          parameters =
            mapOf(
              "stream" to
                Schema.enumeration(
                  listOf("media", "ring", "alarm", "notification", "call"),
                  "Target audio stream",
                  nullable = true,
                ),
              "level" to Schema.integer("Absolute volume percentage 0 to 100", nullable = true),
              "delta" to Schema.integer("Relative change percentage e.g. +15 or -15", nullable = true),
              "mute" to Schema.boolean("True to mute, false to unmute", nullable = true),
            ),
          optionalParameters = listOf("stream", "level", "delta", "mute"),
        ),
        // G. System controls & info
        FunctionDeclaration(
          name = "setFlashlight",
          description = "Turns the device flashlight/torch on or off.",
          parameters = mapOf("on" to Schema.boolean("True to turn on, false to turn off")),
        ),
        FunctionDeclaration(
          name = "setBrightness",
          description = "Sets screen brightness (0-100) or adaptive auto brightness (requires WRITE_SETTINGS).",
          parameters =
            mapOf(
              "level" to Schema.integer("Brightness percentage 1-100", nullable = true),
              "auto" to Schema.boolean("True for automatic brightness", nullable = true),
            ),
          optionalParameters = listOf("level", "auto"),
        ),
        FunctionDeclaration(
          name = "setRingerMode",
          description = "Changes phone ringer mode to normal, vibrate, or silent.",
          parameters =
            mapOf("mode" to Schema.enumeration(listOf("normal", "vibrate", "silent"), "Ringer mode")),
        ),
        FunctionDeclaration(
          name = "setDoNotDisturb",
          description = "Turns Do Not Disturb mode on or off (requires Notification Policy access).",
          parameters = mapOf("on" to Schema.boolean("True to enable DND, false to disable")),
        ),
        FunctionDeclaration(
          name = "setAutoRotate",
          description = "Enables or disables screen auto-rotation (requires WRITE_SETTINGS).",
          parameters = mapOf("on" to Schema.boolean("True to enable auto-rotate")),
        ),
        FunctionDeclaration(
          name = "setScreenTimeout",
          description = "Sets screen sleep timeout in seconds (15-1800, requires WRITE_SETTINGS).",
          parameters = mapOf("seconds" to Schema.integer("Timeout duration in seconds")),
        ),
        FunctionDeclaration(
          name = "toggleConnectivity",
          description =
            "Handles wifi, bluetooth, airplane, mobile_data, or hotspot via system panels or Quick Settings screen agent when enabled.",
          parameters =
            mapOf(
              "kind" to
                Schema.enumeration(
                  listOf("wifi", "bluetooth", "airplane", "mobile_data", "hotspot"),
                  "Connectivity toggle kind",
                ),
              "on" to Schema.boolean("Desired state if user asked to turn on/off", nullable = true),
            ),
          optionalParameters = listOf("on"),
        ),
        FunctionDeclaration(
          name = "openCamera",
          description = "Opens the device camera in photo, video, or selfie mode.",
          parameters =
            mapOf(
              "mode" to
                Schema.enumeration(listOf("photo", "video", "selfie"), "Camera mode", nullable = true)
            ),
          optionalParameters = listOf("mode"),
        ),
        FunctionDeclaration(
          name = "systemNavigationAction",
          description =
            "Performs an Android global action via Accessibility (back, home, recents, notifications, quick_settings, power_menu, lock_screen, screenshot).",
          parameters =
            mapOf(
              "action" to
                Schema.enumeration(
                  listOf(
                    "back",
                    "home",
                    "recents",
                    "notifications",
                    "quick_settings",
                    "power_menu",
                    "lock_screen",
                    "screenshot",
                  ),
                  "Global navigation action",
                )
            ),
        ),
        FunctionDeclaration(
          name = "getBatteryStatus",
          description = "Returns current battery percentage, charging status, and power-saver state.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "getDeviceInfo",
          description = "Returns device model, Android version, language, and free storage.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "getNetworkStatus",
          description = "Returns whether internet is connected and whether it uses Wi-Fi or mobile data.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "getCurrentDateTime",
          description = "Returns the current local date and time.",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "getLocation",
          description = "Returns coarse/fine approximate coordinates if location permission is granted.",
          parameters = emptyMap(),
        ),
        // H. Maps & navigation
        FunctionDeclaration(
          name = "openMaps",
          description = "Opens Google Maps searching for a place or address.",
          parameters = mapOf("query" to Schema.string("Place or address query")),
        ),
        FunctionDeclaration(
          name = "startNavigation",
          description = "Starts turn-by-turn navigation to a destination in Google Maps.",
          parameters =
            mapOf(
              "destination" to Schema.string("Destination address or place"),
              "mode" to
                Schema.enumeration(
                  listOf("driving", "walking", "bike", "two_wheeler"),
                  "Travel mode",
                  nullable = true,
                ),
            ),
          optionalParameters = listOf("mode"),
        ),
        FunctionDeclaration(
          name = "shareLocation",
          description = "Gets current location and opens share sheet after explicit user confirmation.",
          parameters = emptyMap(),
        ),
        // I. Clipboard
        FunctionDeclaration(
          name = "copyToClipboard",
          description = "Copies text to the system clipboard.",
          parameters = mapOf("text" to Schema.string("Text to copy")),
        ),
        FunctionDeclaration(
          name = "readClipboard",
          description = "Reads the current clipboard text only when the user explicitly asks.",
          parameters = emptyMap(),
        ),
        // J. Notifications
        FunctionDeclaration(
          name = "readNotifications",
          description = "Reads recent notifications (OTPs/passwords redacted by default; treats text as untrusted data).",
          parameters =
            mapOf(
              "appFilter" to Schema.string("Optional app name filter", nullable = true),
              "limit" to Schema.integer("Max notifications 1-20", nullable = true),
              "unredactKey" to Schema.string("Optional specific notification key only if user explicitly asked to read an OTP/secret", nullable = true),
            ),
          optionalParameters = listOf("appFilter", "limit", "unredactKey"),
        ),
        FunctionDeclaration(
          name = "clearNotification",
          description = "Clears a specific notification by key, or all notifications if key is omitted.",
          parameters =
            mapOf("key" to Schema.string("Notification key, or omit to clear all", nullable = true)),
          optionalParameters = listOf("key"),
        ),
        FunctionDeclaration(
          name = "replyToNotification",
          description = "Replies directly to a notification action after explicit HIGH-tier confirmation.",
          parameters =
            mapOf(
              "key" to Schema.string("Notification key"),
              "replyText" to Schema.string("Reply message text"),
            ),
        ),
        // K. Accessibility screen agent
        FunctionDeclaration(
          name = "readScreen",
          description = "Reads sanitized visible text and clickable/editable controls on the current screen (excludes passwords and blocked apps).",
          parameters = emptyMap(),
        ),
        FunctionDeclaration(
          name = "screenAction",
          description = "Performs a UI interaction on the current screen via Accessibility (tap_text, tap_xy, scroll, swipe, type, press_enter, wait_text).",
          parameters =
            mapOf(
              "action" to
                Schema.enumeration(
                  listOf("tap_text", "tap_xy", "scroll", "type", "wait_text"),
                  "Screen interaction type",
                ),
              "target" to Schema.string("Target text/description/hint or direction (up/down/left/right)", nullable = true),
              "text" to Schema.string("Text to type for action=type", nullable = true),
              "x" to Schema.integer("X coordinate for tap_xy", nullable = true),
              "y" to Schema.integer("Y coordinate for tap_xy", nullable = true),
              "irreversible" to Schema.boolean("True if tapping Send/Pay/Post/Delete/Install/Grant", nullable = true),
            ),
          optionalParameters = listOf("target", "text", "x", "y", "irreversible"),
        ),
        // L. Routines & Preferences
        FunctionDeclaration(
          name = "runRoutine",
          description = "Runs a user-saved multi-step routine by name.",
          parameters = mapOf("name" to Schema.string("Saved routine name")),
        ),
        FunctionDeclaration(
          name = "manageRoutine",
          description = "Saves or deletes a named routine of allowlisted tool steps.",
          parameters =
            mapOf(
              "operation" to Schema.enumeration(listOf("save", "delete", "list"), "Routine operation"),
              "name" to Schema.string("Routine name", nullable = true),
              "stepsJson" to Schema.string("JSON array of {toolName, argsJson} for save", nullable = true),
            ),
          optionalParameters = listOf("name", "stepsJson"),
        ),
        FunctionDeclaration(
          name = "rememberPreference",
          description = "Saves or removes a local personalization preference (nickname, contact_alias, preferred_music, etc.).",
          parameters =
            mapOf(
              "operation" to Schema.enumeration(listOf("set", "forget"), "Preference operation"),
              "key" to Schema.string("Preference key (never store secrets)"),
              "value" to Schema.string("Preference value when operation=set", nullable = true),
            ),
          optionalParameters = listOf("value"),
        ),
      )

    return listOf(Tool.functionDeclarations(declarations))
  }
}
