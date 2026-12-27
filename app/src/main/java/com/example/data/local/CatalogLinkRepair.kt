package com.example.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.CatalogLinks

internal object CatalogLinkRepair {
  private const val PRODUCT_UPDATE = "UPDATE products SET directUrl = ? WHERE id = ? AND slug = ? AND name = ? AND directUrl = ?"
  private const val FAQ_UPDATE = "UPDATE business_faq SET answer = ? WHERE id = ? AND question = ? AND answer = ?"
  private const val LEGACY_CONSULTATION = "https://calendly.com/oceantidedrop/new-meeting"
  private val legacyHosts = listOf("https://otdaisurfer.surf", "https://aisurferotd.pages.dev")

  fun apply(db: SupportSQLiteDatabase, products: List<ProductEntity>, faqs: List<FaqEntity>) {
    db.beginTransaction()
    try {
      for (product in products) {
        val legacyUrls = when {
          product.directUrl == CatalogLinks.CONSULTATION -> listOf(LEGACY_CONSULTATION)
          product.directUrl.startsWith("${CatalogLinks.WEBSITE}/") ->
            legacyHosts.map { it + product.directUrl.removePrefix(CatalogLinks.WEBSITE) }
          else -> emptyList()
        }
        for (legacyUrl in legacyUrls) {
          db.execSQL(PRODUCT_UPDATE, arrayOf<Any>(product.directUrl, product.id, product.slug, product.name, legacyUrl))
        }
      }
      for (faq in faqs) {
        // Match the complete previous canned answer, not just a link inside user-edited text.
        val oldBooking = faq.answer.replace(CatalogLinks.CONSULTATION, LEGACY_CONSULTATION)
        val candidates = (legacyHosts.map { oldBooking.replace(CatalogLinks.WEBSITE, it) } + oldBooking)
          .distinct().filter { it != faq.answer }
        for (candidate in candidates) {
          db.execSQL(FAQ_UPDATE, arrayOf<Any>(faq.answer, faq.id, faq.question, candidate))
        }
      }
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }
}
