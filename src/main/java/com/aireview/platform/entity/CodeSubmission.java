package com.aireview.platform.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "code_submissions")
public class CodeSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 40)
    private String language;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Lob
    @Column(name = "source_code", nullable = false)
    private String sourceCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @OneToOne(mappedBy = "submission", cascade = CascadeType.ALL, orphanRemoval = true)
    private ReviewResult reviewResult;

    public CodeSubmission() {
    }

    public CodeSubmission(Long id, User user, String title, String language, String fileName,
                           String sourceCode, Status status, Instant submittedAt, ReviewResult reviewResult) {
        this.id = id;
        this.user = user;
        this.title = title;
        this.language = language;
        this.fileName = fileName;
        this.sourceCode = sourceCode;
        this.status = status;
        this.submittedAt = submittedAt;
        this.reviewResult = reviewResult;
    }

    @PrePersist
    void onCreate() {
        this.submittedAt = Instant.now();
    }

    public enum Status {
        PENDING, ANALYZING, COMPLETED, FAILED
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getSourceCode() { return sourceCode; }
    public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }

    public ReviewResult getReviewResult() { return reviewResult; }
    public void setReviewResult(ReviewResult reviewResult) { this.reviewResult = reviewResult; }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Long id;
        private User user;
        private String title;
        private String language;
        private String fileName;
        private String sourceCode;
        private Status status = Status.PENDING;
        private Instant submittedAt;
        private ReviewResult reviewResult;

        public Builder id(Long id) { this.id = id; return this; }
        public Builder user(User user) { this.user = user; return this; }
        public Builder title(String title) { this.title = title; return this; }
        public Builder language(String language) { this.language = language; return this; }
        public Builder fileName(String fileName) { this.fileName = fileName; return this; }
        public Builder sourceCode(String sourceCode) { this.sourceCode = sourceCode; return this; }
        public Builder status(Status status) { this.status = status; return this; }
        public Builder submittedAt(Instant submittedAt) { this.submittedAt = submittedAt; return this; }
        public Builder reviewResult(ReviewResult reviewResult) { this.reviewResult = reviewResult; return this; }

        public CodeSubmission build() {
            return new CodeSubmission(id, user, title, language, fileName, sourceCode, status, submittedAt, reviewResult);
        }
    }
}
