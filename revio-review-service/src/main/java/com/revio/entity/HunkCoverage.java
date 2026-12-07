package com.revio.entity;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Column;

@Entity
@Table(name = "hunk_coverage", uniqueConstraints = @UniqueConstraint(columnNames = { "sessionId", "hunkId" }))
public class HunkCoverage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 36)
    private String sessionId;
    private Long hunkId;
    private long dwellMs;
    private int viewCount;
    private Instant firstViewedAt;
    private Instant lastViewedAt;

    public Long getId() { return id; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String v) { this.sessionId = v; }
    public Long getHunkId() { return hunkId; }
    public void setHunkId(Long v) { this.hunkId = v; }
    public long getDwellMs() { return dwellMs; }
    public void setDwellMs(long v) { this.dwellMs = v; }
    public int getViewCount() { return viewCount; }
    public void setViewCount(int v) { this.viewCount = v; }
    public Instant getFirstViewedAt() { return firstViewedAt; }
    public void setFirstViewedAt(Instant v) { this.firstViewedAt = v; }
    public Instant getLastViewedAt() { return lastViewedAt; }
    public void setLastViewedAt(Instant v) { this.lastViewedAt = v; }
}
