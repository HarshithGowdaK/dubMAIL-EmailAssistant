package com.emailassistant.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a parsed email with all relevant metadata and content.
 * This is the central data object passed between all modules.
 */
public class Email {

    // ── Identity ──────────────────────────────────────────────────────────
    private String messageId;
    private String uid;

    // ── Metadata ──────────────────────────────────────────────────────────
    private String subject;
    private String sender;
    private String senderName;
    private String senderDomain;
    private List<String> recipients;
    private LocalDateTime receivedAt;
    private LocalDateTime sentAt;

    // ── Content ───────────────────────────────────────────────────────────
    private String bodyText;
    private String bodyHtml;
    private boolean hasAttachments;
    private int attachmentCount;

    // ── State ─────────────────────────────────────────────────────────────
    private boolean isRead;
    private boolean isFlagged;
    private String folder;

    // ── AI-Assigned Scores (set by PriorityEngine) ────────────────────────
    private int priorityScore;           // 0–100 composite score
    private PriorityLevel priorityLevel; // CRITICAL / HIGH / MEDIUM / LOW
    private String category;             // work / personal / spam / newsletter / finance / legal
    private List<String> reasonCodes;    // machine-readable tags for why score was assigned
    private String humanReason;          // friendly explanation shown in the UI
    private boolean isActionRequired;
    private String suggestedAction;      // e.g. "Reply", "Review & Sign", "Pay Invoice"
    private String suggestedReply;       // short reply drafted by the suggestion engine
    private List<String> tags = new ArrayList<>(); // AI-generated content tags (#tag)
    private String summary;              // AI-generated summary of the email

    public Email() {
        this.recipients  = new ArrayList<>();
        this.reasonCodes = new ArrayList<>();
        this.priorityScore = 0;
        this.priorityLevel = PriorityLevel.LOW;
    }

    // ── Enums ─────────────────────────────────────────────────────────────
    public enum PriorityLevel {
        CRITICAL(90, "🔴"),
        HIGH    (70, "🟠"),
        MEDIUM  (40, "🟡"),
        LOW     ( 0, "🟢");

        private final int threshold;
        private final String badge;

        PriorityLevel(int threshold, String badge) {
            this.threshold = threshold;
            this.badge     = badge;
        }

        public static PriorityLevel fromScore(int score) {
            if (score >= CRITICAL.threshold) return CRITICAL;
            if (score >= HIGH.threshold)     return HIGH;
            if (score >= MEDIUM.threshold)   return MEDIUM;
            return LOW;
        }

        public String getBadge() { return badge; }
        public int    getThreshold() { return threshold; }
    }

    // ── Getters & Setters ─────────────────────────────────────────────────
    public String          getMessageId()     { return messageId; }
    public void            setMessageId(String v)     { this.messageId = v; }
    public String          getUid()            { return uid; }
    public void            setUid(String v)            { this.uid = v; }
    public String          getSubject()        { return subject; }
    public void            setSubject(String v)        { this.subject = v; }
    public String          getSender()         { return sender; }
    public void            setSender(String v)         { this.sender = v; }
    public String          getSenderName()     { return senderName; }
    public void            setSenderName(String v)     { this.senderName = v; }
    public String          getSenderDomain()   { return senderDomain; }
    public void            setSenderDomain(String v)   { this.senderDomain = v; }
    public List<String>    getRecipients()     { return recipients; }
    public void            setRecipients(List<String> v) { this.recipients = v; }
    public LocalDateTime   getReceivedAt()     { return receivedAt; }
    public void            setReceivedAt(LocalDateTime v) { this.receivedAt = v; }
    public LocalDateTime   getSentAt()         { return sentAt; }
    public void            setSentAt(LocalDateTime v) { this.sentAt = v; }
    public String          getBodyText()       { return bodyText; }
    public void            setBodyText(String v)       { this.bodyText = v; }
    public String          getBodyHtml()       { return bodyHtml; }
    public void            setBodyHtml(String v)       { this.bodyHtml = v; }
    public boolean         hasAttachments()    { return hasAttachments; }
    public void            setHasAttachments(boolean v){ this.hasAttachments = v; }
    public int             getAttachmentCount(){ return attachmentCount; }
    public void            setAttachmentCount(int v)   { this.attachmentCount = v; }
    public boolean         isRead()            { return isRead; }
    public void            setRead(boolean v)           { this.isRead = v; }
    public boolean         isFlagged()         { return isFlagged; }
    public void            setFlagged(boolean v)       { this.isFlagged = v; }
    public String          getFolder()         { return folder; }
    public void            setFolder(String v)         { this.folder = v; }
    public int             getPriorityScore()  { return priorityScore; }
    public void            setPriorityScore(int v)     { this.priorityScore = Math.min(100, Math.max(0, v)); this.priorityLevel = PriorityLevel.fromScore(this.priorityScore); }
    public PriorityLevel   getPriorityLevel()  { return priorityLevel; }
    public String          getCategory()       { return category; }
    public void            setCategory(String v)       { this.category = v; }
    public List<String>    getReasonCodes()    { return reasonCodes; }
    public void            addReasonCode(String v)     { this.reasonCodes.add(v); }
    public String          getHumanReason()    { return humanReason; }
    public void            setHumanReason(String v)    { this.humanReason = v; }
    public boolean         isActionRequired()  { return isActionRequired; }
    public void            setActionRequired(boolean v){ this.isActionRequired = v; }
    public String          getSuggestedAction(){ return suggestedAction; }
    public void            setSuggestedAction(String v){ this.suggestedAction = v; }
    public String          getSuggestedReply() { return suggestedReply; }
    public void            setSuggestedReply(String v) { this.suggestedReply = v; }
    public List<String>    getTags()           { return tags; }
    public void            setTags(List<String> v)   { this.tags = v; }
    public String          getSummary()        { return summary; }
    public void            setSummary(String v)      { this.summary = v; }

    @Override
    public String toString() {
        return String.format("[%3d|%s] %-50s FROM: %s",
            priorityScore, priorityLevel.name(), subject, sender);
    }
}
