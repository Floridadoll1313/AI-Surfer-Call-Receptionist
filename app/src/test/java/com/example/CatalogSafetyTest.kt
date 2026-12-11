package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CallEntity
import com.example.data.local.CatalogLinkRepair
import com.example.data.local.FaqEntity
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CatalogSafetyTest {
  private lateinit var db: AppDatabase
  private val oldBooking = "https://calendly.com/oceantidedrop/new-meeting"
  private val oldWebsite = "https://aisurferotd.pages.dev"

  @Before fun setup() {
    db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After fun close() {
    db.close()
  }

  @Test fun freshCatalogHasCurrentLinks() = runBlocking {
    AppDatabase.populateInitialData(db)
    val products = db.productDao().getAllProductsSnapshot().associateBy { it.slug }
    assertEquals("https://aisurfer.surf/wave-check", products.getValue("wave-check").directUrl)
    assertEquals(
      "https://calendly.com/oceantidedrop/ai-surfer-business-ai-consultation",
      products.getValue("wave-builder").directUrl
    )
    assertTrue(db.faqDao().getAllFaqsSnapshot().single { it.id == 5L }.answer.contains(CatalogLinks.CONSULTATION))
  }

  @Test fun emptyProductsDoesNotOverwriteExistingFaq() = runBlocking {
    val ownerFaq = FaqEntity(1L, "Owner", "My booking question", "My custom booking answer", "owner")
    db.faqDao().insertFaq(ownerFaq)
    repeat(2) { AppDatabase.populateInitialData(db) }
    assertTrue(db.productDao().getAllProductsSnapshot().isNotEmpty())
    assertEquals(listOf(ownerFaq), db.faqDao().getAllFaqsSnapshot())
  }

  @Test fun productionBuilderReopensExistingCatalogWithoutLosingOwnerData() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val name = "kai-catalog-" + UUID.randomUUID()
    val builder = AppDatabase.initialProducts.single { it.slug == "wave-builder" }
    val edited = AppDatabase.initialProducts.single { it.slug == "big-kahuna" }
      .copy(directUrl = "https://example.com/custom")
    val custom = builder.copy(id = 101L, name = "Owner offer", directUrl = oldBooking)
    val faq = FaqEntity(101L, "Owner", "Custom?", "Custom answer", "owner")
    try {
      val old = Room.databaseBuilder(context, AppDatabase::class.java, name)
        .allowMainThreadQueries()
        .build()
      val callId = try {
        old.productDao().insertProducts(listOf(builder.copy(directUrl = oldBooking), edited, custom))
        old.faqDao().insertFaq(faq)
        old.callDao().insertCall(CallEntity(
          callerNumber = "5550100", callerName = "Test caller", summary = "Owner call",
          transcription = "Test", customerQuestion = "Test", aiResponse = "Test"
        ))
      } finally {
        old.close()
      }
      repeat(2) {
        val reopened = AppDatabase.configuredBuilder(context, name).allowMainThreadQueries().build()
        try {
          assertEquals(listOf(builder, edited, custom), reopened.productDao().getAllProductsSnapshot())
          assertEquals(listOf(faq), reopened.faqDao().getAllFaqsSnapshot())
          assertEquals("Owner call", reopened.callDao().getCallById(callId)?.summary)
        } finally {
          reopened.close()
        }
      }
    } finally {
      context.deleteDatabase(name)
    }
  }

  @Test fun existingRecordsKeepOwnerChangesWhenStockLinksAreRepaired() = runBlocking {
    val builder = AppDatabase.initialProducts.single { it.slug == "wave-builder" }
    val kahuna = AppDatabase.initialProducts.single { it.slug == "big-kahuna" }
    val bookingFaq = AppDatabase.initialFaqs.single { it.id == 5L }
    val oldFaq = bookingFaq.copy(
      answer = bookingFaq.answer.replace(CatalogLinks.CONSULTATION, oldBooking).replace(CatalogLinks.WEBSITE, oldWebsite)
    )
    val ownerOffer = builder.copy(id = 101L, directUrl = oldBooking, name = "Owner package")
    val ownerEditedStock = kahuna.copy(directUrl = "https://example.com/owner-booking")
    val ownerEditedFaq = AppDatabase.initialFaqs.first().copy(answer = "Owner notes: $oldWebsite")
    db.productDao().insertProducts(listOf(builder.copy(directUrl = oldBooking), ownerEditedStock, ownerOffer))
    db.faqDao().insertFaqs(listOf(oldFaq, ownerEditedFaq))
    val callId = db.callDao().insertCall(CallEntity(
      callerNumber = "5550100", callerName = "Test caller", summary = "Test",
      transcription = "Test", customerQuestion = "Test", aiResponse = "Test"
    ))
    val callBefore = db.callDao().getCallById(callId)

    repeat(2) {
      CatalogLinkRepair.apply(db.openHelper.writableDatabase, AppDatabase.initialProducts, AppDatabase.initialFaqs)
      AppDatabase.populateInitialData(db)
    }

    assertEquals(listOf(builder, ownerEditedStock, ownerOffer), db.productDao().getAllProductsSnapshot())
    assertEquals(listOf(ownerEditedFaq, bookingFaq), db.faqDao().getAllFaqsSnapshot())
    assertEquals(callBefore, db.callDao().getCallById(callId))
  }
}
