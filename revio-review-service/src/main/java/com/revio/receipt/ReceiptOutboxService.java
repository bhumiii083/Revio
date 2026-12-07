package com.revio.receipt;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.revio.entity.PendingReceipt;
import com.revio.entity.ReceiptStatus;
import com.revio.entity.Review;
import com.revio.entity.Submission;
import com.revio.repo.PendingReceiptRepository;
import com.revio.repo.ReviewRepository;
import com.revio.repo.SubmissionRepository;

/**
 * Reliable delivery of receipt payloads. The review and its outbox row are committed together;
 * this service then delivers to the receipt service and retries with backoff until it succeeds.
 */
@Service
public class ReceiptOutboxService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptOutboxService.class);
    private static final int MAX_ATTEMPTS = 40;

    private final PendingReceiptRepository pending;
    private final ReviewRepository reviews;
    private final SubmissionRepository submissions;
    private final ReceiptClient client;
    private final TransactionTemplate tx;

    public ReceiptOutboxService(PendingReceiptRepository pending, ReviewRepository reviews,
            SubmissionRepository submissions, ReceiptClient client, PlatformTransactionManager txm) {
        this.pending = pending;
        this.reviews = reviews;
        this.submissions = submissions;
        this.client = client;
        this.tx = new TransactionTemplate(txm);
    }

    /** Call inside the transaction that saves the review. */
    public PendingReceipt enqueue(Long reviewId, String payloadJson) {
        PendingReceipt p = new PendingReceipt();
        p.setReviewId(reviewId);
        p.setPayloadJson(payloadJson);
        return pending.save(p);
    }

    /** Never throws. Safe to call from request threads and the scheduler; the receipt service is idempotent. */
    public void tryDeliver(Long pendingId) {
        try {
            PendingReceipt p = pending.findById(pendingId).orElse(null);
            if (p == null || p.getStatus() != ReceiptStatus.PENDING) {
                return;
            }
            Review r = reviews.findById(p.getReviewId()).orElse(null);
            Submission s = r == null ? null : submissions.findById(r.getSubmissionId()).orElse(null);
            if (r == null || s == null) {
                markFailed(pendingId, "review or submission no longer exists");
                return;
            }
            try {
                String receiptId = client.issue("review-" + r.getId(), s.getId(), r.getId(), r.getReviewerId(),
                        r.getReviewerEmail(), s.getDeveloperId(), r.getActorType().name(), r.getDecision().name(),
                        p.getPayloadJson());
                tx.executeWithoutResult(status -> {
                    Review rr = reviews.findById(r.getId()).orElseThrow();
                    rr.setReceiptId(receiptId);
                    rr.setReceiptStatus(ReceiptStatus.ISSUED);
                    reviews.save(rr);
                    PendingReceipt pp = pending.findById(pendingId).orElseThrow();
                    pp.setStatus(ReceiptStatus.ISSUED);
                    pp.setLastError(null);
                    pending.save(pp);
                });
            } catch (RuntimeException e) {
                recordFailure(pendingId, e);
            }
        } catch (RuntimeException e) {
            log.warn("Receipt delivery for pending {} crashed: {}", pendingId, e.toString());
        }
    }

    @Scheduled(fixedDelayString = "${revio.receipt.retry-ms:30000}", initialDelayString = "${revio.receipt.retry-ms:30000}")
    public void retryDue() {
        List<PendingReceipt> due = pending.findByStatusAndNextAttemptAtBeforeOrderByIdAsc(ReceiptStatus.PENDING,
                Instant.now(), PageRequest.of(0, 25));
        for (PendingReceipt p : due) {
            tryDeliver(p.getId());
        }
    }

    private void recordFailure(Long pendingId, RuntimeException e) {
        tx.executeWithoutResult(status -> {
            PendingReceipt p = pending.findById(pendingId).orElseThrow();
            int attempts = p.getAttempts() + 1;
            p.setAttempts(attempts);
            String msg = String.valueOf(e.getMessage());
            p.setLastError(msg.length() > 480 ? msg.substring(0, 480) : msg);
            long backoff = Math.min(900, 10L * (1L << Math.min(attempts, 7)));
            p.setNextAttemptAt(Instant.now().plusSeconds(backoff));
            if (attempts >= MAX_ATTEMPTS) {
                p.setStatus(ReceiptStatus.FAILED);
                reviews.findById(p.getReviewId()).ifPresent(r -> {
                    r.setReceiptStatus(ReceiptStatus.FAILED);
                    reviews.save(r);
                });
            }
            pending.save(p);
        });
        log.warn("Receipt delivery for pending {} failed (will retry): {}", pendingId, e.toString());
    }

    private void markFailed(Long pendingId, String why) {
        tx.executeWithoutResult(status -> {
            PendingReceipt p = pending.findById(pendingId).orElseThrow();
            p.setStatus(ReceiptStatus.FAILED);
            p.setLastError(why);
            pending.save(p);
        });
    }
}
