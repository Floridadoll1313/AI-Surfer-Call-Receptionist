package com.example;
import java.util.Locale;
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
    StringBuilder b = new StringBuilder();
    for (String[] o : OFFERS) { if (b.length()>0) b.append("; "); b.append(o[1]).append(": ").append(o[2]); }
    return b.append(TERMS).toString();
  }
  public static String namedAnswer(String question) {
    String q=question.toLowerCase(Locale.ROOT);
    StringBuilder b=new StringBuilder();
    for (String[] o : OFFERS) {
      if (q.contains(o[1].toLowerCase(Locale.ROOT)) || (o[0].equals("wave-check") && q.contains("wave check")) || (o[0].equals("ai-lead-leak-finder") && q.contains("lead leak"))) {
        if (b.length()>0) b.append("; ");
        b.append(o[1]).append(": ").append(o[2]);
      }
    }
    if (b.length()>0) { if(q.contains("lead leak")) b.append(". Free diagnostic is separate from the paid review"); return b.append(TERMS).toString(); }
    return null;
  }
  public static String answer(String question) {
    String named = namedAnswer(question);
    if (named != null) return named;
    String q=question.toLowerCase(Locale.ROOT);
    for(String term:new String[]{"price","pricing","cost","how much","checkout","purchase","stripe","buy","package"}) if(q.contains(term)) return summary();
    return null;
  }
}
