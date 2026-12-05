package com.example.recordings

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
import java.util.Locale

enum class PlaybackSourceMode {
  NONE,
  LOCAL_AUDIO_FILE,
  TRANSCRIPT_TTS
}

data class CallRecordingPlaybackState(
  val isPlaying: Boolean = false,
  val isPrepared: Boolean = false,
  val sourceMode: PlaybackSourceMode = PlaybackSourceMode.NONE,
  val positionMs: Int = 0,
  val durationMs: Int = 0,
  val playbackSpeed: Float = 1.0f,
  val errorMessage: String? = null
)

object CallPlaybackFormatter {
  fun formatMillis(millis: Int): String {
    val totalSeconds = (millis.coerceAtLeast(0)) / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
  }

  fun nextSpeed(currentSpeed: Float): Float = when {
    currentSpeed < 1.15f -> 1.25f
    currentSpeed < 1.4f -> 1.5f
    else -> 1.0f
  }

  fun formatSpeed(speed: Float): String = when {
    speed < 1.15f -> "1.0x"
    speed < 1.4f -> "1.25x"
    else -> "1.5x"
  }
}

class CallRecordingPlaybackController(
  private val context: Context
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var mediaPlayer: MediaPlayer? = null
  private var tts: TextToSpeech? = null
  private var ttsReady: Boolean = false
  private var pendingTtsText: String? = null
  private var progressJob: Job? = null
  private var loadedUriString: String? = null

  private val _state = MutableStateFlow(CallRecordingPlaybackState())
  val state: StateFlow<CallRecordingPlaybackState> = _state.asStateFlow()

  fun toggleAudioFile(uriString: String) {
    val current = _state.value
    if (current.sourceMode == PlaybackSourceMode.LOCAL_AUDIO_FILE &&
      loadedUriString == uriString &&
      mediaPlayer != null &&
      current.isPrepared
    ) {
      if (current.isPlaying) {
        pause()
      } else {
        resumeMediaPlayer()
      }
      return
    }
    startMediaPlayer(uriString)
  }

  fun playTranscriptTts(transcriptText: String) {
    val clean = transcriptText.trim()
    if (clean.isBlank()) {
      _state.value = _state.value.copy(errorMessage = "No transcript text available to play.")
      return
    }
    if (_state.value.sourceMode == PlaybackSourceMode.TRANSCRIPT_TTS && _state.value.isPlaying) {
      stop()
      return
    }
    stopMediaPlayerOnly()
    _state.value = _state.value.copy(
      isPlaying = true,
      isPrepared = true,
      sourceMode = PlaybackSourceMode.TRANSCRIPT_TTS,
      positionMs = 0,
      durationMs = 0,
      errorMessage = null
    )
    ensureTtsAndSpeak(clean)
  }

  fun pause() {
    if (_state.value.sourceMode == PlaybackSourceMode.TRANSCRIPT_TTS) {
      stop()
      return
    }
    try {
      mediaPlayer?.takeIf { it.isPlaying }?.pause()
      progressJob?.cancel()
      _state.value = _state.value.copy(
        isPlaying = false,
        positionMs = mediaPlayer?.currentPosition ?: _state.value.positionMs
      )
    } catch (_: Exception) {
      _state.value = _state.value.copy(isPlaying = false)
    }
  }

  fun stop() {
    progressJob?.cancel()
    stopMediaPlayerOnly()
    try {
      tts?.stop()
    } catch (_: Exception) {
    }
    _state.value = CallRecordingPlaybackState(playbackSpeed = _state.value.playbackSpeed)
  }

  fun seekTo(positionMs: Int) {
    val player = mediaPlayer ?: return
    if (!_state.value.isPrepared) return
    val clamped = positionMs.coerceIn(0, _state.value.durationMs.coerceAtLeast(0))
    try {
      player.seekTo(clamped)
      _state.value = _state.value.copy(positionMs = clamped)
    } catch (_: Exception) {
    }
  }

  fun cycleSpeed() {
    val next = CallPlaybackFormatter.nextSpeed(_state.value.playbackSpeed)
    _state.value = _state.value.copy(playbackSpeed = next)
    if (_state.value.sourceMode == PlaybackSourceMode.LOCAL_AUDIO_FILE && _state.value.isPrepared) {
      applyMediaPlayerSpeed(next)
    } else if (_state.value.sourceMode == PlaybackSourceMode.TRANSCRIPT_TTS) {
      try {
        tts?.setSpeechRate(next)
      } catch (_: Exception) {
      }
    }
  }

  fun release() {
    progressJob?.cancel()
    stopMediaPlayerOnly()
    try {
      tts?.stop()
      tts?.shutdown()
    } catch (_: Exception) {
    }
    tts = null
    ttsReady = false
  }

  private fun startMediaPlayer(uriString: String) {
    stop()
    loadedUriString = uriString
    val speed = _state.value.playbackSpeed
    try {
      val player = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        setDataSource(context, Uri.parse(uriString))
        setOnPreparedListener { mp ->
          val total = mp.duration.coerceAtLeast(0)
          _state.value = _state.value.copy(
            isPrepared = true,
            isPlaying = true,
            sourceMode = PlaybackSourceMode.LOCAL_AUDIO_FILE,
            durationMs = total,
            positionMs = 0,
            errorMessage = null
          )
          applyMediaPlayerSpeed(speed)
          mp.start()
          startProgressTicker()
        }
        setOnCompletionListener {
          progressJob?.cancel()
          _state.value = _state.value.copy(
            isPlaying = false,
            positionMs = _state.value.durationMs
          )
        }
        setOnErrorListener { _, _, _ ->
          progressJob?.cancel()
          _state.value = _state.value.copy(
            isPlaying = false,
            isPrepared = false,
            errorMessage = "Unable to play attached audio file. Re-attach or use Transcript Playback."
          )
          true
        }
        prepareAsync()
      }
      mediaPlayer = player
    } catch (e: Exception) {
      _state.value = _state.value.copy(
        isPlaying = false,
        isPrepared = false,
        errorMessage = e.localizedMessage ?: "Audio file permission unavailable. Re-attach file."
      )
    }
  }

  private fun resumeMediaPlayer() {
    val player = mediaPlayer ?: return
    try {
      applyMediaPlayerSpeed(_state.value.playbackSpeed)
      player.start()
      _state.value = _state.value.copy(isPlaying = true, errorMessage = null)
      startProgressTicker()
    } catch (_: Exception) {
      _state.value = _state.value.copy(isPlaying = false)
    }
  }

  private fun applyMediaPlayerSpeed(speed: Float) {
    val player = mediaPlayer ?: return
    try {
      val params: PlaybackParams = player.playbackParams ?: PlaybackParams()
      params.speed = speed
      player.playbackParams = params
    } catch (_: Exception) {
    }
  }

  private fun startProgressTicker() {
    progressJob?.cancel()
    progressJob = scope.launch {
      while (isActive) {
        val player = mediaPlayer
        if (player != null && _state.value.isPlaying) {
          val pos = runCatching { player.currentPosition }.getOrDefault(_state.value.positionMs)
          val dur = runCatching { player.duration }.getOrDefault(_state.value.durationMs)
          _state.value = _state.value.copy(
            positionMs = pos.coerceAtLeast(0),
            durationMs = dur.coerceAtLeast(0)
          )
        }
        delay(200L)
      }
    }
  }

  private fun stopMediaPlayerOnly() {
    loadedUriString = null
    try {
      mediaPlayer?.stop()
    } catch (_: Exception) {
    }
    try {
      mediaPlayer?.release()
    } catch (_: Exception) {
    }
    mediaPlayer = null
  }

  private fun ensureTtsAndSpeak(text: String) {
    if (tts != null && ttsReady) {
      speakNow(text)
      return
    }
    pendingTtsText = text
    if (tts != null) return
    tts = TextToSpeech(context.applicationContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        ttsReady = true
        tts?.language = Locale.US
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) = Unit
          override fun onDone(utteranceId: String?) {
            scope.launch {
              _state.value = _state.value.copy(isPlaying = false)
            }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            scope.launch {
              _state.value = _state.value.copy(
                isPlaying = false,
                errorMessage = "Transcript audio playback error."
              )
            }
          }
        })
        pendingTtsText?.let { queued ->
          pendingTtsText = null
          speakNow(queued)
        }
      } else {
        scope.launch {
          _state.value = _state.value.copy(
            isPlaying = false,
            errorMessage = "Device Text-to-Speech unavailable. Attach an audio file to play."
          )
        }
      }
    }
  }

  private fun speakNow(text: String) {
    try {
      tts?.setSpeechRate(_state.value.playbackSpeed)
      tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "call_transcript_${System.currentTimeMillis()}")
    } catch (_: Exception) {
      _state.value = _state.value.copy(isPlaying = false)
    }
  }
}
