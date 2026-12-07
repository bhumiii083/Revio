package com.revio.dto;

import java.time.Instant;
import java.util.List;

import com.revio.entity.SessionStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class SessionDtos {

    private SessionDtos() {}

    public record StartSessionRequest(@NotNull Long submissionId) {
    }

    public record HunkView(Long id, int index, String header, int oldStart, int oldLines, int newStart, int newLines,
            String content, int changedLines, int riskScore, List<String> riskReasons, long requiredDwellMs,
            long dwellMs, boolean viewed) {
    }

    public record FileView(Long id, String path, String oldPath, String changeType, boolean binary, int additions,
            int deletions, int riskScore, List<String> riskReasons, int orderIndex, List<HunkView> hunks) {
    }

    public record CoverageSummary(double coveragePct, int viewedHunks, int totalHunks, int viewedChangedLines,
            int totalChangedLines, List<Long> unviewedHighRiskHunkIds, boolean meetsApprovalPolicy) {
    }

    public record PolicyView(double minCoveragePct, int highRiskThreshold, long baseDwellMs, long msPerChangedLine,
            long maxRequiredDwellMs) {
    }

    public record SessionResponse(String id, Long submissionId, SessionStatus status, Instant startedAt,
            String headSha, String baseSha, String order, PolicyView policy, CoverageSummary coverage,
            List<FileView> files) {
    }

    /** dwellMs = how long (since the last report) this hunk was actually visible on the reviewer's screen. */
    public record HunkEvent(@NotNull Long hunkId, @NotNull @Min(0) @Max(600_000) Long dwellMs) {
    }

    public record RecordEventsRequest(@NotEmpty @Size(max = 200) List<@Valid HunkEvent> events) {
    }

    public record SessionCommentRequest(@NotBlank @Size(max = 2000) String commentText,
            com.revio.entity.IssueType issueType, @Size(max = 500) String filePath, Long hunkId, Integer lineNumber) {
    }
}
