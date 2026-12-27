package com.example.answering

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

enum class AnsweringMachinePhase {
  IDLE,
  GREETING_PLAYING,
  RECORDING_MESSAGE,
  RECORDING_GREETING,
  PROCESSING_AI
}

data class VoicemailCaptureResult(
  val audioUriString: String?,
  val displayName: String,
  val durationSeconds: Int
)

data class AnsweringMachineSessionState(
  val phase: AnsweringMachinePhase = AnsweringMachinePhase.IDLE,
  val elapsedSeconds: Int = 0,
  val remainingSeconds: Int = 90,
  val isPlayingGreetingPreview: Boolean = false,
  val hasMicAudioCapture: Boolean = false,
  val lastFileUri: String? = null,
  val lastFileName: String = "",
  val statusMessage: String = "Answering Machine Ready",
  val errorMessage: String? = null
)

class VoicemailRecorderController(
  private val context: Context
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var mediaPlayer: MediaPlayer? = null
  private var mediaRecorder: MediaRecorder? = null
  private var tts: TextToSpeech? = null
  private var ttsReady: Boolean = false
  private var pendingTtsAction: (() -> Unit)? = null
  private var sessionJob: Job? = null
  private var activeOutputFile: File? = null
  private var recordingStartMs: Long = 0L

  private val _state = MutableStateFlow(AnsweringMachineSessionState())
  val state: StateFlow<AnsweringMachineSessionState> = _state.asStateFlow()

  fun playGreetingPreview(config: AnsweringMachineConfig) {
    if (_state.value.isPlayingGreetingPreview) {
      stopGreetingPreview()
      return
    }
    stopAll()
    _state.value = _state.value.copy(
      isPlayingGreetingPreview = true,
      phase = AnsweringMachinePhase.GREETING_PLAYING,
      statusMessage = "Playing answering machine greeting...",
      errorMessage = null
    )
    playGreetingAudioOrTts(
      config = config,
      onCompleted = {
        _state.value = _state.value.copy(
          isPlayingGreetingPreview = false,
          phase = AnsweringMachinePhase.IDLE,
          statusMessage = "Greeting preview finished."
        )
      }
    )
  }

  fun stopGreetingPreview() {
    stopPlayerAndTts()
    _state.value = _state.value.copy(
      isPlayingGreetingPreview = false,
      phase = AnsweringMachinePhase.IDLE,
      statusMessage = "Answering Machine Ready"
    )
  }

  fun startGreetingRecording(
    maxGreetingSeconds: Int = 30,
    onGreetingSaved: (uriString: String, displayName: String) -> Unit
  ) {
    stopAll()
    if (!hasRecordPermission()) {
      _state.value = _state.value.copy(
        errorMessage = "Microphone permission needed to record a custom voice greeting."
      )
      return
    }
    val file = createAudioFile(prefix = "greeting")
    val started = startMediaRecorder(file)
    if (!started) {
      _state.value = _state.value.copy(
        errorMessage = "Unable to start audio recorder on this device."
      )
      return
    }
    activeOutputFile = file
    recordingStartMs = System.currentTimeMillis()
    _state.value = AnsweringMachineSessionState(
      phase = AnsweringMachinePhase.RECORDING_GREETING,
      elapsedSeconds = 0,
      remainingSeconds = maxGreetingSeconds,
      hasMicAudioCapture = true,
      statusMessage = "Recording custom greeting — speak now..."
    )
    sessionJob = scope.launch {
      var elapsed = 0
      while (isActive && elapsed < maxGreetingSeconds) {
        delay(1000L)
        elapsed++
        _state.value = _state.value.copy(
          elapsedSeconds = elapsed,
          remainingSeconds = (maxGreetingSeconds - elapsed).coerceAtLeast(0)
        )
      }
      if (isActive && _state.value.phase == AnsweringMachinePhase.RECORDING_GREETING) {
        val result = finishGreetingRecording()
        if (result != null) {
          onGreetingSaved(result.first, result.second)
        }
      }
    }
  }

  fun finishGreetingRecording(): Pair<String, String>? {
    sessionJob?.cancel()
    val file = activeOutputFile
    stopRecorderSafely()
    activeOutputFile = null
    return if (file != null && file.exists() && file.length() > 0L) {
      val uri = Uri.fromFile(file).toString()
      val name = file.name
      _state.value = AnsweringMachineSessionState(
        phase = AnsweringMachinePhase.IDLE,
        lastFileUri = uri,
        lastFileName = name,
        statusMessage = "Saved custom greeting: $name"
      )
      uri to name
    } else {
      _state.value = AnsweringMachineSessionState(
        phase = AnsweringMachinePhase.IDLE,
        errorMessage = "No greeting audio captured."
      )
      null
    }
  }

  fun startVoicemailSession(
    config: AnsweringMachineConfig,
    onAutoCompleted: (VoicemailCaptureResult) -> Unit
  ) {
    stopAll()
    _state.value = AnsweringMachineSessionState(
      phase = AnsweringMachinePhase.GREETING_PLAYING,
      elapsedSeconds = 0,
      remainingSeconds = config.maxMessageSeconds,
      statusMessage = "Playing greeting before beep...",
      errorMessage = null
    )

    playGreetingAudioOrTts(
      config = config,
      onCompleted = {
        beginBeepAndRecording(config, onAutoCompleted)
      }
    )
  }

  fun skipGreetingAndRecordNow(
    config: AnsweringMachineConfig,
    onAutoCompleted: (VoicemailCaptureResult) -> Unit
  ) {
    stopPlayerAndTts()
    beginBeepAndRecording(config, onAutoCompleted)
  }

  fun stopAndFinalizeVoicemail(): VoicemailCaptureResult {
    sessionJob?.cancel()
    val file = activeOutputFile
    stopRecorderSafely()
    activeOutputFile = null
    val measuredDuration = if (recordingStartMs > 0L) {
      (((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt()).coerceAtLeast(1)
    } else {
      _state.value.elapsedSeconds.coerceAtLeast(1)
    }
    recordingStartMs = 0L

    val hasValidFile = file != null && file.exists() && file.length() > 0L
    val uriString = if (hasValidFile) Uri.fromFile(file).toString() else null
    val displayName = if (hasValidFile) file!!.name else "voicemail_transcript_${System.currentTimeMillis()}.txt"

    _state.value = AnsweringMachineSessionState(
      phase = AnsweringMachinePhase.IDLE,
      lastFileUri = uriString,
      lastFileName = displayName,
      statusMessage = if (hasValidFile) {
        "Voicemail recorded (${measuredDuration}s) & saved."
      } else {
        "Voicemail logged via transcript mode (${measuredDuration}s)."
      }
    )

    return VoicemailCaptureResult(
      audioUriString = uriString,
      displayName = displayName,
      durationSeconds = measuredDuration
    )
  }

  fun cancelSession() {
    val file = activeOutputFile
    stopAll()
    try {
      file?.delete()
    } catch (_: Exception) {
    }
    _state.value = AnsweringMachineSessionState(statusMessage = "Answering Machine Ready")
  }

  fun release() {
    stopAll()
    try {
      tts?.stop()
      tts?.shutdown()
    } catch (_: Exception) {
    }
    tts = null
    ttsReady = false
  }

  private fun beginBeepAndRecording(
    config: AnsweringMachineConfig,
    onAutoCompleted: (VoicemailCaptureResult) -> Unit
  ) {
    sessionJob?.cancel()
    sessionJob = scope.launch {
      if (config.playBeepTone) {
        playAnsweringBeep()
        delay(380L)
      }
      val micAllowed = hasRecordPermission()
      val targetFile = if (micAllowed) createAudioFile(prefix = "voicemail") else null
      val recorderStarted = targetFile != null && startMediaRecorder(targetFile)
      activeOutputFile = if (recorderStarted) targetFile else null
      recordingStartMs = System.currentTimeMillis()

      _state.value = AnsweringMachineSessionState(
        phase = AnsweringMachinePhase.RECORDING_MESSAGE,
        elapsedSeconds = 0,
        remainingSeconds = config.maxMessageSeconds,
        hasMicAudioCapture = recorderStarted,
        statusMessage = if (recorderStarted) {
          "Recording voicemail message (max ${config.maxMessageSeconds}s)..."
        } else {
          "Listening for message note (grant Mic permission for .m4a audio recording)..."
        }
      )

      var elapsed = 0
      while (isActive && elapsed < config.maxMessageSeconds) {
        delay(1000L)
        elapsed++
        _state.value = _state.value.copy(
          elapsedSeconds = elapsed,
          remainingSeconds = (config.maxMessageSeconds - elapsed).coerceAtLeast(0)
        )
      }
      if (isActive && _state.value.phase == AnsweringMachinePhase.RECORDING_MESSAGE) {
        onAutoCompleted(stopAndFinalizeVoicemail())
      }
    }
  }

  private fun playGreetingAudioOrTts(
    config: AnsweringMachineConfig,
    onCompleted: () -> Unit
  ) {
    val customUri = config.customGreetingAudioUri.trim()
    if (customUri.isNotBlank()) {
      try {
        val player = MediaPlayer().apply {
          setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          setDataSource(context, Uri.parse(customUri))
          setOnPreparedListener { it.start() }
          setOnCompletionListener {
            stopPlayerAndTts()
            onCompleted()
          }
          setOnErrorListener { _, _, _ ->
            stopPlayerAndTts()
            speakGreetingViaTts(config.effectiveGreetingText(), onCompleted)
            true
          }
          prepareAsync()
        }
        mediaPlayer = player
        return
      } catch (_: Exception) {
        stopPlayerAndTts()
      }
    }
    speakGreetingViaTts(config.effectiveGreetingText(), onCompleted)
  }

  private fun speakGreetingViaTts(script: String, onCompleted: () -> Unit) {
    val clean = script.trim().ifBlank { GreetingPreset.SURFER_WELCOME.script }
      .replace(Regex("https?://\\S+"), "aisurferotd.pages.dev")
    val invokeSpeak = {
      try {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) = Unit
          override fun onDone(utteranceId: String?) {
            scope.launch { onCompleted() }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            scope.launch { onCompleted() }
          }
        })
        val res = tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "am_greeting_${System.currentTimeMillis()}")
        if (res != TextToSpeech.SUCCESS) {
          onCompleted()
        }
      } catch (_: Exception) {
        onCompleted()
      }
    }

    if (tts != null && ttsReady) {
      invokeSpeak()
      return
    }
    pendingTtsAction = invokeSpeak
    if (tts == null) {
      tts = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
          ttsReady = true
          tts?.language = Locale.US
          val action = pendingTtsAction
          pendingTtsAction = null
          action?.invoke()
        } else {
          pendingTtsAction = null
          scope.launch { onCompleted() }
        }
      }
    }
  }

  private fun playAnsweringBeep() {
    try {
      val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
      toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 340)
      scope.launch {
        delay(450L)
        runCatching { toneGen.release() }
      }
    } catch (_: Exception) {
    }
  }

  private fun createAudioFile(prefix: String): File {
    val dir = File(context.filesDir, "voicemails").apply { mkdirs() }
    return File(dir, "${prefix}_${System.currentTimeMillis()}.m4a")
  }

  @Suppress("DEPRECATION")
  private fun startMediaRecorder(outputFile: File): Boolean {
    return try {
      val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
      } else {
        MediaRecorder()
      }
      recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
      recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
      recorder.setAudioEncodingBitRate(96_000)
      recorder.setAudioSamplingRate(44_100)
      recorder.setOutputFile(outputFile.absolutePath)
      recorder.prepare()
      recorder.start()
      mediaRecorder = recorder
      true
    } catch (_: Exception) {
      stopRecorderSafely()
      false
    }
  }

  private fun stopRecorderSafely() {
    try {
      mediaRecorder?.stop()
    } catch (_: Exception) {
    }
    try {
      mediaRecorder?.release()
    } catch (_: Exception) {
    }
    mediaRecorder = null
  }

  private fun stopPlayerAndTts() {
    pendingTtsAction = null
    try {
      mediaPlayer?.stop()
    } catch (_: Exception) {
    }
    try {
      mediaPlayer?.release()
    } catch (_: Exception) {
    }
    mediaPlayer = null
    try {
      tts?.stop()
    } catch (_: Exception) {
    }
  }

  private fun stopAll() {
    sessionJob?.cancel()
    sessionJob = null
    stopPlayerAndTts()
    stopRecorderSafely()
    activeOutputFile = null
    recordingStartMs = 0L
  }

  private fun hasRecordPermission(): Boolean {
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
  }
}
