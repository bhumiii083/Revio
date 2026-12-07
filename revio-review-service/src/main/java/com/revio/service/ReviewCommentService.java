package com.revio.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.revio.common.error.ApiException;
import com.revio.common.security.AuthenticatedUser;
import com.revio.dto.CommentDtos.CommentResponse;
import com.revio.dto.CommentDtos.CreateCommentRequest;
import com.revio.entity.Review;
import com.revio.entity.ReviewComment;
import com.revio.entity.Submission;
import com.revio.repo.ReviewCommentRepository;
import com.revio.repo.ReviewRepository;
import com.revio.repo.SubmissionRepository;

@Service
public class ReviewCommentService {

    private final ReviewCommentRepository comments;
    private final ReviewRepository reviews;
    private final SubmissionRepository submissions;
    private final AuditService audit;

    public ReviewCommentService(ReviewCommentRepository comments, ReviewRepository reviews,
            SubmissionRepository submissions, AuditService audit) {
        this.comments = comments;
        this.reviews = reviews;
        this.submissions = submissions;
        this.audit = audit;
    }

    /** The review's author can add to it, and the submission's developer can reply. */
    public CommentResponse add(Long reviewId, CreateCommentRequest req, AuthenticatedUser caller) {
        Review r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review not found"));
        Submission s = submissions.findById(r.getSubmissionId())
                .orElseThrow(() -> ApiException.notFound("Submission not found"));
        boolean isReviewer = r.getReviewerId() != null && r.getReviewerId() == caller.userId();
        boolean isDeveloper = s.getDeveloperId() != null && s.getDeveloperId() == caller.userId();
        if (!isReviewer && !isDeveloper) {
            throw ApiException.forbidden("Only the reviewer or the submission's developer can comment on this review");
        }
        ReviewComment c = new ReviewComment();
        c.setReviewId(reviewId);
        c.setSubmissionId(s.getId());
        c.setAuthorId(caller.userId());
        c.setAuthorEmail(caller.email());
        c.setCommentText(req.commentText().trim());
        c.setIssueType(req.issueType());
        c.setFilePath(req.filePath());
        c.setLineNumber(req.lineNumber());
        ReviewComment saved = comments.save(c);
        audit.record("COMMENT_ADDED", caller.email(), "Review", reviewId, "comment " + saved.getId());
        return CommentResponse.from(saved);
    }

    public List<CommentResponse> forReview(Long reviewId, AuthenticatedUser caller) {
        Review r = reviews.findById(reviewId).orElseThrow(() -> ApiException.notFound("Review not found"));
        Submission s = submissions.findById(r.getSubmissionId())
                .orElseThrow(() -> ApiException.notFound("Review not found"));
        if (!SubmissionService.canView(s, caller)) {
            throw ApiException.notFound("Review not found");
        }
        return comments.findByReviewIdOrderByCreatedAtAsc(reviewId).stream().map(CommentResponse::from).toList();
    }
}
