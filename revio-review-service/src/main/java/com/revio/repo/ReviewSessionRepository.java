package com.revio.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.revio.entity.ReviewSession;
import com.revio.entity.SessionStatus;

import jakarta.persistence.LockModeType;

public interface ReviewSessionRepository extends JpaRepository<ReviewSession, String> {

    Optional<ReviewSession> findFirstBySubmissionIdAndReviewerIdAndStatusOrderByStartedAtDesc(Long submissionId,
            Long reviewerId, SessionStatus status);

    List<ReviewSession> findBySubmissionIdAndStatus(Long submissionId, SessionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ReviewSession s where s.id = :id")
    Optional<ReviewSession> findByIdForUpdate(@Param("id") String id);
}
