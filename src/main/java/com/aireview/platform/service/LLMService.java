package com.aireview.platform.service;

import com.aireview.platform.config.LlmProperties;
import com.aireview.platform.dto.LlmAnalysisResult;
import com.aireview.platform.dto.LlmHealthStatus;
import com.aireview.platform.util.PromptBuilder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client for a privately deployed LLM used to perform deep code review / security
 * analysis. Source code is sent ONLY to the internally configured endpoint
 * (llm.base-url) - never to a public third-party API. Supports two wire formats
 * out of the box:
 *
 *  - "ollama"            -> POST {base-url}/api/generate   (Ollama native API)
 *  - "openai-compatible"  -> POST {base-url}/v1/chat/completions (vLLM, TGI, LM Studio, etc.)
 *
 * If the LLM is unreachable or its output can't be parsed, the caller falls back
 * gracefully to static-analysis-only results (see CodeAnalysisService).
 */
@Service
public class LLMService {

    private static final Logger log = LoggerFactory.getLogger(LLMService.class);
    private static final Pattern JSON_BLOCK = Pattern.compile("\\{.*}", Pattern.DOTALL);

    private final RestTemplate restTemplate;
    private final LlmProperties props;
    private final PromptBuilder promptBuilder;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public LLMService(RestTemplate llmRestTemplate, LlmProperties props, PromptBuilder promptBuilder) {
        this.restTemplate = llmRestTemplate;
        this.props = props;
        this.promptBuilder = promptBuilder;
    }

    public LlmAnalysisResult analyze(String language, String sourceCode) {
        String prompt = promptBuilder.buildCodeReviewPrompt(language, sourceCode, props.getMaxCodeChars());

        String rawResponse;
        try {
            rawResponse = "ollama".equalsIgnoreCase(props.getProvider())
                    ? callOllama(prompt)
                    : callOpenAiCompatible(prompt);
        } catch (RestClientException ex) {
            log.warn("Could not reach privately deployed LLM at {}: {}", props.getBaseUrl(), ex.getMessage());
            return LlmAnalysisResult.failed("LLM unreachable: " + ex.getMessage(), props.getModel());
        }

        return parseResponse(rawResponse, props.getModel());
    }

    /**
     * Lightweight connectivity + model-availability check, used by the
     * /api/llm/health endpoint to power the status indicator in the UI.
     * Does NOT run a generation - just lists installed models (Ollama) or
     * available models (OpenAI-compatible) and checks the configured model
     * is present, so it's fast enough to call on every page load.
     */
    public LlmHealthStatus checkHealth() {
        try {
            if ("ollama".equalsIgnoreCase(props.getProvider())) {
                return checkOllamaHealth();
            }
            return checkOpenAiCompatibleHealth();
        } catch (Exception ex) {
            return new LlmHealthStatus(false, props.getModel(), false,
                    "Could not reach LLM server at " + props.getBaseUrl() + ": " + ex.getMessage());
        }
    }

    private LlmHealthStatus checkOllamaHealth() {
        String url = props.getBaseUrl() + "/api/tags";
        JsonNode response = restTemplate.getForObject(url, JsonNode.class);

        if (response == null || !response.has("models")) {
            return new LlmHealthStatus(false, props.getModel(), false,
                    "Connected to " + props.getBaseUrl() + " but got an unexpected response shape.");
        }

        boolean modelFound = false;
        for (JsonNode m : response.get("models")) {
            String name = m.path("name").asText("");
            String model = m.path("model").asText("");
            if (props.getModel().equals(name) || props.getModel().equals(model)) {
                modelFound = true;
                break;
            }
        }

        if (!modelFound) {
            return new LlmHealthStatus(true, props.getModel(), false,
                    "Ollama is running, but model '" + props.getModel() + "' is not pulled. Run: ollama pull " + props.getModel());
        }

        return new LlmHealthStatus(true, props.getModel(), true,
                "Connected. Model '" + props.getModel() + "' is ready.");
    }

    private LlmHealthStatus checkOpenAiCompatibleHealth() {
        String url = props.getBaseUrl() + "/v1/models";
        JsonNode response = restTemplate.getForObject(url, JsonNode.class);

        if (response == null || !response.has("data")) {
            return new LlmHealthStatus(false, props.getModel(), false,
                    "Connected to " + props.getBaseUrl() + " but got an unexpected response shape.");
        }

        boolean modelFound = false;
        for (JsonNode m : response.get("data")) {
            if (props.getModel().equals(m.path("id").asText(""))) {
                modelFound = true;
                break;
            }
        }

        if (!modelFound) {
            return new LlmHealthStatus(true, props.getModel(), false,
                    "Server is running, but model '" + props.getModel() + "' was not found in /v1/models.");
        }

        return new LlmHealthStatus(true, props.getModel(), true,
                "Connected. Model '" + props.getModel() + "' is ready.");
    }

    // ---- Ollama native API: POST /api/generate ----
    private String callOllama(String prompt) {
        String url = props.getBaseUrl() + "/api/generate";

        // "format": "json" makes Ollama constrain the output to valid JSON, and
        // num_ctx raises the context window from Ollama's 2048-token default so
        // longer files are not silently cut off before the model sees them.
        Map<String, Object> body = Map.of(
                "model", props.getModel(),
                "prompt", prompt,
                "stream", false,
                "format", "json",
                "options", Map.of(
                        "temperature", props.getTemperature(),
                        "num_ctx", props.getNumCtx()
                )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        JsonNode response = restTemplate.postForObject(url, new HttpEntity<>(body, headers), JsonNode.class);
        if (response == null || !response.has("response")) {
            throw new RestClientException("Unexpected Ollama response shape");
        }
        return response.get("response").asText();
    }

    // ---- OpenAI-compatible chat completions (vLLM / TGI / LM Studio etc.) ----
    private String callOpenAiCompatible(String prompt) {
        String url = props.getBaseUrl() + "/v1/chat/completions";

        Map<String, Object> body = Map.of(
                "model", props.getModel(),
                "temperature", props.getTemperature(),
                "messages", List.of(
                        Map.of("role", "system", "content", "You are a precise security code-review assistant that always answers in strict JSON."),
                        Map.of("role", "user", "content", prompt)
                )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        JsonNode response = restTemplate.postForObject(url, new HttpEntity<>(body, headers), JsonNode.class);
        if (response == null || !response.has("choices") || response.get("choices").isEmpty()) {
            throw new RestClientException("Unexpected chat-completions response shape");
        }
        return response.get("choices").get(0).get("message").get("content").asText();
    }

    /** Extracts the JSON object from the model's text output (models sometimes wrap it in prose/fences). */
    private LlmAnalysisResult parseResponse(String rawText, String modelUsed) {
        try {
            Matcher matcher = JSON_BLOCK.matcher(rawText);
            String json = matcher.find() ? matcher.group() : rawText;
            JsonNode node = objectMapper.readTree(json);

            int score = node.path("qualityScore").asInt(50);
            String summary = node.path("summary").asText("No summary provided by model.");

            List<LlmAnalysisResult.Finding> findings = new ArrayList<>();
            if (node.has("findings") && node.get("findings").isArray()) {
                for (JsonNode f : node.get("findings")) {
                    findings.add(new LlmAnalysisResult.Finding(
                            f.path("severity").asText("INFO").toUpperCase(),
                            f.path("category").asText("General"),
                            f.path("title").asText("Untitled finding"),
                            f.path("description").asText(""),
                            f.hasNonNull("lineNumber") ? f.get("lineNumber").asInt() : null,
                            f.path("recommendation").asText("")
                    ));
                }
            }

            return new LlmAnalysisResult(score, summary, findings, rawText, modelUsed, true);
        } catch (Exception ex) {
            log.warn("Failed to parse LLM JSON response: {}", ex.getMessage());
            log.warn("Raw LLM response was: {}", rawText.length() > 2000 ? rawText.substring(0, 2000) + "...[truncated]" : rawText);
            return LlmAnalysisResult.failed(rawText, modelUsed);
        }
    }
}
