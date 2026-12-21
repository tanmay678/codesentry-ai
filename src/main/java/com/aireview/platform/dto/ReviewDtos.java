package com.aireview.platform.dto;

import com.aireview.platform.entity.Vulnerability;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class ReviewDtos {

    public record SubmitCodeRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank String language,
            String fileName,
            @NotBlank @Size(max = 60000) String sourceCode
    ) {}

    public record VulnerabilityDto(
            Long id,
            String severity,
            String category,
            String title,
            String description,
            Integer lineNumber,
            String recommendation,
            String source
    ) {
        public static VulnerabilityDto from(Vulnerability v) {
            return new VulnerabilityDto(
                    v.getId(),
                    v.getSeverity().name(),
                    v.getCategory(),
                    v.getTitle(),
                    v.getDescription(),
                    v.getLineNumber(),
                    v.getRecommendation(),
                    v.getSource().name()
            );
        }
    }

    public record SubmissionSummaryDto(
            Long id,
            String title,
            String language,
            String status,
            Instant submittedAt,
            Integer overallScore,
            Integer criticalCount,
            Integer highCount
    ) {}

    public record ReviewDetailDto(
            Long submissionId,
            String title,
            String language,
            String fileName,
            String sourceCode,
            String status,
            Instant submittedAt,
            Integer overallScore,
            String summary,
            String llmModelUsed,
            String llmRawResponse,
            List<VulnerabilityDto> vulnerabilities
    ) {}

    public record DashboardStatsDto(
            long totalSubmissions,
            long completedReviews,
            long pendingReviews,
            double averageScore,
            long criticalOpen,
            long highOpen
    ) {}
}
