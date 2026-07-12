package com.resumeanalyzer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Calls the Anthropic Messages API to generate a short, tailored paragraph
 * of resume feedback that goes beyond the rule-based checks in
 * {@link ResumeAnalyzerService} — e.g. rewriting suggestions in the context
 * of the whole resume and, if provided, the target job description.
 *
 * <p>Requires an API key. Set the ANTHROPIC_API_KEY environment variable
 * (mapped to {@code anthropic.api.key} in application.properties). If no key
 * is configured, {@link #isEnabled()} returns false and callers should skip
 * AI feedback rather than fail the whole request.
 */
@Service
public class AIFeedbackService {

    private static final Logger log = LoggerFactory.getLogger(AIFeedbackService.class);
    private static final String API_URL = "https://api.anthropic.com/v1/messages";
    private static final String MODEL = "claude-sonnet-5";
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final int MAX_RESUME_CHARS = 6000;
    private static final int MAX_JOB_CHARS = 3000;

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${anthropic.api.key:}")
    private String apiKey;

    public AIFeedbackService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean isEnabled() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Returns a short AI-generated feedback paragraph, or an explanatory
     * fallback message if the API key isn't configured or the call fails.
     * This method never throws — a failed AI call should not break the
     * overall (rule-based) analysis.
     */
    public String generateFeedback(String resumeText, String jobText) {
        if (!isEnabled()) {
            return "AI feedback is disabled. Set the ANTHROPIC_API_KEY environment variable to enable it.";
        }

        try {
            String prompt = buildPrompt(resumeText, jobText);
            String requestBody = buildRequestBody(prompt);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type", "application/json")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", ANTHROPIC_VERSION)
                    .timeout(Duration.ofSeconds(30))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                log.warn("Anthropic API returned status {}: {}", response.statusCode(), response.body());
                return "AI feedback is temporarily unavailable (API returned status " + response.statusCode() + ").";
            }

            return extractText(response.body());

        } catch (Exception e) {
            log.error("Failed to get AI feedback from Anthropic API", e);
            return "AI feedback is temporarily unavailable. Please try again later.";
        }
    }

    private String buildPrompt(String resumeText, String jobText) {
        String truncatedResume = truncate(resumeText, MAX_RESUME_CHARS);

        StringBuilder prompt = new StringBuilder();
        prompt.append("You are an expert resume reviewer. Read the resume below and give ")
                .append("3-5 concise, specific, actionable pieces of feedback a rule-based ")
                .append("checker would miss — things like unclear impact, awkward phrasing, ")
                .append("or ordering/prioritization issues. Use short paragraphs or a tight ")
                .append("bullet list. Do not repeat generic advice like 'add more keywords' ")
                .append("unless you point to a specific example in this resume.\n\n");

        prompt.append("RESUME:\n").append(truncatedResume).append("\n\n");

        if (jobText != null && !jobText.isBlank()) {
            prompt.append("TARGET JOB DESCRIPTION:\n")
                    .append(truncate(jobText, MAX_JOB_CHARS))
                    .append("\n\nAlso comment on how well the resume is positioned for this specific role.\n");
        }

        return prompt.toString();
    }

    private String truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, maxChars) + "\n...[truncated]";
    }

    private String buildRequestBody(String prompt) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", MODEL);
        root.put("max_tokens", 700);

        ArrayNode messages = root.putArray("messages");
        ObjectNode userMessage = messages.addObject();
        userMessage.put("role", "user");
        userMessage.put("content", prompt);

        return objectMapper.writeValueAsString(root);
    }

    private String extractText(String responseBody) throws Exception {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode content = root.path("content");

        StringBuilder text = new StringBuilder();
        if (content.isArray()) {
            for (JsonNode block : content) {
                if ("text".equals(block.path("type").asText())) {
                    text.append(block.path("text").asText());
                }
            }
        }

        if (text.isEmpty()) {
            return "AI feedback response could not be parsed.";
        }
        return text.toString();
    }
}
