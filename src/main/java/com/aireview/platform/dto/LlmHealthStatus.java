package com.aireview.platform.dto;

/**
 * Result of pinging the privately deployed LLM to confirm it's reachable and
 * that the configured model is actually pulled/available. Powers the status
 * badge on the "New Review" page.
 */
public record LlmHealthStatus(
        boolean serverReachable,
        String model,
        boolean modelAvailable,
        String message
) {}
