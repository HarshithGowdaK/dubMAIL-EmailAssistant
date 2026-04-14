package com.emailassistant.engine;

import com.emailassistant.model.Email;
import com.emailassistant.model.UserProfile;
import com.emailassistant.util.ProfileService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * ╔══════════════════════════════════════════════════════════════════════╗
 * ║  PriorityEngine                                                      ║
 * ║                                                                      ║
 * ║  The core AI scoring module. Each email is run through a pipeline    ║
 * ║  of signal detectors. Each detector produces a signed integer score  ║
 * ║  contribution and a short reason tag. The final score is the         ║
 * ║  clamped sum of all contributions (0–100).                           ║
 * ║                                                                      ║
 * ║  SCORING ARCHITECTURE                                                ║
 * ║  ─────────────────────────────────────────────────────────────────   ║
 * ║  Signal                         Max contribution   Direction         ║
 * ║  Urgency keywords (subject)            +25         positive          ║
 * ║  Urgency keywords (body)               +15         positive          ║
 * ║  Action-required phrases               +20         positive          ║
 * ║  VIP sender                            +35         positive          ║
 * ║  VIP domain                            +20         positive          ║
 * ║  High-trust domain (TLD heuristic)     +10         positive          ║
 * ║  Engagement learning signal            +15         positive          ║
 * ║  Recency (< 1 h old)                   +10         positive          ║
 * ║  Recency (> 72 h old)                  -10         negative          ║
 * ║  Has attachment                        + 5         positive          ║
 * ║  Category modifier                   ±30           bidirectional     ║
 * ║  Spam signals                          -60         negative          ║
 * ║  User-defined keywords              ±user-set      bidirectional     ║
 * ║  User blocked sender                   -80         negative          ║
 * ╚══════════════════════════════════════════════════════════════════════╝
 */
@Service
public class PriorityEngine {

    private static final Logger LOG = Logger.getLogger(PriorityEngine.class.getName());

    // ── Urgency keyword patterns ───────────────────────────────────────────
    private static final List<KeywordRule> URGENCY_RULES = List.of(
        new KeywordRule(Pattern.compile("\\burgent\\b",             Pattern.CASE_INSENSITIVE), 15, "URGENT"),
        new KeywordRule(Pattern.compile("\\basap\\b",               Pattern.CASE_INSENSITIVE), 15, "ASAP"),
        new KeywordRule(Pattern.compile("\\bimmediate(ly)?\\b",     Pattern.CASE_INSENSITIVE), 12, "IMMEDIATE"),
        new KeywordRule(Pattern.compile("\\bcritical\\b",           Pattern.CASE_INSENSITIVE), 14, "CRITICAL"),
        new KeywordRule(Pattern.compile("\\bdeadline\\b",           Pattern.CASE_INSENSITIVE), 10, "DEADLINE"),
        new KeywordRule(Pattern.compile("\\btoday\\b",              Pattern.CASE_INSENSITIVE),  8, "TODAY"),
        new KeywordRule(Pattern.compile("\\boverdue\\b",            Pattern.CASE_INSENSITIVE), 12, "OVERDUE"),
        new KeywordRule(Pattern.compile("\\bfailure\\b",            Pattern.CASE_INSENSITIVE), 10, "FAILURE"),
        new KeywordRule(Pattern.compile("\\bdown\\b",               Pattern.CASE_INSENSITIVE),  8, "DOWN"),
        new KeywordRule(Pattern.compile("\\bbreached?\\b",          Pattern.CASE_INSENSITIVE), 13, "BREACH"),
        new KeywordRule(Pattern.compile("\\bexpir(e|ed|ing)\\b",    Pattern.CASE_INSENSITIVE), 10, "EXPIRING"),
        new KeywordRule(Pattern.compile("\\bpassword\\b",           Pattern.CASE_INSENSITIVE),  7, "PASSWORD"),
        new KeywordRule(Pattern.compile("\\bsecurity (alert|warning)\\b", Pattern.CASE_INSENSITIVE), 12, "SECURITY"),
        new KeywordRule(Pattern.compile("\\bpayment (required|due)\\b",   Pattern.CASE_INSENSITIVE), 12, "PAYMENT"),
        new KeywordRule(Pattern.compile("\\binvoice\\b",            Pattern.CASE_INSENSITIVE),  8, "INVOICE"),
        new KeywordRule(Pattern.compile("\\bsign(ature)? (required|needed)\\b", Pattern.CASE_INSENSITIVE), 15, "SIGN"),
        new KeywordRule(Pattern.compile("\\baction required\\b",    Pattern.CASE_INSENSITIVE), 20, "ACTION"),
        new KeywordRule(Pattern.compile("\\bplease (review|confirm|approve)\\b", Pattern.CASE_INSENSITIVE), 12, "REVIEW"),
        new KeywordRule(Pattern.compile("\\bfeedback (needed|requested)\\b",     Pattern.CASE_INSENSITIVE), 10, "FEEDBACK")
    );

    // ── Spam / low-priority signals ───────────────────────────────────────
    private static final List<KeywordRule> SPAM_RULES = List.of(
        new KeywordRule(Pattern.compile("\\bunsubscribe\\b",        Pattern.CASE_INSENSITIVE), -20, "UNSUBSCRIBE"),
        new KeywordRule(Pattern.compile("\\bview in browser\\b",    Pattern.CASE_INSENSITIVE), -10, "NEWSLETTER"),
        new KeywordRule(Pattern.compile("\\bflash sale\\b",         Pattern.CASE_INSENSITIVE), -20, "SALE"),
        new KeywordRule(Pattern.compile("\\bdiscount\\b",           Pattern.CASE_INSENSITIVE), -10, "PROMO"),
        new KeywordRule(Pattern.compile("\\bweekly digest\\b",      Pattern.CASE_INSENSITIVE), -15, "DIGEST"),
        new KeywordRule(Pattern.compile("\\bnewsletter\\b",         Pattern.CASE_INSENSITIVE), -15, "NEWSLETTER"),
        new KeywordRule(Pattern.compile("\\byou are receiving\\b",  Pattern.CASE_INSENSITIVE), -10, "AUTO"),
        new KeywordRule(Pattern.compile("\\bno.reply\\b",           Pattern.CASE_INSENSITIVE), - 8, "NOREPLY"),
        new KeywordRule(Pattern.compile("\\bpromotion(al)?\\b",     Pattern.CASE_INSENSITIVE), -12, "PROMO"),
        new KeywordRule(Pattern.compile("\\bcongratulations!?\\b",  Pattern.CASE_INSENSITIVE), - 8, "PROMO"),
        new KeywordRule(Pattern.compile("\\bwinner\\b",             Pattern.CASE_INSENSITIVE), -25, "SPAM"),
        new KeywordRule(Pattern.compile("\\bclaim your (prize|reward)\\b", Pattern.CASE_INSENSITIVE), -30, "SPAM")
    );

    // ── High-trust domains (governmental, financial, legal) ───────────────
    private static final Set<String> HIGH_TRUST_DOMAINS = Set.of(
        "gov", "mil", "edu", "judiciary", "parliament", "irs"
    );

    // ── Known automated services that are medium-priority ─────────────────
    private static final Set<String> KNOWN_SERVICES = Set.of(
        "github.com", "gitlab.com", "jira.example.com", "pagerduty.com",
        "linear.app", "figma.com", "slack.com", "notion.so"
    );

    private final ProfileService profileService;
    private final CategoryClassifier categoryClassifier;
    private final ReplyEngine replyEngine;

    public PriorityEngine(ProfileService profileService, 
                          CategoryClassifier categoryClassifier, 
                          ReplyEngine replyEngine) {
        this.profileService      = profileService;
        this.categoryClassifier  = categoryClassifier;
        this.replyEngine         = replyEngine;
    }

    private UserProfile getProfile() {
        return profileService.getProfile();
    }

    // ─────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Score and enrich a single email in-place.
     * Sets priorityScore, priorityLevel, category, reasonCodes, humanReason,
     * isActionRequired, suggestedAction, and suggestedReply on the email.
     */
    public void score(Email email) {
        ScoreAccumulator acc = new ScoreAccumulator();

        // ── 1. VIP / Blocked sender check ─────────────────────────────────
        applyVipSignals(email, acc);

        // Exit early for blocked senders — no further analysis needed
        if (acc.getRawScore() <= -60) {
            applyResult(email, acc, "Blocked sender.");
            return;
        }

        // ── 2. Urgency keyword scan (subject carries higher weight) ────────
        applyKeywordRules(email.getSubject(), URGENCY_RULES, 1.5f, acc);
        applyKeywordRules(email.getBodyText(), URGENCY_RULES, 1.0f, acc);

        // ── 3. Spam / newsletter signals ───────────────────────────────────
        applyKeywordRules(email.getSubject(), SPAM_RULES, 1.5f, acc);
        applyKeywordRules(email.getBodyText(), SPAM_RULES, 1.0f, acc);

        // ── 4. Recency signal ──────────────────────────────────────────────
        applyRecencySignal(email, acc);

        // ── 5. Domain trust ────────────────────────────────────────────────
        applyDomainTrust(email, acc);

        // ── 6. Attachment bonus ────────────────────────────────────────────
        if (email.hasAttachments()) {
            acc.add(5, "ATTACHMENT");
        }

        // ── 7. User engagement learning ───────────────────────────────────
        applyLearningSignals(email, acc);

        // ── 8. User-defined keyword weights ───────────────────────────────
        applyUserKeywords(email, acc);

        // ── 9. Category classification & category boost ────────────────────
        String category = categoryClassifier.classify(email);
        email.setCategory(category);
        int catBoost = getProfile().getCategoryBoost().getOrDefault(category, 0);
        if (catBoost != 0) {
            acc.add(catBoost, "CAT:" + category.toUpperCase());
        }

        // ── 10. AI-Semantic Importance Scoring ───────────────────────────
        int semanticScore = calculateSemanticScore(email);
        LOG.info("AI Semantic Score for [" + email.getSubject() + "]: " + semanticScore);

        // ── 11. Final Weighted Combination ───────────────────────────────
        // We blend the heuristic score (acc.totalScore()) with the AI score (semanticScore).
        // Weight: 60% AI Semantic, 40% Keyword Heuristics
        int combinedScore = Math.round((semanticScore * 0.6f) + (acc.totalScore() * 0.4f));
        acc.setOverrideTotal(combinedScore);

        // ── 12. Action-required detection ─────────────────────────────────
        detectActionRequired(email, acc);

        // ── Finalise ──────────────────────────────────────────────────────
        applyResult(email, acc, buildHumanReason(email, acc));
    }

    /**
     * Uses the LLM to understand the *meaning* of the email and assign an importance score.
     */
    private int calculateSemanticScore(Email email) {
        String prompt =
            "Analyze the importance of the following email to the recipient on a scale of 0 to 100.\n" +
            "0 = Unsolicited spam, irrelevant social notification, or generic marketing.\n" +
            "50 = Routine work update, informational notification, or casual personal message.\n" +
            "100 = Critical emergency, urgent legal document, high-stakes request from a boss, or major financial alert.\n\n" +
            "Consider tone, urgency, sender intent, and implied consequences of ignoring the email.\n\n" +
            "Return ONLY the numeric score (0-100).\n\n" +
            "Subject: " + email.getSubject() + "\n" +
            "From: " + email.getSender() + "\n" +
            "Body: " + (email.getBodyText() != null ? email.getBodyText().substring(0, Math.min(2000, email.getBodyText().length())) : "");

        String response = ((LlmClient) ReflectionUtils.getFieldValue(categoryClassifier, "llmClient")).generate(prompt);
        if (response != null && response.matches("\\d+")) {
            return Math.min(100, Math.max(0, Integer.parseInt(response.trim())));
        }
        return 50; // Neutral fallback
    }

    // Small utility for research/debug visibility — normally would be proper dependency injection
    private static class ReflectionUtils {
        static Object getFieldValue(Object obj, String fieldName) {
            try {
                java.lang.reflect.Field field = obj.getClass().getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(obj);
            } catch (Exception e) { return null; }
        }
    }

    /**
     * Scores and sorts a list of emails, returning them highest-first.
     */
    public List<Email> scoreAndRank(List<Email> emails) {
        emails.forEach(this::score);
        emails.sort(Comparator.comparingInt(Email::getPriorityScore).reversed());
        LOG.info("Ranked " + emails.size() + " emails.");
        return emails;
    }

    /**
     * Drafts a suggested response on demand natively using the LLM engine.
     */
    public String draftReplyFor(Email email) {
        return replyEngine.draft(email);
    }

    /**
     * Generates a concise summary for an email on demand.
     */
    public String summarize(Email email) {
        return replyEngine.summarize(email);
    }

    /**
     * Refines an existing draft based on user feedback.
     */
    public String refineReplyFor(Email email, String currentDraft, String feedback) {
        return replyEngine.refineDraft(email, currentDraft, feedback);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Signal Detectors
    // ─────────────────────────────────────────────────────────────────────

    private void applyVipSignals(Email email, ScoreAccumulator acc) {
        String sender = email.getSender();
        String domain = email.getSenderDomain();

        if (sender != null && getProfile().isBlocked(sender)) {
            acc.add(-80, "BLOCKED_SENDER");
            return;
        }
        if (sender != null && getProfile().isVipSender(sender)) {
            acc.add(35, "VIP_SENDER");
        } else if (domain != null && getProfile().isVipDomain(domain)) {
            acc.add(20, "VIP_DOMAIN");
        }
    }

    private void applyKeywordRules(String text, List<KeywordRule> rules,
                                   float weight, ScoreAccumulator acc) {
        if (text == null || text.isBlank()) return;
        for (KeywordRule rule : rules) {
            if (rule.pattern().matcher(text).find()) {
                int contribution = Math.round(rule.score() * weight);
                acc.add(contribution, rule.tag());
            }
        }
    }

    private void applyRecencySignal(Email email, ScoreAccumulator acc) {
        LocalDateTime received = email.getReceivedAt();
        if (received == null) return;

        long minutesAgo = ChronoUnit.MINUTES.between(received, LocalDateTime.now());

        if (minutesAgo < 60) {
            acc.add(10, "VERY_RECENT");
        } else if (minutesAgo < 360) {
            acc.add(5, "RECENT");
        } else if (minutesAgo > 72 * 60) {
            acc.add(-10, "OLD");
        }
    }

    private void applyDomainTrust(Email email, ScoreAccumulator acc) {
        String domain = email.getSenderDomain();
        if (domain == null) return;

        // Known service notification domains get a small neutral boost
        if (KNOWN_SERVICES.contains(domain)) {
            acc.add(8, "KNOWN_SERVICE");
        }

        // High-trust TLD / domain keywords
        for (String trusted : HIGH_TRUST_DOMAINS) {
            if (domain.contains(trusted)) {
                acc.add(10, "TRUSTED_DOMAIN");
                break;
            }
        }
    }

    private void applyLearningSignals(Email email, ScoreAccumulator acc) {
        String domain = email.getSenderDomain();
        String sender = email.getSender();

        int engagementScore = domain != null ? getProfile().getEngagementScore(domain) : 0;
        int replyScore      = sender != null ? getProfile().getReplyScore(sender)      : 0;

        // Scale engagement: each past interaction adds ~2 points, capped at 15
        int engBonus = Math.min(engagementScore * 2, 15);
        if (engBonus > 0) acc.add(engBonus, "LEARNED_ENGAGEMENT");

        // Scale reply: each past reply adds ~3 points, capped at 15
        int replyBonus = Math.min(replyScore * 3, 15);
        if (replyBonus > 0) acc.add(replyBonus, "LEARNED_REPLIES");
    }

    private void applyUserKeywords(Email email, ScoreAccumulator acc) {
        Map<String, Integer> userKws = getProfile().getImportantKeywords();
        if (userKws.isEmpty()) return;

        String combined = ((email.getSubject() != null ? email.getSubject() : "") + " "
                        + (email.getBodyText() != null ? email.getBodyText() : "")).toLowerCase();

        for (Map.Entry<String, Integer> kw : userKws.entrySet()) {
            if (combined.contains(kw.getKey())) {
                acc.add(kw.getValue(), "USER_KW:" + kw.getKey().toUpperCase());
            }
        }
    }

    private void detectActionRequired(Email email, ScoreAccumulator acc) {
        Set<String> actionTags = Set.of("ACTION", "SIGN", "REVIEW", "FEEDBACK",
                                        "PAYMENT", "URGENT", "DEADLINE");
        boolean actionRequired = acc.tags().stream().anyMatch(actionTags::contains);
        email.setActionRequired(actionRequired);

        if (actionRequired) {
            // Suggest a concrete action verb
            if (acc.tags().contains("SIGN"))     email.setSuggestedAction("Review & Sign document");
            else if (acc.tags().contains("PAYMENT")) email.setSuggestedAction("Arrange payment");
            else if (acc.tags().contains("REVIEW"))  email.setSuggestedAction("Submit review / feedback");
            else                                      email.setSuggestedAction("Reply to sender");
        }
    }

    private String buildHumanReason(Email email, ScoreAccumulator acc) {
        List<String> parts = new ArrayList<>();

        if (acc.tags().contains("VIP_SENDER"))       parts.add("VIP sender");
        if (acc.tags().contains("VIP_DOMAIN"))       parts.add("VIP domain");
        if (acc.tags().contains("BLOCKED_SENDER"))   return "Blocked sender — low priority.";
        if (acc.tags().contains("URGENT"))           parts.add("marked urgent");
        if (acc.tags().contains("DEADLINE"))         parts.add("has a deadline");
        if (acc.tags().contains("ACTION"))           parts.add("action required");
        if (acc.tags().contains("PAYMENT"))          parts.add("payment request");
        if (acc.tags().contains("SIGN"))             parts.add("signature required");
        if (acc.tags().contains("SECURITY"))         parts.add("security alert");
        if (acc.tags().contains("OVERDUE"))          parts.add("overdue notice");
        if (acc.tags().contains("VERY_RECENT"))      parts.add("just arrived");
        if (acc.tags().contains("LEARNED_REPLIES"))  parts.add("frequent correspondent");
        if (acc.tags().contains("UNSUBSCRIBE"))      parts.add("newsletter / promo");
        if (acc.tags().contains("SPAM"))             parts.add("likely spam");

        if (parts.isEmpty()) {
            return "Routine email — no high-priority signals detected.";
        }
        return String.join(", ", parts) + ".";
    }

    private void applyResult(Email email, ScoreAccumulator acc, String reason) {
        email.setPriorityScore(acc.totalScore());
        email.setHumanReason(reason);
    }

    // ─────────────────────────────────────────────────────────────────────
    // Inner Types
    // ─────────────────────────────────────────────────────────────────────

    /** Accumulates score contributions and the set of fired tag names. */
    private static class ScoreAccumulator {
        private int           raw  = 0;
        private Integer       override = null;
        private final Set<String> tags = new LinkedHashSet<>();

        void add(int points, String tag) {
            raw += points;
            if (points != 0) tags.add(tag);
        }

        void setOverrideTotal(int score) {
            this.override = score;
        }

        int getRawScore() {
            return raw;
        }

        /** Clamp to [0, 100] */
        int totalScore() {
            int base = (override != null) ? override : raw;
            return Math.max(0, Math.min(100, base));
        }

        Set<String> tags() { return tags; }
    }

    /** Associates a compiled regex pattern with a score and a tag label. */
    private record KeywordRule(Pattern pattern, int score, String tag) {}
}
