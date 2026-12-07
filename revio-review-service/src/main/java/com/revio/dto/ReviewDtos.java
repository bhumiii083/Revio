package com.revio.dto;

import java.time.LocalDateTime;

import com.revio.common.security.ActorType;
import com.revio.entity.Review;
import com.revio.entity.ReceiptStatus;
import com.revio.entity.ReviewDecision;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ReviewDtos {

    private ReviewDtos() {}

    /**
     * sessionId is required for human reviewers (it is what proves what they looked at).
     * overrideReason is required to approve when the coverage policy is not met.
     */
    public record CreateReviewRequest(@NotNull ReviewDecision decision, String sessionId,
            @Size(max = 2000) String summary, @Size(max = 1000) String overrideReason) {
    }

    public record ReviewResponse(Long id, Long submissionId, Long reviewerId, String reviewerEmail,
            ReviewDecision decision, LocalDateTime reviewedAt, String summary, ActorType actorType, String sessionId,
            Double coveragePct, boolean overridden, String overrideReason, String headSha, String receiptId,
            ReceiptStatus receiptStatus) {

        public static ReviewResponse from(Review r) {
            return new ReviewResponse(r.getId(), r.getSubmissionId(), r.getReviewerId(), r.getReviewerEmail(),
                    r.getDecision(), r.getReviewedAt(), r.getSummary(), r.getActorType(), r.getSessionId(),
                    r.getCoveragePct(), r.isOverridden(), r.getOverrideReason(), r.getHeadSha(), r.getReceiptId(),
                    r.getReceiptStatus());
        }
    }
}
