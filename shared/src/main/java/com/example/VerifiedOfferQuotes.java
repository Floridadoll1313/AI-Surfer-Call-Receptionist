package com.example;
import java.util.Locale;
import java.util.StringJoiner;
public final class VerifiedOfferQuotes {
  private VerifiedOfferQuotes() {}
  private static final String[][] OFFERS = {
    {"wave-check", "Free AI Wave Check", "Free"},
    {"aeo-wave-audit", "AEO Wave Audit", "$97"},
    {"ai-lead-leak-finder", "Lead Leak Review", "$197"},
    {"ai-opportunity-report", "AI Opportunity Report", "$297"},
    {"aeo-blueprint", "AEO Blueprint", "$497"},
    {"automation-blueprint", "Automation Blueprint", "$497"},
    {"wave-starter", "Wave Starter", "$497"},
    {"wave-scout", "Wave Scout", "$497"},
    {"content-creator", "Content Creator", "$797"},
    {"sales-rider", "Sales Rider", "$1,497"},
    {"customer-care-cove", "Customer Care Cove", "$1,497"},
    {"automation-architect", "Automation Architect", "$1,997"},
    {"big-kahuna", "Big Kahuna", "$997"},
    {"wave-builder", "Wave Builder", "Consultation required"},
    {"tsunami-growth", "Tsunami Growth", "Consultation required"}
  };
  private static final String TERMS = ". Prices checked Dec 12, 2026; verify scope, taxes and current terms at https://aisurfer.surf. Optional support is separate.";
  public static String amount(String slug) {
    for (String[] o : OFFERS) if (o[0].equals(slug)) return o[2];
    return null;
  }
  public static String summary() {
    StringJoiner quotes = new StringJoiner("; ");
    for (String[] o : OFFERS) {
      quotes.add(o[1] + ": " + o[2]);
    }
    return quotes.toString() + TERMS;
  }
  public static String namedAnswer(String question) {
    String q = question.toLowerCase(Locale.ROOT);
    StringJoiner quotes = new StringJoiner("; ");
    for (String[] o : OFFERS) {
      if (q.contains(o[1].toLowerCase(Locale.ROOT)) || (o[0].equals("wave-check") && q.contains("wave check")) || (o[0].equals("ai-lead-leak-finder") && q.contains("lead leak"))) {
        quotes.add(o[1] + ": " + o[2]);
      }
    }
    if (quotes.length() == 0) {
      return null;
    }
    String note = q.contains("lead leak") ? ". Free diagnostic is separate from the paid review" : "";
    return quotes.toString() + note + TERMS;
  }
  public static String answer(String question) {
    String named = namedAnswer(question);
    if (named != null) return named;
    String q=question.toLowerCase(Locale.ROOT);
    for(String term:new String[]{"price","pricing","cost","how much","checkout","purchase","stripe","buy","package"}) if(q.contains(term)) return summary();
    return null;
  }
}
