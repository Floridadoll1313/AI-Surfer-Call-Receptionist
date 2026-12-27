package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CallEntity
import com.example.recordings.AttachedCallRecording
import com.example.recordings.CallPlaybackFormatter
import com.example.recordings.CallRecordingPlaybackController
import com.example.recordings.PlaybackSourceMode
import com.example.ui.theme.OceanTheme

@Composable
fun CallRecordingPlayer(
  call: CallEntity,
  attachedRecording: AttachedCallRecording?,
  onAttachRecording: ((uriString: String, displayName: String) -> Unit)? = null,
  onClearRecording: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  tagPrefix: String = "recording_player_${call.id}"
) {
  val context = LocalContext.current
  val colors = OceanTheme.colors
  val controller = remember(call.id) { CallRecordingPlaybackController(context) }
  val playbackState by controller.state.collectAsStateWithLifecycle()

  DisposableEffect(controller) {
    onDispose {
      controller.release()
    }
  }

  val audioPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    if (uri != null) {
      try {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
      } catch (_: Exception) {
      }
      val displayName = resolveDocumentDisplayName(context, uri, call.id)
      onAttachRecording?.invoke(uri.toString(), displayName)
    }
  }

  val transcriptForTts = remember(call) {
    call.transcription.trim().ifBlank {
      buildString {
        if (call.customerQuestion.isNotBlank()) {
          append("Caller question: ")
          append(call.customerQuestion)
          append(". ")
        }
        if (call.aiResponse.isNotBlank()) {
          append("AI Surfer response: ")
          append(call.aiResponse)
        }
      }.ifBlank { call.summary }
    }
  }

  val speedLabel = CallPlaybackFormatter.formatSpeed(playbackState.playbackSpeed)

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = colors.deepBlue,
    border = BorderStroke(
      1.dp,
      if (playbackState.isPlaying) colors.turquoise else colors.teal.copy(alpha = 0.45f)
    ),
    modifier = modifier
      .fillMaxWidth()
      .testTag(tagPrefix)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f)
        ) {
          Icon(
            imageVector = if (attachedRecording != null) Icons.Default.GraphicEq else Icons.Default.RecordVoiceOver,
            contentDescription = "Call recording audio player",
            tint = colors.turquoise,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (attachedRecording != null) "CALL RECORDING" else "TRANSCRIPT AUDIO MODE",
              color = colors.cyan,
              fontSize = 10.sp,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.7.sp
            )
            Text(
              text = attachedRecording?.displayName ?: "No audio file attached — stream voice transcript",
              color = colors.textSecondary,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        if (attachedRecording != null && onClearRecording != null) {
          IconButton(
            onClick = {
              controller.stop()
              onClearRecording()
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("${tagPrefix}_clear_attachment")
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Detach call recording",
              tint = colors.textSecondary,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Surface(
          onClick = {
            if (attachedRecording != null) {
              controller.toggleAudioFile(attachedRecording.uriString)
            } else {
              controller.playTranscriptTts(transcriptForTts)
            }
          },
          shape = RoundedCornerShape(10.dp),
          color = if (playbackState.isPlaying) colors.seaGreen else colors.turquoise,
          modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("${tagPrefix}_play_pause")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
          ) {
            Icon(
              imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = if (playbackState.isPlaying) "Pause recording playback" else "Play recording",
              tint = colors.abyss,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = when {
                playbackState.isPlaying -> "Pause"
                attachedRecording != null -> "Play Audio"
                else -> "Play Transcript"
              },
              color = colors.abyss,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        if (playbackState.isPlaying || playbackState.sourceMode != PlaybackSourceMode.NONE) {
          IconButton(
            onClick = { controller.stop() },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("${tagPrefix}_stop")
          ) {
            Icon(
              imageVector = Icons.Default.Stop,
              contentDescription = "Stop playback",
              tint = colors.coralAlert,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        Surface(
          onClick = { controller.cycleSpeed() },
          shape = RoundedCornerShape(8.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.55f)),
          modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("${tagPrefix}_speed")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
          ) {
            Text(
              text = speedLabel,
              color = colors.turquoise,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold
            )
          }
        }

        if (onAttachRecording != null) {
          OutlinedButton(
            onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
            border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.65f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .defaultMinSize(minHeight = 48.dp)
              .testTag("${tagPrefix}_attach_audio")
          ) {
            Icon(
              imageVector = Icons.Default.AttachFile,
              contentDescription = "Attach call recording audio file",
              tint = colors.cyan,
              modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (attachedRecording != null) "Replace" else "Attach Audio",
              color = colors.cyan,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }
        }
      }

      if (attachedRecording != null && (playbackState.isPrepared || playbackState.durationMs > 0)) {
        val total = playbackState.durationMs.coerceAtLeast(1)
        val pos = playbackState.positionMs.coerceIn(0, total)
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "${CallPlaybackFormatter.formatMillis(pos)} / ${CallPlaybackFormatter.formatMillis(total)}",
            color = colors.textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("${tagPrefix}_timer")
          )
          Slider(
            value = pos.toFloat(),
            onValueChange = { newPos -> controller.seekTo(newPos.toInt()) },
            valueRange = 0f..total.toFloat(),
            colors = SliderDefaults.colors(
              thumbColor = colors.turquoise,
              activeTrackColor = colors.turquoise,
              inactiveTrackColor = colors.teal.copy(alpha = 0.35f)
            ),
            modifier = Modifier
              .weight(1f)
              .height(28.dp)
              .testTag("${tagPrefix}_slider")
          )
        }
      }

      if (playbackState.sourceMode == PlaybackSourceMode.TRANSCRIPT_TTS && playbackState.isPlaying) {
        Text(
          text = "Speaking captured transcript & AI response at $speedLabel...",
          color = colors.seaGreen,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold
        )
      }

      if (!playbackState.errorMessage.isNullOrBlank()) {
        Text(
          text = playbackState.errorMessage.orEmpty(),
          color = colors.coralAlert,
          fontSize = 10.sp,
          fontWeight = FontWeight.Medium
        )
      }
    }
  }
}

private fun resolveDocumentDisplayName(context: Context, uri: Uri, callId: Long): String {
  return try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index >= 0) cursor.getString(index)?.trim() else null
        } else {
          null
        }
      }
      ?.takeIf { it.isNotBlank() }
      ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
      ?: "call_recording_$callId.m4a"
  } catch (_: Exception) {
    "call_recording_$callId.m4a"
  }
}
