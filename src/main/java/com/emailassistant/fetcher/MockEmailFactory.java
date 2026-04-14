package com.emailassistant.fetcher;

import com.emailassistant.model.Email;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Produces a realistic set of demo emails for offline/UI testing.
 * Emails cover a range of categories and expected priority levels
 * so the scoring engine can be evaluated visually.
 */
public class MockEmailFactory {

    private MockEmailFactory() {}

    public static List<Email> createDemoEmails() {
        List<Email> emails = new ArrayList<>();

        // ── CRITICAL ──────────────────────────────────────────────────────
        emails.add(build(
            "msg-001",
            "URGENT: Production server down — immediate action required",
            "alerts@pagerduty.example.com", "PagerDuty",
            "pagerduty.example.com",
            LocalDateTime.now().minusMinutes(3),
            """
            ALERT FIRED: api-prod-01 is not responding.
            P1 incident opened. On-call engineer: you.
            MTTR target: 30 minutes. Dashboard: https://status.example.com
            Actions: Check logs, roll back if needed, notify stakeholders.
            """,
            false
        ));

        emails.add(build(
            "msg-002",
            "Contract renewal deadline TODAY — please sign by 5 PM",
            "legal@partnerco.example.com", "PartnerCo Legal",
            "partnerco.example.com",
            LocalDateTime.now().minusHours(1),
            """
            Hi,

            This is a reminder that your master services agreement renewal
            must be signed by 5 PM today or the contract will lapse.

            DocuSign link: https://sign.example.com/abc123

            Please action this immediately.

            Regards,
            PartnerCo Legal Team
            """,
            false
        ));

        // ── HIGH ──────────────────────────────────────────────────────────
        emails.add(build(
            "msg-003",
            "Q3 board presentation — feedback needed ASAP",
            "ceo@mycompany.example.com", "Sarah Chen (CEO)",
            "mycompany.example.com",
            LocalDateTime.now().minusHours(2),
            """
            Hi team,

            I need your input on the Q3 deck before Thursday's board meeting.
            Please review the attached slides and send your comments by EOD Wednesday.

            Slides attached. Focus on slides 12–18 (financials).

            Sarah
            """,
            true
        ));

        emails.add(build(
            "msg-004",
            "Invoice #INV-2024-0847 overdue — payment required",
            "billing@vendor.example.com", "Vendor Billing",
            "vendor.example.com",
            LocalDateTime.now().minusDays(1),
            """
            Dear Customer,

            Invoice #INV-2024-0847 for $4,250.00 was due on Oct 1 and remains unpaid.
            Please arrange payment within 48 hours to avoid service suspension.

            Bank transfer details are in the attached PDF.

            Finance Team
            Vendor Corp
            """,
            true
        ));

        emails.add(build(
            "msg-005",
            "Security alert: New login from unrecognised location",
            "security@accounts.google.com", "Google Security",
            "accounts.google.com",
            LocalDateTime.now().minusHours(5),
            """
            We detected a sign-in to your account from:
            Location: Lagos, Nigeria
            Device: Windows Chrome
            Time: Today at 09:43 AM

            If this was you, no action needed.
            If not, secure your account immediately: https://myaccount.google.com
            """,
            false
        ));

        // ── MEDIUM ────────────────────────────────────────────────────────
        emails.add(build(
            "msg-006",
            "Team standup notes — October 14",
            "team@mycompany.example.com", "Engineering Team",
            "mycompany.example.com",
            LocalDateTime.now().minusHours(4),
            """
            Hey everyone,

            Here are today's standup notes:

            @alice: PR #342 ready for review, blocked on design sign-off
            @bob: working on migration script, ETA Thursday
            @carol: deployed hotfix, monitoring logs

            Next standup: tomorrow 10 AM.

            — Bot
            """,
            false
        ));

        emails.add(build(
            "msg-007",
            "Interview feedback requested — candidate Maria Lopez",
            "hr@mycompany.example.com", "HR Team",
            "mycompany.example.com",
            LocalDateTime.now().minusDays(1).minusHours(3),
            """
            Hi,

            Please submit your interview feedback for Maria Lopez by Friday.
            She interviewed for the Senior Engineer role.

            Scorecard link: https://hr.example.com/feedback/12345

            Thanks,
            HR
            """,
            false
        ));

        emails.add(build(
            "msg-008",
            "GitHub PR review request: feat/oauth-integration",
            "noreply@github.com", "GitHub",
            "github.com",
            LocalDateTime.now().minusHours(3),
            """
            @you requested a review from you on pull request #419:
            feat/oauth-integration

            Files changed: 23 | Additions: +487 | Deletions: -34

            https://github.com/mycompany/api/pull/419
            """,
            false
        ));

        // ── LOW / NEWSLETTER ──────────────────────────────────────────────
        emails.add(build(
            "msg-009",
            "Your weekly digest from Product Hunt",
            "digest@producthunt.com", "Product Hunt",
            "producthunt.com",
            LocalDateTime.now().minusDays(2),
            """
            Top products this week:
            1. Notion AI 2.0 — AI-powered workspace
            2. Linear Shortcuts — keyboard-first project management
            3. Loom 3.0 — async video updates

            See all trending products at producthunt.com
            """,
            false
        ));

        emails.add(build(
            "msg-010",
            "Your Spotify Wrapped 2024 is ready!",
            "no-reply@spotify.com", "Spotify",
            "spotify.com",
            LocalDateTime.now().minusDays(3),
            """
            Your year in music is here!

            You listened to 1,247 songs this year.
            Your top artist: Radiohead
            Your top song: Everything in Its Right Place

            Tap to see your full Wrapped.
            """,
            false
        ));

        emails.add(build(
            "msg-011",
            "Flash sale: 40% off all plans — today only!",
            "offers@saassomething.example.com", "SaaSProduct",
            "saassomething.example.com",
            LocalDateTime.now().minusDays(1),
            """
            HUGE SAVINGS! 🎉

            For the next 24 hours, get 40% off any plan.
            Use code FLASH40 at checkout.

            Buy now before it expires!

            [Unsubscribe] | [View in browser]
            """,
            false
        ));

        emails.add(build(
            "msg-012",
            "Lunch tomorrow? — catching up",
            "friend@personal.example.com", "Alex (friend)",
            "personal.example.com",
            LocalDateTime.now().minusHours(6),
            """
            Hey!

            Are you free for lunch tomorrow? I'll be near your office around 1 PM.
            Let me know!

            Alex
            """,
            false
        ));

        Collections.shuffle(emails); // simulate inbox disorder
        return emails;
    }

    private static Email build(String id, String subject, String sender,
                               String senderName, String senderDomain,
                               LocalDateTime receivedAt, String body,
                               boolean hasAttachments) {
        Email e = new Email();
        e.setMessageId(id);
        e.setUid(id);
        e.setSubject(subject);
        e.setSender(sender);
        e.setSenderName(senderName);
        e.setSenderDomain(senderDomain);
        e.setReceivedAt(receivedAt);
        e.setSentAt(receivedAt.minusMinutes(2));
        e.setBodyText(body.strip());
        
        // Generate a rich HTML version for the web view
        String html = "<html><body style='font-family: sans-serif; line-height: 1.5; color: #333;'>" +
                      "<div style='max-width: 600px; margin: 0 auto;'>" +
                      "<h2 style='color: #2563eb;'>" + subject + "</h2>" +
                      "<div style='padding: 20px; border: 1px solid #eee; border-radius: 8px;'>" +
                      body.strip().replace("\n", "<br>") +
                      "</div>" +
                      "<p style='color: #666; font-size: 0.8rem; margin-top: 20px; border-top: 1px solid #eee; padding-top: 10px;'>" +
                      "Sent from AI Email Assistant via " + senderDomain +
                      "</p>" +
                      "</div></body></html>";
        e.setBodyHtml(html);

        e.setHasAttachments(hasAttachments);
        e.setAttachmentCount(hasAttachments ? 1 : 0);
        e.setRead(false);
        e.setFolder("INBOX");
        return e;
    }
}
