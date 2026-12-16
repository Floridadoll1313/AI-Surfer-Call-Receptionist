package com.example

import com.example.ai.SurferAiReceptionist
import com.example.data.local.FaqEntity
import com.example.data.local.ProductEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CatalogPresentationRegressionTest {
  private val custom = ProductEntity(id=901L, name="Owner Training", price=123.45,
    category="Owner", description="Owner-created training", slug="owner-training",
    directUrl="https://example.invalid/training")
  @Test fun customPriceAndLinkPreserved() {
    assertEquals("$123.45", CatalogPresentation.price(custom))
    assertEquals(custom.directUrl, CatalogPresentation.safeLink(custom.directUrl))
    assertEquals("Open saved link", CatalogPresentation.linkLabel(custom.directUrl))
    assertNull(CatalogPresentation.safeLink("javascript:alert(1)"))
    assertNull(CatalogPresentation.safeLink("https://trusted.example@other.example"))
    assertNull(CatalogPresentation.safeLink("http://example.invalid"))
  }
  @Test fun stockPricingAndRoutes() {
    val stock = custom.copy(slug="sales-rider", price=497.0)
    assertEquals("$1,497", CatalogPresentation.price(stock))
    val booking = CatalogLinks.CONSULTATION
    assertEquals(booking, CatalogPresentation.safeLink(booking))
    assertEquals("Book Call", CatalogPresentation.linkLabel(booking))
    val member = "${CatalogLinks.WEBSITE}/members/products/aeo-blueprint"
    assertEquals(member, CatalogPresentation.safeLink(member))
    assertEquals("Member details (sign in)", CatalogPresentation.linkLabel(member))
    assertEquals("Consultation required", CatalogPresentation.price(stock.copy(slug="wave-builder")))
  }
  @Test fun normalFaqAndCustomQuoteReachActualReceptionist() = runBlocking {
    val faq = FaqEntity(901L,"Location","Where is the studio?","The studio is in Charleston.","studio, location")
    val normal = SurferAiReceptionist.processCallerQuestion("Test","",faq.question,listOf(custom),listOf(faq),useOpenAi=false)
    assertEquals(faq.answer,normal.responseText)
    val quote = SurferAiReceptionist.processCallerQuestion("Test","","How much is Owner Training?",listOf(custom),listOf(faq),useOpenAi=false)
    assertTrue(quote.responseText.contains("$123.45"))
    assertTrue(quote.responseText.contains(custom.directUrl))
  }
  @Test fun officialNameCannotBeOverriddenByCustomProduct() = runBlocking {
    val conflict = custom.copy(name="Sales Rider", price=1.0)
    val result = SurferAiReceptionist.processCallerQuestion("Test","","How much is Sales Rider?",listOf(conflict),emptyList(),useOpenAi=false)
    assertTrue(result.responseText.contains("$1,497"))
    assertFalse(result.responseText.contains("$1.00"))
  }
  @Test fun urgentRequestTakesPriorityOverCatalog() = runBlocking {
    val result = SurferAiReceptionist.processCallerQuestion("Test","","Urgent refund for Owner Training",listOf(custom),emptyList(),useOpenAi=false)
    assertTrue(result.requiresImmediateEscalation)
    assertEquals("URGENT_VIP", result.urgency)
    assertTrue(result.responseText.contains("has not been confirmed"))
    assertFalse(result.responseText.contains(custom.directUrl))
  }
  @Test fun exactNonPriceFaqPreservesUsefulAnswer() = runBlocking {
    val faq = FaqEntity(903L,"General","Where is Sales Rider documentation?","See the member documentation.", "documentation")
    val result = SurferAiReceptionist.processCallerQuestion("Test","",faq.question,emptyList(),listOf(faq),useOpenAi=false)
    assertEquals(faq.answer, result.responseText)
  }
  @Test fun pricingFaqCannotOverrideOfficialPrice() {
    val faq = FaqEntity(902L,"General","What is the Sales Rider price?","$497", "sales")
    assertTrue(CatalogPresentation.faqAnswer(faq).contains("Sales Rider: $1,497"))
  }
}
