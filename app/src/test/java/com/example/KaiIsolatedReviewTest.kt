package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CallEntity
import com.example.integrations.KaiTestSession
import com.example.integrations.SupabaseConfig
import com.example.integrations.SupabaseClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KaiIsolatedReviewTest {
  private fun call(source: String) = CallEntity(callerNumber="+1 202-555-0107",
    callerName="Fictional QA", summary="Synthetic", transcription="Synthetic",
    customerQuestion="AEO Wave Audit", aiResponse="$97", source=source, escalationDeadline=1)

  @Test fun localSimulationNeverQueuesOrDuplicates() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo = AppRepository(db)
      val sim = call("simulation")
      val a = repo.saveReviewEvent(sim)
      val b = repo.saveReviewEvent(sim)
      assertEquals(a.id, b.id)
      assertEquals(1, db.callDao().getCallCount())
      assertTrue(db.callDao().getUnsyncedCalls().isEmpty())
      assertTrue(db.callDao().getCallsNeedingEscalation(Long.MAX_VALUE).isEmpty())
      assertEquals(0, db.callDao().claimReviewWebhook(a.id))
      val test = repo.saveReviewEvent(call("owner-test"))
      assertEquals(1, db.callDao().getUnsyncedCalls().size)
      assertEquals(1, db.callDao().claimReviewWebhook(test.id))
      assertEquals(0, db.callDao().claimReviewWebhook(test.id))
      db.callDao().finishReviewWebhook(test.id, "unknown_reconcile")
      assertEquals(0, db.callDao().claimReviewWebhook(test.id))
    } finally { db.close() }
  }

  @Test fun networkFailsClosedWithoutOwnerSession() = runBlocking {
    KaiTestSession.clear()
    val config = SupabaseConfig(anonKey="sb_publishable_fictional_only")
    assertNull(KaiTestSession.bearer(config))
    assertFalse(KaiTestSession.installVerifiedSession("https://example.invalid",
      "sb_publishable_fictional_only", "not-a-token"))
    assertFalse(KaiTestSession.isPublicKey("sb_secret_fake"))
    assertTrue(SupabaseClient.syncCallRecord(config, call("simulation")).isFailure)
    assertTrue(SupabaseClient.syncCallRecord(config, call("owner-test")).isFailure)
    assertTrue(SupabaseClient.fetchCalls(config.copy(projectUrl="https://example.invalid")).isFailure)
  }
}
