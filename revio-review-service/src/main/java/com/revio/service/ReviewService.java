package com.revio.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.revio.common.error.ApiException;
import com.revio.common.json.MiniJson;
import com.revio.common.security.ActorType;
import com.revio.common.security.AuthenticatedUser;
import com.revio.common.web.PageResponse;
import com.revio.dto.ReviewDtos.CreateReviewRequest;
import com.revio.dto.ReviewDtos.ReviewResponse;
import com.revio.entity.DiffSnapshot;
import com.revio.entity.PendingReceipt;
import com.revio.entity.ReceiptStatus;
import com.revio.entity.Review;
import com.revio.entity.ReviewComment;
import com.revio.entity.ReviewDecision;
import com.revio.entity.ReviewSession;
import com.revio.entity.SessionStatus;
import com.revio.entity.Submission;
import com.revio.entity.SubmissionStatus;
import com.revio.github.GitHubGateway;
import com.revio.github.GitHubRepoRef;
import com.revio.receipt.ReceiptOutboxService;
import com.revio.repo.DiffSnapshotRepository;
import com.revio.repo.ReviewCommentRepository;
import com.revio.repo.ReviewRepository;
import com.revio.repo.ReviewSessionRepository;
import com.revio.repo.SubmissionRepository;

/**
 * Submitting a review. For humans the decision is gated by the coverage policy (feature A):
 * approving requires that the measured coverage meets policy, or an explicit, recorded override.
 * Every review, approved or not, produces a signed receipt through the outbox.
 */
@Service
public class ReviewService {

    private record Outcome(Long reviewId, Long pendingId, Submission submission, ReviewDecision decision,
            double coveragePct, boolean overridden, String headSha) {}

    private final SubmissionRepository submissions;
    private final ReviewRepository reviews;
    private final ReviewSessionRepository sessions;
    private final ReviewCommentRepository comments;
    private final DiffSnapshotRepository snapshots;
    private final CoverageService coverage;
    private final ReceiptOutboxService outbox;
    private final AuditService audit;
    private final GitHubGateway github;
    private final SubmissionService submissionService;
    private final TransactionTemplate tx;
    private final int overrideMinChars;
    private final long sessionMaxHours;

    public ReviewService(SubmissionRepository submissions, ReviewRepository reviews, ReviewSessionRepository sessions,
            ReviewCommentRepository comments, DiffSnapshotRepository snapshots, CoverageService coverage,
            ReceiptOutboxService outbox, AuditService audit, GitHubGateway github,
            SubmissionService submissionService, PlatformTransactionManager txm,
            @Value("${revio.coverage.override-min-chars:20}") int overrideMinChars,
            @Value("${revio.coverage.session-max-hours:8}") long sessionMaxHours) {
        this.submissions = submissions;
        this.reviews = reviews;
        this.sessions = sessions;
        this.comments = comments;
        this.snapshots = snapshots;
        this.coverage = coverage;
        this.outbox = outbox;
        this.audit = audit;
        this.github = github;
        this.submissionService = submissionService;
        this.tx = new TransactionTemplate(txm);
        this.overrideMinChars = overrideMinChars;
        this.sessionMaxHours = sessionMaxHours;
    }

    public ReviewResponse create(Long submissionId, CreateReviewRequest req, AuthenticatedUser caller) {
        boolean bot = caller.actorType() == ActorType.BOT;
        Outcome out = tx.execute(status -> bot ? botReview(submissionId, req, caller)
                : humanReview(submissionId, req, caller));

        // After commit: best-effort immediate delivery (the scheduler retries if this fails), then GitHub status.
        outbox.tryDeliver(out.pendingId());
        publishGithubStatus(out, caller.email());
        return ReviewResponse.from(reviews.findById(out.reviewId()).orElseThrow());
    }

    // ------------------------------------------------------------------ human path

    private Outcome humanReview(Long submissionId, CreateReviewRequest req, AuthenticatedUser caller) {
        Submission s = submissions.findByIdForUpdate(submissionId)
                .orElseThrow(() -> ApiException.notFound("Submission not found"));
        if (s.getDeveloperId() != null && s.getDeveloperId() == caller.userId()) {
            throw ApiException.forbidden("You cannot review your own submission");
        }
        requireReviewable(s);
        if (req.sessionId() == null || req.sessionId().isBlank()) {
            throw ApiException.badRequest(
                    "sessionId is required: start a review session with POST /review-sessions first");
        }
        ReviewSession rs = sessions.findByIdForUpdate(req.sessionId())
                .orElseThrow(() -> ApiException.notFound("Review session not found"));
        if (rs.getReviewerId() != caller.userId() || !rs.getSubmissionId().equals(submissionId)) {
            throw ApiException.notFound("Review session not found");
        }
        if (rs.getStatus() != SessionStatus.ACTIVE) {
            throw ApiException.conflict("Review session is " + rs.getStatus() + "; start a new session");
        }
        if (rs.getStartedAt().plus(Duration.ofHours(sessionMaxHours)).isBefore(Instant.now())) {
            throw ApiException.conflict("Review session expired; start a new session");
        }
        if (!rs.getHeadSha().equals(s.getHeadSha())) {
            throw ApiException.conflict("The submission changed after this session started; start a new session");
        }

        ReviewDecision decision = req.decision();
        boolean approve = decision == ReviewDecision.APPROVED;
        String summary = req.summary() == null ? null : req.summary().trim();
        if (!approve && (summary == null || summary.length() < 10)) {
            throw ApiException.badRequest("summary (at least 10 characters) is required when rejecting or requesting changes");
        }

        CoverageService.Evaluation ev = coverage.evaluate(rs);
        boolean needsOverride = approve && !ev.result().meetsApprovalPolicy();
        String override = req.overrideReason() == null ? null : req.overrideReason().trim();
        if (needsOverride) {
            if (override == null || override.length() < overrideMinChars) {
                throw ApiException.unprocessable("COVERAGE_POLICY_NOT_MET", policyMessage(ev));
            }
        } else {
            override = null;
        }

        Review r = new Review();
        r.setSubmissionId(submissionId);
        r.setReviewerId(caller.userId());
        r.setReviewerEmail(caller.email());
        r.setDecision(decision);
        r.setSummary(summary);
        r.setActorType(ActorType.HUMAN);
        r.setSessionId(rs.getId());
        r.setCoveragePct(ev.result().coveragePct());
        r.setOverridden(needsOverride);
        r.setOverrideReason(override);
        r.setHeadSha(s.getHeadSha());
        r.setReceiptStatus(ReceiptStatus.PENDING);
        r = reviews.save(r);

        List<ReviewComment> sessionComments = comments.findBySessionIdOrderByCreatedAtAsc(rs.getId());
        for (ReviewComment c : sessionComments) {
            c.setReviewId(r.getId());
        }
        comments.saveAll(sessionComments);

        rs.setStatus(SessionStatus.SUBMITTED);
        rs.setSubmittedAt(Instant.now());
        sessions.save(rs);

        s.setStatus(switch (decision) {
            case APPROVED -> SubmissionStatus.APPROVED;
            case REJECTED -> SubmissionStatus.REJECTED;
            case CHANGES_REQUESTED -> SubmissionStatus.CHANGES_REQUESTED;
        });
        submissions.save(s);

        DiffSnapshot snap = snapshots.findById(rs.getSnapshotId()).orElse(null);
        Map<String, Object> payload = ReceiptPayloadBuilder.build(s, r, rs, ev, snap, coverage.policy().settings(),
                sessionComments.size());
        PendingReceipt pr = outbox.enqueue(r.getId(), MiniJson.canonical(payload));

        audit.record("REVIEW_" + decision.name(), caller.email(), "Submission", submissionId,
                "review " + r.getId() + ", coverage " + ev.result().coveragePct() + "%"
                        + (needsOverride ? ", OVERRIDE: " + override : ""));
        return new Outcome(r.getId(), pr.getId(), s, decision, ev.result().coveragePct(), needsOverride,
                s.getHeadSha());
    }

    private String policyMessage(CoverageService.Evaluation ev) {
        var res = ev.result();
        StringBuilder sb = new StringBuilder("Approval blocked by the review coverage policy: coverage is ")
                .append(res.coveragePct()).append("% (required ")
                .append(coverage.policy().settings().minCoveragePct()).append("%)");
        if (!res.unviewedHighRiskHunkIds().isEmpty()) {
            sb.append(" and ").append(res.unviewedHighRiskHunkIds().size())
                    .append(" high-risk hunk(s) have not been viewed (ids ").append(res.unviewedHighRiskHunkIds())
                    .append(")");
        }
        sb.append(". Review the remaining hunks, or send overrideReason (at least ").append(overrideMinChars)
                .append(" characters) to approve anyway; the override is recorded in the signed receipt.");
        return sb.toString();
    }

    // ------------------------------------------------------------------ bot path

    private Outcome botReview(Long submissionId, CreateReviewRequest req, AuthenticatedUser caller) {
        Submission s = submissions.findByIdForUpdate(submissionId)
                .orElseThrow(() -> ApiException.notFound("Submission not found"));
        requireReviewable(s);
        String summary = req.summary() == null ? null : req.summary().trim();
        if (summary == null || summary.length() < 10) {
            throw ApiException.badRequest("summary (at least 10 characters) is required for automated reviews");
        }
        Review r = new Review();
        r.setSubmissionId(submissionId);
        r.setReviewerId(caller.userId());
        r.setReviewerEmail(caller.email());
        r.setDecision(req.decision());
        r.setSummary(summary);
        r.setActorType(ActorType.BOT);
        r.setOverridden(false);
        r.setHeadSha(s.getHeadSha());
        r.setReceiptStatus(ReceiptStatus.PENDING);
        r = reviews.save(r);

        // An automated review is recorded and receipted, but never decides the submission: a person must.
        if (s.getStatus() == SubmissionStatus.PENDING) {
            s.setStatus(SubmissionStatus.UNDER_REVIEW);
            submissions.save(s);
        }
        DiffSnapshot snap = snapshots.findBySubmissionIdAndHeadSha(submissionId, s.getHeadSha()).orElse(null);
        Map<String, Object> payload = ReceiptPayloadBuilder.build(s, r, null, null, snap,
                coverage.policy().settings(), 0);
        PendingReceipt pr = outbox.enqueue(r.getId(), MiniJson.canonical(payload));
        audit.record("AI_REVIEW_RECORDED", caller.email(), "Submission", submissionId,
                "review " + r.getId() + " decision " + req.decision() + " (does not change submission status)");
        return new Outcome(r.getId(), pr.getId(), s, req.decision(), 0, false, s.getHeadSha());
    }

    // ------------------------------------------------------------------ reads

    public List<ReviewResponse> forSubmission(Long submissionId, AuthenticatedUser caller) {
        submissionService.loadVisible(submissionId, caller);
        return reviews.findBySubmissionIdOrderByReviewedAtDesc(submissionId).stream().map(ReviewResponse::from)
                .toList();
    }

    public PageResponse<ReviewResponse> mine(AuthenticatedUser caller, int page, int size) {
        Page<Review> p = reviews.findByReviewerId(caller.userId(),
                PageRequest.of(Math.max(0, page), AuditService.clamp(size), Sort.by("reviewedAt").descending()));
        return PageResponse.of(p.getContent().stream().map(ReviewResponse::from).toList(), p.getNumber(),
                p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    // ------------------------------------------------------------------ helpers

    private void requireReviewable(Submission s) {
        if (s.getStatus() != SubmissionStatus.PENDING && s.getStatus() != SubmissionStatus.UNDER_REVIEW) {
            throw ApiException.conflict("Submission is " + s.getStatus()
                    + "; it can only be reviewed while PENDING or UNDER_REVIEW");
        }
    }

    private void publishGithubStatus(Outcome out, String reviewer) {
        Submission s = out.submission();
        if (!s.isGithub() || out.headSha() == null) {
            return;
        }
        GitHubGateway.StatusState state;
        String desc;
        switch (out.decision()) {
            case APPROVED -> {
                state = GitHubGateway.StatusState.SUCCESS;
                desc = "Approved by " + reviewer + ", coverage " + out.coveragePct() + "%"
                        + (out.overridden() ? " (override recorded)" : "");
            }
            case REJECTED -> {
                state = GitHubGateway.StatusState.FAILURE;
                desc = "Rejected by " + reviewer;
            }
            default -> {
                state = GitHubGateway.StatusState.FAILURE;
                desc = "Changes requested by " + reviewer;
            }
        }
        // An AI/bot review does not decide the submission, so it must not flip the commit status.
        if (s.getStatus() == SubmissionStatus.UNDER_REVIEW || s.getStatus() == SubmissionStatus.PENDING) {
            return;
        }
        github.publishStatus(new GitHubRepoRef(s.getRepoOwner(), s.getRepoName()), out.headSha(), state, desc,
                submissionService.targetUrl(s.getId()));
    }
}
