package com.emailassistant.engine;

import com.emailassistant.model.Email;
import com.emailassistant.model.UserProfile;
import com.emailassistant.util.ProfileService;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.List;
import java.util.regex.Pattern;
import java.util.logging.Logger;

/**
 * Classifies emails using the LLM first, falling back to weighted regex rules.
 */
@Service
public class CategoryClassifier {

    private static final Logger LOG = Logger.getLogger(CategoryClassifier.class.getName());

    private final LlmClient llmClient;

    public CategoryClassifier(ProfileService profileService) {
        this.llmClient = new LlmClient(profileService.getProfile());
    }

    private record CategoryRule(String category, Pattern pattern, int weight) {}

    private static final CategoryRule[] RULES = {
        // SPAM — highest priority negative signal
        new CategoryRule("spam",         p("(you.ve won|lottery|claim.your.prize|winner|click.here.to.claim|free.gift|congratulations.*won)"), 40),
        new CategoryRule("spam",         p("(earn \\$|make money|work from home|get rich|mlm|pyramid|inheritance|nigerian prince)"), 35),
        new CategoryRule("spam",         p("(viagra|cialis|pharmacy|weight loss|keto|loan approval|cheap.mortgage)"), 30),

        // NEWSLETTER — strong unsubscribe/marketing signals
        new CategoryRule("newsletter",   p("(unsubscribe|view.this.email.in.your.browser|mailing.list|email.preferences|manage.your.subscriptions)"), 25),
        new CategoryRule("newsletter",   p("(weekly.digest|daily.digest|morning.brew|product.hunt|hacker.newsletter|substack|medium.daily)"), 20),
        new CategoryRule("newsletter",   p("(% off|discount.code|promo.code|flash.sale|limited.time.offer|shop.now|buy.now|black friday|cyber monday)"), 22),
        new CategoryRule("newsletter",   p("(you.are.receiving.this|this.email.was.sent.to|sent.to.your.address)"), 15),
        new CategoryRule("newsletter",   p("(marketing|promotional|advertising|newsletter|circular)"), 15),

        // NOTIFICATION — automated system messages
        new CategoryRule("notification", p("(new.sign.in|login.attempt|security.code|verification.code|otp|your.account|password.reset|mfa)"), 25),
        new CategoryRule("notification", p("(automated.message|do.not.reply|no.reply|system.notification|alert.fired|monitoring|status.page)"), 15),
        new CategoryRule("notification", p("(github.com|gitlab|jira|pagerduty|linear.app|sentry.io|slack.com|notion.so|trello|asana)"), 15),
        new CategoryRule("notification", p("(order confirmed|shipping update|package.arrived|delivery status|your.order)"), 18),

        // FINANCE — invoices and payments
        new CategoryRule("finance",      p("(invoice #|payment due|amount due|billing statement|receipt for|payment received|your subscription)"), 25),
        new CategoryRule("finance",      p("(stripe|paypal|razorpay|bank transfer|wire transfer|direct debit|\\$[0-9]|₹[0-9]|€[0-9]|credit card)"), 20),
        new CategoryRule("finance",      p("(transaction alert|withdraw|deposit|account balance|overdue payment|late fee)"), 20),

        // LEGAL — contracts and legal documents
        new CategoryRule("legal",        p("(non.disclosure.agreement|nda|master.service.agreement|statement.of.work|please.sign|docusign|you.must.sign|hellosign)"), 30),
        new CategoryRule("legal",        p("(lawsuit|litigation|court order|legal notice|attorney|your.attorney|jurisdiction|hereby.agree|terms of service|privacy policy)"), 25),
        new CategoryRule("legal",        p("(copyright|trademark|intellectual property|patent|confidentiality|arbitration)"), 20),

        // WORK — professional context
        new CategoryRule("work",         p("(pull request|code review|deployment|standup|sprint|action item|deliverable|milestone|meeting.agenda)"), 18),
        new CategoryRule("work",         p("(your.colleague|your.team|interview|performance.review|hr.department|onboarding|slack message)"), 15),
        new CategoryRule("work",         p("(attached please find the report|presentation|deck|spreadsheet|project update)"), 15),
        new CategoryRule("work",         p("(client meeting|feedback on the proposal|next steps|touch base)"), 12),

        // PERSONAL
        new CategoryRule("personal",     p("(lunch|dinner|birthday|wedding|catch.up|how are you|hope you.re well|let's meet|miss you)"), 15),
        new CategoryRule("personal",     p("(family|parents|grandparents|weekend|vacation|trip|hiking|party)"), 15),
    };

    public String classify(Email email) {
        // Build a compact snippet to avoid token overuse
        String subject = email.getSubject() != null ? email.getSubject() : "";
        String body    = email.getBodyText() != null
                ? email.getBodyText().substring(0, Math.min(5000, email.getBodyText().length()))
                : "";
        String sender  = email.getSender() != null ? email.getSender() : "";

        // --- LLM PATH ---
        String prompt =
            "Analyze the email below for intent and context, then classify it into EXACTLY ONE category.\n\n" +
            "Category Definitions:\n" +
            "- 'work': PURELY Human-to-Human professional communication. includes direct asks from colleagues, internal team discussions, and direct client queries. (NOT for bot-sent Jira/GitHub alerts).\n" +
            "- 'finance': Money-related transactions. Invoices, receipts, overdue notices, or bank-sent security alerts about your balance.\n" +
            "- 'legal': Documents requiring signature (NDA, MSA) or formal legal notices. High sensitivity.\n" +
            "- 'personal': Direct emails from friends, family, or personal acquaintances (non-work).\n" +
            "- 'newsletter': Mass-sent marketing, weekly summaries, Substack, or promotional 'flash sales'.\n" +
            "- 'notification': Automated bot-sent signals from apps (GitHub PR alerts, Jira updates, AWS monitoring, OTP codes, login alerts).\n" +
            "- 'spam': Unsolicited commercial junk, scams, or obvious 'winner' traps.\n" +
            "- 'other': Only use if absolutely none of the above fit.\n\n" +
            "Format your response EXACTLY like this:\n" +
            "Intent: <summary of the core sender request or message in 1 sentence>\n" +
            "Category: <one word lowercase category from the list above>\n" +
            "Tags: #keyword1, #keyword2, #keyword3\n\n" +
            "Email Details:\n" +
            "From: " + sender + "\n" +
            "Subject: " + subject + "\n" +
            "Body Snippet: " + body;

        String llmResponse = llmClient.generate(prompt);
        if (llmResponse != null && !llmResponse.isBlank()) {
            LOG.info("Raw LLM Response for [" + subject + "]:\n" + llmResponse);
            
            // Extract lines
            String pickedCategory = "other";
            List<String> pickedTags = new java.util.ArrayList<>();
            
            String[] lines = llmResponse.split("\n");
            for (String line : lines) {
                String lowerLine = line.toLowerCase().trim();
                if (lowerLine.startsWith("category:")) {
                    pickedCategory = line.substring(line.indexOf(":") + 1).toLowerCase().trim()
                                         .replaceAll("[^a-z]", "");
                } else if (lowerLine.startsWith("tags:")) {
                    String tagsPart = line.substring(line.indexOf(":") + 1).trim();
                    String[] tagArray = tagsPart.split("[, ]+");
                    for (String t : tagArray) {
                        if (!t.isBlank()) pickedTags.add(t.trim());
                    }
                }
            }
            
            email.setTags(pickedTags);

            // Validate against allowed set
            String[] validCats = {"work", "finance", "legal", "personal", "newsletter", "spam", "notification", "other"};
            for (String valid : validCats) {
                if (pickedCategory.equals(valid)) {
                    LOG.info("Verified Category: '" + valid + "'");
                    return valid;
                }
            }
            
            // Last-ditch fuzzy match in the whole response
            for (String valid : validCats) {
                if (llmResponse.toLowerCase().contains(valid)) {
                    LOG.info("LLM fuzzy match fallback: '" + valid + "'");
                    return valid;
                }
            }
            LOG.warning("LLM returned unrecognised category formatting — falling back to heuristics.");
        }

        // --- HEURISTIC FALLBACK ---
        String combined = (subject + " " + body + " " + sender).toLowerCase();
        Map<String, Integer> scores = new java.util.LinkedHashMap<>();
        for (CategoryRule rule : RULES) {
            if (rule.pattern().matcher(combined).find()) {
                scores.merge(rule.category(), rule.weight(), Integer::sum);
            }
        }
        String result = scores.entrySet().stream()
            .max(Map.Entry.comparingByValue())
            .map(Map.Entry::getKey)
            .orElse("other");
        LOG.info("Heuristic category for [" + subject + "]: '" + result + "'");
        return result;
    }

    private static Pattern p(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    }
}
