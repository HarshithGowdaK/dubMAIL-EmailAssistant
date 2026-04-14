package com.emailassistant.engine;

import com.emailassistant.model.Email;
import com.emailassistant.model.UserProfile;
import com.emailassistant.util.ProfileService;

import org.springframework.stereotype.Service;

import java.util.logging.Logger;

/**
 * Drafts personalized AI replies to emails using Groq LLM.
 * Falls back to context-aware heuristic templates if LLM is unavailable.
 */
@Service
public class ReplyEngine {

    private static final Logger LOG = Logger.getLogger(ReplyEngine.class.getName());

    private final LlmClient llmClient;

    public ReplyEngine(ProfileService profileService) {
        this.llmClient = new LlmClient(profileService.getProfile());
    }

    /**
     * Generates a concise 2-sentence summary of the email.
     */
    public String summarize(Email email) {
        String subject = email.getSubject() != null ? email.getSubject() : "(no subject)";
        String body    = email.getBodyText() != null
                         ? email.getBodyText().substring(0, Math.min(5000, email.getBodyText().length()))
                         : "(no body)";

        String prompt =
            "Summarize the email below in EXACTLY 2 sentences. Focus on the core purpose and any required actions.\n\n" +
            "Email Details:\n" +
            "Subject: " + subject + "\n" +
            "Body:\n" + body;

        String llmReply = llmClient.generate(prompt);
        if (llmReply != null && !llmReply.isBlank()) {
            LOG.info("LLM generated summary for: " + subject);
            return llmReply;
        }

        LOG.warning("LLM unavailable — could not generate summary for: " + subject);
        return "Summary unavailable.";
    }

    /**
     * Generates a personalized reply for any email.
     */
    public String draft(Email email) {
        String subject = email.getSubject() != null ? email.getSubject() : "(no subject)";
        String sender  = email.getSenderName() != null && !email.getSenderName().isBlank()
                         ? email.getSenderName() : email.getSender();
        String body    = email.getBodyText() != null
                         ? email.getBodyText().substring(0, Math.min(5000, email.getBodyText().length()))
                         : "(no body)";
        String cat     = email.getCategory() != null ? email.getCategory() : "other";

        // --- LLM GENERATIVE PATH ---
        String prompt =
            "You are the recipient of the email below. Write a concise, professional, and direct reply to the sender in the FIRST PERSON ('I').\n\n" +
            "Guidelines:\n" +
            "- Write as if you are the one sending the email (e.g., 'I will look into this', 'Thanks for the update').\n" +
            "- Keep the reply to 3 sentences max.\n" +
            "- Match the tone of the original email (e.g., formal for finance/legal, casual for personal).\n" +
            "- Do NOT include subject lines, greetings like 'Dear [Name]', or sign-off placeholders.\n" +
            "- JUST write the body text of the reply.\n\n" +
            "Original Email:\n" +
            "From: " + sender + "\n" +
            "Subject: " + subject + "\n" +
            "Category: " + cat + "\n" +
            "Body:\n" + body;

        String llmReply = llmClient.generate(prompt);
        if (llmReply != null && !llmReply.isBlank()) {
            LOG.info("LLM generated reply for: " + subject);
            return llmReply;
        }

        LOG.warning("LLM unavailable — using heuristic reply for: " + subject);

        // --- HEURISTIC FALLBACK (context-aware) ---
        String firstName = (sender != null && sender.contains(" "))
                           ? sender.split(" ")[0] : sender;

        return switch (cat) {
            case "finance"  -> "Thanks for sending this over. I'll review the payment details and process it promptly. Please let me know if you need any additional information from my end.";
            case "legal"    -> "Thank you for sharing this. I'll review the document carefully and get back to you with my feedback or signature as soon as possible.";
            case "work"     -> "Thanks for the update, " + firstName + ". I'll look into this and take the necessary action. I'll keep you posted on the progress.";
            case "personal" -> "Hey " + firstName + ", great to hear from you! Let's catch up soon and discuss this further.";
            case "newsletter", "notification" -> "Thanks for the information. I've noted this for reference.";
            default         -> "Thank you for reaching out. I've received your email and will get back to you shortly with a proper response.";
        };
    }

    /**
     * Refines an existing draft based on user feedback.
     */
    public String refineDraft(Email email, String currentDraft, String feedback) {
        String subject = email.getSubject() != null ? email.getSubject() : "(no subject)";
        String sender  = email.getSenderName() != null && !email.getSenderName().isBlank()
                         ? email.getSenderName() : email.getSender();
        String body    = email.getBodyText() != null
                         ? email.getBodyText().substring(0, Math.min(5000, email.getBodyText().length()))
                         : "(no body)";

        String prompt =
            "You are a professional email assistant. You have previously drafted a reply, and the user has feedback on how to improve it.\n\n" +
            "Original Email Content:\n" +
            "From: " + sender + "\n" +
            "Subject: " + subject + "\n" +
            "Body:\n" + body + "\n\n" +
            "Current Draft:\n" +
            "\"" + currentDraft + "\"\n\n" +
            "User's Instruction for Improvement:\n" +
            "\"" + feedback + "\"\n\n" +
            "Task:\n" +
            "Rewrite the draft strictly following the user's instruction. Keep it concise (3-5 sentences), match the original tone unless instructed otherwise, and do NOT include subject lines, greetings, or placeholders.";

        String llmReply = llmClient.generate(prompt);
        if (llmReply != null && !llmReply.isBlank()) {
            LOG.info("LLM refined draft for: " + subject);
            return llmReply;
        }

        return currentDraft; // Fallback to current if refinement fails
    }
}
