package com.aireview.platform.dto;

import java.util.List;

/**
 * Parsed, structured output produced from the privately deployed LLM's raw text
 * response. The LLM is prompted to answer strictly in JSON (see PromptBuilder);
 * this record is what that JSON gets deserialized into.
 */
public record LlmAnalysisResult(
        int qualityScore,          // 0-100 model's opinion of code quality/safety
        String summary,            // short human-readable summary of the review
        List<Finding> findings,
        String rawResponse,        // original text returned by the model, kept for audit
        String modelUsed,
        boolean parsedSuccessfully
) {
    public record Finding(
            String severity,       // CRITICAL | HIGH | MEDIUM | LOW | INFO
            String category,       // e.g. "SQL Injection", "Hardcoded Secret"
            String title,
            String description,
            Integer lineNumber,
            String recommendation
    ) {}

    public static LlmAnalysisResult failed(String rawResponse, String modelUsed) {
        return new LlmAnalysisResult(50, "LLM response could not be parsed; showing static analysis only.",
                List.of(), rawResponse, modelUsed, false);
    }
}
