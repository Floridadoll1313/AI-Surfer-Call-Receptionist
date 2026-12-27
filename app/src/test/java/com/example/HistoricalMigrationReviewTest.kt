package com.example
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistoricalMigrationReviewTest {
  @Test fun v3RowsSurvive() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val name = "review-" + UUID.randomUUID()
    try {
      val raw = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
      try {
        raw.execSQL("CREATE TABLE calls (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, callerNumber TEXT NOT NULL, callerName TEXT NOT NULL, timestamp INTEGER NOT NULL, durationSeconds INTEGER NOT NULL, status TEXT NOT NULL, urgency TEXT NOT NULL, topic TEXT NOT NULL, summary TEXT NOT NULL, transcription TEXT NOT NULL, customerQuestion TEXT NOT NULL, aiResponse TEXT NOT NULL, escalationAlertMinutes INTEGER NOT NULL, escalationDeadline INTEGER NOT NULL, isEscalated INTEGER NOT NULL, escalatedAt INTEGER NOT NULL, escalationNotes TEXT NOT NULL, supabaseSynced INTEGER NOT NULL)")
        raw.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, price REAL NOT NULL, category TEXT NOT NULL, description TEXT NOT NULL, inStock INTEGER NOT NULL, popularBadge TEXT NOT NULL, surfLevel TEXT NOT NULL, ctaText TEXT NOT NULL, directUrl TEXT NOT NULL, slug TEXT NOT NULL)")
        raw.execSQL("CREATE TABLE business_faq (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, category TEXT NOT NULL, question TEXT NOT NULL, answer TEXT NOT NULL, tags TEXT NOT NULL)")
        raw.execSQL("CREATE TABLE wave_audit_leads (id TEXT PRIMARY KEY NOT NULL, businessName TEXT NOT NULL, contactName TEXT NOT NULL, contactEmail TEXT NOT NULL, contactPhone TEXT NOT NULL, biggestBottleneck TEXT NOT NULL, recommendedProduct TEXT NOT NULL, syncedToSupabase INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
        raw.execSQL("INSERT INTO calls VALUES (903,'5550100','Test',1,45,'PENDING_REVIEW','MEDIUM','GENERAL','History','Test','Test','Test',10,2,0,0,'',0)")
        raw.execSQL("INSERT INTO calls VALUES (904,'5550101','Fixture',1,45,'PENDING_REVIEW','MEDIUM','GENERAL','Demo fixture','Test','Test','Test',10,2,0,0,'',0)")
        raw.execSQL("INSERT INTO products VALUES (901,'Owner test',123,'Owner','Custom',1,'','Owner','','https://example.invalid','custom')")
        raw.execSQL("INSERT INTO business_faq VALUES (902,'Owner','Question','Answer','owner')")
        raw.execSQL("INSERT INTO wave_audit_leads VALUES ('review-lead','Test Business','Test','test@example.invalid','5550100','Test','Test',0,1)")
        raw.version = 3
      } finally { raw.close() }
      repeat(2) {
        val migrated = AppDatabase.configuredBuilder(context, name).allowMainThreadQueries().build()
        try {
          assertEquals("History", migrated.callDao().getCallById(903L)?.summary)
          assertEquals("PHONE_1", migrated.callDao().getCallById(903L)?.receivingLine)
          val ordinary = requireNotNull(migrated.callDao().getCallById(903L))
          val fixture = requireNotNull(migrated.callDao().getCallById(904L))
          assertEquals("legacy-unverified", ordinary.source)
          assertEquals("legacy-unverified", fixture.source)
          assertNotEquals(ordinary.eventId, fixture.eventId)
          assertTrue(migrated.callDao().getUnsyncedCalls().isEmpty())
          assertTrue(migrated.callDao().getCallsNeedingEscalation(Long.MAX_VALUE).isEmpty())
          assertEquals(123.0, migrated.productDao().getAllProductsSnapshot().single().price, 0.0)
          assertEquals("Answer", migrated.faqDao().getAllFaqsSnapshot().single().answer)
          migrated.openHelper.readableDatabase.query("SELECT businessName FROM wave_audit_leads WHERE id = 'review-lead'").use {
            assertTrue(it.moveToFirst()); assertEquals("Test Business", it.getString(0))
          }
        } finally { migrated.close() }
      }
    } finally { context.deleteDatabase(name) }
  }
}
