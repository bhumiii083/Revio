package com.revio.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Outbox row: the review decision and the receipt payload are saved in ONE database transaction.
 * Delivery to the receipt service happens afterwards and is retried until it succeeds, so a
 * receipt-service outage can never lose a receipt or block a review.
 */
@Entity
@Table(name = "pending_receipts")
public class PendingReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private Long reviewId;

    @Column(length = 2_000_000)
    private String payloadJson;

    @Enumerated(EnumType.STRING)
    private ReceiptStatus status = ReceiptStatus.PENDING;

    private int attempts;
    private Instant nextAttemptAt = Instant.now();
    @Column(length = 500)
    private String lastError;
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Long getReviewId() { return reviewId; }
    public void setReviewId(Long v) { this.reviewId = v; }
    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String v) { this.payloadJson = v; }
    public ReceiptStatus getStatus() { return status; }
    public void setStatus(ReceiptStatus v) { this.status = v; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int v) { this.attempts = v; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(Instant v) { this.nextAttemptAt = v; }
    public String getLastError() { return lastError; }
    public void setLastError(String v) { this.lastError = v; }
    public Instant getCreatedAt() { return createdAt; }
}
