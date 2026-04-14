package com.emailassistant.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents the user's preferences, IMAP configuration, and learned engagement scores.
 * This class is serialized/deserialized to JSON by ProfileStore.
 */
public class UserProfile {

    // ── IMAP Configuration ───────────────────────────────────────────────
    private String imapHost = "imap.gmail.com";
    private int imapPort = 993;
    private String imapUsername = "jeeviteshmishra26@gmail.com";
    private boolean useSSL = true;
    private int maxFetchCount = 50;

    // ── LLM Configuration ────────────────────────────────────────────────
    private String llmProvider = "groq"; // or "grok"
    private String llmApiKey = "";
    private String llmModel = "llama-3.1-8b-instant";

    // ── Filtering and Boosts ─────────────────────────────────────────────
    private List<String> blockedSenders = new ArrayList<>();
    private List<String> vipSenders = new ArrayList<>();
    private List<String> vipDomains = new ArrayList<>();
    
    // Category -> Score Boost
    private Map<String, Integer> categoryBoost = new HashMap<>();
    
    // Keyword -> Score Boost
    private Map<String, Integer> importantKeywords = new HashMap<>();

    // ── Learned Engagement Signals ───────────────────────────────────────
    // Domain -> Engagement Level
    private Map<String, Integer> engagementScores = new HashMap<>();
    
    // Sender -> Reply Count/Score
    private Map<String, Integer> replyScores = new HashMap<>();

    public UserProfile() {
        // Defaults
        categoryBoost.put("work", 15);
        categoryBoost.put("finance", 10);
        categoryBoost.put("legal", 10);
        categoryBoost.put("spam", -30);
    }

    // ── IMAP Getters & Setters ───────────────────────────────────────────
    public String getImapHost() { return imapHost; }
    public void setImapHost(String imapHost) { this.imapHost = imapHost; }

    public int getImapPort() { return imapPort; }
    public void setImapPort(int imapPort) { this.imapPort = imapPort; }

    public String getImapUsername() { return imapUsername; }
    public void setImapUsername(String imapUsername) { this.imapUsername = imapUsername; }

    public boolean isUseSSL() { return useSSL; }
    public void setUseSSL(boolean useSSL) { this.useSSL = useSSL; }

    public int getMaxFetchCount() { return maxFetchCount; }
    public void setMaxFetchCount(int maxFetchCount) { this.maxFetchCount = maxFetchCount; }

    // ── LLM Getters & Setters ────────────────────────────────────────────
    public String getLlmProvider() { return llmProvider; }
    public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }

    public String getLlmApiKey() { return llmApiKey; }
    public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }

    public String getLlmModel() { return llmModel; }
    public void setLlmModel(String llmModel) { this.llmModel = llmModel; }

    // ── AI Engine Methods ────────────────────────────────────────────────
    public boolean isBlocked(String sender) {
        if (sender == null) return false;
        return blockedSenders.contains(sender.toLowerCase());
    }

    public boolean isVipSender(String sender) {
        if (sender == null) return false;
        return vipSenders.contains(sender.toLowerCase());
    }

    public boolean isVipDomain(String domain) {
        if (domain == null) return false;
        return vipDomains.contains(domain.toLowerCase());
    }

    public Map<String, Integer> getCategoryBoost() {
        return categoryBoost;
    }

    public Map<String, Integer> getImportantKeywords() {
        return importantKeywords;
    }

    public int getEngagementScore(String domain) {
        if (domain == null) return 0;
        return engagementScores.getOrDefault(domain.toLowerCase(), 0);
    }

    public int getReplyScore(String sender) {
        if (sender == null) return 0;
        return replyScores.getOrDefault(sender.toLowerCase(), 0);
    }

    // ── User Management Methods ──────────────────────────────────────────
    public void blockSender(String sender) {
        if (sender != null && !blockedSenders.contains(sender.toLowerCase())) {
            blockedSenders.add(sender.toLowerCase());
        }
    }

    public void addVipSender(String sender) {
        if (sender != null && !vipSenders.contains(sender.toLowerCase())) {
            vipSenders.add(sender.toLowerCase());
        }
    }

    public void addImportantKeyword(String keyword, int score) {
        if (keyword != null && !keyword.isBlank()) {
            importantKeywords.put(keyword.toLowerCase(), score);
        }
    }

    public void recordEngagement(String domain) {
        if (domain != null) {
            String key = domain.toLowerCase();
            engagementScores.put(key, engagementScores.getOrDefault(key, 0) + 1);
        }
    }

    public void recordReply(String sender) {
        if (sender != null) {
            String key = sender.toLowerCase();
            replyScores.put(key, replyScores.getOrDefault(key, 0) + 1);
        }
    }
}
