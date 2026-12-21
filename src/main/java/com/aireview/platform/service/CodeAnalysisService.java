package com.aireview.platform.service;

import com.aireview.platform.dto.LlmAnalysisResult;
import com.aireview.platform.entity.CodeSubmission;
import com.aireview.platform.entity.ReviewResult;
import com.aireview.platform.entity.Vulnerability;
import com.aireview.platform.repository.CodeSubmissionRepository;
import com.aireview.platform.repository.ReviewResultRepository;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Orchestrates the end-to-end review pipeline for one submission:
 *   1. run deterministic static analysis (SecurityScanService)
 *   2. call the privately deployed LLM for deep review (LLMService)
 *   3. merge findings, compute an overall score, persist ReviewResult + Vulnerabilities
 */
@Service
public class CodeAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(CodeAnalysisService.class);

    private static final Map<String, Integer> SEVERITY_WEIGHT = Map.of(
            "CRITICAL", 25,
            "HIGH", 12,
            "MEDIUM", 6,
            "LOW", 2,
            "INFO", 0
    );

    private final SecurityScanService securityScanService;
    private final LLMService llmService;
    private final CodeSubmissionRepository submissionRepository;
    private final ReviewResultRepository reviewResultRepository;
    private final MeterRegistry meterRegistry;

    public CodeAnalysisService(SecurityScanService securityScanService,
                                LLMService llmService,
                                CodeSubmissionRepository submissionRepository,
                                ReviewResultRepository reviewResultRepository,
                                MeterRegistry meterRegistry) {
        this.securityScanService = securityScanService;
        this.llmService = llmService;
        this.submissionRepository = submissionRepository;
        this.reviewResultRepository = reviewResultRepository;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public ReviewResult runFullAnalysis(CodeSubmission submission) {
        submission.setStatus(CodeSubmission.Status.ANALYZING);
        submissionRepository.save(submission);

        List<LlmAnalysisResult.Finding> staticFindings;
        try {
            staticFindings = securityScanService.scan(submission.getSourceCode());
        } catch (Exception ex) {
            log.error("Static scan failed for submission {}: {}", submission.getId(), ex.getMessage());
            staticFindings = List.of();
        }

        LlmAnalysisResult llmResult;
        Timer.Sample llmTimer = Timer.start(meterRegistry);
        try {
            llmResult = llmService.analyze(submission.getLanguage(), submission.getSourceCode());
        } catch (Exception ex) {
            log.error("LLM analysis failed for submission {}: {}", submission.getId(), ex.getMessage());
            llmResult = LlmAnalysisResult.failed("LLM call threw an exception: " + ex.getMessage(), "unknown");
        }
        String llmOutcome = llmResult.parsedSuccessfully() ? "success" : "failure";
        llmTimer.stop(Timer.builder("codesentry.llm.duration")
                .description("Time spent waiting for the LLM review")
                .tag("outcome", llmOutcome)
                .publishPercentileHistogram()
                .register(meterRegistry));

        int score = computeScore(staticFindings, llmResult);

        ReviewResult reviewResult = ReviewResult.builder()
                .submission(submission)
                .overallScore(score)
                .summary(buildSummary(llmResult, staticFindings.size()))
                .llmRawResponse(llmResult.rawResponse())
                .llmModelUsed(llmResult.modelUsed())
                .staticIssueCount(staticFindings.size())
                .llmIssueCount(llmResult.findings().size())
                .build();

        for (LlmAnalysisResult.Finding f : staticFindings) {
            reviewResult.getVulnerabilities().add(toVulnerability(f, reviewResult, Vulnerability.Source.STATIC));
        }
        for (LlmAnalysisResult.Finding f : llmResult.findings()) {
            reviewResult.getVulnerabilities().add(toVulnerability(f, reviewResult, Vulnerability.Source.LLM));
        }

        // ReviewResult is the OWNING side of the relationship (it holds submission_id via
        // @JoinColumn). Save it first so the FK is written exactly once, cascading the
        // insert of its vulnerabilities. CodeSubmission.reviewResult is mappedBy and must
        // NOT be saved before this, or Hibernate ends up trying to insert review_results
        // twice for the same submission_id and hits the UNIQUE constraint.
        ReviewResult savedReviewResult = reviewResultRepository.save(reviewResult);

        submission.setStatus(CodeSubmission.Status.COMPLETED);
        submission.setReviewResult(savedReviewResult);
        submissionRepository.save(submission);

        recordMetrics(savedReviewResult, llmOutcome);
        return savedReviewResult;
    }

    /** Prometheus metrics: reviews, findings by severity/source and the score distribution. */
    private void recordMetrics(ReviewResult result, String llmOutcome) {
        meterRegistry.counter("codesentry.reviews", "llm", llmOutcome).increment();
        for (Vulnerability v : result.getVulnerabilities()) {
            meterRegistry.counter("codesentry.findings",
                    "severity", v.getSeverity().name(),
                    "source", v.getSource().name()).increment();
        }
        DistributionSummary.builder("codesentry.review.score")
                .description("Overall review score (0-100)")
                .register(meterRegistry)
                .record(result.getOverallScore());
    }

    private int computeScore(List<LlmAnalysisResult.Finding> staticFindings, LlmAnalysisResult llmResult) {
        int score = llmResult.parsedSuccessfully() ? llmResult.qualityScore() : 90;

        for (LlmAnalysisResult.Finding f : staticFindings) {
            score -= SEVERITY_WEIGHT.getOrDefault(f.severity().toUpperCase(), 2);
        }
        return Math.max(0, Math.min(100, score));
    }

    private String buildSummary(LlmAnalysisResult llmResult, int staticCount) {
        String base = llmResult.parsedSuccessfully()
                ? llmResult.summary()
                : "Automated LLM review was unavailable or unparsable; results below reflect static analysis only.";
        return base + " (" + staticCount + " static finding(s), " + llmResult.findings().size() + " LLM finding(s).)";
    }

    private Vulnerability toVulnerability(LlmAnalysisResult.Finding f, ReviewResult reviewResult, Vulnerability.Source source) {
        Vulnerability.Severity severity;
        try {
            severity = Vulnerability.Severity.valueOf(f.severity().toUpperCase());
        } catch (IllegalArgumentException ex) {
            severity = Vulnerability.Severity.INFO;
        }

        return Vulnerability.builder()
                .reviewResult(reviewResult)
                .severity(severity)
                .category(f.category())
                .title(f.title())
                .description(f.description())
                .lineNumber(f.lineNumber())
                .recommendation(f.recommendation())
                .source(source)
                .build();
    }
}
