package com.emailassistant.web;

import com.emailassistant.engine.PriorityEngine;
import com.emailassistant.fetcher.EmailFetcher;
import com.emailassistant.model.Email;
import com.emailassistant.util.ProfileService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@Controller
@RequestMapping("/")
public class DashboardController {

    private final EmailFetcher fetcher;
    private final PriorityEngine engine;
    private final ProfileService profileService;

    private List<Email> currentInbox = new ArrayList<>();

    public DashboardController(EmailFetcher fetcher, PriorityEngine engine, ProfileService profileService) {
        this.fetcher = fetcher;
        this.engine = engine;
        this.profileService = profileService;
    }

    @GetMapping
    public String index(Model model) {
        model.addAttribute("inbox", currentInbox);
        model.addAttribute("profile", profileService.getProfile());
        return "index";
    }

    @PostMapping("/fetch")
    public String fetchEmails(@RequestParam(required = false) String password, Model model) {
        if (password != null && !password.isBlank()) {
            currentInbox = fetcher.fetchEmails(password);
            engine.scoreAndRank(currentInbox);
        } else {
            // Demo fallback if no password provided
            currentInbox = com.emailassistant.fetcher.MockEmailFactory.createDemoEmails();
            engine.scoreAndRank(currentInbox);
        }
        model.addAttribute("inbox", currentInbox);
        return "fragments/inbox-list :: inbox-list";
    }

    @GetMapping("/email/{index}")
    public String viewEmail(@PathVariable int index, Model model) {
        if (index >= 0 && index < currentInbox.size()) {
            Email email = currentInbox.get(index);
            model.addAttribute("email", email);
            return "fragments/email-detail :: email-detail";
        }
        return "fragments/error :: error";
    }

    @PostMapping("/email/{index}/summarize")
    @ResponseBody
    public String summarizeEmail(@PathVariable int index) {
        if (index >= 0 && index < currentInbox.size()) {
            Email email = currentInbox.get(index);
            if (email.getSummary() == null) {
                email.setSummary(engine.summarize(email));
            }
            return email.getSummary();
        }
        return "Email not found.";
    }

    @PostMapping("/email/{index}/reply")
    public String replyEmail(@PathVariable int index, Model model) {
        if (index >= 0 && index < currentInbox.size()) {
            Email email = currentInbox.get(index);
            if (email.getSuggestedReply() == null) {
                email.setSuggestedReply(engine.draftReplyFor(email));
            }
            model.addAttribute("email", email);
            return "fragments/ai-reply-result :: ai-reply-result";
        }
        return "fragments/error :: error";
    }

    @PostMapping("/email/{index}/refine")
    public String refineReply(@PathVariable int index, 
                              @RequestParam String currentDraft, 
                              @RequestParam String feedback, 
                              Model model) {
        if (index >= 0 && index < currentInbox.size()) {
            Email email = currentInbox.get(index);
            String refined = engine.refineReplyFor(email, currentDraft, feedback);
            email.setSuggestedReply(refined);
            model.addAttribute("email", email);
            model.addAttribute("index", index);
            return "fragments/ai-reply-result :: ai-reply-result";
        }
        return "fragments/error :: error";
    }
}
