package com.emailassistant.engine;

import com.emailassistant.model.UserProfile;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.logging.Logger;

/**
 * Communicates with Cloud LLM APIs (Groq or xAI Grok) via OpenAI-compatible endpoints.
 */
public class LlmClient {
    private static final Logger LOG = Logger.getLogger(LlmClient.class.getName());
    
    private final UserProfile profile;
    private final HttpClient client;
    private final Gson gson;

    public LlmClient(UserProfile profile) {
        this.profile = profile;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.gson = new Gson();
    }

    private String getEndpoint() {
        if ("grok".equalsIgnoreCase(profile.getLlmProvider())) {
            return "https://api.x.ai/v1/chat/completions";
        }
        // Default to Groq
        return "https://api.groq.com/openai/v1/chat/completions";
    }

    public String generate(String prompt) {
        String apiKey = profile.getLlmApiKey();
        if (apiKey == null || apiKey.trim().isEmpty()) {
            LOG.warning("LLM API Key is missing. Falling back to simple heuristics.");
            return null;
        }

        // Log active config on every call during debug
        LOG.info("Using LLM: provider=" + profile.getLlmProvider() 
                + " model=" + profile.getLlmModel() 
                + " key=..." + apiKey.substring(Math.max(0, apiKey.length() - 6)));

        try {
            JsonObject requestBody = new JsonObject();
            requestBody.addProperty("model", profile.getLlmModel());
            
            JsonArray messages = new JsonArray();
            JsonObject message = new JsonObject();
            message.addProperty("role", "user");
            message.addProperty("content", prompt);
            messages.add(message);
            
            requestBody.add("messages", messages);
            requestBody.addProperty("temperature", 0.3); // Low temp for categorization predictability

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(getEndpoint()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(Duration.ofSeconds(45)) 
                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(requestBody)))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                LOG.warning("LLM API failed with status " + response.statusCode() + ": " + response.body());
                return null;
            }

            JsonObject jsonResponse = gson.fromJson(response.body(), JsonObject.class);
            return jsonResponse.getAsJsonArray("choices")
                               .get(0).getAsJsonObject()
                               .getAsJsonObject("message")
                               .get("content").getAsString().trim();

        } catch (Exception e) {
            LOG.warning("Failed to connect to Cloud LLM: " + e.getMessage());
            return null;
        }
    }
}
