package com.revio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "diff_files", indexes = @Index(name = "idx_dfile_snap", columnList = "snapshotId"))
public class DiffFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long snapshotId;
    @Column(length = 500)
    private String path;
    @Column(length = 500)
    private String oldPath;
    @Column(length = 16)
    private String changeType;
    @Column(name = "is_binary")
    private boolean binary;
    private int additions;
    private int deletions;
    private int riskScore;
    @Column(length = 1000)
    private String riskReasons; // joined with " | "

    // Position of this file under each ordering strategy (0-based)
    private int orderDependency;
    private int orderRisk;
    private int orderAlpha;

    public Long getId() { return id; }
    public Long getSnapshotId() { return snapshotId; }
    public void setSnapshotId(Long v) { this.snapshotId = v; }
    public String getPath() { return path; }
    public void setPath(String v) { this.path = v; }
    public String getOldPath() { return oldPath; }
    public void setOldPath(String v) { this.oldPath = v; }
    public String getChangeType() { return changeType; }
    public void setChangeType(String v) { this.changeType = v; }
    public boolean isBinary() { return binary; }
    public void setBinary(boolean v) { this.binary = v; }
    public int getAdditions() { return additions; }
    public void setAdditions(int v) { this.additions = v; }
    public int getDeletions() { return deletions; }
    public void setDeletions(int v) { this.deletions = v; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int v) { this.riskScore = v; }
    public String getRiskReasons() { return riskReasons; }
    public void setRiskReasons(String v) { this.riskReasons = v; }
    public int getOrderDependency() { return orderDependency; }
    public void setOrderDependency(int v) { this.orderDependency = v; }
    public int getOrderRisk() { return orderRisk; }
    public void setOrderRisk(int v) { this.orderRisk = v; }
    public int getOrderAlpha() { return orderAlpha; }
    public void setOrderAlpha(int v) { this.orderAlpha = v; }
}
