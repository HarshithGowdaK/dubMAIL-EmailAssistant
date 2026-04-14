package com.emailassistant.engine;

import com.emailassistant.model.Email;
import com.emailassistant.model.UserProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the PriorityEngine scoring logic.
 * These tests verify that each signal category scores correctly in isolation.
 */
class PriorityEngineTest {

    private UserProfile    profile;
    private PriorityEngine engine;

    @BeforeEach
    void setUp() {
        profile = new UserProfile();
        com.emailassistant.util.ProfileService ps = new com.emailassistant.util.ProfileService() {
            @Override
            public UserProfile getProfile() { return profile; }
        };
        CategoryClassifier cc = new CategoryClassifier(ps);
        ReplyEngine        re = new ReplyEngine(ps);
        engine  = new PriorityEngine(ps, cc, re);
    }

    // ── Urgency signals ───────────────────────────────────────────────────

    @Test
    void urgentSubjectShouldScoreHigh() {
        Email email = emailWith("URGENT: Server down", "pager@pagerduty.com", "pagerduty.com", "Please fix ASAP");
        engine.score(email);
        assertTrue(email.getPriorityScore() >= 55,
            "Urgent subject should score HIGH or CRITICAL, got: " + email.getPriorityScore());
    }

    @Test
    void urgentSubjectWithActionShouldBeActionRequired() {
        Email email = emailWith("Action required: deadline today", "boss@company.com", "company.com", "Please review and sign");
        engine.score(email);
        assertTrue(email.isActionRequired(), "Should detect action required");
    }

    // ── VIP sender ────────────────────────────────────────────────────────

    @Test
    void vipSenderShouldBoostScore() {
        profile.addVipSender("important@vip.com");
        Email baseline = emailWith("Regular update", "other@example.com", "example.com", "Nothing urgent here.");
        Email vip      = emailWith("Regular update", "important@vip.com", "vip.com",    "Nothing urgent here.");

        engine.score(baseline);
        engine.score(vip);

        assertTrue(vip.getPriorityScore() > baseline.getPriorityScore(),
            "VIP sender should boost score. baseline=" + baseline.getPriorityScore()
            + " vip=" + vip.getPriorityScore());
    }

    // ── Blocked sender ────────────────────────────────────────────────────

    @Test
    void blockedSenderShouldScoreLow() {
        profile.blockSender("spam@spammer.com");
        Email email = emailWith("URGENT WIN A PRIZE", "spam@spammer.com", "spammer.com", "Claim your reward today!");
        engine.score(email);
        assertTrue(email.getPriorityScore() <= 10,
            "Blocked sender should score very low, got: " + email.getPriorityScore());
    }

    // ── Spam signals ──────────────────────────────────────────────────────

    @Test
    void newsletterEmailShouldScoreLow() {
        Email email = emailWith("Weekly digest — top stories", "digest@newsletter.com", "newsletter.com",
            "Click here to unsubscribe. View in browser.");
        engine.score(email);
        assertTrue(email.getPriorityScore() < 40,
            "Newsletter should score LOW, got: " + email.getPriorityScore());
    }

    // ── Recency ───────────────────────────────────────────────────────────

    @Test
    void veryRecentEmailShouldScoreHigherThanOld() {
        Email recent = emailWith("Project update", "team@work.com", "work.com", "FYI.");
        recent.setReceivedAt(LocalDateTime.now().minusMinutes(10));

        Email old = emailWith("Project update", "team@work.com", "work.com", "FYI.");
        old.setReceivedAt(LocalDateTime.now().minusDays(5));

        engine.score(recent);
        engine.score(old);

        assertTrue(recent.getPriorityScore() >= old.getPriorityScore(),
            "Recent email should score >= old email. recent=" + recent.getPriorityScore()
            + " old=" + old.getPriorityScore());
    }

    // ── Category classification ───────────────────────────────────────────

    @Test
    void invoiceEmailShouldBeFinanceCategory() {
        Email email = emailWith("Invoice #1234 — payment due", "billing@vendor.com", "vendor.com",
            "Please settle invoice #1234 for $500. Amount due.");
        engine.score(email);
        assertEquals("finance", email.getCategory(),
            "Invoice email should be categorised as finance, got: " + email.getCategory());
    }

    @Test
    void contractEmailShouldBeLegalCategory() {
        Email email = emailWith("NDA agreement for review", "legal@partner.com", "partner.com",
            "Please review and sign the attached non-disclosure agreement.");
        engine.score(email);
        assertEquals("legal", email.getCategory(),
            "Contract email should be categorised as legal, got: " + email.getCategory());
    }

    // ── Learning signals ──────────────────────────────────────────────────

    @Test
    void engagedDomainShouldScoreHigher() {
        // Simulate past engagement with a domain
        for (int i = 0; i < 5; i++) profile.recordEngagement("engaged-domain.com");

        Email engaged = emailWith("Routine note", "contact@engaged-domain.com", "engaged-domain.com", "Just a note.");
        Email fresh   = emailWith("Routine note", "contact@unknown-domain.com",  "unknown-domain.com",  "Just a note.");

        engine.score(engaged);
        engine.score(fresh);

        assertTrue(engaged.getPriorityScore() >= fresh.getPriorityScore(),
            "Engaged domain should score >= unknown domain.");
    }

    // ── User keywords ─────────────────────────────────────────────────────

    @Test
    void userDefinedKeywordShouldBoostScore() {
        profile.addImportantKeyword("kubernetes", 25);

        Email withKw    = emailWith("Kubernetes cluster alert", "ops@infra.com", "infra.com", "Kubernetes pod failing");
        Email withoutKw = emailWith("Daily report",            "ops@infra.com", "infra.com", "All systems normal");

        engine.score(withKw);
        engine.score(withoutKw);

        assertTrue(withKw.getPriorityScore() > withoutKw.getPriorityScore(),
            "User keyword should boost score. withKw=" + withKw.getPriorityScore()
            + " without=" + withoutKw.getPriorityScore());
    }

    // ── Helper ────────────────────────────────────────────────────────────

    private Email emailWith(String subject, String sender, String domain, String body) {
        Email e = new Email();
        e.setSubject(subject);
        e.setSender(sender);
        e.setSenderName(sender.split("@")[0]);
        e.setSenderDomain(domain);
        e.setBodyText(body);
        e.setReceivedAt(LocalDateTime.now().minusMinutes(30));
        return e;
    }
}
