package com.revio.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.revio.common.security.ActorType;
import com.revio.coverage.CoveragePolicy;
import com.revio.entity.DiffFile;
import com.revio.entity.DiffHunk;
import com.revio.entity.DiffSnapshot;
import com.revio.entity.Review;
import com.revio.entity.ReviewSession;
import com.revio.entity.Submission;

/**
 * Builds the claims that go into a signed review receipt: who reviewed what, which exact commit,
 * what the author declared about AI use, and exactly which parts of the diff were (and were not)
 * on the reviewer's screen. Receipts carry measured facts, never a claim of understanding.
 */
final class ReceiptPayloadBuilder {

    private ReceiptPayloadBuilder() {}

    static Map<String, Object> build(Submission s, Review r, ReviewSession rs, CoverageService.Evaluation ev,
            DiffSnapshot snap, CoveragePolicy.Settings policy, int commentCount) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("version", "revio-review-receipt/1");

        Map<String, Object> sub = new LinkedHashMap<>();
        sub.put("id", s.getId());
        sub.put("title", s.getTitle());
        sub.put("source", s.isGithub() ? "GITHUB" : "MANUAL");
        sub.put("githubUrl", s.getGithubUrl());
        sub.put("branch", s.getBranchName());
        sub.put("baseSha", snap == null ? null : snap.getBaseSha());
        sub.put("headSha", r.getHeadSha());
        sub.put("pullRequestNumber", s.getPullRequestNumber());
        sub.put("developerId", s.getDeveloperId());
        sub.put("developerEmail", s.getDeveloperEmail());
        m.put("submission", sub);

        Map<String, Object> decl = new LinkedHashMap<>();
        decl.put("aiAssisted", s.isAiAssisted());
        decl.put("aiTools", s.getAiTools());
        decl.put("aiVerificationNotes", s.getAiVerificationNotes());
        m.put("authorDeclaration", decl);

        Map<String, Object> reviewer = new LinkedHashMap<>();
        reviewer.put("id", r.getReviewerId());
        reviewer.put("email", r.getReviewerEmail());
        reviewer.put("actorType", r.getActorType().name());
        m.put("reviewer", reviewer);

        Map<String, Object> rev = new LinkedHashMap<>();
        rev.put("id", r.getId());
        rev.put("decision", r.getDecision().name());
        rev.put("summary", r.getSummary());
        rev.put("commentCount", commentCount);
        rev.put("reviewedAt", Instant.now().toString());
        m.put("review", rev);

        Map<String, Object> over = new LinkedHashMap<>();
        over.put("used", r.isOverridden());
        over.put("reason", r.getOverrideReason());
        m.put("override", over);

        Map<String, Object> pol = new LinkedHashMap<>();
        pol.put("minCoveragePct", policy.minCoveragePct());
        pol.put("highRiskThreshold", policy.highRiskThreshold());
        pol.put("baseDwellMs", policy.baseDwellMs());
        pol.put("msPerChangedLine", policy.msPerChangedLine());
        pol.put("maxRequiredDwellMs", policy.maxRequiredDwellMs());
        m.put("policy", pol);

        if (snap != null) {
            Map<String, Object> sn = new LinkedHashMap<>();
            sn.put("diffHash", snap.getDiffHash());
            sn.put("fileCount", snap.getFileCount());
            sn.put("hunkCount", snap.getHunkCount());
            sn.put("source", snap.getSource());
            m.put("snapshot", sn);
        }

        Map<String, Object> cov = new LinkedHashMap<>();
        if (ev == null || rs == null || r.getActorType() == ActorType.BOT) {
            cov.put("measured", false);
            cov.put("reason", "Automated reviewer: no human attention was measured");
        } else {
            CoveragePolicy.Result res = ev.result();
            cov.put("measured", true);
            cov.put("coveragePct", res.coveragePct());
            cov.put("viewedHunks", res.viewedHunks());
            cov.put("totalHunks", res.totalHunks());
            cov.put("viewedChangedLines", res.viewedChangedLines());
            cov.put("totalChangedLines", res.totalChangedLines());
            cov.put("meetsPolicy", res.meetsApprovalPolicy());
            cov.put("sessionSeconds", Duration.between(rs.getStartedAt(), Instant.now()).toSeconds());
            cov.put("acceptedDwellMs", rs.getAcceptedDwellMs());
            cov.put("clampedDwellMs", rs.getClampedDwellMs());

            List<Object> skippedHigh = new ArrayList<>();
            for (Long id : res.unviewedHighRiskHunkIds()) {
                DiffHunk h = ev.hunksById().get(id);
                DiffFile f = ev.filesById().get(h.getFileId());
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("hunkId", id);
                one.put("path", f == null ? null : f.getPath());
                one.put("header", h.getHeader());
                one.put("risk", h.getRiskScore());
                skippedHigh.add(one);
            }
            cov.put("unviewedHighRiskHunks", skippedHigh);

            List<Object> hunkList = new ArrayList<>();
            Set<Long> filesWithHunks = new HashSet<>();
            for (CoveragePolicy.HunkInput in : ev.inputs()) {
                DiffHunk h = ev.hunksById().get(in.hunkId());
                filesWithHunks.add(h.getFileId());
                Map<String, Object> one = new LinkedHashMap<>();
                one.put("hunkId", in.hunkId());
                one.put("path", in.path());
                one.put("header", h.getHeader());
                one.put("hash", h.getContentHash());
                one.put("changedLines", in.changedLines());
                one.put("risk", in.riskScore());
                one.put("requiredDwellMs", in.requiredDwellMs());
                one.put("dwellMs", in.dwellMs());
                one.put("viewed", in.viewed());
                hunkList.add(one);
            }
            cov.put("hunks", hunkList);

            List<Object> notReviewable = new ArrayList<>();
            for (DiffFile f : ev.filesById().values()) {
                if (!filesWithHunks.contains(f.getId())) {
                    notReviewable.add(f.getPath() + (f.isBinary() ? " (binary)" : " (no line changes)"));
                }
            }
            cov.put("filesWithoutReviewableHunks", notReviewable);
        }
        m.put("coverage", cov);
        return m;
    }
}
