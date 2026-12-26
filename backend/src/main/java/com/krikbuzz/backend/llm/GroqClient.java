package com.krikbuzz.backend.llm;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@Component
public class GroqClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(GroqClient.class);
    private static final URI ENDPOINT = URI.create("https://api.groq.com/openai/v1/chat/completions");

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();
    private final ObjectMapper mapper = JsonMapper.builder().build();

    private final String apiKey;
    private final String model;
    private final Duration defaultTimeout;

    public GroqClient(@Value("${GROQ_API_KEY:}") String apiKey,
                      @Value("${GROQ_MODEL:openai/gpt-oss-20b}") String model,
                      @Value("${GROQ_TIMEOUT_MS:3000}") long timeoutMs) {
        this.apiKey = apiKey;
        this.model = model;
        this.defaultTimeout = Duration.ofMillis(timeoutMs);
        log.info("LLM client ready: model={}, keyPresent={}, timeoutMs={}", model, !apiKey.isBlank(), timeoutMs);
    }

    /** Moderation style call: temperature 0 (same input, same answer) and the default timeout. */
    @Override
    public Optional<String> complete(String system, String user, boolean jsonOnly) {
        return complete(system, user, jsonOnly, 0, defaultTimeout);
    }

    @Override
    public Optional<String> complete(String system, String user, boolean jsonOnly,
                                     double temperature, Duration timeout) {
        if (apiKey.isBlank()) {
            return Optional.empty();           // no key configured: behave like "AI is down"
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("messages", List.of(
                    Map.of("role", "system", "content", system),
                    Map.of("role", "user", "content", user)));
            body.put("temperature", temperature);
            body.put("reasoning_effort", "low");
            body.put("max_completion_tokens", 600);
            if (jsonOnly) {
                body.put("response_format", Map.of("type", "json_object"));
            }

            HttpRequest request = HttpRequest.newBuilder(ENDPOINT)
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("LLM call failed: HTTP {}", response.statusCode());
                return Optional.empty();
            }
            return extractText(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            log.warn("LLM call failed: {}", e.toString());
            return Optional.empty();
        }
    }

    /** Reads choices[0].message.content without trusting the shape of the reply. */
    private Optional<String> extractText(String json) {
        Map<?, ?> root = mapper.readValue(json, Map.class);
        if (root.get("choices") instanceof List<?> choices && !choices.isEmpty()
                && choices.get(0) instanceof Map<?, ?> first
                && first.get("message") instanceof Map<?, ?> message
                && message.get("content") instanceof String content
                && !content.isBlank()) {
            return Optional.of(content.trim());
        }
        log.warn("LLM reply had no usable content");
        return Optional.empty();
    }
}