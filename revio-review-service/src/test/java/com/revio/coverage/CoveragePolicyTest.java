package com.revio.coverage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class CoveragePolicyTest {

    private final CoveragePolicy policy = new CoveragePolicy(CoveragePolicy.Settings.defaults());

    @Test
    void requiredDwellScalesWithSizeAndIsCapped() {
        assertEquals(1500 + 250 * 4, policy.requiredDwellMs(4));
        assertEquals(20000, policy.requiredDwellMs(10_000));
        assertEquals(1500, policy.requiredDwellMs(0));
    }

    @Test
    void fullCoverageMeetsPolicy() {
        var r = policy.evaluate(List.of(
                new CoveragePolicy.HunkInput(1, "a", 4, 30, 2500, 3000),
                new CoveragePolicy.HunkInput(2, "b", 2, 90, 2000, 2000)));
        assertEquals(100.0, r.coveragePct(), 0.001);
        assertTrue(r.meetsApprovalPolicy());
        assertEquals(2, r.viewedHunks());
    }

    @Test
    void skippedHighRiskHunkBlocksEvenWithHighPercentage() {
        var r = policy.evaluate(List.of(
                new CoveragePolicy.HunkInput(1, "big", 95, 20, 5000, 5000),
                new CoveragePolicy.HunkInput(2, "auth", 1, 85, 1750, 100)));
        assertTrue(r.coveragePct() >= 80.0);
        assertEquals(List.of(2L), r.unviewedHighRiskHunkIds());
        assertFalse(r.meetsApprovalPolicy());
    }

    @Test
    void lowCoverageBlocks() {
        var r = policy.evaluate(List.of(
                new CoveragePolicy.HunkInput(1, "a", 10, 10, 4000, 4000),
                new CoveragePolicy.HunkInput(2, "b", 10, 10, 4000, 0)));
        assertEquals(50.0, r.coveragePct(), 0.001);
        assertFalse(r.meetsApprovalPolicy());
        assertEquals(List.of(2L), r.unviewedHunkIds());
    }

    @Test
    void emptyDiffIsTriviallyCovered() {
        var r = policy.evaluate(List.of());
        assertEquals(100.0, r.coveragePct(), 0.001);
        assertTrue(r.meetsApprovalPolicy());
    }

    @Test
    void dwellCannotExceedWhatWallClockAllows() {
        // 10s elapsed, factor 3, grace 5s => at most 35s of dwell in total
        assertEquals(30000, policy.acceptDwell(10_000, 0, 60_000)); // per-event cap
        assertEquals(5000, policy.acceptDwell(10_000, 30_000, 20_000)); // only 5s of budget left
        assertEquals(0, policy.acceptDwell(10_000, 35_000, 1_000));
        assertEquals(0, policy.acceptDwell(10_000, 0, -5));
    }
}
