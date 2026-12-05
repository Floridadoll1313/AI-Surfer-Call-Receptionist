package com.example.answering

import android.content.Context
import java.util.Calendar
import java.util.Locale

enum class AnsweringMachineMode(
  val id: String,
  val label: String,
  val subtitle: String
) {
  AI_SCREEN_AND_TAKE_MESSAGE(
    id = "AI_SCREEN",
    label = "AI Screen & Message",
    subtitle = "Play greeting, capture message, transcribe & draft Kai AI reply"
  ),
  GREETING_AND_VOICEMAIL(
    id = "VOICEMAIL_ONLY",
    label = "Greeting & Record",
    subtitle = "Play custom greeting after beep & save audio voicemail"
  ),
  AFTER_HOURS_ONLY(
    id = "AFTER_HOURS",
    label = "After Hours Only",
    subtitle = "Auto-answer missed calls during evening & early morning hours"
  );

  companion object {
    fun fromId(raw: String?): AnsweringMachineMode {
      return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
        ?: AI_SCREEN_AND_TAKE_MESSAGE
    }
  }
}

enum class GreetingPreset(
  val id: String,
  val label: String,
  val script: String
) {
  SURFER_WELCOME(
    id = "SURFER_WELCOME",
    label = "Surfer Welcome",
    script = "Aloha! You've reached Ocean Tide Drop AI Surfer at aisurferotd.pages.dev. We can't get to the line right now, so please leave your name, callback number, and AI goal after the beep and Kai will alert our crew!"
  ),
  AFTER_HOURS(
    id = "AFTER_HOURS",
    label = "After Hours",
    script = "Aloha! Our office is currently riding the evening tide. Leave a detailed voicemail after the tone and our 24/7 AI Answering Machine will queue your callback first thing in the morning."
  ),
  BUSY_IN_SESSION(
    id = "BUSY_IN_SESSION",
    label = "In Client Session",
    script = "Aloha! Our team is in an active AI strategy build right now. Leave your message and priority level after the beep and we will follow up within minutes."
  ),
  CUSTOM(
    id = "CUSTOM",
    label = "Custom Script",
    script = ""
  );

  companion object {
    fun fromId(raw: String?): GreetingPreset {
      return entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
        ?: SURFER_WELCOME
    }
  }
}

data class AnsweringMachineConfig(
  val isEnabled: Boolean = true,
  val mode: AnsweringMachineMode = AnsweringMachineMode.AI_SCREEN_AND_TAKE_MESSAGE,
  val ringCountBeforeAnswer: Int = 4,
  val activePreset: GreetingPreset = GreetingPreset.SURFER_WELCOME,
  val customGreetingScript: String = GreetingPreset.SURFER_WELCOME.script,
  val customGreetingAudioUri: String = "",
  val customGreetingAudioName: String = "",
  val maxMessageSeconds: Int = 90,
  val playBeepTone: Boolean = true,
  val autoTranscribeWithAi: Boolean = true,
  val afterHoursStartHour: Int = 18,
  val afterHoursEndHour: Int = 9
) {
  fun effectiveGreetingText(): String {
    val custom = customGreetingScript.trim()
    return when {
      activePreset == GreetingPreset.CUSTOM && custom.isNotBlank() -> custom
      custom.isNotBlank() && custom != GreetingPreset.SURFER_WELCOME.script -> custom
      activePreset != GreetingPreset.CUSTOM -> activePreset.script
      else -> GreetingPreset.SURFER_WELCOME.script
    }
  }

  fun ringDelaySeconds(): Int = ringCountBeforeAnswer.coerceIn(2, 8) * 5

  fun shouldAnswerCallNow(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
    if (!isEnabled) return false
    return when (mode) {
      AnsweringMachineMode.AI_SCREEN_AND_TAKE_MESSAGE,
      AnsweringMachineMode.GREETING_AND_VOICEMAIL -> true
      AnsweringMachineMode.AFTER_HOURS_ONLY -> {
        val h = hourOfDay.coerceIn(0, 23)
        if (afterHoursStartHour > afterHoursEndHour) {
          h >= afterHoursStartHour || h < afterHoursEndHour
        } else if (afterHoursStartHour < afterHoursEndHour) {
          h in afterHoursStartHour until afterHoursEndHour
        } else {
          true
        }
      }
    }
  }

  fun summaryStatusLabel(): String {
    if (!isEnabled) return "Answering Machine Off"
    val greetingKind = if (customGreetingAudioUri.isNotBlank()) "Audio Greeting" else activePreset.label
    return String.format(
      Locale.US,
      "%s • %d rings (%ds) • %s",
      mode.label,
      ringCountBeforeAnswer,
      ringDelaySeconds(),
      greetingKind
    )
  }
}

object AnsweringMachineStore {
  private const val PREFS_NAME = "ocean_surfer_answering_machine"
  private const val KEY_ENABLED = "am_enabled"
  private const val KEY_MODE = "am_mode"
  private const val KEY_RING_COUNT = "am_ring_count"
  private const val KEY_PRESET = "am_preset"
  private const val KEY_CUSTOM_SCRIPT = "am_custom_script"
  private const val KEY_AUDIO_URI = "am_audio_uri"
  private const val KEY_AUDIO_NAME = "am_audio_name"
  private const val KEY_MAX_SECONDS = "am_max_seconds"
  private const val KEY_BEEP = "am_play_beep"
  private const val KEY_AUTO_TRANSCRIBE = "am_auto_transcribe"
  private const val KEY_AFTER_START = "am_after_start_hour"
  private const val KEY_AFTER_END = "am_after_end_hour"

  fun loadConfig(context: Context): AnsweringMachineConfig {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val defaults = AnsweringMachineConfig()
    return AnsweringMachineConfig(
      isEnabled = prefs.getBoolean(KEY_ENABLED, defaults.isEnabled),
      mode = AnsweringMachineMode.fromId(prefs.getString(KEY_MODE, defaults.mode.id)),
      ringCountBeforeAnswer = prefs.getInt(KEY_RING_COUNT, defaults.ringCountBeforeAnswer).coerceIn(2, 8),
      activePreset = GreetingPreset.fromId(prefs.getString(KEY_PRESET, defaults.activePreset.id)),
      customGreetingScript = prefs.getString(KEY_CUSTOM_SCRIPT, defaults.customGreetingScript)
        ?.takeIf { it.isNotBlank() } ?: defaults.customGreetingScript,
      customGreetingAudioUri = prefs.getString(KEY_AUDIO_URI, "")?.trim().orEmpty(),
      customGreetingAudioName = prefs.getString(KEY_AUDIO_NAME, "")?.trim().orEmpty(),
      maxMessageSeconds = prefs.getInt(KEY_MAX_SECONDS, defaults.maxMessageSeconds).coerceIn(30, 180),
      playBeepTone = prefs.getBoolean(KEY_BEEP, defaults.playBeepTone),
      autoTranscribeWithAi = prefs.getBoolean(KEY_AUTO_TRANSCRIBE, defaults.autoTranscribeWithAi),
      afterHoursStartHour = prefs.getInt(KEY_AFTER_START, defaults.afterHoursStartHour).coerceIn(0, 23),
      afterHoursEndHour = prefs.getInt(KEY_AFTER_END, defaults.afterHoursEndHour).coerceIn(0, 23)
    )
  }

  fun saveConfig(context: Context, config: AnsweringMachineConfig) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .putBoolean(KEY_ENABLED, config.isEnabled)
      .putString(KEY_MODE, config.mode.id)
      .putInt(KEY_RING_COUNT, config.ringCountBeforeAnswer.coerceIn(2, 8))
      .putString(KEY_PRESET, config.activePreset.id)
      .putString(KEY_CUSTOM_SCRIPT, config.customGreetingScript.trim())
      .putString(KEY_AUDIO_URI, config.customGreetingAudioUri.trim())
      .putString(KEY_AUDIO_NAME, config.customGreetingAudioName.trim())
      .putInt(KEY_MAX_SECONDS, config.maxMessageSeconds.coerceIn(30, 180))
      .putBoolean(KEY_BEEP, config.playBeepTone)
      .putBoolean(KEY_AUTO_TRANSCRIBE, config.autoTranscribeWithAi)
      .putInt(KEY_AFTER_START, config.afterHoursStartHour.coerceIn(0, 23))
      .putInt(KEY_AFTER_END, config.afterHoursEndHour.coerceIn(0, 23))
      .apply()
  }
}
