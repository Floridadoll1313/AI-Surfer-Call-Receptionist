package com.example
import org.junit.Assert.*
import org.junit.Test
class VerifiedOfferQuotesTest {
 @Test fun amountsAndQuoteOnly() {
  assertEquals("Free", VerifiedOfferQuotes.amount("wave-check"))
  assertEquals("\$97", VerifiedOfferQuotes.amount("aeo-wave-audit"))
  assertEquals("\$197", VerifiedOfferQuotes.amount("ai-lead-leak-finder"))
  assertEquals("\$297", VerifiedOfferQuotes.amount("ai-opportunity-report"))
  assertEquals("\$497", VerifiedOfferQuotes.amount("aeo-blueprint"))
  assertEquals("\$497", VerifiedOfferQuotes.amount("automation-blueprint"))
  assertEquals("\$497", VerifiedOfferQuotes.amount("wave-starter"))
  assertEquals("\$497", VerifiedOfferQuotes.amount("wave-scout"))
  assertEquals("\$797", VerifiedOfferQuotes.amount("content-creator"))
  assertEquals("\$1,497", VerifiedOfferQuotes.amount("sales-rider"))
  assertEquals("\$1,497", VerifiedOfferQuotes.amount("customer-care-cove"))
  assertEquals("\$1,997", VerifiedOfferQuotes.amount("automation-architect"))
  assertEquals("\$997", VerifiedOfferQuotes.amount("big-kahuna"))
  assertEquals("Consultation required", VerifiedOfferQuotes.amount("wave-builder"))
  assertEquals("Consultation required", VerifiedOfferQuotes.amount("tsunami-growth"))
  assertTrue(VerifiedOfferQuotes.answer("Wave Builder and Big Kahuna").contains("\$997"))
  assertTrue(VerifiedOfferQuotes.answer("lead leak").contains("Free diagnostic"))
 }
}
