package com.aireview.platform.controller;

import com.aireview.platform.dto.LlmHealthStatus;
import com.aireview.platform.service.LLMService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/llm")
public class LlmHealthController {

    private final LLMService llmService;

    public LlmHealthController(LLMService llmService) {
        this.llmService = llmService;
    }

    @GetMapping("/health")
    public ResponseEntity<LlmHealthStatus> health() {
        return ResponseEntity.ok(llmService.checkHealth());
    }
}
