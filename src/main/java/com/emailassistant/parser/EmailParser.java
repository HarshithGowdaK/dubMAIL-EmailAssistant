package com.emailassistant.parser;

import com.emailassistant.model.Email;

import jakarta.mail.*;
import jakarta.mail.internet.*;

import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * ╔══════════════════════════════════════════════════════════╗
 * ║  EmailParser                                             ║
 * ║  Responsibility: Convert a raw MimeMessage into a clean  ║
 * ║  Email domain object.                                    ║
 * ╚══════════════════════════════════════════════════════════╝
 *
 * Handles:
 *  - Multipart MIME (plain text + HTML + attachments)
 *  - Nested multipart/alternative and multipart/mixed
 *  - Encoded headers (RFC 2047)
 *  - Date timezone normalisation to system local time
 *  - Extraction of sender name, email address, and domain
 */
public class EmailParser {

    private static final Logger LOG = Logger.getLogger(EmailParser.class.getName());

    // Matches email addresses inside angle brackets: Name <addr@host.com>
    private static final Pattern ANGLE_ADDR = Pattern.compile("<([^>]+)>");
    // Matches basic domain extraction from an email address
    private static final Pattern DOMAIN_PART = Pattern.compile("@([\\w.-]+)$");

    // ─────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Parses a raw Jakarta MimeMessage into an Email object.
     * Never throws — logs warnings and returns a best-effort Email.
     */
    public Email parse(MimeMessage msg) {
        Email email = new Email();
        try {
            parseHeaders(msg, email);
            parseBody(msg, email);
        } catch (Exception e) {
            LOG.warning("Partial parse failure: " + e.getMessage());
        }
        return email;
    }

    // ─────────────────────────────────────────────────────────────────────
    // Header Parsing
    // ─────────────────────────────────────────────────────────────────────

    private void parseHeaders(MimeMessage msg, Email email) throws MessagingException {
        // Message-ID
        String msgId = msg.getMessageID();
        email.setMessageId(msgId != null ? msgId : UUID.randomUUID().toString());

        // Subject — decode RFC 2047 encoded words
        String rawSubject = msg.getSubject();
        email.setSubject(rawSubject != null
            ? MimeUtility.unfold(rawSubject).trim()
            : "(No Subject)");

        // From
        Address[] from = msg.getFrom();
        if (from != null && from.length > 0) {
            parseFromAddress((InternetAddress) from[0], email);
        }

        // To recipients
        Address[] toAddrs = msg.getRecipients(Message.RecipientType.TO);
        if (toAddrs != null) {
            List<String> recipients = new ArrayList<>();
            for (Address a : toAddrs) {
                recipients.add(a.toString());
            }
            email.setRecipients(recipients);
        }

        // Date
        java.util.Date sentDate = msg.getSentDate();
        if (sentDate != null) {
            email.setSentAt(sentDate.toInstant()
                .atZone(ZoneId.systemDefault()).toLocalDateTime());
        }
        java.util.Date receivedDate = msg.getReceivedDate();
        if (receivedDate != null) {
            email.setReceivedAt(receivedDate.toInstant()
                .atZone(ZoneId.systemDefault()).toLocalDateTime());
        } else {
            email.setReceivedAt(email.getSentAt() != null
                ? email.getSentAt() : LocalDateTime.now());
        }

        // Flags
        Flags flags = msg.getFlags();
        email.setRead(flags.contains(Flags.Flag.SEEN));
        email.setFlagged(flags.contains(Flags.Flag.FLAGGED));
    }

    private void parseFromAddress(InternetAddress addr, Email email) {
        String raw = addr.toString();
        email.setSender(raw);

        // Extract personal name
        String personal = addr.getPersonal();
        if (personal != null && !personal.isBlank()) {
            try { personal = MimeUtility.decodeText(personal); } catch (Exception ignored) {}
            email.setSenderName(personal.trim());
        }

        // Extract bare email address
        String bareAddress = addr.getAddress();
        if (bareAddress == null || bareAddress.isBlank()) {
            // Fallback: parse angle-bracket address from raw string
            var m = ANGLE_ADDR.matcher(raw);
            bareAddress = m.find() ? m.group(1) : raw;
        }
        email.setSender(bareAddress.toLowerCase().trim());

        // Extract domain
        var dm = DOMAIN_PART.matcher(bareAddress);
        if (dm.find()) {
            email.setSenderDomain(dm.group(1).toLowerCase());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Body / MIME Parsing
    // ─────────────────────────────────────────────────────────────────────

    private void parseBody(MimeMessage msg, Email email)
            throws MessagingException, IOException {

        Object content = msg.getContent();

        if (content instanceof String text) {
            // Simple single-part message
            if (msg.isMimeType("text/html")) {
                email.setBodyHtml(text);
                email.setBodyText(htmlToPlainText(text));
            } else {
                email.setBodyText(text);
            }

        } else if (content instanceof Multipart mp) {
            BodyExtract extract = new BodyExtract();
            extractMultipart(mp, extract);
            email.setBodyText(extract.plainText);
            email.setBodyHtml(extract.htmlText);
            email.setHasAttachments(extract.attachmentCount > 0);
            email.setAttachmentCount(extract.attachmentCount);
        }

        // Ensure plainText never null
        if (email.getBodyText() == null || email.getBodyText().isBlank()) {
            if (email.getBodyHtml() != null) {
                email.setBodyText(htmlToPlainText(email.getBodyHtml()));
            } else {
                email.setBodyText("");
            }
        }

        // Truncate very long bodies — we only need enough for scoring
        if (email.getBodyText().length() > 5_000) {
            email.setBodyText(email.getBodyText().substring(0, 5_000) + "…");
        }
    }

    /** Accumulates text and attachment count across nested multiparts */
    private static class BodyExtract {
        String plainText = "";
        String htmlText  = "";
        int    attachmentCount = 0;
    }

    private void extractMultipart(Multipart mp, BodyExtract out)
            throws MessagingException, IOException {

        for (int i = 0; i < mp.getCount(); i++) {
            BodyPart part = mp.getBodyPart(i);
            String   disp = part.getDisposition();

            if (Part.ATTACHMENT.equalsIgnoreCase(disp)
                    || Part.INLINE.equalsIgnoreCase(disp) && part.getFileName() != null) {
                out.attachmentCount++;
                continue;
            }

            if (part.isMimeType("text/plain") && out.plainText.isBlank()) {
                out.plainText = (String) part.getContent();
            } else if (part.isMimeType("text/html") && out.htmlText.isBlank()) {
                out.htmlText = (String) part.getContent();
            } else if (part.isMimeType("multipart/*")) {
                extractMultipart((Multipart) part.getContent(), out);
            }
        }
    }

    /**
     * Very lightweight HTML → plain-text conversion.
     * Does NOT use a full HTML parser to keep dependencies minimal.
     * Suitable for scoring-only use; not for user display.
     */
    private String htmlToPlainText(String html) {
        if (html == null) return "";
        return html
            .replaceAll("(?i)<br\\s*/?>", "\n")
            .replaceAll("(?i)<p[^>]*>",   "\n")
            .replaceAll("(?i)<[^>]+>",    "")
            .replaceAll("&amp;",          "&")
            .replaceAll("&lt;",           "<")
            .replaceAll("&gt;",           ">")
            .replaceAll("&nbsp;",         " ")
            .replaceAll("&#?[a-zA-Z0-9]+;", "")
            .replaceAll("[ \\t]+",        " ")
            .replaceAll("\n{3,}",         "\n\n")
            .trim();
    }
}
