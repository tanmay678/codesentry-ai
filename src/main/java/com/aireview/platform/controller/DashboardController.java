package com.aireview.platform.controller;

import com.aireview.platform.dto.ReviewDtos;
import com.aireview.platform.entity.CodeSubmission;
import com.aireview.platform.entity.ReviewResult;
import com.aireview.platform.entity.User;
import com.aireview.platform.entity.Vulnerability;
import com.aireview.platform.repository.CodeSubmissionRepository;
import com.aireview.platform.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final CodeSubmissionRepository submissionRepository;
    private final UserService userService;

    public DashboardController(CodeSubmissionRepository submissionRepository, UserService userService) {
        this.submissionRepository = submissionRepository;
        this.userService = userService;
    }

    @GetMapping("/stats")
    @Transactional(readOnly = true)
    public ResponseEntity<ReviewDtos.DashboardStatsDto> stats(Authentication auth) {
        User user = userService.getByUsername(auth.getName());
        List<CodeSubmission> submissions = submissionRepository.findByUserOrderBySubmittedAtDesc(user);

        long total = submissions.size();
        long completed = submissions.stream().filter(s -> s.getStatus() == CodeSubmission.Status.COMPLETED).count();
        long pending = submissions.stream()
                .filter(s -> s.getStatus() == CodeSubmission.Status.PENDING || s.getStatus() == CodeSubmission.Status.ANALYZING)
                .count();

        List<ReviewResult> results = submissions.stream()
                .map(CodeSubmission::getReviewResult)
                .filter(r -> r != null)
                .toList();

        double avgScore = results.stream().mapToInt(ReviewResult::getOverallScore).average().orElse(0.0);

        long criticalOpen = results.stream()
                .flatMap(r -> r.getVulnerabilities().stream())
                .filter(v -> v.getSeverity() == Vulnerability.Severity.CRITICAL)
                .count();
        long highOpen = results.stream()
                .flatMap(r -> r.getVulnerabilities().stream())
                .filter(v -> v.getSeverity() == Vulnerability.Severity.HIGH)
                .count();

        return ResponseEntity.ok(new ReviewDtos.DashboardStatsDto(
                total, completed, pending, Math.round(avgScore * 10.0) / 10.0, criticalOpen, highOpen));
    }
}
