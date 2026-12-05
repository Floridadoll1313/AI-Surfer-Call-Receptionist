package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CallEntity
import com.example.export.CallExporter
import com.example.security.BiometricHardwareStatus
import com.example.tags.ContactTagsStore
import com.example.ui.OceanSurferViewModel
import com.example.ui.components.AnsweringMachineDialog
import com.example.ui.components.BiometricLockGate
import com.example.ui.components.CallExportActionsCard
import com.example.ui.components.CallFilterMatcher
import com.example.ui.components.CallNotificationSettingsDialog
import com.example.ui.components.CallPriorityMatcher
import com.example.ui.components.CallScheduleSection
import com.example.ui.components.CallSearchBar
import com.example.ui.components.CallStatusFilter
import com.example.ui.components.CallSummaryDashboard
import com.example.ui.components.CallTrendsCard
import com.example.ui.components.OceanWaveHeader
import com.example.ui.components.ScheduleCallDialog
import com.example.ui.components.SupabaseCallsDashboard
import com.example.ui.components.SwellTrendsCard
import com.example.ui.components.rememberCsvExportTrigger
import com.example.ui.theme.OceanTheme

private enum class CallsDashboardTab {
  SUMMARY,
  FILTERS,
  TRENDS_AND_SCHEDULE
}

@Composable
fun CallsScreen(
  viewModel: OceanSurferViewModel,
  modifier: Modifier = Modifier,
  isCallLogsLocked: Boolean = false,
  biometricHardwareStatus: BiometricHardwareStatus = BiometricHardwareStatus.NONE_ENROLLED,
  biometricAuthError: String? = null,
  onUnlockCallLogs: () -> Unit = {}
) {
  val context = LocalContext.current
  val allCalls by viewModel.calls.collectAsStateWithLifecycle()
  val scheduledCalls by viewModel.scheduledCalls.collectAsStateWithLifecycle()
  val isFetching by viewModel.isFetchingFromSupabase.collectAsStateWithLifecycle()
  val lastSyncTime by viewModel.lastSupabaseFetchTime.collectAsStateWithLifecycle()
  val unsyncedCount by viewModel.unsyncedCallCount.collectAsStateWithLifecycle()
  val selectedStatusFilter by viewModel.selectedStatusFilter.collectAsStateWithLifecycle()
  val callSearchQuery by viewModel.callSearchQuery.collectAsStateWithLifecycle()
  val selectedDateFilter by viewModel.selectedDateFilter.collectAsStateWithLifecycle()
  val customDateRange by viewModel.customDateRange.collectAsStateWithLifecycle()
  val businessPhonesConfig by viewModel.businessPhonesConfig.collectAsStateWithLifecycle()
  val selectedPhoneLineFilter by viewModel.selectedPhoneLineFilter.collectAsStateWithLifecycle()
  val selectedPriorityFilter by viewModel.selectedPriorityFilter.collectAsStateWithLifecycle()
  val sortByPriority by viewModel.sortByPriority.collectAsStateWithLifecycle()
  val contactTagsByKey by viewModel.contactTagsByKey.collectAsStateWithLifecycle()
  val selectedContactTag by viewModel.selectedContactTagFilter.collectAsStateWithLifecycle()
  val attachedRecordings by viewModel.attachedRecordings.collectAsStateWithLifecycle()
  val hubSpotSyncedCallIds by viewModel.hubSpotSyncedCallIds.collectAsStateWithLifecycle()
  val sendingHubSpotCallIds by viewModel.sendingHubSpotCallIds.collectAsStateWithLifecycle()
  val escalationTriggerConfig by viewModel.escalationTriggerConfig.collectAsStateWithLifecycle()
  val notificationSettings by viewModel.notificationSettings.collectAsStateWithLifecycle()
  val biometricSettings by viewModel.biometricSettings.collectAsStateWithLifecycle()
  val supabaseConfig by viewModel.supabaseConfig.collectAsStateWithLifecycle()
  val answeringMachineConfig by viewModel.answeringMachineConfig.collectAsStateWithLifecycle()
  val scrollState = rememberScrollState()
  val colors = OceanTheme.colors

  var activeTab by rememberSaveable { mutableStateOf(CallsDashboardTab.SUMMARY) }
  var showScheduleDialog by remember { mutableStateOf(false) }
  var showNotificationSettingsDialog by remember { mutableStateOf(false) }
  var showAnsweringMachineDialog by remember { mutableStateOf(false) }
  var scheduleSourceCall by remember { mutableStateOf<CallEntity?>(null) }

  if (isCallLogsLocked) {
    Column(
      modifier = modifier
        .fillMaxSize()
        .background(colors.abyss)
    ) {
      OceanWaveHeader(
        title = "AI Call Dashboard",
        subtitle = "Protected by FaceID / Fingerprint Authentication"
      )
      BiometricLockGate(
        title = "Call Logs & Analytics Locked",
        subtitle = "Authenticate with FaceID, Fingerprint, or your Android screen lock to view call recordings, AI transcripts, trends, and CSV exports.",
        hardwareStatus = biometricHardwareStatus,
        errorMessage = biometricAuthError,
        onUnlockWithBiometrics = onUnlockCallLogs,
        testTagPrefix = "calls_biometric_gate",
        modifier = Modifier.weight(1f)
      )
    }
    return
  }

  val filteredCallsForExportAndTrends = remember(
    allCalls,
    callSearchQuery,
    selectedDateFilter,
    customDateRange,
    selectedPhoneLineFilter,
    selectedStatusFilter,
    selectedPriorityFilter,
    sortByPriority,
    contactTagsByKey,
    selectedContactTag
  ) {
    val base = allCalls.filter { call ->
      val callTags = ContactTagsStore.tagsForCall(contactTagsByKey, call)
      val matchesStatus = when (selectedStatusFilter) {
        CallStatusFilter.ALL -> true
        CallStatusFilter.PENDING -> call.status == "PENDING_REVIEW"
        CallStatusFilter.ESCALATED -> call.status == "ESCALATED" || call.isEscalated
        CallStatusFilter.REVIEWED -> call.status == "REVIEWED"
        CallStatusFilter.URGENT_VIP -> call.urgency == "URGENT_VIP"
      }
      matchesStatus &&
        CallFilterMatcher.matchesSearch(call, callSearchQuery, callTags) &&
        CallFilterMatcher.matchesDateFilter(
          timestampMillis = call.timestamp,
          filter = selectedDateFilter,
          customStartUtcMillis = customDateRange.first,
          customEndUtcMillis = customDateRange.second
        ) &&
        CallFilterMatcher.matchesPhoneLine(call, selectedPhoneLineFilter) &&
        CallFilterMatcher.matchesContactTag(callTags, selectedContactTag)
    }
    CallPriorityMatcher.applyPriorityFilterAndSort(
      calls = base,
      filter = selectedPriorityFilter,
      sortByPriority = sortByPriority
    )
  }

  val launchCsvExport = rememberCsvExportTrigger(
    calls = filteredCallsForExportAndTrends,
    phonesConfig = businessPhonesConfig,
    onResultMessage = { msg -> viewModel.showSnackbar(msg) }
  )

  LaunchedEffect(selectedStatusFilter) {
    if (selectedStatusFilter != CallStatusFilter.ALL) {
      activeTab = CallsDashboardTab.FILTERS
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.abyss)
  ) {
    OceanWaveHeader(
      title = "AI Call Dashboard",
      subtitle = "Search, Export, Trends & Scheduled Callbacks",
      compact = true
    )

    // Pinned Top Search Bar + Quick Export & Schedule Bar (Always Accessible)
    Surface(
      color = colors.deepBlue,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        CallSearchBar(
          query = callSearchQuery,
          onQueryChange = { viewModel.setCallSearchQuery(it) },
          searchFieldTag = "top_call_search_input",
          clearButtonTag = "top_clear_call_search_button",
          containerColor = colors.abyss.copy(alpha = 0.75f),
          modifier = Modifier.fillMaxWidth()
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          IconButton(
            onClick = launchCsvExport,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("export_calls_button")
          ) {
            Icon(
              imageVector = Icons.Default.FileDownload,
              contentDescription = "Export calls to CSV",
              tint = colors.turquoise
            )
          }

          IconButton(
            onClick = {
              val digest = CallExporter.buildTextDigest(
                calls = filteredCallsForExportAndTrends,
                scheduledCalls = scheduledCalls,
                phonesConfig = businessPhonesConfig
              )
              val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Ocean Tide Drop AI Call Report")
                putExtra(Intent.EXTRA_TEXT, digest)
              }
              try {
                context.startActivity(Intent.createChooser(shareIntent, "Share Call Report"))
              } catch (_: Exception) {
                viewModel.showSnackbar("No share app available.")
              }
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("quick_share_calls_button")
          ) {
            Icon(
              imageVector = Icons.Default.Share,
              contentDescription = "Share call report",
              tint = colors.cyan
            )
          }

          IconButton(
            onClick = { showAnsweringMachineDialog = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("open_answering_machine_from_calls_button")
          ) {
            Icon(
              imageVector = Icons.Default.Voicemail,
              contentDescription = "Open Answering Machine and Voicemail Box",
              tint = if (answeringMachineConfig.isEnabled) colors.seaGreen else colors.textSecondary
            )
          }

          IconButton(
            onClick = {
              scheduleSourceCall = null
              showScheduleDialog = true
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("quick_schedule_call_button")
          ) {
            Icon(
              imageVector = Icons.Default.EventAvailable,
              contentDescription = "Schedule a business callback",
              tint = colors.goldenSun
            )
          }

          IconButton(
            onClick = { showNotificationSettingsDialog = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("open_notification_settings_button")
          ) {
            Icon(
              imageVector = if (notificationSettings.notificationsEnabled) {
                Icons.Default.Notifications
              } else {
                Icons.Default.NotificationsOff
              },
              contentDescription = "Call notification settings",
              tint = if (notificationSettings.notificationsEnabled) colors.seaGreen else colors.textSecondary
            )
          }

          if (biometricSettings.lockCallLogs && biometricHardwareStatus == BiometricHardwareStatus.READY) {
            IconButton(
              onClick = { viewModel.lockBiometricSession() },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("lock_calls_now_button")
            ) {
              Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Lock call logs now",
                tint = colors.goldenSun
              )
            }
          }
        }

        // Mode Switcher: Wave Summary | Search & Filters | Trends & Schedule
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          val summarySelected = activeTab == CallsDashboardTab.SUMMARY
          OutlinedButton(
            onClick = { activeTab = CallsDashboardTab.SUMMARY },
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = if (summarySelected) colors.turquoise else colors.card,
              contentColor = if (summarySelected) colors.abyss else colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (summarySelected) Color.Transparent else colors.teal.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = 48.dp)
              .testTag("mode_wave_summary_button")
          ) {
            Icon(imageVector = Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Summary", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          val filtersSelected = activeTab == CallsDashboardTab.FILTERS
          OutlinedButton(
            onClick = { activeTab = CallsDashboardTab.FILTERS },
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = if (filtersSelected) colors.turquoise else colors.card,
              contentColor = if (filtersSelected) colors.abyss else colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (filtersSelected) Color.Transparent else colors.teal.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = 48.dp)
              .testTag("mode_search_filters_button")
          ) {
            Icon(imageVector = Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Filters", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }

          val trendsSelected = activeTab == CallsDashboardTab.TRENDS_AND_SCHEDULE
          OutlinedButton(
            onClick = { activeTab = CallsDashboardTab.TRENDS_AND_SCHEDULE },
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = if (trendsSelected) colors.turquoise else colors.card,
              contentColor = if (trendsSelected) colors.abyss else colors.textPrimary
            ),
            border = BorderStroke(1.dp, if (trendsSelected) Color.Transparent else colors.teal.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .weight(1.1f)
              .defaultMinSize(minHeight = 48.dp)
              .testTag("mode_trends_schedule_button")
          ) {
            Icon(imageVector = Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Trends & Plan", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
    ) {
      when (activeTab) {
        CallsDashboardTab.SUMMARY -> {
          CallSummaryDashboard(
            viewModel = viewModel,
            modifier = Modifier.fillMaxSize(),
            onCallSelected = { activeTab = CallsDashboardTab.FILTERS },
            onScheduleCallback = { call ->
              scheduleSourceCall = call
              showScheduleDialog = true
            }
          )
        }

        CallsDashboardTab.FILTERS -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(scrollState)
          ) {
            SupabaseCallsDashboard(
              calls = allCalls,
              isFetchingFromSupabase = isFetching,
              lastSupabaseFetchTime = lastSyncTime,
              unsyncedCallCount = unsyncedCount,
              selectedStatusFilter = selectedStatusFilter,
              onSelectStatusFilter = { filter -> viewModel.setStatusFilter(filter) },
              escalationTriggerConfig = escalationTriggerConfig,
              onUpdateTriggerConfig = { enabled, channel, email, webhookUrl ->
                viewModel.updateEscalationTriggerConfig(
                  isEnabled = enabled,
                  alertChannel = channel,
                  targetEmail = email,
                  webhookUrl = webhookUrl
                )
              },
              onFetchFromSupabase = { viewModel.fetchCallsFromSupabase() },
              onMarkReviewed = { callId -> viewModel.markCallReviewed(callId) },
              onMarkPending = { callId -> viewModel.markCallPending(callId) },
              onTriggerEscalation = { call -> viewModel.triggerManualEscalation(call) },
              onDeleteCall = { callId -> viewModel.deleteCall(callId) },
              supabaseProjectUrl = supabaseConfig.projectUrl,
              searchQuery = callSearchQuery,
              onSearchQueryChange = { query -> viewModel.setCallSearchQuery(query) },
              selectedDateFilter = selectedDateFilter,
              onSelectDateFilter = { filter -> viewModel.setDateFilter(filter) },
              customStartDateUtcMillis = customDateRange.first,
              customEndDateUtcMillis = customDateRange.second,
              onSelectCustomDateRange = { start, end -> viewModel.setCustomDateRange(start, end) },
              businessPhonesConfig = businessPhonesConfig,
              selectedPhoneLineFilter = selectedPhoneLineFilter,
              onSelectPhoneLineFilter = { line -> viewModel.setPhoneLineFilter(line) },
              selectedPriorityFilter = selectedPriorityFilter,
              onSelectPriorityFilter = { filter -> viewModel.setPriorityFilter(filter) },
              sortByPriority = sortByPriority,
              onToggleSortByPriority = { viewModel.setSortByPriority(!sortByPriority) },
              onUpdateCallPriority = { callId, tag -> viewModel.updateCallPriorityTag(callId, tag) },
              contactTagsByKey = contactTagsByKey,
              selectedContactTag = selectedContactTag,
              onSelectContactTag = { tag -> viewModel.setContactTagFilter(tag) },
              onAddContactTag = { call, tag -> viewModel.addContactTagForCall(call, tag) },
              onRemoveContactTag = { call, tag -> viewModel.removeContactTagForCall(call, tag) },
              attachedRecordings = attachedRecordings,
              onAttachRecording = { callId, uri, name -> viewModel.attachCallRecording(callId, uri, name) },
              onClearRecording = { callId -> viewModel.clearCallRecording(callId) },
              hubSpotSyncedCallIds = hubSpotSyncedCallIds,
              sendingHubSpotCallIds = sendingHubSpotCallIds,
              onSendToHubSpot = { call -> viewModel.sendCallToHubSpot(call) },
              onScheduleCallback = { call ->
                scheduleSourceCall = call
                showScheduleDialog = true
              },
              onExportMessage = { msg -> viewModel.showSnackbar(msg) },
              modifier = Modifier.padding(bottom = 24.dp)
            )
          }
        }

        CallsDashboardTab.TRENDS_AND_SCHEDULE -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 14.dp)
              .testTag("trends_and_schedule_pane"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            CallTrendsCard(
              calls = filteredCallsForExportAndTrends,
              phonesConfig = businessPhonesConfig
            )

            SwellTrendsCard(
              calls = filteredCallsForExportAndTrends
            )

            CallExportActionsCard(
              calls = filteredCallsForExportAndTrends,
              scheduledCalls = scheduledCalls,
              phonesConfig = businessPhonesConfig,
              onExportMessage = { msg -> viewModel.showSnackbar(msg) }
            )

            CallScheduleSection(
              scheduledCalls = scheduledCalls,
              phonesConfig = businessPhonesConfig,
              onOpenNewSchedule = {
                scheduleSourceCall = null
                showScheduleDialog = true
              },
              onMarkCompleted = { id -> viewModel.markScheduledCallCompleted(id) },
              onCancelScheduled = { id -> viewModel.cancelScheduledCall(id) },
              onDeleteScheduled = { id -> viewModel.deleteScheduledCall(id) }
            )

            Spacer(modifier = Modifier.height(16.dp))
          }
        }
      }
    }
  }

  if (showScheduleDialog) {
    ScheduleCallDialog(
      initialCall = scheduleSourceCall,
      phonesConfig = businessPhonesConfig,
      onDismiss = {
        showScheduleDialog = false
        scheduleSourceCall = null
      },
      onConfirmSchedule = { name, phone, line, timestamp, topic, notes, sourceId ->
        viewModel.scheduleCall(
          callerName = name,
          callerNumber = phone,
          receivingLine = line,
          scheduledAtMillis = timestamp,
          topic = topic,
          notes = notes,
          sourceCallId = sourceId
        )
      }
    )
  }

  if (showNotificationSettingsDialog) {
    CallNotificationSettingsDialog(
      notificationSettings = notificationSettings,
      escalationConfig = escalationTriggerConfig,
      phonesConfig = businessPhonesConfig,
      onUpdateNotificationSettings = { updated -> viewModel.updateNotificationSettings(updated) },
      onUpdateEscalationConfig = { enabled, channel, email, webhookUrl, escalateHigh ->
        viewModel.updateEscalationTriggerConfig(
          isEnabled = enabled,
          alertChannel = channel,
          targetEmail = email,
          webhookUrl = webhookUrl,
          escalateOnHighUrgency = escalateHigh
        )
      },
      onFeedbackMessage = { msg -> viewModel.showSnackbar(msg) },
      onDismiss = { showNotificationSettingsDialog = false }
    )
  }

  if (showAnsweringMachineDialog) {
    AnsweringMachineDialog(
      config = answeringMachineConfig,
      calls = allCalls,
      contactTagsByKey = contactTagsByKey,
      attachedRecordings = attachedRecordings,
      onToggleEnabled = { enabled -> viewModel.setAnsweringMachineEnabled(enabled) },
      onSaveSettings = { mode, rings, preset, script, maxSecs, beep, aiSummary ->
        viewModel.updateAnsweringMachineConfig(
          mode = mode,
          ringCountBeforeAnswer = rings,
          activePreset = preset,
          customGreetingScript = script,
          maxMessageSeconds = maxSecs,
          playBeepTone = beep,
          autoTranscribeWithAi = aiSummary
        )
      },
      onSelectPreset = { preset -> viewModel.selectAnsweringMachinePreset(preset) },
      onSetGreetingAudio = { uri, name -> viewModel.setCustomGreetingAudio(uri, name) },
      onClearGreetingAudio = { viewModel.clearCustomGreetingAudio() },
      onSaveVoicemail = { name, phone, notes, uri, displayName, dur ->
        viewModel.saveRecordedVoicemail(name, phone, notes, uri, displayName, dur)
      },
      onMarkReviewed = { id -> viewModel.markCallReviewed(id) },
      onAttachRecording = { id, uri, name -> viewModel.attachCallRecording(id, uri, name) },
      onClearRecording = { id -> viewModel.clearCallRecording(id) },
      onAddContactTag = { call, tag -> viewModel.addContactTagForCall(call, tag) },
      onRemoveContactTag = { call, tag -> viewModel.removeContactTagForCall(call, tag) },
      onDismiss = { showAnsweringMachineDialog = false }
    )
  }
}
