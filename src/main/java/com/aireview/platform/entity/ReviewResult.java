package com.aireview.platform.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "review_results")
public class ReviewResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, unique = true)
    private CodeSubmission submission;

    @Column(name = "overall_score", nullable = false)
    private Integer overallScore;

    @Lob
    @Column(nullable = false)
    private String summary;

    @Lob
    @Column(name = "llm_raw_response")
    private String llmRawResponse;

    @Column(name = "llm_model_used", length = 100)
    private String llmModelUsed;

    @Column(name = "static_issue_count", nullable = false)
    private Integer staticIssueCount = 0;

    @Column(name = "llm_issue_count", nullable = false)
    private Integer llmIssueCount = 0;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt;

    @OneToMany(mappedBy = "reviewResult", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Vulnerability> vulnerabilities = new ArrayList<>();

    public ReviewResult() {
    }

    public ReviewResult(Long id, CodeSubmission submission, Integer overallScore, String summary,
                         String llmRawResponse, String llmModelUsed, Integer staticIssueCount,
                         Integer llmIssueCount, Instant completedAt, List<Vulnerability> vulnerabilities) {
        this.id = id;
        this.submission = submission;
        this.overallScore = overallScore;
        this.summary = summary;
        this.llmRawResponse = llmRawResponse;
        this.llmModelUsed = llmModelUsed;
        this.staticIssueCount = staticIssueCount;
        this.llmIssueCount = llmIssueCount;
        this.completedAt = completedAt;
        this.vulnerabilities = vulnerabilities != null ? vulnerabilities : new ArrayList<>();
    }

    @PrePersist
    void onCreate() {
        this.completedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public CodeSubmission getSubmission() { return submission; }
    public void setSubmission(CodeSubmission submission) { this.submission = submission; }

    public Integer getOverallScore() { return overallScore; }
    public void setOverallScore(Integer overallScore) { this.overallScore = overallScore; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public String getLlmRawResponse() { return llmRawResponse; }
    public void setLlmRawResponse(String llmRawResponse) { this.llmRawResponse = llmRawResponse; }

    public String getLlmModelUsed() { return llmModelUsed; }
    public void setLlmModelUsed(String llmModelUsed) { this.llmModelUsed = llmModelUsed; }

    public Integer getStaticIssueCount() { return staticIssueCount; }
    public void setStaticIssueCount(Integer staticIssueCount) { this.staticIssueCount = staticIssueCount; }

    public Integer getLlmIssueCount() { return llmIssueCount; }
    public void setLlmIssueCount(Integer llmIssueCount) { this.llmIssueCount = llmIssueCount; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }

    public List<Vulnerability> getVulnerabilities() { return vulnerabilities; }
    public void setVulnerabilities(List<Vulnerability> vulnerabilities) { this.vulnerabilities = vulnerabilities; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private CodeSubmission submission;
        private Integer overallScore;
        private String summary;
        private String llmRawResponse;
        private String llmModelUsed;
        private Integer staticIssueCount = 0;
        private Integer llmIssueCount = 0;
        private Instant completedAt;
        private List<Vulnerability> vulnerabilities = new ArrayList<>();

        public Builder id(Long id) { this.id = id; return this; }
        public Builder submission(CodeSubmission submission) { this.submission = submission; return this; }
        public Builder overallScore(Integer overallScore) { this.overallScore = overallScore; return this; }
        public Builder summary(String summary) { this.summary = summary; return this; }
        public Builder llmRawResponse(String llmRawResponse) { this.llmRawResponse = llmRawResponse; return this; }
        public Builder llmModelUsed(String llmModelUsed) { this.llmModelUsed = llmModelUsed; return this; }
        public Builder staticIssueCount(Integer staticIssueCount) { this.staticIssueCount = staticIssueCount; return this; }
        public Builder llmIssueCount(Integer llmIssueCount) { this.llmIssueCount = llmIssueCount; return this; }
        public Builder completedAt(Instant completedAt) { this.completedAt = completedAt; return this; }
        public Builder vulnerabilities(List<Vulnerability> vulnerabilities) { this.vulnerabilities = vulnerabilities; return this; }

        public ReviewResult build() {
            return new ReviewResult(id, submission, overallScore, summary, llmRawResponse, llmModelUsed,
                    staticIssueCount, llmIssueCount, completedAt, vulnerabilities);
        }
    }
}
