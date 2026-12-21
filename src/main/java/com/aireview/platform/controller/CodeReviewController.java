package com.aireview.platform.controller;

import com.aireview.platform.dto.ReviewDtos;
import com.aireview.platform.entity.CodeSubmission;
import com.aireview.platform.entity.ReviewResult;
import com.aireview.platform.entity.User;
import com.aireview.platform.entity.Vulnerability;
import com.aireview.platform.repository.CodeSubmissionRepository;
import com.aireview.platform.service.CodeAnalysisService;
import com.aireview.platform.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reviews")
public class CodeReviewController {

    private final CodeSubmissionRepository submissionRepository;
    private final CodeAnalysisService codeAnalysisService;
    private final UserService userService;

    public CodeReviewController(CodeSubmissionRepository submissionRepository,
                                 CodeAnalysisService codeAnalysisService,
                                 UserService userService) {
        this.submissionRepository = submissionRepository;
        this.codeAnalysisService = codeAnalysisService;
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<?> submit(@Valid @RequestBody ReviewDtos.SubmitCodeRequest req, Authentication auth) {
        User user = userService.getByUsername(auth.getName());

        CodeSubmission submission = CodeSubmission.builder()
                .user(user)
                .title(req.title())
                .language(req.language())
                .fileName(req.fileName())
                .sourceCode(req.sourceCode())
                .status(CodeSubmission.Status.PENDING)
                .build();

        submission = submissionRepository.save(submission);

        // Run synchronously for simplicity/demo purposes. For production scale,
        // dispatch this to an async executor / message queue and poll status.
        try {
            ReviewResult result = codeAnalysisService.runFullAnalysis(submission);
            return ResponseEntity.ok(toDetailDto(submission, result));
        } catch (Exception ex) {
            submission.setStatus(CodeSubmission.Status.FAILED);
            submissionRepository.save(submission);
            return ResponseEntity.status(500).body(Map.of("error", "Analysis failed: " + ex.getMessage()));
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<List<ReviewDtos.SubmissionSummaryDto>> listMine(Authentication auth) {
        User user = userService.getByUsername(auth.getName());
        List<CodeSubmission> submissions = submissionRepository.findByUserOrderBySubmittedAtDesc(user);

        List<ReviewDtos.SubmissionSummaryDto> dtos = submissions.stream().map(s -> {
            ReviewResult r = s.getReviewResult();
            long critical = r == null ? 0 : r.getVulnerabilities().stream()
                    .filter(v -> v.getSeverity() == Vulnerability.Severity.CRITICAL).count();
            long high = r == null ? 0 : r.getVulnerabilities().stream()
                    .filter(v -> v.getSeverity() == Vulnerability.Severity.HIGH).count();

            return new ReviewDtos.SubmissionSummaryDto(
                    s.getId(), s.getTitle(), s.getLanguage(), s.getStatus().name(), s.getSubmittedAt(),
                    r == null ? null : r.getOverallScore(),
                    (int) critical, (int) high
            );
        }).toList();

        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getOne(@PathVariable Long id, Authentication auth) {
        User user = userService.getByUsername(auth.getName());
        CodeSubmission submission = submissionRepository.findById(id).orElse(null);

        if (submission == null || !submission.getUser().getId().equals(user.getId())) {
            return ResponseEntity.status(404).body(Map.of("error", "Submission not found"));
        }

        return ResponseEntity.ok(toDetailDto(submission, submission.getReviewResult()));
    }

    private ReviewDtos.ReviewDetailDto toDetailDto(CodeSubmission submission, ReviewResult result) {
        List<ReviewDtos.VulnerabilityDto> vulns = result == null ? List.of() :
                result.getVulnerabilities().stream().map(ReviewDtos.VulnerabilityDto::from).toList();

        return new ReviewDtos.ReviewDetailDto(
                submission.getId(),
                submission.getTitle(),
                submission.getLanguage(),
                submission.getFileName(),
                submission.getSourceCode(),
                submission.getStatus().name(),
                submission.getSubmittedAt(),
                result == null ? null : result.getOverallScore(),
                result == null ? null : result.getSummary(),
                result == null ? null : result.getLlmModelUsed(),
                result == null ? null : result.getLlmRawResponse(),
                vulns
        );
    }
}
