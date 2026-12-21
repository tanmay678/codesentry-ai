package com.aireview.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.File;

/**
 * Entry point for the AI-Powered Code Review and Security Analysis Platform.
 *
 * The platform combines:
 *  - deterministic static-analysis rules (SecurityScanService) for fast, explainable
 *    detection of common vulnerability classes (SQLi, XSS, hardcoded secrets, etc.)
 *  - a privately deployed LLM (LLMService), reachable over a configurable HTTP
 *    endpoint (Ollama / vLLM / any OpenAI-compatible server running on your own
 *    infrastructure) for deeper, context-aware code review and remediation advice.
 *
 * No source code ever leaves your network: the LLM base-url is expected to point
 * at an internally hosted model server (see application.yml -> llm.base-url).
 */
@SpringBootApplication
public class AiCodeReviewPlatformApplication {

    public static void main(String[] args) {
        // sqlite-jdbc will not create missing parent directories for the DB file path
        // (default: ./data/codereview.db). Ensure it exists before the datasource
        // bean / Hibernate try to open a connection, or startup fails with
        // "path to './data/codereview.db': ... does not exist".
        String dbPath = System.getenv().getOrDefault("DB_PATH", "./data/codereview.db");
        File dbFile = new File(dbPath);
        File parentDir = dbFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }

        SpringApplication.run(AiCodeReviewPlatformApplication.class, args);
    }
}
