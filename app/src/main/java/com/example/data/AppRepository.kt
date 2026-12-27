package com.example.data

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.CallEntity
import com.example.data.local.FaqEntity
import com.example.data.local.ProductEntity
import com.example.data.local.WaveAuditLeadEntity
import com.example.integrations.IntegrationPrefsStore
import com.example.integrations.SupabaseCallSyncWorker
import com.example.telephony.CallEscalationManager
import com.example.telephony.EscalationWebhookDispatcher
import kotlinx.coroutines.flow.Flow

class AppRepository(private val database: AppDatabase) {

  private val callDao = database.callDao()
  private val productDao = database.productDao()
  private val faqDao = database.faqDao()
  private val waveAuditLeadDao = database.waveAuditLeadDao()

  val allCalls: Flow<List<CallEntity>> = callDao.getAllCalls()
  val latestCalls: Flow<List<CallEntity>> = callDao.getLatestCalls()
  val pendingCalls: Flow<List<CallEntity>> = callDao.getPendingCalls()

  fun observeLatestCalls(limit: Int = 25): Flow<List<CallEntity>> = callDao.getLatestCalls(limit)
  val allProducts: Flow<List<ProductEntity>> = productDao.getAllProducts()
  val allFaqs: Flow<List<FaqEntity>> = faqDao.getAllFaqs()
  val allLeads: Flow<List<WaveAuditLeadEntity>> = waveAuditLeadDao.getAllLeads()

  suspend fun insertCall(call: CallEntity): Long {
    return callDao.insertCall(call)
  }

  suspend fun saveReviewEvent(call: CallEntity): CallEntity {
    require(call.source == "simulation" || call.source == "owner-test")
    callDao.insertReviewEvent(call)
    val stored = requireNotNull(callDao.getCallByEventId(call.eventId))
    require(stored.source == call.source && stored.customerQuestion == call.customerQuestion &&
      stored.callerNumber == call.callerNumber) { "Event ID already used with different input" }
    return stored
  }

  suspend fun insertCalls(calls: List<CallEntity>) {
    callDao.insertCalls(calls)
  }

  suspend fun getUnsyncedCalls(): List<CallEntity> {
    return callDao.getUnsyncedCalls()
  }

  suspend fun markSupabaseSynced(callId: Long) {
    callDao.markSupabaseSynced(callId)
  }

  data class RemoteSyncReconcileResult(
    val updatedCount: Int,
    val newlyArrivedCalls: List<CallEntity>
  )

  suspend fun reconcileRemoteCalls(remoteCalls: List<CallEntity>): Int {
    return reconcileRemoteCallsDetailed(remoteCalls).updatedCount
  }

  suspend fun reconcileRemoteCallsDetailed(remoteCalls: List<CallEntity>): RemoteSyncReconcileResult {
    if (remoteCalls.isEmpty()) return RemoteSyncReconcileResult(0, emptyList())
    val localCalls = callDao.getAllCallsSnapshot()
    var updated = 0
    val newlyArrived = mutableListOf<CallEntity>()
    for (remote in remoteCalls) {
      if (remote.source != "owner-test" || remote.eventId.isBlank()) continue
      val match = localCalls.firstOrNull { local ->
        local.source == "owner-test" && local.eventId == remote.eventId
      }
      if (match != null) {
        if (match.status != remote.status || !match.supabaseSynced || match.isEscalated != remote.isEscalated || match.receivingLine != remote.receivingLine) {
          callDao.updateRemoteReviewFields(
            match.id, remote.status, remote.isEscalated,
            remote.escalationNotes.ifBlank { match.escalationNotes },
            remote.receivingLine.ifBlank { match.receivingLine }
          )
          updated++
        }
      } else {
        val insertedId = callDao.insertReviewEvent(remote.copy(id = 0L, supabaseSynced = true))
        if (insertedId != -1L) {
          newlyArrived.add(remote.copy(id = insertedId, supabaseSynced = true))
          updated++
        }
      }
    }
    return RemoteSyncReconcileResult(updated, newlyArrived)
  }

  suspend fun insertLead(lead: WaveAuditLeadEntity) {
    waveAuditLeadDao.insertLead(lead)
  }

  suspend fun findReturningCallerContext(phoneNumber: String): ReturningCallerContext {
    val calls = callDao.getAllCallsSnapshot().filter { it.source == "live" }
    val leads = waveAuditLeadDao.getAllLeadsSnapshot()
    return ReturningCallerMatcher.match(phoneNumber, calls, leads)
  }

  suspend fun getCallCount(): Int {
    return callDao.getCallCount()
  }

  suspend fun markReviewed(callId: Long) {
    callDao.markReviewed(callId)
  }

  suspend fun markPending(callId: Long) {
    callDao.markPending(callId)
  }

  suspend fun updateCallPriority(callId: Long, urgency: String) {
    callDao.updateCallPriority(callId, urgency)
  }

  suspend fun deleteCall(callId: Long) {
    callDao.deleteCall(callId)
  }

  suspend fun clearAllCalls() {
    callDao.clearAllCalls()
  }

  suspend fun escalateCallNow(
    context: Context,
    call: CallEntity,
    reason: String = "Manual crew escalation or overdue trigger",
    targetEmail: String = CallEscalationManager.TARGET_CREW_EMAIL,
    sendNotification: Boolean = true,
    webhookUrl: String = IntegrationPrefsStore.loadEscalationConfig(context).webhookUrl,
    isManualEscalation: Boolean = false
  ): CallEntity {
    // Quarantined, local-review and test records never send customer alerts.
    if (call.source != "live" && call.source != "owner-test") return call
    val reloaded = callDao.getCallById(call.id) ?: return call
    val updatedCall = reloaded.copy(
      status = "ESCALATED",
      isEscalated = true,
      escalatedAt = System.currentTimeMillis(),
      escalationNotes = reason,
      supabaseSynced = false
    )
    callDao.updateEscalationFields(updatedCall.id, updatedCall.escalatedAt, reason)
    if (sendNotification && call.source == "live" && callDao.claimLocalNotification(call.id) == 1) {
      CallEscalationManager.triggerEscalationAlert(
        context = context,
        call = updatedCall,
        urgencyReason = reason,
        targetEmail = targetEmail,
        isManualEscalation = isManualEscalation
      )
    }
    // In the isolated candidate external destinations are disabled. Only a dedicated
    // synthetic loopback test may reserve a persisted event; unknown results aren't replayed.
    if (call.source == "owner-test" && webhookUrl.isNotBlank() && callDao.claimReviewWebhook(call.id) == 1) {
      val result = EscalationWebhookDispatcher.dispatch(webhookUrl, updatedCall, reason, targetEmail)
      callDao.finishReviewWebhook(call.id, if (result.isSuccess) "delivered" else "unknown_reconcile")
    }
    SupabaseCallSyncWorker.enqueueImmediateSync(context)
    return callDao.getCallById(call.id) ?: updatedCall
  }

  suspend fun checkOverdueEscalations(context: Context): List<CallEntity> {
    val currentTime = System.currentTimeMillis()
    val overdue = callDao.getCallsNeedingEscalation(currentTime)
    val cfg = IntegrationPrefsStore.loadEscalationConfig(context)
    if (!cfg.isEnabled) return emptyList()
    for (call in overdue) {
      escalateCallNow(
        context = context,
        call = call,
        reason = "Call unreviewed past ${call.escalationAlertMinutes} minutes limit! Escalated to ocean crew.",
        targetEmail = cfg.targetEmail,
        sendNotification = cfg.alertChannel != com.example.integrations.EscalationAlertChannel.EMAIL,
        webhookUrl = cfg.webhookUrl,
        isManualEscalation = false
      )
    }
    return overdue
  }

  suspend fun insertProduct(product: ProductEntity): Long {
    return productDao.insertProduct(product)
  }

  suspend fun insertFaq(faq: FaqEntity): Long {
    return faqDao.insertFaq(faq)
  }

  suspend fun getProductsSnapshot(): List<ProductEntity> {
    val stored = productDao.getAllProductsSnapshot()
    return stored.ifEmpty { AppDatabase.initialProducts }
  }

  suspend fun getFaqsSnapshot(): List<FaqEntity> {
    val stored = faqDao.getAllFaqsSnapshot()
    return stored.ifEmpty { AppDatabase.initialFaqs }
  }
}
