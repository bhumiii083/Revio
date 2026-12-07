package com.revio.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.revio.coverage.CoveragePolicy;
import com.revio.diff.DiffParser;

@Configuration
public class CoverageConfig {

    @Bean
    public CoveragePolicy coveragePolicy(
            @Value("${revio.coverage.base-dwell-ms:1500}") long baseDwellMs,
            @Value("${revio.coverage.ms-per-changed-line:250}") long msPerLine,
            @Value("${revio.coverage.max-required-dwell-ms:20000}") long maxRequired,
            @Value("${revio.coverage.min-coverage-pct:80}") double minPct,
            @Value("${revio.coverage.high-risk-threshold:70}") int highRisk,
            @Value("${revio.coverage.max-event-ms:30000}") long maxEventMs,
            @Value("${revio.coverage.concurrency-factor:3}") double factor,
            @Value("${revio.coverage.grace-ms:5000}") long graceMs) {
        return new CoveragePolicy(new CoveragePolicy.Settings(baseDwellMs, msPerLine, maxRequired, minPct, highRisk,
                maxEventMs, factor, graceMs));
    }

    @Bean
    public DiffParser diffParser(@Value("${revio.diff.max-files:300}") int maxFiles,
            @Value("${revio.diff.max-hunks:1500}") int maxHunks) {
        return new DiffParser(maxFiles, maxHunks);
    }
}
