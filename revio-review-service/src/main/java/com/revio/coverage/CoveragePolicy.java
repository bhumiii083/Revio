package com.revio.coverage;

import java.util.ArrayList;
import java.util.List;

/**
 * Feature A policy: when does a hunk count as "actually reviewed", and when may a reviewer approve?
 *
 * Honest limits: on-screen dwell time is a PROXY for attention, not proof of understanding. The
 * policy raises the cost of rubber-stamping and makes skipping visible; it does not read minds.
 */
public final class CoveragePolicy {

    public record Settings(long baseDwellMs, long msPerChangedLine, long maxRequiredDwellMs,
            double minCoveragePct, int highRiskThreshold, long maxEventMs, double concurrencyFactor, long graceMs) {

        public static Settings defaults() {
            return new Settings(1500, 250, 20000, 80.0, 70, 30000, 3.0, 5000);
        }
    }

    public record HunkInput(long hunkId, String path, int changedLines, int riskScore, long requiredDwellMs,
            long dwellMs) {
        public boolean viewed() {
            return dwellMs >= requiredDwellMs;
        }
    }

    public record Result(int totalHunks, int viewedHunks, int totalChangedLines, int viewedChangedLines,
            double coveragePct, List<Long> unviewedHunkIds, List<Long> unviewedHighRiskHunkIds,
            boolean meetsApprovalPolicy) {}

    private final Settings s;

    public CoveragePolicy(Settings settings) {
        this.s = settings;
    }

    public Settings settings() {
        return s;
    }

    /** More changed lines need more time on screen, within sane bounds. */
    public long requiredDwellMs(int changedLines) {
        long req = s.baseDwellMs() + s.msPerChangedLine() * Math.max(0, changedLines);
        return Math.min(req, s.maxRequiredDwellMs());
    }

    public Result evaluate(List<HunkInput> hunks) {
        int viewed = 0;
        int totalLines = 0;
        int viewedLines = 0;
        List<Long> unviewed = new ArrayList<>();
        List<Long> unviewedHigh = new ArrayList<>();
        for (HunkInput h : hunks) {
            int weight = Math.max(1, h.changedLines());
            totalLines += weight;
            if (h.viewed()) {
                viewed++;
                viewedLines += weight;
            } else {
                unviewed.add(h.hunkId());
                if (h.riskScore() >= s.highRiskThreshold()) {
                    unviewedHigh.add(h.hunkId());
                }
            }
        }
        double pct = totalLines == 0 ? 100.0 : Math.round(viewedLines * 10000.0 / totalLines) / 100.0;
        boolean ok = pct >= s.minCoveragePct() && unviewedHigh.isEmpty();
        return new Result(hunks.size(), viewed, totalLines, viewedLines, pct, unviewed, unviewedHigh, ok);
    }

    /**
     * Anti-gaming: a reviewer cannot report more dwell time than could have elapsed. Returns how
     * much of the requested increment is accepted.
     *
     * @param elapsedMs      wall-clock time since the session started
     * @param currentTotalMs dwell already accepted for the whole session
     * @param requestedMs    increment the client reports for one hunk
     */
    public long acceptDwell(long elapsedMs, long currentTotalMs, long requestedMs) {
        long perEvent = Math.max(0, Math.min(requestedMs, s.maxEventMs()));
        long budget = (long) (elapsedMs * s.concurrencyFactor()) + s.graceMs() - currentTotalMs;
        return Math.max(0, Math.min(perEvent, budget));
    }
}
