package com.revio.dto;

import java.time.LocalDateTime;

import com.revio.entity.IssueType;
import com.revio.entity.ReviewComment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class CommentDtos {

    private CommentDtos() {}

    public record CreateCommentRequest(@NotBlank @Size(max = 2000) String commentText, IssueType issueType,
            @Size(max = 500) String filePath, Integer lineNumber) {
    }

    public record CommentResponse(Long id, Long reviewId, String sessionId, Long submissionId, Long authorId,
            String authorEmail, String commentText, IssueType issueType, String filePath, Long hunkId,
            Integer lineNumber, LocalDateTime createdAt) {

        public static CommentResponse from(ReviewComment c) {
            return new CommentResponse(c.getId(), c.getReviewId(), c.getSessionId(), c.getSubmissionId(),
                    c.getAuthorId(), c.getAuthorEmail(), c.getCommentText(), c.getIssueType(), c.getFilePath(),
                    c.getHunkId(), c.getLineNumber(), c.getCreatedAt());
        }
    }
}
