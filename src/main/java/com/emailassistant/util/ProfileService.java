package com.emailassistant.util;

import com.emailassistant.model.UserProfile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.*;
import java.nio.file.*;
import java.util.logging.Logger;

/**
 * Spring Service that manages the UserProfile.
 * Loads on startup and provides methods for saving.
 */
@Service
public class ProfileService {

    private static final Logger LOG = Logger.getLogger(ProfileService.class.getName());

    private static final Path PROFILE_DIR  = Path.of(System.getProperty("user.home"), ".email-assistant");
    private static final Path PROFILE_FILE = PROFILE_DIR.resolve("profile.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private UserProfile profile;

    @PostConstruct
    public void init() {
        this.profile = load();
    }

    public UserProfile getProfile() {
        return profile;
    }

    private UserProfile load() {
        if (!Files.exists(PROFILE_FILE)) {
            LOG.info("No profile found at " + PROFILE_FILE + " — using defaults.");
            return new UserProfile();
        }
        try (Reader reader = Files.newBufferedReader(PROFILE_FILE)) {
            UserProfile p = GSON.fromJson(reader, UserProfile.class);
            LOG.info("Loaded profile from " + PROFILE_FILE);
            return p != null ? p : new UserProfile();
        } catch (IOException e) {
            LOG.warning("Failed to load profile: " + e.getMessage() + " — using defaults.");
            return new UserProfile();
        }
    }

    public void save() {
        if (profile == null) return;
        try {
            Files.createDirectories(PROFILE_DIR);
            try (Writer writer = Files.newBufferedWriter(PROFILE_FILE)) {
                GSON.toJson(profile, writer);
            }
            LOG.info("Profile saved to " + PROFILE_FILE);
        } catch (IOException e) {
            LOG.warning("Failed to save profile: " + e.getMessage());
        }
    }
}
