package com.revio.dto;

import java.time.LocalDateTime;

import com.revio.entity.Submission;
import com.revio.entity.SubmissionStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class SubmissionDtos {

    private SubmissionDtos() {}

    /**
     * Provide EITHER (githubUrl + branchName) OR diffText (a unified diff, e.g. from `git diff`).
     * If the work was AI-assisted, say so and describe what you personally verified.
     */
    public record CreateSubmissionRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 2000) String description,
            @Size(max = 500) String githubUrl,
            @Size(max = 255) String branchName,
            @Size(max = 255) String baseBranch,
            Integer pullRequestNumber,
            @Size(max = 3_000_000) String diffText,
            Boolean aiAssisted,
            @Size(max = 255) String aiTools,
            @Size(max = 2000) String aiVerificationNotes) {
    }

    public record ResubmitRequest(@Size(max = 3_000_000) String diffText) {
    }

    public record SubmissionResponse(Long id, String title, String description, String githubUrl, String branchName,
            String baseBranch, Integer pullRequestNumber, String headSha, String source, SubmissionStatus status,
            Long developerId, String developerEmail, boolean aiAssisted, String aiTools, String aiVerificationNotes,
            LocalDateTime createdAt, LocalDateTime updatedAt) {

        public static SubmissionResponse from(Submission s) {
            return new SubmissionResponse(s.getId(), s.getTitle(), s.getDescription(), s.getGithubUrl(),
                    s.getBranchName(), s.getBaseBranch(), s.getPullRequestNumber(), s.getHeadSha(),
                    s.isGithub() ? "GITHUB" : "MANUAL", s.getStatus(), s.getDeveloperId(), s.getDeveloperEmail(),
                    s.isAiAssisted(), s.getAiTools(), s.getAiVerificationNotes(), s.getCreatedAt(), s.getUpdatedAt());
        }
    }
}
