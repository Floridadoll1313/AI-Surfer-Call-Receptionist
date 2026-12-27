package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.answering.AnsweringMachineConfig
import com.example.answering.AnsweringMachineMode
import com.example.answering.AnsweringMachinePhase
import com.example.answering.GreetingPreset
import com.example.answering.VoicemailRecorderController
import com.example.data.local.CallEntity
import com.example.recordings.AttachedCallRecording
import com.example.recordings.CallPlaybackFormatter
import com.example.tags.ContactTagsStore
import com.example.ui.input.deduplicateHardwareKeyEvents
import com.example.ui.input.rememberDeduplicatedOnValueChange
import com.example.ui.theme.OceanTheme

fun isVoicemailCall(call: CallEntity): Boolean {
  return call.topic.equals("VOICEMAIL", ignoreCase = true) ||
    call.transcription.contains("Answering Machine", ignoreCase = true)
}

@Composable
fun AnsweringMachineQuickCard(
  config: AnsweringMachineConfig,
  voicemailCalls: List<CallEntity>,
  onToggleEnabled: (Boolean) -> Unit,
  onOpenStudio: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = OceanTheme.colors
  val unreadCount = remember(voicemailCalls) {
    voicemailCalls.count { it.status == "PENDING_REVIEW" || it.status == "ESCALATED" }
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("answering_machine_quick_card"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
    border = BorderStroke(
      1.dp,
      if (config.isEnabled) colors.seaGreen.copy(alpha = 0.6f) else colors.teal.copy(alpha = 0.4f)
    )
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = CircleShape,
          color = (if (config.isEnabled) colors.seaGreen else colors.textSecondary).copy(alpha = 0.18f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Voicemail,
              contentDescription = "AI Answering Machine",
              tint = if (config.isEnabled) colors.seaGreen else colors.textSecondary,
              modifier = Modifier.size(22.dp)
            )
          }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = "Digital Answering Machine",
              color = colors.textPrimary,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp
            )
            if (unreadCount > 0) {
              Badge(
                containerColor = colors.coralAlert,
                contentColor = Color.White,
                modifier = Modifier.testTag("answering_machine_unread_badge")
              ) {
                Text("$unreadCount")
              }
            }
          }
          Text(
            text = config.summaryStatusLabel(),
            color = if (config.isEnabled) colors.seaGreen else colors.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Switch(
          checked = config.isEnabled,
          onCheckedChange = onToggleEnabled,
          colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = colors.seaGreen
          ),
          modifier = Modifier.testTag("answering_machine_home_switch")
        )
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = "\"${config.effectiveGreetingText()}\"",
          color = colors.textSecondary,
          fontSize = 11.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
      }

      Button(
        onClick = onOpenStudio,
        colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 48.dp)
          .testTag("open_answering_machine_button")
      ) {
        Icon(
          imageVector = Icons.Default.Voicemail,
          contentDescription = null,
          tint = colors.abyss,
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "Open Answering Machine & Voicemail Box (${voicemailCalls.size})",
          color = colors.abyss,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
fun AnsweringMachineDialog(
  config: AnsweringMachineConfig,
  calls: List<CallEntity>,
  contactTagsByKey: Map<String, List<String>>,
  attachedRecordings: Map<Long, AttachedCallRecording>,
  onToggleEnabled: (Boolean) -> Unit,
  onSaveSettings: (
    mode: AnsweringMachineMode,
    ringCount: Int,
    preset: GreetingPreset,
    customScript: String,
    maxSeconds: Int,
    playBeep: Boolean,
    autoTranscribe: Boolean
  ) -> Unit,
  onSelectPreset: (GreetingPreset) -> Unit,
  onSetGreetingAudio: (uriString: String, displayName: String) -> Unit,
  onClearGreetingAudio: () -> Unit,
  onSaveVoicemail: (
    callerName: String,
    callerNumber: String,
    spokenNotes: String,
    audioUriString: String?,
    audioDisplayName: String,
    durationSeconds: Int
  ) -> Unit,
  onMarkReviewed: (Long) -> Unit,
  onAttachRecording: (Long, String, String) -> Unit,
  onClearRecording: (Long) -> Unit,
  onAddContactTag: (CallEntity, String) -> Unit,
  onRemoveContactTag: (CallEntity, String) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val colors = OceanTheme.colors
  val recorder = remember { VoicemailRecorderController(context) }
  val sessionState by recorder.state.collectAsStateWithLifecycle()

  DisposableEffect(recorder) {
    onDispose { recorder.release() }
  }

  var hasMicPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    )
  }

  var greetingScriptInput by remember(config.customGreetingScript, config.activePreset) {
    mutableStateOf(config.effectiveGreetingText())
  }
  var callerNameInput by remember { mutableStateOf("") }
  var callerNumberInput by remember { mutableStateOf("") }
  var callerNotesInput by remember { mutableStateOf("") }
  var pendingRecordAction by remember { mutableStateOf<String?>(null) }

  val greetingPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    if (uri != null) {
      try {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
      } catch (_: Exception) {
      }
      val displayName = resolveAudioFileName(context, uri)
      onSetGreetingAudio(uri.toString(), displayName)
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasMicPermission = granted
    if (granted) {
      when (pendingRecordAction) {
        "GREETING" -> recorder.startGreetingRecording { uri, name ->
          onSetGreetingAudio(uri, name)
        }
        "VOICEMAIL" -> recorder.startVoicemailSession(config) { captured ->
          onSaveVoicemail(
            callerNameInput,
            callerNumberInput,
            callerNotesInput,
            captured.audioUriString,
            captured.displayName,
            captured.durationSeconds
          )
          callerNameInput = ""
          callerNumberInput = ""
          callerNotesInput = ""
        }
      }
    }
    pendingRecordAction = null
  }

  val voicemailCalls = remember(calls) {
    calls.filter { isVoicemailCall(it) }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxSize()
        .deduplicateHardwareKeyEvents()
        .testTag("answering_machine_dialog"),
      color = colors.abyss
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Top Header Bar
        Surface(
          color = colors.deepBlue,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Default.Voicemail,
                contentDescription = null,
                tint = colors.turquoise,
                modifier = Modifier.size(24.dp)
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "AI Answering Machine",
                  color = colors.textPrimary,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 17.sp
                )
                Text(
                  text = "Greeting Studio • Beep Recorder • Voicemail Inbox",
                  color = colors.cyan,
                  fontSize = 11.sp
                )
              }
            }
            IconButton(
              onClick = {
                recorder.cancelSession()
                onDismiss()
              },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("close_answering_machine_dialog")
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close Answering Machine",
                tint = colors.textPrimary
              )
            }
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          // 1. Controls & Ring Settings Card
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
            border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.55f))
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Answering Machine Active",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                  )
                  Text(
                    text = if (config.isEnabled) {
                      "Auto-answers missed calls after ${config.ringCountBeforeAnswer} rings (${config.ringDelaySeconds()}s)"
                    } else {
                      "Paused — missed calls log without answering machine"
                    },
                    color = if (config.isEnabled) colors.seaGreen else colors.textSecondary,
                    fontSize = 11.sp
                  )
                }
                Switch(
                  checked = config.isEnabled,
                  onCheckedChange = onToggleEnabled,
                  colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.seaGreen
                  ),
                  modifier = Modifier.testTag("am_dialog_enabled_switch")
                )
              }

              Text(
                text = "ANSWERING MODE",
                color = colors.cyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
              )
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                AnsweringMachineMode.entries.forEach { mode ->
                  val selected = config.mode == mode
                  FilterChip(
                    selected = selected,
                    onClick = {
                      onSaveSettings(
                        mode,
                        config.ringCountBeforeAnswer,
                        config.activePreset,
                        greetingScriptInput,
                        config.maxMessageSeconds,
                        config.playBeepTone,
                        config.autoTranscribeWithAi
                      )
                    },
                    label = { Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                      selectedContainerColor = colors.turquoise,
                      selectedLabelColor = colors.abyss,
                      containerColor = colors.card,
                      labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("am_mode_chip_${mode.id.lowercase()}")
                  )
                }
              }

              // Ring Delay Stepper & Max Message Length
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column {
                  Text("Rings Before Answer", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                  Text("${config.ringCountBeforeAnswer} rings (~${config.ringDelaySeconds()}s)", color = colors.turquoise, fontSize = 11.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(
                    onClick = {
                      val nextRings = (config.ringCountBeforeAnswer - 1).coerceAtLeast(2)
                      onSaveSettings(
                        config.mode,
                        nextRings,
                        config.activePreset,
                        greetingScriptInput,
                        config.maxMessageSeconds,
                        config.playBeepTone,
                        config.autoTranscribeWithAi
                      )
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                      .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                      .testTag("am_rings_minus_button")
                  ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease rings", tint = colors.cyan, modifier = Modifier.size(16.dp))
                  }
                  OutlinedButton(
                    onClick = {
                      val nextRings = (config.ringCountBeforeAnswer + 1).coerceAtMost(8)
                      onSaveSettings(
                        config.mode,
                        nextRings,
                        config.activePreset,
                        greetingScriptInput,
                        config.maxMessageSeconds,
                        config.playBeepTone,
                        config.autoTranscribeWithAi
                      )
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                      .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                      .testTag("am_rings_plus_button")
                  ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase rings", tint = colors.cyan, modifier = Modifier.size(16.dp))
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("Play Beep Tone Before Recording", color = colors.textPrimary, fontSize = 12.sp)
                Switch(
                  checked = config.playBeepTone,
                  onCheckedChange = { beep ->
                    onSaveSettings(
                      config.mode,
                      config.ringCountBeforeAnswer,
                      config.activePreset,
                      greetingScriptInput,
                      config.maxMessageSeconds,
                      beep,
                      config.autoTranscribeWithAi
                    )
                  },
                  colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.turquoise),
                  modifier = Modifier.testTag("am_beep_switch")
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("Auto-Summarize Voicemail with Kai AI", color = colors.textPrimary, fontSize = 12.sp)
                Switch(
                  checked = config.autoTranscribeWithAi,
                  onCheckedChange = { ai ->
                    onSaveSettings(
                      config.mode,
                      config.ringCountBeforeAnswer,
                      config.activePreset,
                      greetingScriptInput,
                      config.maxMessageSeconds,
                      config.playBeepTone,
                      ai
                    )
                  },
                  colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.seaGreen),
                  modifier = Modifier.testTag("am_ai_summary_switch")
                )
              }
            }
          }

          // 2. Greeting Studio Card
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
            border = BorderStroke(1.dp, colors.turquoise.copy(alpha = 0.45f))
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Text(
                text = "GREETING STUDIO",
                color = colors.cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
              )

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                GreetingPreset.entries.forEach { preset ->
                  val selected = config.activePreset == preset
                  FilterChip(
                    selected = selected,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                      selectedContainerColor = colors.turquoise,
                      selectedLabelColor = colors.abyss,
                      containerColor = colors.card,
                      labelColor = colors.textPrimary
                    ),
                    modifier = Modifier.testTag("am_preset_chip_${preset.id.lowercase()}")
                  )
                }
              }

              val deduplicatedScriptChange = rememberDeduplicatedOnValueChange(greetingScriptInput) {
                greetingScriptInput = it
              }
              OutlinedTextField(
                value = greetingScriptInput,
                onValueChange = deduplicatedScriptChange,
                label = { Text("Outgoing Answering Machine Greeting", fontSize = 12.sp) },
                minLines = 3,
                maxLines = 5,
                keyboardOptions = KeyboardOptions(
                  imeAction = ImeAction.Default,
                  autoCorrectEnabled = false
                ),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = colors.turquoise,
                  unfocusedBorderColor = colors.teal,
                  focusedTextColor = colors.textPrimary,
                  unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .deduplicateHardwareKeyEvents()
                  .testTag("am_greeting_script_input")
              )

              if (config.customGreetingAudioUri.isNotBlank()) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = colors.seaGreen.copy(alpha = 0.14f),
                  border = BorderStroke(1.dp, colors.seaGreen.copy(alpha = 0.45f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                      Icon(Icons.Default.GraphicEq, contentDescription = null, tint = colors.seaGreen, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = "Voice Greeting: ${config.customGreetingAudioName}",
                        color = colors.seaGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                    IconButton(
                      onClick = onClearGreetingAudio,
                      modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                      Icon(Icons.Default.Close, contentDescription = "Clear custom audio greeting", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = {
                    val tempCfg = config.copy(
                      activePreset = GreetingPreset.CUSTOM,
                      customGreetingScript = greetingScriptInput
                    )
                    recorder.playGreetingPreview(tempCfg)
                  },
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, colors.turquoise),
                  modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("am_preview_greeting_button")
                ) {
                  Icon(
                    imageVector = if (sessionState.isPlayingGreetingPreview) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = colors.turquoise,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = if (sessionState.isPlayingGreetingPreview) "Stop" else "Play Greeting",
                    color = colors.turquoise,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                  )
                }

                Button(
                  onClick = {
                    onSaveSettings(
                      config.mode,
                      config.ringCountBeforeAnswer,
                      GreetingPreset.CUSTOM,
                      greetingScriptInput,
                      config.maxMessageSeconds,
                      config.playBeepTone,
                      config.autoTranscribeWithAi
                    )
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = colors.seaGreen),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("am_save_greeting_button")
                ) {
                  Icon(Icons.Default.Save, contentDescription = null, tint = colors.abyss, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Save Script", color = colors.abyss, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = {
                    if (sessionState.phase == AnsweringMachinePhase.RECORDING_GREETING) {
                      val saved = recorder.finishGreetingRecording()
                      if (saved != null) onSetGreetingAudio(saved.first, saved.second)
                    } else if (hasMicPermission) {
                      recorder.startGreetingRecording { uri, name ->
                        onSetGreetingAudio(uri, name)
                      }
                    } else {
                      pendingRecordAction = "GREETING"
                      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(
                    1.dp,
                    if (sessionState.phase == AnsweringMachinePhase.RECORDING_GREETING) colors.coralAlert else colors.cyan.copy(alpha = 0.7f)
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("am_record_greeting_button")
                ) {
                  Icon(
                    imageVector = if (sessionState.phase == AnsweringMachinePhase.RECORDING_GREETING) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = null,
                    tint = if (sessionState.phase == AnsweringMachinePhase.RECORDING_GREETING) colors.coralAlert else colors.cyan,
                    modifier = Modifier.size(15.dp)
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = if (sessionState.phase == AnsweringMachinePhase.RECORDING_GREETING) "Stop (${sessionState.elapsedSeconds}s)" else "Record Voice",
                    color = if (sessionState.phase == AnsweringMachinePhase.RECORDING_GREETING) colors.coralAlert else colors.cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                  )
                }

                OutlinedButton(
                  onClick = { greetingPickerLauncher.launch(arrayOf("audio/*")) },
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.7f)),
                  modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("am_pick_greeting_audio_button")
                ) {
                  Icon(Icons.Default.AttachFile, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(15.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Pick Audio", color = colors.cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }

          // 3. Live Answering Machine Console ("Leave / Capture Voicemail")
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = colors.deepBlue),
            border = BorderStroke(
              1.dp,
              if (sessionState.phase == AnsweringMachinePhase.RECORDING_MESSAGE) colors.coralAlert else colors.seaGreen.copy(alpha = 0.55f)
            )
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = colors.seaGreen, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "LIVE ANSWERING CONSOLE",
                    color = colors.seaGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                  )
                }
                if (sessionState.phase == AnsweringMachinePhase.RECORDING_MESSAGE ||
                  sessionState.phase == AnsweringMachinePhase.GREETING_PLAYING
                ) {
                  Text(
                    text = "${CallPlaybackFormatter.formatMillis(sessionState.elapsedSeconds * 1000)} / ${CallPlaybackFormatter.formatMillis(config.maxMessageSeconds * 1000)}",
                    color = colors.coralAlert,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("am_live_timer")
                  )
                }
              }

              Text(
                text = sessionState.statusMessage,
                color = colors.textSecondary,
                fontSize = 11.sp
              )
              if (!sessionState.errorMessage.isNullOrBlank()) {
                Text(
                  text = sessionState.errorMessage.orEmpty(),
                  color = colors.coralAlert,
                  fontSize = 11.sp
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                val deduplicatedNameChange = rememberDeduplicatedOnValueChange(callerNameInput) { callerNameInput = it }
                OutlinedTextField(
                  value = callerNameInput,
                  onValueChange = deduplicatedNameChange,
                  label = { Text("Caller Name", fontSize = 11.sp) },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.turquoise,
                    unfocusedBorderColor = colors.teal,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .deduplicateHardwareKeyEvents()
                    .testTag("am_caller_name_input")
                )

                val deduplicatedPhoneChange = rememberDeduplicatedOnValueChange(callerNumberInput) { callerNumberInput = it }
                OutlinedTextField(
                  value = callerNumberInput,
                  onValueChange = deduplicatedPhoneChange,
                  label = { Text("Phone Number", fontSize = 11.sp) },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    autoCorrectEnabled = false
                  ),
                  colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.turquoise,
                    unfocusedBorderColor = colors.teal,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .deduplicateHardwareKeyEvents()
                    .testTag("am_caller_number_input")
                )
              }

              val deduplicatedNotesChange = rememberDeduplicatedOnValueChange(callerNotesInput) { callerNotesInput = it }
              OutlinedTextField(
                value = callerNotesInput,
                onValueChange = deduplicatedNotesChange,
                label = { Text("Voicemail Transcript / Message Note (Optional)", fontSize = 11.sp) },
                placeholder = { Text("Type or speak a voicemail message...", fontSize = 11.sp) },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = colors.turquoise,
                  unfocusedBorderColor = colors.teal,
                  focusedTextColor = colors.textPrimary,
                  unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .deduplicateHardwareKeyEvents()
                  .testTag("am_voicemail_notes_input")
              )

              when (sessionState.phase) {
                AnsweringMachinePhase.IDLE,
                AnsweringMachinePhase.PROCESSING_AI -> {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Button(
                      onClick = {
                        val activeCfg = config.copy(customGreetingScript = greetingScriptInput)
                        if (hasMicPermission) {
                          recorder.startVoicemailSession(activeCfg) { captured ->
                            onSaveVoicemail(
                              callerNameInput,
                              callerNumberInput,
                              callerNotesInput,
                              captured.audioUriString,
                              captured.displayName,
                              captured.durationSeconds
                            )
                            callerNameInput = ""
                            callerNumberInput = ""
                            callerNotesInput = ""
                          }
                        } else {
                          pendingRecordAction = "VOICEMAIL"
                          micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = colors.turquoise),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier
                        .weight(1.3f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("am_start_session_button")
                    ) {
                      Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = colors.abyss, modifier = Modifier.size(15.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Answer & Record", color = colors.abyss, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                      onClick = {
                        onSaveVoicemail(
                          callerNameInput,
                          callerNumberInput,
                          callerNotesInput,
                          null,
                          "voicemail_note.txt",
                          12
                        )
                        callerNameInput = ""
                        callerNumberInput = ""
                        callerNotesInput = ""
                      },
                      enabled = callerNotesInput.trim().isNotBlank() || callerNameInput.trim().isNotBlank(),
                      shape = RoundedCornerShape(10.dp),
                      border = BorderStroke(1.dp, colors.seaGreen),
                      modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("am_save_text_voicemail_button")
                    ) {
                      Icon(Icons.Default.Save, contentDescription = null, tint = colors.seaGreen, modifier = Modifier.size(15.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Log Message", color = colors.seaGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }

                AnsweringMachinePhase.GREETING_PLAYING -> {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Button(
                      onClick = {
                        val activeCfg = config.copy(customGreetingScript = greetingScriptInput)
                        recorder.skipGreetingAndRecordNow(activeCfg) { captured ->
                          onSaveVoicemail(
                            callerNameInput,
                            callerNumberInput,
                            callerNotesInput,
                            captured.audioUriString,
                            captured.displayName,
                            captured.durationSeconds
                          )
                          callerNameInput = ""
                          callerNumberInput = ""
                          callerNotesInput = ""
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = colors.seaGreen),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("am_skip_greeting_button")
                    ) {
                      Text("Skip Greeting & Record", color = colors.abyss, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                      onClick = { recorder.cancelSession() },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                      Text("Cancel", color = colors.coralAlert, fontSize = 11.sp)
                    }
                  }
                }

                AnsweringMachinePhase.RECORDING_MESSAGE -> {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Button(
                      onClick = {
                        val captured = recorder.stopAndFinalizeVoicemail()
                        onSaveVoicemail(
                          callerNameInput,
                          callerNumberInput,
                          callerNotesInput,
                          captured.audioUriString,
                          captured.displayName,
                          captured.durationSeconds
                        )
                        callerNameInput = ""
                        callerNumberInput = ""
                        callerNotesInput = ""
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = colors.coralAlert),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("am_stop_save_voicemail_button")
                    ) {
                      Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Stop & Save Voicemail", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                      onClick = { recorder.cancelSession() },
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                      Text("Discard", color = colors.textSecondary, fontSize = 11.sp)
                    }
                  }
                }

                AnsweringMachinePhase.RECORDING_GREETING -> {
                  Button(
                    onClick = {
                      val saved = recorder.finishGreetingRecording()
                      if (saved != null) onSetGreetingAudio(saved.first, saved.second)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.coralAlert),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .defaultMinSize(minHeight = 48.dp)
                  ) {
                    Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Finish Custom Greeting", color = Color.White, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }

          // 4. Voicemail Inbox Section
          Text(
            text = "VOICEMAIL INBOX (${voicemailCalls.size})",
            color = colors.cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.testTag("am_voicemail_inbox_header")
          )

          if (voicemailCalls.isEmpty()) {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = colors.card),
              border = BorderStroke(1.dp, colors.teal.copy(alpha = 0.35f)),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("am_empty_voicemail_box")
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(Icons.Default.Voicemail, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(28.dp))
                Text(
                  text = "No Voicemails Yet",
                  color = colors.textPrimary,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp
                )
                Text(
                  text = "Missed phone calls and recorded messages from your Answering Machine appear here with playback.",
                  color = colors.textSecondary,
                  fontSize = 11.sp
                )
              }
            }
          } else {
            voicemailCalls.forEach { call ->
              val callTags = ContactTagsStore.tagsForCall(contactTagsByKey, call)
              val rec = attachedRecordings[call.id]
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = colors.card),
                border = BorderStroke(
                  1.dp,
                  if (call.status == "ESCALATED") colors.coralAlert else colors.teal.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("am_voicemail_item_${call.id}")
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = call.callerName,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                      )
                      Text(
                        text = "${call.callerNumber} • ${call.durationSeconds}s",
                        color = colors.cyan,
                        fontSize = 11.sp
                      )
                    }
                    if (call.status != "REVIEWED") {
                      OutlinedButton(
                        onClick = { onMarkReviewed(call.id) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.seaGreen),
                        modifier = Modifier
                          .defaultMinSize(minHeight = 40.dp)
                          .testTag("am_mark_reviewed_${call.id}")
                      ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.seaGreen, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reviewed", color = colors.seaGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                      }
                    } else {
                      Text("Reviewed ✓", color = colors.seaGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                  }

                  Text(
                    text = call.customerQuestion,
                    color = colors.textPrimary,
                    fontSize = 12.sp
                  )

                  if (call.aiResponse.isNotBlank()) {
                    Text(
                      text = "Kai AI: ${call.aiResponse}",
                      color = colors.textSecondary,
                      fontSize = 11.sp,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis
                    )
                  }

                  ContactTagsRow(
                    call = call,
                    tags = callTags,
                    onAddTag = { tag -> onAddContactTag(call, tag) },
                    onRemoveTag = { tag -> onRemoveContactTag(call, tag) },
                    tagPrefix = "am_contact_tags_${call.id}"
                  )

                  CallRecordingPlayer(
                    call = call,
                    attachedRecording = rec,
                    onAttachRecording = { uri, name -> onAttachRecording(call.id, uri, name) },
                    onClearRecording = { onClearRecording(call.id) },
                    tagPrefix = "am_player_${call.id}"
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(20.dp))
        }
      }
    }
  }
}

private fun resolveAudioFileName(context: android.content.Context, uri: Uri): String {
  return try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx)?.trim() else null
        } else {
          null
        }
      }
      ?.takeIf { it.isNotBlank() }
      ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
      ?: "greeting_audio.m4a"
  } catch (_: Exception) {
    "greeting_audio.m4a"
  }
}
