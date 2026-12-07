package com.revio.entity;

import java.time.LocalDateTime;

import com.revio.common.security.ActorType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "reviews", indexes = {
        @Index(name = "idx_review_sub", columnList = "submissionId"),
        @Index(name = "idx_review_reviewer", columnList = "reviewerId") })
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long submissionId;
    private Long reviewerId;
    private String reviewerEmail;

    @Enumerated(EnumType.STRING)
    private ReviewDecision decision;

    private LocalDateTime reviewedAt;

    @Column(length = 2000)
    private String summary;

    @Enumerated(EnumType.STRING)
    private ActorType actorType;

    @Column(length = 36)
    private String sessionId;

    /** Null when no human attention was measured (bot reviews). */
    private Double coveragePct;
    private Boolean overridden;
    @Column(length = 1000)
    private String overrideReason;
    @Column(length = 64)
    private String headSha;

    @Column(length = 36)
    private String receiptId;

    @Enumerated(EnumType.STRING)
    private ReceiptStatus receiptStatus;

    public Review() {
    }

    @PrePersist
    public void prePersist() {
        reviewedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getSubmissionId() { return submissionId; }
    public void setSubmissionId(Long submissionId) { this.submissionId = submissionId; }
    public Long getReviewerId() { return reviewerId; }
    public void setReviewerId(Long reviewerId) { this.reviewerId = reviewerId; }
    public String getReviewerEmail() { return reviewerEmail; }
    public void setReviewerEmail(String reviewerEmail) { this.reviewerEmail = reviewerEmail; }
    public ReviewDecision getDecision() { return decision; }
    public void setDecision(ReviewDecision decision) { this.decision = decision; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public ActorType getActorType() { return actorType == null ? ActorType.HUMAN : actorType; }
    public void setActorType(ActorType actorType) { this.actorType = actorType; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public Double getCoveragePct() { return coveragePct; }
    public void setCoveragePct(Double coveragePct) { this.coveragePct = coveragePct; }
    public boolean isOverridden() { return overridden != null && overridden; }
    public void setOverridden(boolean overridden) { this.overridden = overridden; }
    public String getOverrideReason() { return overrideReason; }
    public void setOverrideReason(String overrideReason) { this.overrideReason = overrideReason; }
    public String getHeadSha() { return headSha; }
    public void setHeadSha(String headSha) { this.headSha = headSha; }
    public String getReceiptId() { return receiptId; }
    public void setReceiptId(String receiptId) { this.receiptId = receiptId; }
    public ReceiptStatus getReceiptStatus() { return receiptStatus; }
    public void setReceiptStatus(ReceiptStatus receiptStatus) { this.receiptStatus = receiptStatus; }
}
