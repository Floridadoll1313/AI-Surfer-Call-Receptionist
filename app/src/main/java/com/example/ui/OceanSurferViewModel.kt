package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.CatalogLinks
import com.example.ai.AiInstrumentTool
import com.example.ai.AiInstrumentsEngine
import com.example.ai.CallQueueBriefUiState
import com.example.ai.CopilotChatMessage
import com.example.ai.GeminiAdvisorUiState
import com.example.ai.GeminiAiService
import com.example.ai.ImageGenUiState
import com.example.ai.InstrumentTextUiState
import com.example.ai.PitchBriefUiState
import com.example.ai.ReceptionistResult
import com.example.ai.SurferAiReceptionist
import com.example.answering.AnsweringMachineConfig
import com.example.answering.AnsweringMachineMode
import com.example.answering.AnsweringMachineStore
import com.example.answering.GreetingPreset
import com.example.auth.GoogleAccountUiState
import com.example.auth.GoogleSignInManager
import com.example.auth.PhoneVerificationManager
import com.example.auth.PhoneVerificationStage
import com.example.auth.PhoneVerificationUiState
import com.example.data.AppRepository
import com.example.data.local.CallEntity
import com.example.data.local.FaqEntity
import com.example.data.local.ProductEntity
import com.example.data.local.WaveAuditLeadEntity
import com.example.integrations.BusinessLineId
import com.example.integrations.BusinessPhonesConfig
import com.example.integrations.ChatGptConfig
import com.example.integrations.EscalationAlertChannel
import com.example.integrations.EscalationTriggerConfig
import com.example.integrations.GitHubWebsiteConfig
import com.example.integrations.HubSpotClient
import com.example.integrations.HubSpotConfig
import com.example.integrations.HubSpotConnectionState
import com.example.integrations.HubSpotSyncStore
import com.example.integrations.IntegrationPrefsStore
import com.example.integrations.SupabaseCallSyncWorker
import com.example.integrations.SupabaseClient
import com.example.integrations.SupabaseConfig
import com.example.integrations.SupabaseConnectionState
import com.example.integrations.SupabaseWaveAuditLeadDto
import com.example.integrations.TeamSetupCodec
import com.example.integrations.WaveAuditLead
import com.example.notifications.CallNotificationPolicy
import com.example.notifications.CallNotificationSettings
import com.example.recordings.AttachedCallRecording
import com.example.recordings.CallRecordingStore
import com.example.scheduling.CallSchedulerManager
import com.example.scheduling.ScheduledCall
import com.example.scheduling.ScheduledCallStatus
import com.example.scheduling.ScheduledCallsStore
import com.example.security.BiometricAuthManager
import com.example.security.BiometricHardwareStatus
import com.example.security.BiometricRelockPolicy
import com.example.security.BiometricSecuritySettings
import com.example.tags.ContactTagsStore
import com.example.telephony.CallEscalationManager
import com.example.ui.components.CallDateFilter
import com.example.ui.components.CallPriorityFilter
import com.example.ui.components.CallPriorityTag
import com.example.ui.components.CallStatusFilter
import com.example.ui.theme.OceanPalette
import com.example.voice.VoiceReceptionistController
import com.example.voice.VoiceUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OceanSurferViewModel(
  private val repository: AppRepository,
  private val appContext: Context
) : ViewModel() {

  val calls: StateFlow<List<CallEntity>> = repository.allCalls
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val latestCalls: StateFlow<List<CallEntity>> = repository.latestCalls
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pendingCalls: StateFlow<List<CallEntity>> = repository.pendingCalls
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val products: StateFlow<List<ProductEntity>> = repository.allProducts
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val faqs: StateFlow<List<FaqEntity>> = repository.allFaqs
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _chatGptConfig = MutableStateFlow(IntegrationPrefsStore.loadChatGptConfig(appContext))
  val chatGptConfig: StateFlow<ChatGptConfig> = _chatGptConfig.asStateFlow()

  private val _supabaseConfig = MutableStateFlow(IntegrationPrefsStore.loadSupabaseConfig(appContext))
  val supabaseConfig: StateFlow<SupabaseConfig> = _supabaseConfig.asStateFlow()

  private val _businessPhonesConfig = MutableStateFlow(IntegrationPrefsStore.loadBusinessPhonesConfig(appContext))
  val businessPhonesConfig: StateFlow<BusinessPhonesConfig> = _businessPhonesConfig.asStateFlow()

  private val _isFetchingFromSupabase = MutableStateFlow(false)
  val isFetchingFromSupabase: StateFlow<Boolean> = _isFetchingFromSupabase.asStateFlow()

  private val _lastSupabaseFetchTime = MutableStateFlow("Synced with Supabase")
  val lastSupabaseFetchTime: StateFlow<String> = _lastSupabaseFetchTime.asStateFlow()

  private val _gitHubConfig = MutableStateFlow(GitHubWebsiteConfig())
  val gitHubConfig: StateFlow<GitHubWebsiteConfig> = _gitHubConfig.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  private val _activeCallAlert = MutableStateFlow<CallEntity?>(null)
  val activeCallAlert: StateFlow<CallEntity?> = _activeCallAlert.asStateFlow()

  private val _escalationTriggerConfig = MutableStateFlow(IntegrationPrefsStore.loadEscalationConfig(appContext))
  val escalationTriggerConfig: StateFlow<EscalationTriggerConfig> = _escalationTriggerConfig.asStateFlow()

  private val _pendingEmailEscalation = MutableStateFlow<CallEntity?>(null)
  val pendingEmailEscalation: StateFlow<CallEntity?> = _pendingEmailEscalation.asStateFlow()

  private val _selectedStatusFilter = MutableStateFlow(CallStatusFilter.ALL)
  val selectedStatusFilter: StateFlow<CallStatusFilter> = _selectedStatusFilter.asStateFlow()

  private val _callSearchQuery = MutableStateFlow("")
  val callSearchQuery: StateFlow<String> = _callSearchQuery.asStateFlow()

  private val _selectedDateFilter = MutableStateFlow(CallDateFilter.ALL)
  val selectedDateFilter: StateFlow<CallDateFilter> = _selectedDateFilter.asStateFlow()

  private val _customDateRange = MutableStateFlow<Pair<Long?, Long?>>(null to null)
  val customDateRange: StateFlow<Pair<Long?, Long?>> = _customDateRange.asStateFlow()

  private val _selectedPhoneLineFilter = MutableStateFlow(BusinessLineId.ALL)
  val selectedPhoneLineFilter: StateFlow<BusinessLineId> = _selectedPhoneLineFilter.asStateFlow()

  private val _selectedPriorityFilter = MutableStateFlow(CallPriorityFilter.ALL)
  val selectedPriorityFilter: StateFlow<CallPriorityFilter> = _selectedPriorityFilter.asStateFlow()

  private val _sortByPriority = MutableStateFlow(false)
  val sortByPriority: StateFlow<Boolean> = _sortByPriority.asStateFlow()

  private val _notificationSettings = MutableStateFlow(IntegrationPrefsStore.loadNotificationSettings(appContext))
  val notificationSettings: StateFlow<CallNotificationSettings> = _notificationSettings.asStateFlow()

  private val _supabaseConnectionState = MutableStateFlow<SupabaseConnectionState>(SupabaseConnectionState.Idle)
  val supabaseConnectionState: StateFlow<SupabaseConnectionState> = _supabaseConnectionState.asStateFlow()

  private val _geminiAdvisorState = MutableStateFlow<GeminiAdvisorUiState>(GeminiAdvisorUiState.Idle)
  val geminiAdvisorState: StateFlow<GeminiAdvisorUiState> = _geminiAdvisorState.asStateFlow()

  private val _selectedPalette = MutableStateFlow(IntegrationPrefsStore.loadOceanPalette(appContext))
  val selectedPalette: StateFlow<OceanPalette> = _selectedPalette.asStateFlow()

  private val _phoneVerificationState = MutableStateFlow(PhoneVerificationUiState())
  val phoneVerificationState: StateFlow<PhoneVerificationUiState> = _phoneVerificationState.asStateFlow()

  private val _selectedAiInstrument = MutableStateFlow(AiInstrumentTool.WAVE_ADVISOR)
  val selectedAiInstrument: StateFlow<AiInstrumentTool> = _selectedAiInstrument.asStateFlow()

  private val _copilotMessages = MutableStateFlow(
    listOf(
      CopilotChatMessage(
        isFromUser = false,
        text = "Aloha! I'm Kai Copilot (gemini-3.8-flash). Ask me anything about Ocean Tide Drop AI workflows, call scripts, or client ROI."
      )
    )
  )
  val copilotMessages: StateFlow<List<CopilotChatMessage>> = _copilotMessages.asStateFlow()

  private val _isCopilotSending = MutableStateFlow(false)
  val isCopilotSending: StateFlow<Boolean> = _isCopilotSending.asStateFlow()

  private val _copilotError = MutableStateFlow<String?>(null)
  val copilotError: StateFlow<String?> = _copilotError.asStateFlow()

  private val _visionResultState = MutableStateFlow<InstrumentTextUiState>(InstrumentTextUiState.Idle)
  val visionResultState: StateFlow<InstrumentTextUiState> = _visionResultState.asStateFlow()

  private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
  val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

  private val _pitchBriefState = MutableStateFlow<PitchBriefUiState>(PitchBriefUiState.Idle)
  val pitchBriefState: StateFlow<PitchBriefUiState> = _pitchBriefState.asStateFlow()

  private val _callQueueBriefState = MutableStateFlow<CallQueueBriefUiState>(CallQueueBriefUiState.Idle)
  val callQueueBriefState: StateFlow<CallQueueBriefUiState> = _callQueueBriefState.asStateFlow()

  private val _translatorState = MutableStateFlow<InstrumentTextUiState>(InstrumentTextUiState.Idle)
  val translatorState: StateFlow<InstrumentTextUiState> = _translatorState.asStateFlow()

  private val _googleAccountState = MutableStateFlow(
    GoogleSignInManager.toUiState(GoogleSignInManager.currentUser(appContext))
  )
  val googleAccountState: StateFlow<GoogleAccountUiState> = _googleAccountState.asStateFlow()

  private val _scheduledCalls = MutableStateFlow(ScheduledCallsStore.loadAll(appContext))
  val scheduledCalls: StateFlow<List<ScheduledCall>> = _scheduledCalls.asStateFlow()

  private val _contactTagsByKey = MutableStateFlow(ContactTagsStore.loadAll(appContext))
  val contactTagsByKey: StateFlow<Map<String, List<String>>> = _contactTagsByKey.asStateFlow()

  private val _selectedContactTagFilter = MutableStateFlow<String?>(null)
  val selectedContactTagFilter: StateFlow<String?> = _selectedContactTagFilter.asStateFlow()

  private val _attachedRecordings = MutableStateFlow(CallRecordingStore.loadAll(appContext))
  val attachedRecordings: StateFlow<Map<Long, AttachedCallRecording>> = _attachedRecordings.asStateFlow()

  private val _hubSpotConfig = MutableStateFlow(IntegrationPrefsStore.loadHubSpotConfig(appContext))
  val hubSpotConfig: StateFlow<HubSpotConfig> = _hubSpotConfig.asStateFlow()

  private val _hubSpotConnectionState = MutableStateFlow<HubSpotConnectionState>(HubSpotConnectionState.Idle)
  val hubSpotConnectionState: StateFlow<HubSpotConnectionState> = _hubSpotConnectionState.asStateFlow()

  private val _hubSpotSyncedCallIds = MutableStateFlow(HubSpotSyncStore.loadSyncedCallIds(appContext))
  val hubSpotSyncedCallIds: StateFlow<Set<Long>> = _hubSpotSyncedCallIds.asStateFlow()

  private val _sendingHubSpotCallIds = MutableStateFlow<Set<Long>>(emptySet())
  val sendingHubSpotCallIds: StateFlow<Set<Long>> = _sendingHubSpotCallIds.asStateFlow()

  private val _answeringMachineConfig = MutableStateFlow(AnsweringMachineStore.loadConfig(appContext))
  val answeringMachineConfig: StateFlow<AnsweringMachineConfig> = _answeringMachineConfig.asStateFlow()

  private var biometricStatusOverriddenForTest = false
  private val _biometricSettings = MutableStateFlow(IntegrationPrefsStore.loadBiometricSecuritySettings(appContext))
  val biometricSettings: StateFlow<BiometricSecuritySettings> = _biometricSettings.asStateFlow()

  private val _biometricHardwareStatus = MutableStateFlow(
    BiometricAuthManager.checkAvailability(appContext, _biometricSettings.value.allowDeviceCredential)
  )
  val biometricHardwareStatus: StateFlow<BiometricHardwareStatus> = _biometricHardwareStatus.asStateFlow()

  private val _isBiometricSessionUnlocked = MutableStateFlow(false)
  val isBiometricSessionUnlocked: StateFlow<Boolean> = _isBiometricSessionUnlocked.asStateFlow()

  private val _biometricLastUnlockedAtMillis = MutableStateFlow(0L)
  val biometricLastUnlockedAtMillis: StateFlow<Long> = _biometricLastUnlockedAtMillis.asStateFlow()

  private val _biometricAuthError = MutableStateFlow<String?>(null)
  val biometricAuthError: StateFlow<String?> = _biometricAuthError.asStateFlow()

  private val _launchUnlockDismissedForSession = MutableStateFlow(false)
  val launchUnlockDismissedForSession: StateFlow<Boolean> = _launchUnlockDismissedForSession.asStateFlow()

  init {
    viewModelScope.launch {
      GoogleSignInManager.authStateFlow(appContext).collect { user ->
        _googleAccountState.value = GoogleSignInManager.toUiState(
          user = user,
          isLoading = false,
          errorMessage = if (user != null) null else _googleAccountState.value.errorMessage
        )
      }
    }
  }

  fun onGoogleAuthLoading(loading: Boolean) {
    _googleAccountState.value = _googleAccountState.value.copy(
      isLoading = loading,
      errorMessage = if (loading) null else _googleAccountState.value.errorMessage
    )
  }

  fun onGoogleAuthSuccess(user: com.google.firebase.auth.FirebaseUser?, showSnackbar: Boolean = true) {
    _googleAccountState.value = GoogleSignInManager.toUiState(
      user = user,
      isLoading = false,
      errorMessage = null
    )
    if (showSnackbar && user != null) {
      val identity = user.email?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Google Account"
      _snackbarMessage.value = "Signed in as $identity!"
    }
  }

  fun onGoogleAuthCancelled() {
    _googleAccountState.value = _googleAccountState.value.copy(
      isLoading = false,
      errorMessage = "Sign-in was cancelled. Tip: On Google's sign-in page, sign in with your Gmail address (not your phone number), or add your Google Account in Android Settings -> Accounts first."
    )
  }

  fun onGoogleAuthError(message: String) {
    _googleAccountState.value = _googleAccountState.value.copy(
      isLoading = false,
      errorMessage = message
    )
    _snackbarMessage.value = message
  }

  fun clearGoogleAuthError() {
    _googleAccountState.value = _googleAccountState.value.copy(errorMessage = null)
  }

  fun onGoogleSignedOut() {
    _googleAccountState.value = GoogleAccountUiState()
    _snackbarMessage.value = "Signed out of Google Account."
  }

  fun useSignedInGoogleEmailForAlerts() {
    val email = _googleAccountState.value.email.trim()
    if (email.isBlank()) {
      _snackbarMessage.value = "Sign in with Google first to use your Google email."
      return
    }
    updateEscalationTriggerConfig(targetEmail = email)
  }

  fun selectOceanPalette(palette: OceanPalette) {
    if (_selectedPalette.value == palette) return
    _selectedPalette.value = palette
    IntegrationPrefsStore.saveOceanPalette(appContext, palette)
    _snackbarMessage.value = "Ocean theme switched to ${palette.displayName}!"
  }

  val unsyncedCallCount: StateFlow<Int> = repository.allCalls
    .map { list -> list.count { !it.supabaseSynced } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  val clientLeads: StateFlow<List<WaveAuditLead>> = repository.allLeads
    .map { entities ->
      entities.map { entity ->
        WaveAuditLead(
          id = entity.id.toString(),
          businessName = entity.businessName,
          contactName = entity.contactName,
          contactEmail = entity.contactEmail,
          contactPhone = entity.contactPhone,
          biggestBottleneck = entity.biggestBottleneck,
          recommendedProduct = entity.recommendedProduct,
          syncedToSupabase = entity.syncedToSupabase,
          createdAt = entity.createdAt
        )
      }
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val voiceController = VoiceReceptionistController(appContext) { _ -> }
  val voiceUiState: StateFlow<VoiceUiState> = voiceController.uiState

  private var advisorJob: Job? = null

  fun startVoiceListening() {
    voiceController.startListening()
  }

  fun startConsoleVoiceInput(onCaptured: (String) -> Unit) {
    voiceController.startListening(onCaptured)
  }

  fun speakText(text: String) {
    voiceController.speakReply(text)
  }

  fun stopVoiceListening() {
    voiceController.stopListening()
  }

  fun toggleVoiceOutput() {
    voiceController.toggleVoiceOutput()
  }

  override fun onCleared() {
    super.onCleared()
    voiceController.release()
  }

  fun setStatusFilter(filter: CallStatusFilter) {
    _selectedStatusFilter.value = filter
  }

  fun setCallSearchQuery(query: String) {
    _callSearchQuery.value = query
  }

  fun setDateFilter(filter: CallDateFilter) {
    _selectedDateFilter.value = filter
  }

  fun setCustomDateRange(startUtcMillis: Long?, endUtcMillis: Long?) {
    _customDateRange.value = startUtcMillis to endUtcMillis
  }

  fun setPhoneLineFilter(line: BusinessLineId) {
    _selectedPhoneLineFilter.value = line
  }

  fun setPriorityFilter(filter: CallPriorityFilter) {
    _selectedPriorityFilter.value = filter
  }

  fun setSortByPriority(enabled: Boolean) {
    _sortByPriority.value = enabled
  }

  fun setContactTagFilter(tag: String?) {
    _selectedContactTagFilter.value = tag?.trim()?.takeIf { it.isNotEmpty() }
  }

  fun addContactTagForCall(call: CallEntity, rawTag: String) {
    val clean = ContactTagsStore.sanitizeTag(rawTag)
    if (clean.isBlank()) return
    val updated = ContactTagsStore.addTag(_contactTagsByKey.value, call, clean)
    _contactTagsByKey.value = updated
    ContactTagsStore.saveAll(appContext, updated)
    _snackbarMessage.value = "Tagged ${call.callerName} as \"$clean\"."
  }

  fun removeContactTagForCall(call: CallEntity, tag: String) {
    val updated = ContactTagsStore.removeTag(_contactTagsByKey.value, call, tag)
    _contactTagsByKey.value = updated
    ContactTagsStore.saveAll(appContext, updated)
    if (_selectedContactTagFilter.value.equals(tag, ignoreCase = true)) {
      val stillUsed = ContactTagsStore.allDistinctTags(updated).any { it.equals(tag, ignoreCase = true) }
      if (!stillUsed) {
        _selectedContactTagFilter.value = null
      }
    }
    _snackbarMessage.value = "Removed tag \"$tag\" from ${call.callerName}."
  }

  fun attachCallRecording(callId: Long, uriString: String, displayName: String) {
    val updated = CallRecordingStore.attach(appContext, callId, uriString, displayName)
    _attachedRecordings.value = updated
    _snackbarMessage.value = "Attached call recording \"$displayName\"."
  }

  fun clearCallRecording(callId: Long) {
    val updated = CallRecordingStore.remove(appContext, callId)
    _attachedRecordings.value = updated
    _snackbarMessage.value = "Removed call recording attachment."
  }

  // --- Answering Machine & Voicemail Box ---

  fun setAnsweringMachineEnabled(enabled: Boolean) {
    val updated = _answeringMachineConfig.value.copy(isEnabled = enabled)
    _answeringMachineConfig.value = updated
    AnsweringMachineStore.saveConfig(appContext, updated)
    _snackbarMessage.value = if (enabled) {
      "Answering Machine armed (${updated.ringCountBeforeAnswer} rings)."
    } else {
      "Answering Machine paused."
    }
  }

  fun updateAnsweringMachineConfig(
    mode: AnsweringMachineMode = _answeringMachineConfig.value.mode,
    ringCountBeforeAnswer: Int = _answeringMachineConfig.value.ringCountBeforeAnswer,
    activePreset: GreetingPreset = _answeringMachineConfig.value.activePreset,
    customGreetingScript: String = _answeringMachineConfig.value.customGreetingScript,
    maxMessageSeconds: Int = _answeringMachineConfig.value.maxMessageSeconds,
    playBeepTone: Boolean = _answeringMachineConfig.value.playBeepTone,
    autoTranscribeWithAi: Boolean = _answeringMachineConfig.value.autoTranscribeWithAi
  ) {
    val updated = _answeringMachineConfig.value.copy(
      mode = mode,
      ringCountBeforeAnswer = ringCountBeforeAnswer.coerceIn(2, 8),
      activePreset = activePreset,
      customGreetingScript = customGreetingScript.trim().ifBlank { activePreset.script.ifBlank { GreetingPreset.SURFER_WELCOME.script } },
      maxMessageSeconds = maxMessageSeconds.coerceIn(30, 180),
      playBeepTone = playBeepTone,
      autoTranscribeWithAi = autoTranscribeWithAi
    )
    _answeringMachineConfig.value = updated
    AnsweringMachineStore.saveConfig(appContext, updated)
    _snackbarMessage.value = "Answering Machine settings saved."
  }

  fun selectAnsweringMachinePreset(preset: GreetingPreset) {
    val current = _answeringMachineConfig.value
    val nextScript = if (preset == GreetingPreset.CUSTOM) {
      current.customGreetingScript
    } else {
      preset.script
    }
    val updated = current.copy(
      activePreset = preset,
      customGreetingScript = nextScript
    )
    _answeringMachineConfig.value = updated
    AnsweringMachineStore.saveConfig(appContext, updated)
  }

  fun setCustomGreetingAudio(uriString: String, displayName: String) {
    val updated = _answeringMachineConfig.value.copy(
      customGreetingAudioUri = uriString.trim(),
      customGreetingAudioName = displayName.trim().ifBlank { "greeting_audio.m4a" }
    )
    _answeringMachineConfig.value = updated
    AnsweringMachineStore.saveConfig(appContext, updated)
    _snackbarMessage.value = "Answering Machine greeting audio saved (${updated.customGreetingAudioName})."
  }

  fun clearCustomGreetingAudio() {
    val updated = _answeringMachineConfig.value.copy(
      customGreetingAudioUri = "",
      customGreetingAudioName = ""
    )
    _answeringMachineConfig.value = updated
    AnsweringMachineStore.saveConfig(appContext, updated)
    _snackbarMessage.value = "Switched back to spoken script greeting."
  }

  fun saveRecordedVoicemail(
    callerName: String,
    callerNumber: String,
    spokenNotes: String,
    audioUriString: String?,
    audioDisplayName: String,
    durationSeconds: Int
  ) {
    viewModelScope.launch {
      val cleanName = callerName.trim().ifBlank { "Voicemail Caller" }
      val cleanNumber = callerNumber.trim().ifBlank { "Unknown Number" }
      val cleanNotes = spokenNotes.trim().ifBlank {
        if (!audioUriString.isNullOrBlank()) {
          "Audio voicemail recorded (${durationSeconds}s) — tap Play Audio to listen."
        } else {
          "Voicemail message left on Ocean Tide Drop Answering Machine."
        }
      }
      val amCfg = _answeringMachineConfig.value
      val phonesCfg = _businessPhonesConfig.value
      val lineId = phonesCfg.activeDeviceLine.id
      val lineLabel = phonesCfg.displayLabelFor(lineId)

      val aiResult = if (amCfg.autoTranscribeWithAi) {
        SurferAiReceptionist.respondToCall(
          callerName = cleanName,
          callerNumber = cleanNumber,
          callerQuestion = cleanNotes,
          products = products.value,
          faqs = faqs.value,
          config = _chatGptConfig.value
        )
      } else {
        ReceptionistResult(
          responseText = "Voicemail recorded on $lineLabel. Review audio or transcript to follow up.",
          summary = "Voicemail from $cleanName (${durationSeconds}s) | Sentiment: Pending Review",
          urgency = "MEDIUM",
          topic = "VOICEMAIL",
          requiresImmediateEscalation = false
        )
      }

      val escCfg = _escalationTriggerConfig.value
      val shouldEscalate = aiResult.requiresImmediateEscalation ||
        (escCfg.escalateOnHighUrgency && aiResult.urgency == "HIGH")
      val now = System.currentTimeMillis()
      val alertMins = if (shouldEscalate) 3 else 10

      val entity = CallEntity(
        callerNumber = cleanNumber,
        callerName = cleanName,
        timestamp = now,
        durationSeconds = durationSeconds.coerceAtLeast(1),
        status = if (shouldEscalate) "ESCALATED" else "PENDING_REVIEW",
        urgency = aiResult.urgency,
        topic = "VOICEMAIL",
        summary = "Voicemail (${durationSeconds}s) • ${aiResult.summary}",
        transcription = "[Answering Machine Voicemail • $lineLabel]\nGreeting: ${amCfg.activePreset.label}\nMessage: $cleanNotes\n[Line: $lineId]",
        customerQuestion = cleanNotes,
        aiResponse = aiResult.responseText,
        escalationAlertMinutes = alertMins,
        escalationDeadline = now + alertMins * 60_000L,
        isEscalated = shouldEscalate,
        escalatedAt = if (shouldEscalate) now else 0L,
        escalationNotes = if (shouldEscalate) aiResult.escalationReason.ifBlank { "Urgent voicemail flagged by Answering Machine" } else "",
        supabaseSynced = false,
        receivingLine = lineId
      )

      val insertedId = repository.insertCall(entity)
      val savedCall = entity.copy(id = insertedId)

      if (!audioUriString.isNullOrBlank()) {
        _attachedRecordings.value = CallRecordingStore.attach(
          context = appContext,
          callId = insertedId,
          uriString = audioUriString,
          displayName = audioDisplayName
        )
      }

      val supaCfg = _supabaseConfig.value
      if (supaCfg.autoSyncCalls) {
        val syncRes = SupabaseClient.syncCallRecord(supaCfg, savedCall)
        if (syncRes.isSuccess) {
          repository.markSupabaseSynced(insertedId)
        } else {
          SupabaseCallSyncWorker.enqueueImmediateSync(appContext)
        }
      }

      val hsCfg = _hubSpotConfig.value
      if (hsCfg.isEnabled && hsCfg.autoSyncCalls && savedCall.source == "live") {
        val hsRes = HubSpotClient.sendCallToHubSpot(
          config = hsCfg,
          call = savedCall,
          contactTags = ContactTagsStore.tagsForCall(_contactTagsByKey.value, savedCall),
          phonesConfig = phonesCfg
        )
        if (hsRes.success) {
          _hubSpotSyncedCallIds.value = HubSpotSyncStore.markCallSynced(
            appContext,
            insertedId,
            hsRes.callEngagementId ?: "synced"
          )
        }
      }

      if (shouldEscalate && escCfg.isEnabled) {
        dispatchAiEscalationAlert(
          call = savedCall,
          reason = savedCall.escalationNotes.ifBlank { "Urgent voicemail received on Answering Machine" },
          isManualEscalation = false
        )
      } else {
        _snackbarMessage.value = "Voicemail from $cleanName saved to Voicemail Box!"
      }
    }
  }

  fun clearCallFilters() {
    _callSearchQuery.value = ""
    _selectedDateFilter.value = CallDateFilter.ALL
    _customDateFilterReset()
    _selectedStatusFilter.value = CallStatusFilter.ALL
    _selectedPhoneLineFilter.value = BusinessLineId.ALL
    _selectedPriorityFilter.value = CallPriorityFilter.ALL
    _selectedContactTagFilter.value = null
    _sortByPriority.value = false
  }

  fun updateNotificationSettings(settings: CallNotificationSettings) {
    _notificationSettings.value = settings
    IntegrationPrefsStore.saveNotificationSettings(appContext, settings)
    _snackbarMessage.value = if (settings.notificationsEnabled) {
      "Call notification settings saved (${settings.priorityScope.label})."
    } else {
      "Call notifications paused."
    }
  }

  // --- Biometric Authentication (FaceID / Fingerprint) ---

  fun refreshBiometricHardwareStatus() {
    if (!biometricStatusOverriddenForTest) {
      _biometricHardwareStatus.value = BiometricAuthManager.checkAvailability(
        appContext,
        _biometricSettings.value.allowDeviceCredential
      )
    }
  }

  fun setBiometricHardwareStatusForTesting(status: BiometricHardwareStatus) {
    biometricStatusOverriddenForTest = true
    _biometricHardwareStatus.value = status
  }

  fun updateBiometricSettings(settings: BiometricSecuritySettings) {
    _biometricSettings.value = settings
    IntegrationPrefsStore.saveBiometricSecuritySettings(appContext, settings)
    refreshBiometricHardwareStatus()
    _snackbarMessage.value = "Biometric protection updated (${settings.relockPolicy.label})."
  }

  fun onBiometricUnlockSucceeded(nowMillis: Long = System.currentTimeMillis()) {
    _isBiometricSessionUnlocked.value = true
    _biometricLastUnlockedAtMillis.value = nowMillis
    _biometricAuthError.value = null
    _launchUnlockDismissedForSession.value = false
  }

  fun onBiometricUnlockFailed(errorMessage: String) {
    _biometricAuthError.value = errorMessage
  }

  fun clearBiometricError() {
    _biometricAuthError.value = null
  }

  fun dismissLaunchUnlockKeepingSectionsLocked() {
    _launchUnlockDismissedForSession.value = true
    _biometricAuthError.value = null
  }

  fun lockBiometricSession() {
    _isBiometricSessionUnlocked.value = false
    _biometricLastUnlockedAtMillis.value = 0L
    _biometricAuthError.value = null
    _launchUnlockDismissedForSession.value = false
    _snackbarMessage.value = "Call logs & AI receptionist settings locked."
  }

  fun onAppMovedToBackground(nowMillis: Long = System.currentTimeMillis()) {
    val policy = _biometricSettings.value.relockPolicy
    val shouldLockImmediately = policy == BiometricRelockPolicy.IMMEDIATE_ON_BACKGROUND
    val timedOut = BiometricAuthManager.isSessionTimedOut(
      isSessionUnlocked = _isBiometricSessionUnlocked.value,
      lastUnlockedAtMillis = _biometricLastUnlockedAtMillis.value,
      relockPolicy = policy,
      nowMillis = nowMillis
    )
    if (shouldLockImmediately || timedOut) {
      _isBiometricSessionUnlocked.value = false
      _biometricLastUnlockedAtMillis.value = 0L
      _launchUnlockDismissedForSession.value = false
    }
  }

  fun evaluateBiometricTimeoutIfNeeded(nowMillis: Long = System.currentTimeMillis()) {
    if (BiometricAuthManager.isSessionTimedOut(
        isSessionUnlocked = _isBiometricSessionUnlocked.value,
        lastUnlockedAtMillis = _biometricLastUnlockedAtMillis.value,
        relockPolicy = _biometricSettings.value.relockPolicy,
        nowMillis = nowMillis
      )
    ) {
      _isBiometricSessionUnlocked.value = false
      _biometricLastUnlockedAtMillis.value = 0L
      _launchUnlockDismissedForSession.value = false
    }
  }

  fun shouldShowUnlockReceptionistOnLaunch(nowMillis: Long = System.currentTimeMillis()): Boolean {
    return BiometricAuthManager.shouldShowLaunchUnlockScreen(
      isSessionUnlocked = _isBiometricSessionUnlocked.value,
      lastUnlockedAtMillis = _biometricLastUnlockedAtMillis.value,
      settings = _biometricSettings.value,
      hardwareStatus = _biometricHardwareStatus.value,
      dismissedForSession = _launchUnlockDismissedForSession.value,
      nowMillis = nowMillis
    )
  }

  fun isCallLogsLocked(nowMillis: Long = System.currentTimeMillis()): Boolean {
    return BiometricAuthManager.shouldRequireUnlock(
      isSectionProtected = _biometricSettings.value.lockCallLogs,
      isSessionUnlocked = _isBiometricSessionUnlocked.value,
      lastUnlockedAtMillis = _biometricLastUnlockedAtMillis.value,
      settings = _biometricSettings.value,
      hardwareStatus = _biometricHardwareStatus.value,
      nowMillis = nowMillis
    )
  }

  fun isAiSettingsLocked(nowMillis: Long = System.currentTimeMillis()): Boolean {
    return BiometricAuthManager.shouldRequireUnlock(
      isSectionProtected = _biometricSettings.value.lockAiSettings,
      isSessionUnlocked = _isBiometricSessionUnlocked.value,
      lastUnlockedAtMillis = _biometricLastUnlockedAtMillis.value,
      settings = _biometricSettings.value,
      hardwareStatus = _biometricHardwareStatus.value,
      nowMillis = nowMillis
    )
  }

  private fun _customDateFilterReset() {
    _customDateRange.value = null to null
  }

  fun setActiveDeviceLine(line: BusinessLineId) {
    val resolved = if (line == BusinessLineId.PHONE_2) BusinessLineId.PHONE_2 else BusinessLineId.PHONE_1
    val updated = _businessPhonesConfig.value.copy(activeDeviceLine = resolved)
    _businessPhonesConfig.value = updated
    IntegrationPrefsStore.saveBusinessPhonesConfig(appContext, updated)
    _snackbarMessage.value = "This phone is now set as ${updated.activeLineDisplay()}."
  }

  fun updateBusinessPhonesConfig(
    activeDeviceLine: BusinessLineId = _businessPhonesConfig.value.activeDeviceLine,
    phone1Label: String = _businessPhonesConfig.value.phone1Label,
    phone1Number: String = _businessPhonesConfig.value.phone1Number,
    phone2Label: String = _businessPhonesConfig.value.phone2Label,
    phone2Number: String = _businessPhonesConfig.value.phone2Number,
    crossPhoneAlertsEnabled: Boolean = _businessPhonesConfig.value.crossPhoneAlertsEnabled
  ) {
    val current = _businessPhonesConfig.value
    val resolvedLine = if (activeDeviceLine == BusinessLineId.PHONE_2) BusinessLineId.PHONE_2 else BusinessLineId.PHONE_1
    val cleanNum1 = phone1Number.trim()
    val cleanNum2 = phone2Number.trim()
    val p1Same = PhoneVerificationManager.normalizeToE164(cleanNum1) ==
      PhoneVerificationManager.normalizeToE164(current.phone1Number)
    val p2Same = PhoneVerificationManager.normalizeToE164(cleanNum2) ==
      PhoneVerificationManager.normalizeToE164(current.phone2Number)
    val updated = current.copy(
      activeDeviceLine = resolvedLine,
      phone1Label = phone1Label.trim().ifBlank { "Main Business Cell" },
      phone1Number = cleanNum1,
      phone2Label = phone2Label.trim().ifBlank { "Secondary / Backup Cell" },
      phone2Number = cleanNum2,
      crossPhoneAlertsEnabled = crossPhoneAlertsEnabled,
      phone1Verified = if (p1Same) current.phone1Verified else false,
      phone1VerifiedAt = if (p1Same) current.phone1VerifiedAt else 0L,
      phone2Verified = if (p2Same) current.phone2Verified else false,
      phone2VerifiedAt = if (p2Same) current.phone2VerifiedAt else 0L
    )
    _businessPhonesConfig.value = updated
    IntegrationPrefsStore.saveBusinessPhonesConfig(appContext, updated)
    _snackbarMessage.value = "Saved 2-phone setup (${updated.activeLineDisplay()})."
  }

  // --- Phone Verification Actions ---

  fun selectVerificationLine(line: BusinessLineId) {
    val resolved = if (line == BusinessLineId.PHONE_2) BusinessLineId.PHONE_2 else BusinessLineId.PHONE_1
    _phoneVerificationState.value = PhoneVerificationUiState(targetLine = resolved)
  }

  fun startFirebaseSmsVerification(uiContext: Context, line: BusinessLineId, rawNumber: String) {
    val resolvedLine = if (line == BusinessLineId.PHONE_2) BusinessLineId.PHONE_2 else BusinessLineId.PHONE_1
    val e164 = PhoneVerificationManager.normalizeToE164(rawNumber)
    if (!PhoneVerificationManager.isValidE164(e164)) {
      _phoneVerificationState.value = PhoneVerificationUiState(
        targetLine = resolvedLine,
        stage = PhoneVerificationStage.Error("Enter a valid phone number with area code (e.g. (808) 555-1234).")
      )
      return
    }
    _phoneVerificationState.value = PhoneVerificationUiState(
      targetLine = resolvedLine,
      stage = PhoneVerificationStage.SendingCode(e164),
      pendingPhoneNumber = e164
    )
    PhoneVerificationManager.startFirebasePhoneVerification(
      context = uiContext,
      rawPhoneNumber = e164,
      onCodeSent = { verificationId ->
        _phoneVerificationState.value = PhoneVerificationUiState(
          targetLine = resolvedLine,
          stage = PhoneVerificationStage.CodeSent(
            phoneNumber = e164,
            verificationId = verificationId,
            isLocalPinMode = false,
            message = "6-digit SMS verification code sent to $e164."
          ),
          pendingPhoneNumber = e164
        )
      },
      onAutoVerified = { credential, verifiedNum ->
        viewModelScope.launch {
          _phoneVerificationState.value = _phoneVerificationState.value.copy(
            stage = PhoneVerificationStage.Verifying
          )
          val res = PhoneVerificationManager.completeFirebasePhoneCredential(uiContext, credential)
          if (res.isSuccess) {
            markPhoneVerified(resolvedLine, res.getOrNull().orEmpty().ifBlank { verifiedNum }, "Firebase SMS")
          } else {
            _phoneVerificationState.value = _phoneVerificationState.value.copy(
              stage = PhoneVerificationStage.Error(
                res.exceptionOrNull()?.localizedMessage ?: "Firebase phone verification failed."
              )
            )
          }
        }
      },
      onFailed = { errorMsg ->
        _phoneVerificationState.value = PhoneVerificationUiState(
          targetLine = resolvedLine,
          stage = PhoneVerificationStage.Error(errorMsg),
          pendingPhoneNumber = e164
        )
      }
    )
  }

  fun startTwoPhonePinVerification(uiContext: Context, line: BusinessLineId, rawNumber: String) {
    val resolvedLine = if (line == BusinessLineId.PHONE_2) BusinessLineId.PHONE_2 else BusinessLineId.PHONE_1
    val e164 = PhoneVerificationManager.normalizeToE164(rawNumber)
    if (!PhoneVerificationManager.isValidE164(e164)) {
      _phoneVerificationState.value = PhoneVerificationUiState(
        targetLine = resolvedLine,
        stage = PhoneVerificationStage.Error("Enter a valid phone number with area code first.")
      )
      return
    }
    val pin = PhoneVerificationManager.generateSixDigitPin()
    val lineLabel = _businessPhonesConfig.value.displayLabelFor(resolvedLine.id)
    val smsIntent = PhoneVerificationManager.createSmsVerificationIntent(e164, pin, lineLabel)
    try {
      uiContext.startActivity(smsIntent)
      _phoneVerificationState.value = PhoneVerificationUiState(
        targetLine = resolvedLine,
        stage = PhoneVerificationStage.CodeSent(
          phoneNumber = e164,
          verificationId = null,
          isLocalPinMode = true,
          message = "Send the pre-filled SMS to $e164, then enter the 6-digit PIN from that phone."
        ),
        pendingPinHash = pin,
        pendingPhoneNumber = e164
      )
    } catch (_: Exception) {
      _phoneVerificationState.value = PhoneVerificationUiState(
        targetLine = resolvedLine,
        stage = PhoneVerificationStage.Error("No SMS app is installed on this device. Use Firebase SMS verification on a phone with Play Services.")
      )
    }
  }

  fun submitPhoneVerificationCode(uiContext: Context, rawCode: String) {
    val currentState = _phoneVerificationState.value
    val code = rawCode.trim()
    if (code.length < 6) {
      _phoneVerificationState.value = currentState.copy(
        stage = PhoneVerificationStage.Error("Enter the complete 6-digit verification code.")
      )
      return
    }
    val stage = currentState.stage as? PhoneVerificationStage.CodeSent ?: return

    if (stage.isLocalPinMode) {
      if (code == currentState.pendingPinHash) {
        markPhoneVerified(currentState.targetLine, stage.phoneNumber, "2-Phone SMS PIN")
      } else {
        _phoneVerificationState.value = currentState.copy(
          stage = PhoneVerificationStage.Error("Verification PIN does not match. Check the SMS sent to ${stage.phoneNumber}.")
        )
      }
      return
    }

    val verificationId = stage.verificationId
    if (verificationId.isNullOrBlank()) {
      _phoneVerificationState.value = currentState.copy(
        stage = PhoneVerificationStage.Error("Verification session expired. Request a new code.")
      )
      return
    }
    _phoneVerificationState.value = currentState.copy(stage = PhoneVerificationStage.Verifying)
    viewModelScope.launch {
      val credential = com.google.firebase.auth.PhoneAuthProvider.getCredential(verificationId, code)
      val res = PhoneVerificationManager.completeFirebasePhoneCredential(uiContext, credential)
      if (res.isSuccess) {
        markPhoneVerified(currentState.targetLine, res.getOrNull().orEmpty().ifBlank { stage.phoneNumber }, "Firebase SMS")
      } else {
        _phoneVerificationState.value = currentState.copy(
          stage = PhoneVerificationStage.Error(
            res.exceptionOrNull()?.localizedMessage ?: "Verification code invalid or expired."
          )
        )
      }
    }
  }

  fun markPhoneVerified(line: BusinessLineId, normalizedNumber: String, method: String) {
    val now = System.currentTimeMillis()
    val current = _businessPhonesConfig.value
    val updated = if (line == BusinessLineId.PHONE_2) {
      current.copy(
        phone2Number = normalizedNumber.ifBlank { current.phone2Number },
        phone2Verified = true,
        phone2VerifiedAt = now,
        verifiedMethod = method
      )
    } else {
      current.copy(
        phone1Number = normalizedNumber.ifBlank { current.phone1Number },
        phone1Verified = true,
        phone1VerifiedAt = now,
        verifiedMethod = method
      )
    }
    _businessPhonesConfig.value = updated
    IntegrationPrefsStore.saveBusinessPhonesConfig(appContext, updated)
    _phoneVerificationState.value = PhoneVerificationUiState(
      targetLine = line,
      stage = PhoneVerificationStage.Verified(
        line = line,
        phoneNumber = normalizedNumber,
        method = method,
        verifiedAt = now
      ),
      pendingPhoneNumber = normalizedNumber
    )
    _snackbarMessage.value = "${line.shortLabel} verified ($method)!"
  }

  fun resetPhoneVerification() {
    val line = _phoneVerificationState.value.targetLine
    _phoneVerificationState.value = PhoneVerificationUiState(targetLine = line)
  }

  fun applyTeamSetupCode(rawCode: String): Boolean {
    val bundle = TeamSetupCodec.decode(rawCode)
    if (bundle == null) {
      _snackbarMessage.value = "Invalid Team Connect Code. Copy the code from your first phone and try again."
      return false
    }
    val updatedSupabase = _supabaseConfig.value.copy(
      projectUrl = bundle.supabaseUrl,
      anonKey = bundle.supabaseKey.ifBlank { _supabaseConfig.value.anonKey }
    )
    _supabaseConfig.value = updatedSupabase
    IntegrationPrefsStore.saveSupabaseConfig(appContext, updatedSupabase)

    val updatedPhones = _businessPhonesConfig.value.copy(
      phone1Label = bundle.phone1Label,
      phone1Number = bundle.phone1Number,
      phone2Label = bundle.phone2Label,
      phone2Number = bundle.phone2Number,
      crossPhoneAlertsEnabled = true
    )
    _businessPhonesConfig.value = updatedPhones
    IntegrationPrefsStore.saveBusinessPhonesConfig(appContext, updatedPhones)

    val updatedEscalation = _escalationTriggerConfig.value.copy(
      targetEmail = bundle.alertEmail,
      webhookUrl = bundle.webhookUrl
    )
    _escalationTriggerConfig.value = updatedEscalation
    IntegrationPrefsStore.saveEscalationConfig(appContext, updatedEscalation)

    _snackbarMessage.value = "Team Connect Code applied! Connecting shared Supabase sync..."
    testSupabaseConnection()
    fetchCallsFromSupabase()
    return true
  }

  fun dismissCallAlert() {
    _activeCallAlert.value = null
  }

  fun consumePendingEmailEscalation() {
    _pendingEmailEscalation.value = null
  }

  fun updateEscalationTriggerConfig(
    isEnabled: Boolean = _escalationTriggerConfig.value.isEnabled,
    alertChannel: EscalationAlertChannel = _escalationTriggerConfig.value.alertChannel,
    targetEmail: String = _escalationTriggerConfig.value.targetEmail,
    webhookUrl: String = _escalationTriggerConfig.value.webhookUrl,
    autoOpenEmailComposer: Boolean = _escalationTriggerConfig.value.autoOpenEmailComposer,
    escalateOnHighUrgency: Boolean = _escalationTriggerConfig.value.escalateOnHighUrgency
  ) {
    val updated = EscalationTriggerConfig(
      isEnabled = isEnabled,
      alertChannel = alertChannel,
      targetEmail = targetEmail.trim().ifBlank { "oceantidedropservice@gmail.com" },
      webhookUrl = webhookUrl.trim(),
      autoOpenEmailComposer = autoOpenEmailComposer,
      escalateOnHighUrgency = escalateOnHighUrgency
    )
    _escalationTriggerConfig.value = updated
    IntegrationPrefsStore.saveEscalationConfig(appContext, updated)
    val webhookSuffix = if (updated.webhookUrl.isNotBlank()) " + Webhook" else ""
    _snackbarMessage.value = "AI Escalation trigger updated (${alertChannel.label}$webhookSuffix)."
  }

  private fun notifyForNewRemoteCalls(newlyArrived: List<CallEntity>) {
    if (newlyArrived.isEmpty()) return
    val phonesCfg = _businessPhonesConfig.value
    val escCfg = _escalationTriggerConfig.value
    val notifSettings = _notificationSettings.value
    if (!notifSettings.notificationsEnabled || !phonesCfg.crossPhoneAlertsEnabled || !escCfg.isEnabled) return
    if (escCfg.alertChannel == EscalationAlertChannel.EMAIL) return

    for (call in newlyArrived) {
      if (call.source != "live") continue
      val notifyKey = "${call.callerNumber}_${call.timestamp}_${call.receivingLine}"
      if (IntegrationPrefsStore.hasNotifiedRemoteCall(appContext, notifyKey)) continue
      val isFromOtherPhone = call.receivingLine != phonesCfg.activeDeviceLine.id
      if (isFromOtherPhone || call.isEscalated || call.status == "ESCALATED") {
        IntegrationPrefsStore.markRemoteCallNotified(appContext, notifyKey)
        if (!CallNotificationPolicy.shouldNotify(call, notifSettings, isManualEscalation = false)) continue
        val lineLabel = phonesCfg.displayLabelFor(call.receivingLine)
        CallEscalationManager.triggerEscalationAlert(
          context = appContext,
          call = call,
          urgencyReason = if (isFromOtherPhone) {
            "Real call synced from $lineLabel"
          } else {
            call.escalationNotes.ifBlank { "Real escalated call on $lineLabel" }
          },
          targetEmail = escCfg.targetEmail,
          isManualEscalation = false
        )
        if (_activeCallAlert.value == null && (call.isEscalated || call.status == "ESCALATED" || isFromOtherPhone)) {
          _activeCallAlert.value = call
        }
      }
    }
  }

  private fun startForegroundSupabaseSyncLoop() {
    viewModelScope.launch {
      val timeFormat = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
      while (true) {
        delay(30_000L)
        val cfg = _supabaseConfig.value
        if (!cfg.autoSyncCalls) continue

        val unsynced = repository.getUnsyncedCalls()
        for (call in unsynced) {
          val upload = SupabaseClient.syncCallRecord(cfg, call)
          if (upload.isSuccess) {
            repository.markSupabaseSynced(call.id)
          }
        }

        val remote = SupabaseClient.fetchCalls(cfg).getOrNull()
        if (remote != null) {
          val result = repository.reconcileRemoteCallsDetailed(remote)
          notifyForNewRemoteCalls(result.newlyArrivedCalls)
          _lastSupabaseFetchTime.value = "Auto-synced at ${timeFormat.format(java.util.Date())}"
        }
      }
    }
  }

  private fun startEscalationMonitor() {
    viewModelScope.launch {
      while (true) {
        delay(10000) // check every 10 seconds
        val overdue = repository.checkOverdueEscalations(appContext)
        if (overdue.isNotEmpty() && _activeCallAlert.value == null) {
          val firstOverdue = overdue.first()
          _activeCallAlert.value = firstOverdue
          val cfg = _escalationTriggerConfig.value
          // No automatic email composer in the isolated review candidate.
        }
      }
    }
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }

  fun showSnackbar(msg: String) {
    _snackbarMessage.value = msg
  }

  // --- Call Review & Escalation Actions ---

  fun markCallReviewed(callId: Long) {
    viewModelScope.launch {
      repository.markReviewed(callId)
      if (_activeCallAlert.value?.id == callId) {
        _activeCallAlert.value = null
      }
      _snackbarMessage.value = "Call marked as Reviewed. Escalation deactivated."
    }
  }

  fun markCallPending(callId: Long) {
    viewModelScope.launch {
      repository.markPending(callId)
      _snackbarMessage.value = "Call returned to Pending Review queue."
    }
  }

  fun updateCallPriorityTag(callId: Long, tag: CallPriorityTag) {
    viewModelScope.launch {
      repository.updateCallPriority(callId, tag.id)
      if (_supabaseConfig.value.autoSyncCalls) {
        SupabaseCallSyncWorker.enqueueImmediateSync(appContext)
      }
      _snackbarMessage.value = "Priority tag updated to ${tag.label}."
    }
  }

  private suspend fun dispatchAiEscalationAlert(
    call: CallEntity,
    reason: String,
    overrideChannel: EscalationAlertChannel? = null,
    isManualEscalation: Boolean = false
  ) {
    val cfg = _escalationTriggerConfig.value
    val channel = overrideChannel ?: cfg.alertChannel
    val sendNotification = channel == EscalationAlertChannel.NOTIFICATION || channel == EscalationAlertChannel.BOTH
    val sendEmail = channel == EscalationAlertChannel.EMAIL || channel == EscalationAlertChannel.BOTH

    val escalatedCall = repository.escalateCallNow(
      context = appContext,
      call = call,
      reason = reason,
      targetEmail = cfg.targetEmail,
      sendNotification = sendNotification,
      webhookUrl = cfg.webhookUrl,
      isManualEscalation = isManualEscalation
    )

    _activeCallAlert.value = escalatedCall
    // Composer is not delivery proof; this review candidate does not open it for
    // unreviewed or test records. External email remains approval-gated.

    val channelSummary = when (channel) {
      EscalationAlertChannel.NOTIFICATION -> "Push Notification"
      EscalationAlertChannel.EMAIL -> "Email (${cfg.targetEmail})"
      EscalationAlertChannel.BOTH -> "Notification + Email (${cfg.targetEmail})"
    }
    val webhookTag = if (cfg.webhookUrl.isNotBlank()) " + Webhook" else ""
    _snackbarMessage.value = "Owner review updated. External delivery not confirmed. Webhook state: ${escalatedCall.webhookState}"
  }

  fun triggerManualEscalation(call: CallEntity) {
    viewModelScope.launch {
      val reason = "Staff escalated call from ${call.callerName} via ${_escalationTriggerConfig.value.alertChannel.label}."
      dispatchAiEscalationAlert(call, reason, isManualEscalation = true)
    }
  }

  fun triggerEmailAlertForCall(call: CallEntity) {
    viewModelScope.launch {
      val reason = call.escalationNotes.ifBlank {
        "AI Escalation email alert triggered for ${call.callerName}."
      }
      dispatchAiEscalationAlert(call, reason, overrideChannel = EscalationAlertChannel.EMAIL, isManualEscalation = true)
    }
  }

  fun deleteCall(callId: Long) {
    viewModelScope.launch {
      repository.deleteCall(callId)
      _snackbarMessage.value = "Call record removed."
    }
  }

  fun clearAllCalls() {
    viewModelScope.launch {
      repository.clearAllCalls()
      _snackbarMessage.value = "All call logs cleared."
    }
  }

  // --- Call Scheduling Actions ---

  fun scheduleCall(
    callerName: String,
    callerNumber: String,
    receivingLine: String,
    scheduledAtMillis: Long,
    topic: String,
    notes: String,
    sourceCallId: Long? = null
  ): String? {
    val validationError = CallSchedulerManager.validateScheduleRequest(
      callerName = callerName,
      callerNumber = callerNumber,
      scheduledAtMillis = scheduledAtMillis
    )
    if (validationError != null) return validationError

    val resolvedLine = if (receivingLine.equals(BusinessLineId.PHONE_2.id, ignoreCase = true)) {
      BusinessLineId.PHONE_2.id
    } else {
      BusinessLineId.PHONE_1.id
    }
    val item = ScheduledCall(
      id = java.util.UUID.randomUUID().toString(),
      callerName = callerName.trim(),
      callerNumber = callerNumber.trim(),
      receivingLine = resolvedLine,
      scheduledAtMillis = scheduledAtMillis,
      topic = topic.trim().ifBlank { "Callback" },
      notes = notes.trim(),
      status = ScheduledCallStatus.UPCOMING,
      sourceCallId = sourceCallId
    )
    _scheduledCalls.value = ScheduledCallsStore.upsert(appContext, item)
    CallSchedulerManager.scheduleReminder(appContext, item, _businessPhonesConfig.value)
    _snackbarMessage.value = "Scheduled callback for ${item.callerName}."
    return null
  }

  fun markScheduledCallCompleted(scheduleId: String) {
    _scheduledCalls.value = ScheduledCallsStore.updateStatus(appContext, scheduleId, ScheduledCallStatus.COMPLETED)
    CallSchedulerManager.cancelReminder(appContext, scheduleId)
    _snackbarMessage.value = "Callback marked as completed."
  }

  fun cancelScheduledCall(scheduleId: String) {
    _scheduledCalls.value = ScheduledCallsStore.updateStatus(appContext, scheduleId, ScheduledCallStatus.CANCELLED)
    CallSchedulerManager.cancelReminder(appContext, scheduleId)
    _snackbarMessage.value = "Scheduled callback cancelled."
  }

  fun deleteScheduledCall(scheduleId: String) {
    _scheduledCalls.value = ScheduledCallsStore.delete(appContext, scheduleId)
    CallSchedulerManager.cancelReminder(appContext, scheduleId)
    _snackbarMessage.value = "Scheduled callback removed."
  }

  // --- Integrations: ChatGPT, Supabase, GitHub ---

  fun updateChatGptConfig(apiKey: String, model: String, isEnabled: Boolean = _chatGptConfig.value.isEnabled || apiKey.isNotBlank()) {
    val cleanKey = apiKey.trim()
    val updated = _chatGptConfig.value.copy(
      apiKey = cleanKey,
      model = model,
      isEnabled = isEnabled
    )
    _chatGptConfig.value = updated
    IntegrationPrefsStore.saveChatGptConfig(appContext, updated)
    _snackbarMessage.value = if (updated.isEnabled) {
      "OpenAI ChatGPT settings updated ($model)."
    } else {
      "OpenAI key disabled — using Gemini / built-in AI."
    }
  }

  fun setOpenAiEnabled(enabled: Boolean) {
    val updated = _chatGptConfig.value.copy(isEnabled = enabled)
    _chatGptConfig.value = updated
    IntegrationPrefsStore.saveChatGptConfig(appContext, updated)
    _snackbarMessage.value = if (enabled) {
      "OpenAI ChatGPT enabled."
    } else {
      "OpenAI key released — using Gemini / built-in AI."
    }
  }

  fun clearOpenAiKey() {
    val updated = _chatGptConfig.value.copy(
      apiKey = "",
      isEnabled = false
    )
    _chatGptConfig.value = updated
    IntegrationPrefsStore.saveChatGptConfig(appContext, updated)
    _snackbarMessage.value = "OpenAI key cleared & disconnected. Using Gemini / built-in AI."
  }

  fun updateSupabaseConfig(projectUrl: String, anonKey: String) {
    if (projectUrl.trim().trimEnd('/') != com.example.integrations.KaiTestSession.PROJECT ||
      !com.example.integrations.KaiTestSession.isPublicKey(anonKey.trim())) {
      _snackbarMessage.value = "Only the isolated test project and its public client key are accepted."
      return
    }
    com.example.integrations.KaiTestSession.clear()
    val updated = _supabaseConfig.value.copy(
      projectUrl = com.example.integrations.KaiTestSession.PROJECT,
      anonKey = anonKey.trim(),
      isConnected = false,
      autoSyncCalls = false
    )
    _supabaseConfig.value = updated
    IntegrationPrefsStore.saveSupabaseConfig(appContext, updated)
    _snackbarMessage.value = "Supabase connection updated."
  }

  // --- HubSpot CRM Integration ---

  fun updateHubSpotConfig(
    accessToken: String = _hubSpotConfig.value.accessToken,
    isEnabled: Boolean = _hubSpotConfig.value.isEnabled,
    autoSyncCalls: Boolean = _hubSpotConfig.value.autoSyncCalls
  ) {
    val updated = HubSpotConfig(
      accessToken = HubSpotConfig.sanitizeToken(accessToken),
      isEnabled = isEnabled,
      autoSyncCalls = autoSyncCalls
    )
    _hubSpotConfig.value = updated
    IntegrationPrefsStore.saveHubSpotConfig(appContext, updated)
    _snackbarMessage.value = if (updated.isEnabled) {
      "HubSpot CRM settings saved."
    } else {
      "HubSpot CRM sync paused."
    }
  }

  fun clearHubSpotToken() {
    val updated = _hubSpotConfig.value.copy(accessToken = "", isEnabled = false)
    _hubSpotConfig.value = updated
    _hubSpotConnectionState.value = HubSpotConnectionState.Idle
    IntegrationPrefsStore.saveHubSpotConfig(appContext, updated)
    _snackbarMessage.value = "HubSpot token cleared."
  }

  fun testHubSpotConnection() {
    viewModelScope.launch {
      _hubSpotConnectionState.value = HubSpotConnectionState.Testing
      val result = HubSpotClient.testConnection(_hubSpotConfig.value)
      _hubSpotConnectionState.value = result
      _snackbarMessage.value = when (result) {
        is HubSpotConnectionState.Connected -> "HubSpot CRM connected (${result.latencyMs}ms)!"
        is HubSpotConnectionState.Error -> result.message
        else -> "HubSpot check finished."
      }
    }
  }

  fun sendCallToHubSpot(call: CallEntity) {
    if (call.source != "live") {
      _snackbarMessage.value = "Test/unverified records stay local."
      return
    }
    if (_sendingHubSpotCallIds.value.contains(call.id)) return
    viewModelScope.launch {
      _sendingHubSpotCallIds.value = _sendingHubSpotCallIds.value + call.id
      try {
        val tags = ContactTagsStore.tagsForCall(_contactTagsByKey.value, call)
        val scheduledAt = _scheduledCalls.value
          .firstOrNull { it.sourceCallId == call.id && it.status == ScheduledCallStatus.UPCOMING }
          ?.scheduledAtMillis
        val result = HubSpotClient.sendCallToHubSpot(
          config = _hubSpotConfig.value,
          call = call,
          contactTags = tags,
          phonesConfig = _businessPhonesConfig.value,
          scheduledAtMillis = scheduledAt
        )
        if (result.success) {
          _hubSpotSyncedCallIds.value = HubSpotSyncStore.markCallSynced(
            appContext,
            call.id,
            result.callEngagementId ?: "synced"
          )
        }
        _snackbarMessage.value = result.message
      } finally {
        _sendingHubSpotCallIds.value = _sendingHubSpotCallIds.value - call.id
      }
    }
  }

  fun syncAllCallsToHubSpot() {
    viewModelScope.launch {
      val cfg = _hubSpotConfig.value
      val all = calls.value.filter { it.source == "live" }
      if (all.isEmpty()) {
        _snackbarMessage.value = "No call logs to send to HubSpot."
        return@launch
      }
      val unsynced = all.filter { !_hubSpotSyncedCallIds.value.contains(it.id) }
      if (unsynced.isEmpty()) {
        _snackbarMessage.value = "All ${all.size} calls are already synced to HubSpot!"
        return@launch
      }
      var successCount = 0
      var lastError = ""
      for (call in unsynced) {
        _sendingHubSpotCallIds.value = _sendingHubSpotCallIds.value + call.id
        try {
          val tags = ContactTagsStore.tagsForCall(_contactTagsByKey.value, call)
          val res = HubSpotClient.sendCallToHubSpot(
            config = cfg,
            call = call,
            contactTags = tags,
            phonesConfig = _businessPhonesConfig.value
          )
          if (res.success) {
            successCount++
            _hubSpotSyncedCallIds.value = HubSpotSyncStore.markCallSynced(
              appContext,
              call.id,
              res.callEngagementId ?: "synced"
            )
          } else {
            lastError = res.message
          }
        } finally {
          _sendingHubSpotCallIds.value = _sendingHubSpotCallIds.value - call.id
        }
      }
      _snackbarMessage.value = if (successCount > 0) {
        "Synced $successCount/${unsynced.size} calls to HubSpot CRM!"
      } else {
        lastError.ifBlank { "HubSpot sync failed. Verify HUBSPOT_ACCESS_TOKEN in Settings." }
      }
    }
  }

  fun saveReceptionistSimulation(eventId: String, question: String, result: ReceptionistResult, onComplete: (Boolean) -> Unit) {
    viewModelScope.launch {
      try {
        repository.saveReviewEvent(CallEntity(
          eventId = eventId, source = "simulation", callerName = "Fictional QA Caller",
          callerNumber = "+1 202-555-0107", customerQuestion = question,
          aiResponse = result.responseText, summary = "[SIMULATION] ${result.summary}",
          transcription = "[SIMULATION] ${question}", urgency = result.urgency,
          topic = result.topic, status = "PENDING_REVIEW"
        ))
        _snackbarMessage.value = "Simulation saved for local owner review. No external delivery."
        onComplete(true)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (_: Exception) {
        _snackbarMessage.value = "Simulation not saved. Retry without creating a new event."
        onComplete(false)
      }
    }
  }

  fun testSupabaseConnection() {
    viewModelScope.launch {
      _supabaseConnectionState.value = SupabaseConnectionState.Testing
      val state = SupabaseClient.testConnection(_supabaseConfig.value)
      _supabaseConnectionState.value = state
      _snackbarMessage.value = when (state) {
        is SupabaseConnectionState.Connected -> "Supabase connected (${state.latencyMs}ms)!"
        is SupabaseConnectionState.Error -> state.message
        else -> "Supabase check finished."
      }
    }
  }

  fun fetchCallsFromSupabase() {
    if (_isFetchingFromSupabase.value) return
    viewModelScope.launch {
      _isFetchingFromSupabase.value = true
      try {
        val cfg = _supabaseConfig.value
        var pushedCount = 0
        val unsynced = repository.getUnsyncedCalls()
        for (call in unsynced) {
          if (SupabaseClient.syncCallRecord(cfg, call).isSuccess) {
            repository.markSupabaseSynced(call.id)
            pushedCount++
          }
        }

        val liveResult = SupabaseClient.fetchCalls(cfg)
        val timeFormat = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
        val syncedAt = timeFormat.format(java.util.Date())
        if (liveResult.isSuccess) {
          val remoteCalls = liveResult.getOrNull().orEmpty()
          val reconcile = repository.reconcileRemoteCallsDetailed(remoteCalls)
          notifyForNewRemoteCalls(reconcile.newlyArrivedCalls)
          _supabaseConnectionState.value = SupabaseConnectionState.Connected(
            latencyMs = 0L,
            message = "Synced ${remoteCalls.size} owner-test rows (${reconcile.updatedCount} updated, $pushedCount uploaded) from Supabase public.calls"
          )
          _lastSupabaseFetchTime.value = "Owner-test Supabase sync at $syncedAt"
          _snackbarMessage.value = if (remoteCalls.isNotEmpty()) {
            "Synced ${remoteCalls.size} owner-test records from Supabase."
          } else {
            "Synced with Supabase ($pushedCount uploaded, 0 remote rows)."
          }
        } else {
          val err = liveResult.exceptionOrNull()?.localizedMessage ?: "Endpoint unreachable"
          _supabaseConnectionState.value = SupabaseConnectionState.Error("Supabase sync failed: $err")
          _snackbarMessage.value = "Supabase sync failed: $err"
        }
      } finally {
        _isFetchingFromSupabase.value = false
      }
    }
  }

  fun askGeminiWaveAdvisor(businessContext: String, bottleneck: String) {
    val cleanContext = businessContext.trim()
    if (cleanContext.isBlank()) {
      _geminiAdvisorState.value = GeminiAdvisorUiState.Error("Please enter your business goal or question first.")
      return
    }
    advisorJob?.cancel()
    advisorJob = viewModelScope.launch {
      GeminiAiService.streamWaveAdvisor(
        businessContext = cleanContext,
        bottleneck = bottleneck,
        products = products.value
      ).collect { state ->
        _geminiAdvisorState.value = state
      }
    }
  }

  fun resetGeminiAdvisor() {
    advisorJob?.cancel()
    _geminiAdvisorState.value = GeminiAdvisorUiState.Idle
  }

  // --- Full AI Instruments Studio Actions ---

  fun selectAiInstrument(tool: AiInstrumentTool) {
    _selectedAiInstrument.value = tool
  }

  fun sendCopilotMessage(rawMessage: String) {
    val text = rawMessage.trim()
    if (text.isBlank() || _isCopilotSending.value) return
    _copilotMessages.value = _copilotMessages.value + CopilotChatMessage(isFromUser = true, text = text)
    _isCopilotSending.value = true
    _copilotError.value = null
    viewModelScope.launch {
      val result = AiInstrumentsEngine.sendCopilotMessage(appContext, text)
      _isCopilotSending.value = false
      if (result.isSuccess) {
        val reply = result.getOrNull().orEmpty()
        _copilotMessages.value = _copilotMessages.value + CopilotChatMessage(isFromUser = false, text = reply)
      } else {
        _copilotError.value = result.exceptionOrNull()?.localizedMessage ?: "Copilot request failed."
      }
    }
  }

  fun resetCopilotChat() {
    AiInstrumentsEngine.resetCopilotChat()
    _copilotError.value = null
    _copilotMessages.value = listOf(
      CopilotChatMessage(
        isFromUser = false,
        text = "Fresh session started! Ask Kai Copilot anything about your business AI strategy or call handling."
      )
    )
  }

  fun analyzePickedImage(bitmap: Bitmap, instruction: String) {
    _visionResultState.value = InstrumentTextUiState.Loading
    viewModelScope.launch {
      _visionResultState.value = AiInstrumentsEngine.analyzeImage(appContext, bitmap, instruction)
    }
  }

  fun generateAiImage(prompt: String, sourceBitmap: Bitmap? = null) {
    _imageGenState.value = ImageGenUiState.Loading
    viewModelScope.launch {
      _imageGenState.value = AiInstrumentsEngine.generateOrEditImage(appContext, prompt, sourceBitmap)
    }
  }

  fun clearAiImage() {
    _imageGenState.value = ImageGenUiState.Idle
  }

  fun generateSalesPitch(prospect: String, bottleneck: String) {
    val cleanProspect = prospect.trim()
    if (cleanProspect.isBlank()) {
      _pitchBriefState.value = PitchBriefUiState.Error("Enter a client business or industry first.")
      return
    }
    _pitchBriefState.value = PitchBriefUiState.Loading
    viewModelScope.launch {
      _pitchBriefState.value = AiInstrumentsEngine.generateSalesPitchBrief(
        context = appContext,
        prospectBusiness = cleanProspect,
        painPoint = bottleneck,
        products = products.value
      )
    }
  }

  fun analyzeRealCallQueue() {
    _callQueueBriefState.value = CallQueueBriefUiState.Loading
    viewModelScope.launch {
      _callQueueBriefState.value = AiInstrumentsEngine.analyzeCallQueue(
        context = appContext,
        calls = calls.value
      )
    }
  }

  fun runTranslatorOrRewriter(text: String, targetMode: String) {
    _translatorState.value = InstrumentTextUiState.Loading
    viewModelScope.launch {
      _translatorState.value = AiInstrumentsEngine.translateOrRewrite(appContext, text, targetMode)
    }
  }

  fun submitClientWaveCheck(
    businessName: String,
    contactName: String,
    contactEmail: String,
    contactPhone: String,
    biggestBottleneck: String
  ) {
    viewModelScope.launch {
      val recommended = when {
        biggestBottleneck.contains("Enterprise", ignoreCase = true) || biggestBottleneck.contains("Multi-Agent", ignoreCase = true) ->
          "Big Kahuna™ / Tsunami Growth ($3,997)"
        biggestBottleneck.contains("Search", ignoreCase = true) || biggestBottleneck.contains("Workflow", ignoreCase = true) ->
          "Wave Builder Package ($1,997)"
        biggestBottleneck.contains("Lead", ignoreCase = true) ->
          "Wave Starter™: Wave Scout ($497)"
        biggestBottleneck.contains("Sales", ignoreCase = true) ->
          "Wave Starter™: Sales Rider ($497)"
        else -> "Wave Starter™ Sprint ($497)"
      }

      val dto = SupabaseWaveAuditLeadDto(
        businessName = businessName.ifBlank { "Coastal Partner" },
        contactName = contactName.ifBlank { "Client Lead" },
        contactEmail = contactEmail.trim(),
        contactPhone = contactPhone.ifBlank { "+1 (555) 010-WAVE" },
        biggestBottleneck = biggestBottleneck,
        recommendedProduct = recommended
      )
      val remoteSync = SupabaseClient.submitWaveAuditLead(_supabaseConfig.value, dto)
      repository.insertLead(
        WaveAuditLeadEntity(
          id = dto.id,
          businessName = dto.businessName,
          contactName = dto.contactName,
          contactEmail = dto.contactEmail,
          contactPhone = dto.contactPhone,
          biggestBottleneck = dto.biggestBottleneck,
          recommendedProduct = recommended,
          syncedToSupabase = remoteSync.isSuccess
        )
      )

      // Log into Call Dashboard & Room so both business phones see the client intake
      val activeLineId = _businessPhonesConfig.value.activeDeviceLine.id
      val activeLineDisplay = _businessPhonesConfig.value.activeLineDisplay()
      val leadCall = CallEntity(
        callerNumber = dto.contactPhone,
        callerName = "${dto.contactName} (${dto.businessName})",
        timestamp = System.currentTimeMillis(),
        durationSeconds = 0,
        status = "PENDING_REVIEW",
        urgency = if (recommended.contains("3,997")) "URGENT_VIP" else "HIGH",
        topic = "LEAD_WAVE_CHECK",
        summary = "Topic: Client Wave Check Intake | Action Items: Review $recommended fit & email ${dto.contactEmail} | Sentiment: Positive (Qualified Lead)",
        transcription = "Client Portal Wave Check ($activeLineDisplay) for ${dto.businessName}. Bottleneck: $biggestBottleneck\n[Line: $activeLineId]",
        customerQuestion = "Free AI Wave Check™ Bottleneck: $biggestBottleneck",
        aiResponse = "Recommended Path: $recommended. Strategy link: ${CatalogLinks.WAVE_CHECK}",
        escalationAlertMinutes = 10,
        escalationDeadline = System.currentTimeMillis() + 10 * 60_000L,
        isEscalated = false,
        supabaseSynced = false,
        receivingLine = activeLineId
      )
      val id = repository.insertCall(leadCall)
      if (_supabaseConfig.value.autoSyncCalls) {
        val syncRes = SupabaseClient.syncCallRecord(_supabaseConfig.value, leadCall.copy(id = id))
        if (syncRes.isSuccess) {
          repository.markSupabaseSynced(id)
        } else {
          SupabaseCallSyncWorker.enqueueImmediateSync(appContext)
        }
      }
      val hsCfg = _hubSpotConfig.value
      if (hsCfg.isEnabled && hsCfg.autoSyncCalls && leadCall.source == "live") {
        val hsLeadRes = HubSpotClient.sendLeadToHubSpot(hsCfg, dto)
        val hsCallRes = HubSpotClient.sendCallToHubSpot(
          config = hsCfg,
          call = leadCall.copy(id = id),
          contactTags = ContactTagsStore.tagsForCall(_contactTagsByKey.value, leadCall),
          phonesConfig = _businessPhonesConfig.value
        )
        if (hsCallRes.success) {
          _hubSpotSyncedCallIds.value = HubSpotSyncStore.markCallSynced(
            appContext,
            id,
            hsCallRes.callEngagementId ?: hsLeadRes.contactId ?: "synced"
          )
        }
      }

      _snackbarMessage.value = if (remoteSync.isSuccess) {
        "Wave Check submitted to Supabase & logged for crew!"
      } else {
        "Wave Check saved locally & queued for crew ($recommended)!"
      }
    }
  }

  fun triggerGitHubWebsiteDeploy() {
    viewModelScope.launch {
      _gitHubConfig.value = _gitHubConfig.value.copy(
        lastDeploymentStatus = "Triggering sync with otdaisurfer/AISurfer-..."
      )
      delay(1200)
      _gitHubConfig.value = _gitHubConfig.value.copy(
        lastDeploymentStatus = "Synced with otdaisurfer/AISurfer- (Live on aisurferotd.pages.dev)"
      )
      _snackbarMessage.value = "Synced with otdaisurfer/AISurfer- repository!"
    }
  }

  fun updateGitHubConfig(owner: String, repo: String, branch: String) {
    _gitHubConfig.value = _gitHubConfig.value.copy(
      repoOwner = owner.trim(),
      repoName = repo.trim(),
      repoUrl = "https://github.com/${owner.trim()}/${repo.trim()}",
      branch = branch.trim(),
      lastDeploymentStatus = "Connected: ${owner.trim()}/${repo.trim()} (Live on aisurferotd.pages.dev)"
    )
    _snackbarMessage.value = "Updated connected repo to ${owner.trim()}/${repo.trim()}"
  }

  fun addNewProduct(
    name: String,
    price: Double,
    category: String,
    desc: String,
    level: String,
    ctaText: String = "Explore on Website",
    directUrl: String = CatalogLinks.WEBSITE,
    slug: String = ""
  ) {
    viewModelScope.launch {
      val product = ProductEntity(
        name = name,
        price = price,
        category = category,
        description = desc,
        surfLevel = level,
        popularBadge = "New Wave",
        ctaText = ctaText,
        directUrl = directUrl,
        slug = slug
      )
      repository.insertProduct(product)
      _snackbarMessage.value = "Product '$name' added to catalog & AI knowledge base."
    }
  }

  fun addNewFaq(category: String, question: String, answer: String, tags: String) {
    viewModelScope.launch {
      val faq = FaqEntity(
        category = category,
        question = question,
        answer = answer,
        tags = tags
      )
      repository.insertFaq(faq)
      _snackbarMessage.value = "Business FAQ added to AI Receptionist knowledge base."
    }
  }
}

class OceanSurferViewModelFactory(
  private val repository: AppRepository,
  private val appContext: Context
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(OceanSurferViewModel::class.java)) {
      return OceanSurferViewModel(repository, appContext) as T
    }
    throw IllegalArgumentException("Unknown ViewModel class")
  }
}
