package com.revio.dto;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ReceiptDtos {

    private ReceiptDtos() {}

    /** Sent only by the review service. claimsJson is the canonical receipt payload. */
    public record IssueReceiptRequest(
            @NotBlank @Size(max = 100) String idempotencyKey,
            @NotNull Long submissionId,
            @NotNull Long reviewId,
            @NotNull Long reviewerId,
            String reviewerEmail,
            Long developerId,
            @NotBlank String actorType,
            @NotBlank String decision,
            @NotBlank String claimsJson) {
    }

    public record IssuedReceipt(String receiptId, long seq, String chainHash, String keyId, Instant issuedAt) {
    }

    /** Everything needed to verify a receipt independently: the exact signed text, hashes, signature, key id. */
    public record ReceiptView(String receiptId, long seq, Instant issuedAt, String keyId, String payloadHash,
            String prevHash, String chainHash, String signature, String signedPayload, Object document) {
    }

    /** Safe for anonymous callers: no emails, no free text. */
    public record VerifyResult(String receiptId, boolean valid, boolean payloadHashMatches,
            boolean chainHashMatches, boolean signatureValid, Boolean linkedToPreviousReceipt, String keyId,
            Instant issuedAt, Long submissionId, String decision, String actorType, String headSha,
            Double coveragePct, Boolean overrideUsed) {
    }

    public record PublicKeyInfo(String activeKeyId, String algorithm, String format, List<KeyEntry> keys) {
    }

    public record KeyEntry(String keyId, String publicKey, Instant createdAt) {
    }

    public record ChainReport(boolean valid, long checked, Long firstFailureSeq, String message) {
    }
}
