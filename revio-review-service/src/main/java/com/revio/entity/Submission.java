package com.revio.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "submissions", indexes = {
        @Index(name = "idx_sub_dev", columnList = "developer_id"),
        @Index(name = "idx_sub_status", columnList = "status"),
        @Index(name = "idx_sub_repo", columnList = "repoOwner,repoName,branch_name") })
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "github_url", length = 500)
    private String githubUrl;

    @Column(name = "branch_name", length = 255)
    private String branchName;

    private String baseBranch;
    private String repoOwner;
    private String repoName;
    private Integer pullRequestNumber;

    @Column(length = 64)
    private String headSha;
    @Column(length = 64)
    private String baseSha;

    @Column(name = "developer_id")
    private Long developerId;

    @Column(name = "developer_email")
    private String developerEmail;

    @Enumerated(EnumType.STRING)
    private SubmissionStatus status;

    // Author's declaration about AI involvement (feeds the review receipt)
    private Boolean aiAssisted;
    private String aiTools;
    @Column(length = 2000)
    private String aiVerificationNotes;

    /** Only for submissions made without GitHub: the unified diff supplied by the author. */
    @Column(length = 3_000_000)
    private String manualDiff;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Submission() {
    }

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean isGithub() {
        return repoOwner != null && repoName != null;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getGithubUrl() { return githubUrl; }
    public void setGithubUrl(String githubUrl) { this.githubUrl = githubUrl; }
    public String getBranchName() { return branchName; }
    public void setBranchName(String branchName) { this.branchName = branchName; }
    public String getBaseBranch() { return baseBranch; }
    public void setBaseBranch(String baseBranch) { this.baseBranch = baseBranch; }
    public String getRepoOwner() { return repoOwner; }
    public void setRepoOwner(String repoOwner) { this.repoOwner = repoOwner; }
    public String getRepoName() { return repoName; }
    public void setRepoName(String repoName) { this.repoName = repoName; }
    public Integer getPullRequestNumber() { return pullRequestNumber; }
    public void setPullRequestNumber(Integer n) { this.pullRequestNumber = n; }
    public String getHeadSha() { return headSha; }
    public void setHeadSha(String headSha) { this.headSha = headSha; }
    public String getBaseSha() { return baseSha; }
    public void setBaseSha(String baseSha) { this.baseSha = baseSha; }
    public Long getDeveloperId() { return developerId; }
    public void setDeveloperId(Long developerId) { this.developerId = developerId; }
    public String getDeveloperEmail() { return developerEmail; }
    public void setDeveloperEmail(String developerEmail) { this.developerEmail = developerEmail; }
    public SubmissionStatus getStatus() { return status; }
    public void setStatus(SubmissionStatus status) { this.status = status; }
    public boolean isAiAssisted() { return aiAssisted != null && aiAssisted; }
    public void setAiAssisted(Boolean aiAssisted) { this.aiAssisted = aiAssisted; }
    public String getAiTools() { return aiTools; }
    public void setAiTools(String aiTools) { this.aiTools = aiTools; }
    public String getAiVerificationNotes() { return aiVerificationNotes; }
    public void setAiVerificationNotes(String s) { this.aiVerificationNotes = s; }
    public String getManualDiff() { return manualDiff; }
    public void setManualDiff(String manualDiff) { this.manualDiff = manualDiff; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
