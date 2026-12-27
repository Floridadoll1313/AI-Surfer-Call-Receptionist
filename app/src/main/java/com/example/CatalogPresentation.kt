package com.example

import com.example.data.local.FaqEntity
import com.example.data.local.ProductEntity
import java.net.URI
import java.util.Locale

/** Keep owner data intact; official price quotes are a separate dated snapshot. */
internal object CatalogPresentation {
  fun price(product: ProductEntity): String {
    VerifiedOfferQuotes.amount(product.slug)?.let { return it }
    if (!product.price.isFinite() || product.price < 0.0) return "Verify price"
    return if (product.price == 0.0) "Free" else String.format(Locale.US, "$%.2f", product.price)
  }

  fun safeLink(value: String): String? {
    val candidate = value.trim()
    val uri = try { URI(candidate) } catch (_: Exception) { return null }
    if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() ||
        uri.rawUserInfo != null || uri.isOpaque || uri.port !in listOf(-1, 443)) return null
    return candidate
  }

  fun linkLabel(url: String): String = when {
    url.startsWith("${CatalogLinks.WEBSITE}/members/products/") -> "Member details (sign in)"
    url == CatalogLinks.CONSULTATION -> "Book Call"
    url == CatalogLinks.WAVE_CHECK -> "Start Free"
    url.startsWith("https://buy.stripe.com/") -> "View checkout"
    else -> "Open saved link"
  }

  fun isPricingFaq(faq: FaqEntity): Boolean {
    val text = "${faq.category} ${faq.question} ${faq.answer}"
    return Regex("""(?i)\b(price|pricing|cost|checkout|payment|how much|buy|purchase)\b|\$\s*\d""").containsMatchIn(text)
  }

  fun faqAnswer(faq: FaqEntity): String =
    if (isPricingFaq(faq)) VerifiedOfferQuotes.summary() else faq.answer

  fun exactNormalFaq(question: String, faqs: List<FaqEntity>): FaqEntity? =
    faqs.firstOrNull { !isPricingFaq(it) && it.question.isNotBlank() && it.question.trim().equals(question.trim(), ignoreCase = true) }

  fun normalFaq(question: String, faqs: List<FaqEntity>): FaqEntity? {
    val q = question.trim().lowercase(Locale.ROOT)
    if (q.isBlank()) return null
    val eligible = faqs.filterNot { isPricingFaq(it) }
    return exactNormalFaq(question, eligible)
      ?: eligible.firstOrNull { faq ->
        faq.tags.split(",").map { it.trim().lowercase(Locale.ROOT) }
          .filter { it.length >= 3 }.any { q.contains(it) } ||
          (faq.category.isNotBlank() && q.contains(faq.category.lowercase(Locale.ROOT)))
      }
  }

  fun customProduct(question: String, products: List<ProductEntity>): ProductEntity? {
    val q = question.lowercase(Locale.ROOT)
    return products.firstOrNull { product ->
      VerifiedOfferQuotes.amount(product.slug) == null &&
        product.name.trim().length >= 3 && q.contains(product.name.trim().lowercase(Locale.ROOT))
    }
  }

  fun customAnswer(product: ProductEntity): String =
    "${product.name}: ${price(product)} (owner-entered catalog price; confirm current terms). ${product.description}" +
      (safeLink(product.directUrl)?.let { " Details: $it." } ?: "")
}
