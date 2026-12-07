package com.revio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "diff_hunks", indexes = {
        @Index(name = "idx_dhunk_snap", columnList = "snapshotId"),
        @Index(name = "idx_dhunk_file", columnList = "fileId") })
public class DiffHunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long snapshotId;
    private Long fileId;
    private int hunkIndex;
    @Column(length = 500)
    private String header;
    private int oldStart;
    private int oldLines;
    private int newStart;
    private int newLines;
    @Column(length = 1_000_000)
    private String content;
    private int changedLines;
    @Column(length = 64)
    private String contentHash;
    private int riskScore;
    @Column(length = 1000)
    private String riskReasons;
    private long requiredDwellMs;

    public Long getId() { return id; }
    public Long getSnapshotId() { return snapshotId; }
    public void setSnapshotId(Long v) { this.snapshotId = v; }
    public Long getFileId() { return fileId; }
    public void setFileId(Long v) { this.fileId = v; }
    public int getHunkIndex() { return hunkIndex; }
    public void setHunkIndex(int v) { this.hunkIndex = v; }
    public String getHeader() { return header; }
    public void setHeader(String v) { this.header = v; }
    public int getOldStart() { return oldStart; }
    public void setOldStart(int v) { this.oldStart = v; }
    public int getOldLines() { return oldLines; }
    public void setOldLines(int v) { this.oldLines = v; }
    public int getNewStart() { return newStart; }
    public void setNewStart(int v) { this.newStart = v; }
    public int getNewLines() { return newLines; }
    public void setNewLines(int v) { this.newLines = v; }
    public String getContent() { return content; }
    public void setContent(String v) { this.content = v; }
    public int getChangedLines() { return changedLines; }
    public void setChangedLines(int v) { this.changedLines = v; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String v) { this.contentHash = v; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int v) { this.riskScore = v; }
    public String getRiskReasons() { return riskReasons; }
    public void setRiskReasons(String v) { this.riskReasons = v; }
    public long getRequiredDwellMs() { return requiredDwellMs; }
    public void setRequiredDwellMs(long v) { this.requiredDwellMs = v; }
}
