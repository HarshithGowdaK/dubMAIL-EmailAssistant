package com.emailassistant.fetcher;

import com.emailassistant.model.Email;
import com.emailassistant.model.UserProfile;
import com.emailassistant.parser.EmailParser;
import com.emailassistant.util.ProfileService;

import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.FlagTerm;

import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Arrays;

/**
 * ╔══════════════════════════════════════════════════════════╗
 * ║  EmailFetcher                                            ║
 * ║  Responsibility: Connect to IMAP server and download     ║
 * ║  messages. Delegates raw MIME parsing to EmailParser.    ║
 * ╚══════════════════════════════════════════════════════════╝
 *
 * Features:
 *  - Connects via IMAP over SSL/TLS (port 993) or plain (143)
 *  - Fetches only UNSEEN messages by default
 *  - Falls back to mock data when no IMAP credentials are configured
 *  - Applies a configurable fetch limit from UserProfile
 */
@org.springframework.stereotype.Service
public class EmailFetcher {

    private static final Logger LOG = Logger.getLogger(EmailFetcher.class.getName());

    private final ProfileService profileService;
    private final EmailParser  parser;

    public EmailFetcher(ProfileService profileService) {
        this.profileService = profileService;
        this.parser  = new EmailParser();
    }

    private UserProfile getProfile() {
        return profileService.getProfile();
    }

    // ─────────────────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Fetches emails from the configured IMAP account.
     * If IMAP is not configured, returns realistic demo data.
     *
     * @param password IMAP password (not stored in UserProfile for security)
     * @return List of parsed Email objects, newest first
     */
    public List<Email> fetchEmails(String password) {
        if (getProfile().getImapHost() == null || getProfile().getImapHost().isBlank()) {
            LOG.info("No IMAP host configured — returning demo data.");
            return MockEmailFactory.createDemoEmails();
        }
        return fetchFromImap(password);
    }

    /**
     * Returns demo data for UI testing without network access.
     */
    public List<Email> fetchDemoEmails() {
        return MockEmailFactory.createDemoEmails();
    }

    // ─────────────────────────────────────────────────────────────────────
    // IMAP Implementation
    // ─────────────────────────────────────────────────────────────────────

    private List<Email> fetchFromImap(String password) {
        List<Email> emails = new ArrayList<>();
        Store store = null;

        try {
            Properties props = buildMailProperties();
            Session session  = Session.getInstance(props, null);
            store = session.getStore(getProfile().isUseSSL() ? "imaps" : "imap");

            LOG.info("Connecting to " + getProfile().getImapHost() + ":" + getProfile().getImapPort());
            store.connect(getProfile().getImapHost(), getProfile().getImapPort(),
                          getProfile().getImapUsername(), password);

            Folder inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_WRITE);

            // Fetch only UNSEEN messages for efficiency
            Message[] messages = inbox.search(
                new FlagTerm(new Flags(Flags.Flag.SEEN), false));
            
            LOG.info("IMAP Filter: Fetching ONLY unread (UNSEEN) messages. Found: " + messages.length);

            // Apply fetch limit
            int limit = Math.min(messages.length, getProfile().getMaxFetchCount());
            int start = Math.max(0, messages.length - limit);
            
            Message[] limitedMessages = Arrays.copyOfRange(messages, start, messages.length);
            
            // Bulk fetch headers to radically speed up IMAP pulling
            FetchProfile fp = new FetchProfile();
            fp.add(FetchProfile.Item.ENVELOPE);
            fp.add(FetchProfile.Item.CONTENT_INFO);
            fp.add(FetchProfile.Item.FLAGS);
            inbox.fetch(limitedMessages, fp);
            LOG.info("Pre-fetched headers for " + limitedMessages.length + " messages over IMAP.");

            // Most recent first — reverse array iteration
            for (int i = limitedMessages.length - 1; i >= 0; i--) {
                try {
                    Email email = parser.parse((MimeMessage) limitedMessages[i]);
                    emails.add(email);
                } catch (Exception ex) {
                    LOG.warning("Failed to parse message: " + ex.getMessage());
                }
            }

            inbox.close(false);

        } catch (AuthenticationFailedException afe) {
            LOG.severe("Authentication failed — check your username/password.");
        } catch (MessagingException me) {
            LOG.log(Level.SEVERE, "IMAP error: " + me.getMessage(), me);
        } finally {
            if (store != null && store.isConnected()) {
                try { store.close(); } catch (MessagingException ignored) {}
            }
        }

        return emails;
    }

    private Properties buildMailProperties() {
        Properties props = new Properties();
        String protocol = getProfile().isUseSSL() ? "imaps" : "imap";

        props.put("mail.store.protocol",              protocol);
        props.put("mail." + protocol + ".host",       getProfile().getImapHost());
        props.put("mail." + protocol + ".port",       getProfile().getImapPort());
        props.put("mail." + protocol + ".ssl.enable", getProfile().isUseSSL());
        props.put("mail." + protocol + ".timeout",    10_000);    // 10 s connect timeout
        props.put("mail." + protocol + ".connectiontimeout", 10_000);
        // Prefer modern TLS
        props.put("mail." + protocol + ".ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.debug", "true");
        return props;
    }

    // ─────────────────────────────────────────────────────────────────────
    // Mark as Read
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Marks an email as read on the server by UID.
     * Reconnects briefly and closes — avoids keeping a permanent open folder.
     */
    public boolean markAsRead(String uid, String password) {
        try {
            Properties props = buildMailProperties();
            Session session  = Session.getInstance(props);
            Store store      = session.getStore(getProfile().isUseSSL() ? "imaps" : "imap");
            store.connect(getProfile().getImapHost(), getProfile().getImapPort(),
                          getProfile().getImapUsername(), password);
            UIDFolder inbox = (UIDFolder) store.getFolder("INBOX");
            ((Folder) inbox).open(Folder.READ_WRITE);
            Message msg = inbox.getMessageByUID(Long.parseLong(uid));
            if (msg != null) {
                msg.setFlag(Flags.Flag.SEEN, true);
            }
            ((Folder) inbox).close(false);
            store.close();
            return true;
        } catch (Exception e) {
            LOG.warning("Could not mark as read: " + e.getMessage());
            return false;
        }
    }
}
