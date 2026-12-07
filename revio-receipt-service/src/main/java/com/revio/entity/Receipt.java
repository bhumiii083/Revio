package com.revio.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** Immutable once written. payloadJson is the exact text that was hashed and signed. */
@Entity
@Table(name = "receipts", indexes = {
        @Index(name = "idx_receipt_sub", columnList = "submissionId"),
        @Index(name = "idx_receipt_seq", columnList = "seq", unique = true) })
public class Receipt {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false)
    private Long seq;

    @Column(nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    private Long submissionId;
    private Long reviewId;
    private Long reviewerId;
    private Long developerId;
    @Column(length = 16)
    private String actorType;
    @Column(length = 24)
    private String decision;

    @Column(nullable = false, length = 2_000_000)
    private String payloadJson;
    @Column(nullable = false, length = 64)
    private String payloadHash;
    @Column(nullable = false, length = 64)
    private String prevHash;
    @Column(nullable = false, length = 64)
    private String chainHash;
    @Column(nullable = false, length = 200)
    private String signature;
    @Column(nullable = false, length = 32)
    private String keyId;
    @Column(nullable = false)
    private Instant issuedAt;

    public String getId() { return id; }
    public void setId(String v) { this.id = v; }
    public Long getSeq() { return seq; }
    public void setSeq(Long v) { this.seq = v; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String v) { this.idempotencyKey = v; }
    public Long getSubmissionId() { return submissionId; }
    public void setSubmissionId(Long v) { this.submissionId = v; }
    public Long getReviewId() { return reviewId; }
    public void setReviewId(Long v) { this.reviewId = v; }
    public Long getReviewerId() { return reviewerId; }
    public void setReviewerId(Long v) { this.reviewerId = v; }
    public Long getDeveloperId() { return developerId; }
    public void setDeveloperId(Long v) { this.developerId = v; }
    public String getActorType() { return actorType; }
    public void setActorType(String v) { this.actorType = v; }
    public String getDecision() { return decision; }
    public void setDecision(String v) { this.decision = v; }
    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String v) { this.payloadJson = v; }
    public String getPayloadHash() { return payloadHash; }
    public void setPayloadHash(String v) { this.payloadHash = v; }
    public String getPrevHash() { return prevHash; }
    public void setPrevHash(String v) { this.prevHash = v; }
    public String getChainHash() { return chainHash; }
    public void setChainHash(String v) { this.chainHash = v; }
    public String getSignature() { return signature; }
    public void setSignature(String v) { this.signature = v; }
    public String getKeyId() { return keyId; }
    public void setKeyId(String v) { this.keyId = v; }
    public Instant getIssuedAt() { return issuedAt; }
    public void setIssuedAt(Instant v) { this.issuedAt = v; }
}
