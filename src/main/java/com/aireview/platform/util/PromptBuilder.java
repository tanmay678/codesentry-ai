package com.aireview.platform.util;

import org.springframework.stereotype.Component;

/**
 * Builds the instruction prompt sent to the privately deployed LLM. The prompt
 * forces strict JSON output so LLMService can deserialize it reliably.
 */
@Component
public class PromptBuilder {

    public String buildCodeReviewPrompt(String language, String code, int maxChars) {
        String truncatedCode = code.length() > maxChars ? code.substring(0, maxChars) + "\n/* ...truncated... */" : code;

        return """
                You are a senior application security engineer performing an automated code review.
                Analyze the following %s source code for:
                  - security vulnerabilities (e.g. injection flaws, broken auth, sensitive data exposure,
                    insecure deserialization, SSRF, path traversal, hardcoded credentials/secrets,
                    weak cryptography, improper input validation)
                  - code quality issues (poor error handling, resource leaks, concurrency bugs, dead code)
                  - maintainability concerns
                  - syntax errors, if the code does not parse/compile as valid %s

                Respond with ONLY a single valid JSON object, no markdown fences, no commentary outside JSON,
                matching exactly this schema:

                {
                  "qualityScore": <integer 0-100, where 100 is excellent/safe>,
                  "summary": "<2-4 sentence overall assessment>",
                  "findings": [
                    {
                      "severity": "CRITICAL|HIGH|MEDIUM|LOW|INFO",
                      "category": "<short category name>",
                      "title": "<short title>",
                      "description": "<what the issue is and why it matters>",
                      "lineNumber": <integer or null>,
                      "recommendation": "<concrete fix>"
                    }
                  ]
                }

                If no issues are found, return an empty "findings" array and a high qualityScore.
                Do not include any text before or after the JSON object.

                SOURCE CODE (%s):
                ```
                %s
                ```
                """.formatted(language, language, language, truncatedCode);
    }
}
