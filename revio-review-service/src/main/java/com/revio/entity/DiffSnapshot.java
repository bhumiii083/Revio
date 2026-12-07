package com.revio.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Frozen copy of the diff a reviewer saw, so what was reviewed can be proven later. */
@Entity
@Table(name = "diff_snapshots", uniqueConstraints = @UniqueConstraint(columnNames = { "submissionId", "headSha" }))
public class DiffSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long submissionId;
    @Column(length = 64)
    private String baseSha;
    @Column(length = 64)
    private String headSha;
    @Column(length = 16)
    private String source; // GITHUB | MANUAL
    @Column(length = 64)
    private String diffHash;
    private int fileCount;
    private int hunkCount;
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Long getSubmissionId() { return submissionId; }
    public void setSubmissionId(Long v) { this.submissionId = v; }
    public String getBaseSha() { return baseSha; }
    public void setBaseSha(String v) { this.baseSha = v; }
    public String getHeadSha() { return headSha; }
    public void setHeadSha(String v) { this.headSha = v; }
    public String getSource() { return source; }
    public void setSource(String v) { this.source = v; }
    public String getDiffHash() { return diffHash; }
    public void setDiffHash(String v) { this.diffHash = v; }
    public int getFileCount() { return fileCount; }
    public void setFileCount(int v) { this.fileCount = v; }
    public int getHunkCount() { return hunkCount; }
    public void setHunkCount(int v) { this.hunkCount = v; }
    public Instant getCreatedAt() { return createdAt; }
}
