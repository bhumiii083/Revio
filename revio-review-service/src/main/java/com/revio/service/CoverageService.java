package com.revio.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.revio.coverage.CoveragePolicy;
import com.revio.dto.SessionDtos.CoverageSummary;
import com.revio.entity.DiffFile;
import com.revio.entity.DiffHunk;
import com.revio.entity.HunkCoverage;
import com.revio.entity.ReviewSession;
import com.revio.repo.DiffFileRepository;
import com.revio.repo.DiffHunkRepository;
import com.revio.repo.HunkCoverageRepository;

@Service
public class CoverageService {

    public record Evaluation(CoveragePolicy.Result result, List<CoveragePolicy.HunkInput> inputs,
            Map<Long, DiffHunk> hunksById, Map<Long, DiffFile> filesById, Map<Long, HunkCoverage> coverageByHunk) {

        public CoverageSummary summary() {
            return new CoverageSummary(result.coveragePct(), result.viewedHunks(), result.totalHunks(),
                    result.viewedChangedLines(), result.totalChangedLines(), result.unviewedHighRiskHunkIds(),
                    result.meetsApprovalPolicy());
        }
    }

    private final CoveragePolicy policy;
    private final DiffFileRepository files;
    private final DiffHunkRepository hunks;
    private final HunkCoverageRepository coverage;

    public CoverageService(CoveragePolicy policy, DiffFileRepository files, DiffHunkRepository hunks,
            HunkCoverageRepository coverage) {
        this.policy = policy;
        this.files = files;
        this.hunks = hunks;
        this.coverage = coverage;
    }

    public CoveragePolicy policy() {
        return policy;
    }

    public Evaluation evaluate(ReviewSession session) {
        List<DiffHunk> allHunks = hunks.findBySnapshotIdOrderByFileIdAscHunkIndexAsc(session.getSnapshotId());
        Map<Long, DiffFile> fileMap = new HashMap<>();
        for (DiffFile f : files.findBySnapshotId(session.getSnapshotId())) {
            fileMap.put(f.getId(), f);
        }
        Map<Long, HunkCoverage> cov = new HashMap<>();
        for (HunkCoverage c : coverage.findBySessionId(session.getId())) {
            cov.put(c.getHunkId(), c);
        }
        Map<Long, DiffHunk> hunkMap = new HashMap<>();
        List<CoveragePolicy.HunkInput> inputs = new ArrayList<>();
        for (DiffHunk h : allHunks) {
            hunkMap.put(h.getId(), h);
            HunkCoverage c = cov.get(h.getId());
            DiffFile f = fileMap.get(h.getFileId());
            inputs.add(new CoveragePolicy.HunkInput(h.getId(), f == null ? "" : f.getPath(), h.getChangedLines(),
                    h.getRiskScore(), h.getRequiredDwellMs(), c == null ? 0 : c.getDwellMs()));
        }
        return new Evaluation(policy.evaluate(inputs), inputs, hunkMap, fileMap, cov);
    }
}
