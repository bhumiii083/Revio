package com.revio.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.revio.entity.Submission;
import com.revio.entity.SubmissionStatus;

import jakarta.persistence.LockModeType;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    Page<Submission> findByDeveloperId(Long developerId, Pageable pageable);

    Page<Submission> findByStatus(SubmissionStatus status, Pageable pageable);

    List<Submission> findByRepoOwnerIgnoreCaseAndRepoNameIgnoreCaseAndBranchNameAndStatusIn(String owner, String repo,
            String branch, Collection<SubmissionStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Submission s where s.id = :id")
    Optional<Submission> findByIdForUpdate(@Param("id") Long id);
}
