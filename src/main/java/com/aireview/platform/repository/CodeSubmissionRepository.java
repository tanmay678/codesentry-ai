package com.aireview.platform.repository;

import com.aireview.platform.entity.CodeSubmission;
import com.aireview.platform.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodeSubmissionRepository extends JpaRepository<CodeSubmission, Long> {
    List<CodeSubmission> findByUserOrderBySubmittedAtDesc(User user);
    long countByUser(User user);
    long countByUserAndStatus(User user, CodeSubmission.Status status);
}
