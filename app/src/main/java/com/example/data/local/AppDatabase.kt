package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import androidx.room.migration.Migration
import com.example.CatalogLinks

@Database(
  entities = [CallEntity::class, ProductEntity::class, FaqEntity::class, WaveAuditLeadEntity::class],
  version = 5,
  exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun callDao(): CallDao
  abstract fun productDao(): ProductDao
  abstract fun faqDao(): FaqDao
  abstract fun waveAuditLeadDao(): WaveAuditLeadDao

  companion object {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    private val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE calls ADD COLUMN receivingLine TEXT NOT NULL DEFAULT 'PHONE_1'")
      }
    }

    // Existing rows cannot be reliably distinguished from old simulations. Quarantine
    // ALL old origins without deleting or changing the caller data. Owner review is required.
    private val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE calls ADD COLUMN source TEXT NOT NULL DEFAULT 'legacy-unverified'")
        db.execSQL("ALTER TABLE calls ADD COLUMN eventId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE calls ADD COLUMN webhookState TEXT NOT NULL DEFAULT 'not_attempted'")
        db.execSQL("ALTER TABLE calls ADD COLUMN notificationState TEXT NOT NULL DEFAULT 'not_attempted'")
        db.execSQL("UPDATE calls SET eventId = lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || substr(lower(hex(randomblob(2))),2) || '-a' || substr(lower(hex(randomblob(2))),2) || '-' || lower(hex(randomblob(6)))")
        db.execSQL("CREATE UNIQUE INDEX index_calls_eventId ON calls(eventId)")
      }
    }

    fun getDatabase(context: Context): AppDatabase =
      INSTANCE ?: synchronized(this) {
        INSTANCE ?: configuredBuilder(context, "ocean_tide_surfer_database")
          .build()
          .also { INSTANCE = it }
      }

    internal fun configuredBuilder(context: Context, name: String): RoomDatabase.Builder<AppDatabase> =
      Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
        .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
        .addCallback(DatabaseCallback())

    private class DatabaseCallback : RoomDatabase.Callback() {
      override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        CatalogLinkRepair.apply(db, initialProducts, initialFaqs)
        INSTANCE?.let { database ->
          CoroutineScope(Dispatchers.IO).launch {
            populateInitialData(database)
          }
        }
      }
    }

    suspend fun populateInitialData(database: AppDatabase) {
      database.withTransaction {
        val productDao = database.productDao()
        if (productDao.getCount() == 0) {
          productDao.insertProducts(initialProducts)
        }

        val faqDao = database.faqDao()
        if (faqDao.getCount() == 0) {
          faqDao.insertFaqs(initialFaqs)
        }
      }
    }

    val initialProducts = listOf(
      ProductEntity(
        id = 1,
        name = "Free AI Wave Check™",
        price = 0.0,
        category = "Business AI Opportunity Check",
        description = "Answer five quick questions to see your strongest AI opportunity, practical first move, and the implementation path that fits your business.",
        inStock = true,
        popularBadge = "Start Here",
        surfLevel = "Stage: Discover (Free)",
        ctaText = "Start Free Wave Check",
        directUrl = CatalogLinks.WAVE_CHECK,
        slug = "wave-check"
      ),
      ProductEntity(
        id = 2,
        name = "AI Opportunity Report™",
        price = 297.0,
        category = "Business AI Strategy",
        description = "Turn scattered AI possibilities into a prioritized list of the opportunities most likely to create measurable business value.",
        inStock = true,
        popularBadge = "Core Diagnosis",
        surfLevel = "Stage: Diagnose (\$297)",
        ctaText = "Explore Opportunities",
        directUrl = "https://buy.stripe.com/14A4gz2pt0WSfPs1tt4gg0f",
        slug = "ai-opportunity-report"
      ),
      ProductEntity(
        id = 3,
        name = "Wave Starter™ Sprint",
        price = 497.0,
        category = "AI Implementation Sprint",
        description = "A focused implementation sprint to turn your clearest AI opportunity into a working business system. Includes build & deploy of Wave Scout, Sales Rider, Content Creator, or Customer Care Cove.",
        inStock = true,
        popularBadge = "Best Seller",
        surfLevel = "Stage: Implement ($497)",
        ctaText = "Buy Wave Starter ($497)",
        directUrl = "https://buy.stripe.com/aFa8wP7JN3500Uy1tt4gg0b",
        slug = "wave-starter"
      ),
      ProductEntity(
        id = 4,
        name = "Wave Scout™",
        price = 497.0,
        category = "Lead Generation AI",
        description = "Identify prospects, research buying signals, and organize opportunities so your sales team spends less time hunting and more time closing.",
        inStock = true,
        popularBadge = "Lead Generation",
        surfLevel = "Stage: Implement (Wave Starter)",
        ctaText = "Ride with Wave Scout",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/wave-scout",
        slug = "wave-scout"
      ),
      ProductEntity(
        id = 5,
        name = "Sales Rider™",
        price = 1497.0,
        category = "AI Sales Assistant",
        description = "Turn leads into conversations and conversations into opportunities with an always-on sales assistant that responds instantly and organizes follow-up.",
        inStock = true,
        popularBadge = "Sales Conversion",
        surfLevel = "Stage: Implement (Wave Starter)",
        ctaText = "Meet Sales Rider",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/sales-rider",
        slug = "sales-rider"
      ),
      ProductEntity(
        id = 6,
        name = "Content Creator™",
        price = 797.0,
        category = "AI Marketing Engine",
        description = "Generate strategic social posts, emails, blogs, campaigns, offers, and marketing assets while keeping your message and tone strictly aligned.",
        inStock = true,
        popularBadge = "Marketing Engine",
        surfLevel = "Stage: Implement (Wave Starter)",
        ctaText = "Create with Content Creator",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/content-creator",
        slug = "content-creator"
      ),
      ProductEntity(
        id = 7,
        name = "Customer Care Cove™",
        price = 1497.0,
        category = "AI Customer Support",
        description = "Automate helpful customer support while keeping the human touch. Creates faster, more consistent answers for routine customer questions and service requests.",
        inStock = true,
        popularBadge = "Customer Support",
        surfLevel = "Stage: Implement (Wave Starter)",
        ctaText = "Design Support Flow",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/customer-care-cove",
        slug = "customer-care-cove"
      ),
      ProductEntity(
        id = 8,
        name = "AEO Blueprint™",
        price = 497.0,
        category = "AI Search Strategy",
        description = "Build a practical roadmap for becoming more visible, understandable, and authoritative across AI-powered search engines (ChatGPT, Perplexity, Gemini, Claude).",
        inStock = true,
        popularBadge = "Answer Engine SEO",
        surfLevel = "Stage: Plan (\$497)",
        ctaText = "Build the Blueprint",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/aeo-blueprint",
        slug = "aeo-blueprint"
      ),
      ProductEntity(
        id = 9,
        name = "Automation Blueprint™",
        price = 497.0,
        category = "AI Workflow Strategy",
        description = "Map repetitive work into AI-powered workflows that reduce manual effort, connect your business tools, and make operations scalable.",
        inStock = true,
        popularBadge = "Workflow Strategy",
        surfLevel = "Stage: Plan (Wave Builder)",
        ctaText = "Map Your Workflows",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/automation-blueprint",
        slug = "automation-blueprint"
      ),
      ProductEntity(
        id = 10,
        name = "Automation Architect™",
        price = 1997.0,
        category = "AI Business Automation",
        description = "Connect processes, tools, data, and AI agents into practical automated workflows that eliminate repetitive handoffs and scale your business.",
        inStock = true,
        popularBadge = "Ops Automation",
        surfLevel = "Stage: Implement (Wave Builder)",
        ctaText = "Automate the Work",
        directUrl = "${CatalogLinks.WEBSITE}/members/products/automation-architect",
        slug = "automation-architect"
      ),
      ProductEntity(
        id = 11,
        name = "Wave Builder Package",
        price = 1997.0,
        category = "Growth System Package",
        description = "A larger build for businesses ready to connect AI visibility, lead flow, follow-up, and automation into one practical, unified growth system.",
        inStock = true,
        popularBadge = "Growth System",
        surfLevel = "Stage: Plan & Build ($1,997)",
        ctaText = "Request Strategy Call",
        directUrl = CatalogLinks.CONSULTATION,
        slug = "wave-builder"
      ),
      ProductEntity(
        id = 12,
        name = "Big Kahuna™",
        price = 997.0,
        category = "AI Growth Architect",
        description = "Bring strategy, visibility, automation, AI agents, workflows, and growth opportunities together into one complete, high-touch AI transformation experience.",
        inStock = true,
        popularBadge = "VIP Transformation",
        surfLevel = "Stage: Transform ($3,997)",
        ctaText = "Talk With AI Surfer",
        directUrl = CatalogLinks.CONSULTATION,
        slug = "big-kahuna"
      ),
      ProductEntity(id = 13, name = "AEO Wave Audit", price = 97.0, category = "Visibility", description = "Personalized visibility analysis and action plan.", directUrl = CatalogLinks.WEBSITE, slug = "aeo-wave-audit"),
      ProductEntity(id = 14, name = "Lead Leak Review", price = 197.0, category = "Lead capture", description = "Paid written findings and consultation; separate from the free diagnostic.", directUrl = CatalogLinks.WEBSITE, slug = "ai-lead-leak-finder")
    )

    val initialFaqs = listOf(
      FaqEntity(
        id = 1,
        category = "What We Do",
        question = "What is Ocean Tide Drop AI Surfer and how do you help businesses?",
        answer = "Ocean Tide Drop AI Surfer ('Ride the Wave 🌊 Grow with AI' - ${CatalogLinks.WEBSITE}) helps businesses identify high-leverage AI opportunities and implements custom AI sales assistants, lead generators, content engines, support agents, answer-engine SEO, and end-to-end automation systems.",
        tags = "about, what we do, services, agency, ai surfer, overview"
      ),
      FaqEntity(
        id = 2,
        category = "Free Diagnostic",
        question = "How does the Free AI Wave Check™ work?",
        answer = "The Free AI Wave Check is a 5-question diagnostic at ${CatalogLinks.WAVE_CHECK} that pinpoints your biggest bottleneck (lead response, consistent content, repetitive operations) and gives you a practical first move with a recommended implementation path.",
        tags = "wave check, free audit, diagnosis, start, assessment"
      ),
      FaqEntity(
        id = 3,
        category = "Pricing & Packages",
        question = "What are your core packages and pricing?",
        answer = "Visit ${CatalogLinks.WEBSITE} for current scope and pricing; Wave Builder and Tsunami Growth require consultation.",
        tags = "pricing, cost, price, packages, $497, $1997, $3997, tiers"
      ),
      FaqEntity(
        id = 4,
        category = "Wave Starter",
        question = "What is included in the $497 Wave Starter™ Sprint?",
        answer = "Wave Starter is a focused starter engagement, separate from standalone specialist services. Verify scope and terms on ${CatalogLinks.WEBSITE}.",
        tags = "wave starter, $497, sprint, buy, stripe, sales rider, wave scout"
      ),
      FaqEntity(
        id = 5,
        category = "Strategy & Booking",
        question = "How can I book an AI Strategy Call or get in touch?",
        answer = "You can schedule a strategy session directly via Calendly at ${CatalogLinks.CONSULTATION}, email us at oceantidedropservice@gmail.com, or explore live interactive tools on ${CatalogLinks.WEBSITE}.",
        tags = "book, call, contact, calendly, email, strategy, meeting"
      ),
      FaqEntity(
        id = 6,
        category = "AI Receptionist & SLA",
        question = "How does the AI Phone Receptionist & Call Escalation work?",
        answer = "Our AI Receptionist ('Kai') fields cell phone inquiries 24/7, answers questions about our AI catalog and packages, qualifies caller interest, and logs every call. Any high-priority inquiry triggers a prompt notification and email escalation to oceantidedropservice@gmail.com within our 3 to 10 minute SLA.",
        tags = "receptionist, phone, call, kai, hours, sla, escalation, emergency"
      )
    )
  }
}
