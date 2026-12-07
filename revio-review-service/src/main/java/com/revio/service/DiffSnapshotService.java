package com.revio.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.revio.common.crypto.Sha256;
import com.revio.common.error.ApiException;
import com.revio.coverage.CoveragePolicy;
import com.revio.diff.DependencyOrderer;
import com.revio.diff.DiffParser;
import com.revio.diff.DiffTooLargeException;
import com.revio.diff.ParsedDiff;
import com.revio.diff.RiskScorer;
import com.revio.entity.DiffFile;
import com.revio.entity.DiffHunk;
import com.revio.entity.DiffSnapshot;
import com.revio.repo.DiffFileRepository;
import com.revio.repo.DiffHunkRepository;
import com.revio.repo.DiffSnapshotRepository;

/** Parses a diff, scores risk, computes the three review orders, and stores the frozen snapshot. */
@Service
public class DiffSnapshotService {

    private final DiffParser parser;
    private final CoveragePolicy policy;
    private final DiffSnapshotRepository snapshots;
    private final DiffFileRepository files;
    private final DiffHunkRepository hunks;

    public DiffSnapshotService(DiffParser parser, CoveragePolicy policy, DiffSnapshotRepository snapshots,
            DiffFileRepository files, DiffHunkRepository hunks) {
        this.parser = parser;
        this.policy = policy;
        this.snapshots = snapshots;
        this.files = files;
        this.hunks = hunks;
    }

    /** Throws 422 for oversized or empty diffs. Used for early validation of manual submissions too. */
    public ParsedDiff parseOrReject(String diffText) {
        ParsedDiff parsed;
        try {
            parsed = parser.parse(diffText);
        } catch (DiffTooLargeException e) {
            throw ApiException.unprocessable("DIFF_TOO_LARGE", e.getMessage() + "; split the change into smaller submissions");
        }
        if (parsed.files.isEmpty()) {
            throw ApiException.unprocessable("NO_CHANGES", "The diff contains no file changes to review");
        }
        return parsed;
    }

    public DiffSnapshot create(Long submissionId, String baseSha, String headSha, String diffText, String source) {
        ParsedDiff parsed = parseOrReject(diffText);

        int n = parsed.files.size();
        List<Integer> fileRisk = new ArrayList<>();
        List<List<RiskScorer.Risk>> hunkRisk = new ArrayList<>();
        List<DependencyOrderer.Item> items = new ArrayList<>();
        for (ParsedDiff.File f : parsed.files) {
            RiskScorer.Risk base = RiskScorer.scoreFileBase(f);
            int max = base.score();
            List<RiskScorer.Risk> hr = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            for (ParsedDiff.Hunk h : f.hunks) {
                RiskScorer.Risk r = RiskScorer.scoreHunk(f, h);
                hr.add(r);
                max = f.hunks.isEmpty() ? max : Math.max(max, r.score());
                for (String line : h.content.split("\n")) {
                    if (!line.startsWith("-") && !line.startsWith("\\") && !line.isEmpty()) {
                        text.append(line, 1, line.length()).append('\n');
                    }
                }
            }
            fileRisk.add(max);
            hunkRisk.add(hr);
            items.add(new DependencyOrderer.Item(f.path, f.changeType, max, text.toString()));
        }
        int[] posDep = positions(DependencyOrderer.dependencyOrder(items), n);
        int[] posRisk = positions(DependencyOrderer.riskOrder(items), n);
        int[] posAlpha = positions(DependencyOrderer.alphabeticalOrder(items), n);

        DiffSnapshot snap = new DiffSnapshot();
        snap.setSubmissionId(submissionId);
        snap.setBaseSha(baseSha);
        snap.setHeadSha(headSha);
        snap.setSource(source);
        snap.setDiffHash(Sha256.hex(diffText));
        snap.setFileCount(n);
        snap.setHunkCount(parsed.totalHunks());
        snap = snapshots.save(snap);

        for (int i = 0; i < n; i++) {
            ParsedDiff.File f = parsed.files.get(i);
            DiffFile df = new DiffFile();
            df.setSnapshotId(snap.getId());
            df.setPath(f.path);
            df.setOldPath(f.oldPath);
            df.setChangeType(f.changeType.name());
            df.setBinary(f.binary);
            df.setAdditions(f.additions);
            df.setDeletions(f.deletions);
            RiskScorer.Risk fileBase = RiskScorer.scoreFileBase(f);
            df.setRiskScore(fileRisk.get(i));
            df.setRiskReasons(String.join(" | ", fileBase.reasons()));
            df.setOrderDependency(posDep[i]);
            df.setOrderRisk(posRisk[i]);
            df.setOrderAlpha(posAlpha[i]);
            df = files.save(df);

            List<DiffHunk> toSave = new ArrayList<>();
            for (int j = 0; j < f.hunks.size(); j++) {
                ParsedDiff.Hunk h = f.hunks.get(j);
                RiskScorer.Risk r = hunkRisk.get(i).get(j);
                DiffHunk dh = new DiffHunk();
                dh.setSnapshotId(snap.getId());
                dh.setFileId(df.getId());
                dh.setHunkIndex(j);
                dh.setHeader(h.header.length() > 500 ? h.header.substring(0, 500) : h.header);
                dh.setOldStart(h.oldStart);
                dh.setOldLines(h.oldLines);
                dh.setNewStart(h.newStart);
                dh.setNewLines(h.newLines);
                dh.setContent(h.content);
                dh.setChangedLines(h.changedLines);
                dh.setContentHash(Sha256.hex(f.path + "\n" + h.header + "\n" + h.content));
                dh.setRiskScore(r.score());
                String reasons = String.join(" | ", r.reasons());
                dh.setRiskReasons(reasons.length() > 1000 ? reasons.substring(0, 1000) : reasons);
                dh.setRequiredDwellMs(policy.requiredDwellMs(h.changedLines));
                toSave.add(dh);
            }
            hunks.saveAll(toSave);
        }
        return snap;
    }

    private static int[] positions(List<Integer> order, int n) {
        int[] pos = new int[n];
        for (int rank = 0; rank < order.size(); rank++) {
            pos[order.get(rank)] = rank;
        }
        return pos;
    }
}
