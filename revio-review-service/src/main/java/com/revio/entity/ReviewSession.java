package com.revio.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One reviewer's pass over one snapshot of one submission. Coverage is measured per session. */
@Entity
@Table(name = "review_sessions", indexes = @Index(name = "idx_session_sub", columnList = "submissionId"))
public class ReviewSession {

    @Id
    @Column(length = 36)
    private String id;

    private Long submissionId;
    private Long snapshotId;
    private Long reviewerId;
    private String reviewerEmail;
    @Column(length = 64)
    private String headSha;

    @Enumerated(EnumType.STRING)
    private SessionStatus status = SessionStatus.ACTIVE;

    private Instant startedAt = Instant.now();
    private Instant lastActivityAt = Instant.now();
    private Instant submittedAt;

    private long acceptedDwellMs;
    /** Reported dwell the server refused because it exceeded what wall-clock time allows. */
    private long clampedDwellMs;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public Long getSubmissionId() { return submissionId; }
    public void setSubmissionId(Long v) { this.submissionId = v; }
    public Long getSnapshotId() { return snapshotId; }
    public void setSnapshotId(Long v) { this.snapshotId = v; }
    public Long getReviewerId() { return reviewerId; }
    public void setReviewerId(Long v) { this.reviewerId = v; }
    public String getReviewerEmail() { return reviewerEmail; }
    public void setReviewerEmail(String v) { this.reviewerEmail = v; }
    public String getHeadSha() { return headSha; }
    public void setHeadSha(String v) { this.headSha = v; }
    public SessionStatus getStatus() { return status; }
    public void setStatus(SessionStatus v) { this.status = v; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant v) { this.startedAt = v; }
    public Instant getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(Instant v) { this.lastActivityAt = v; }
    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant v) { this.submittedAt = v; }
    public long getAcceptedDwellMs() { return acceptedDwellMs; }
    public void setAcceptedDwellMs(long v) { this.acceptedDwellMs = v; }
    public long getClampedDwellMs() { return clampedDwellMs; }
    public void setClampedDwellMs(long v) { this.clampedDwellMs = v; }
}
