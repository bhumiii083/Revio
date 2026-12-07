package com.revio.service;

import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.revio.common.crypto.Sha256;
import com.revio.common.error.ApiException;
import com.revio.common.security.AuthenticatedUser;
import com.revio.common.web.PageResponse;
import com.revio.dto.SubmissionDtos.CreateSubmissionRequest;
import com.revio.dto.SubmissionDtos.ResubmitRequest;
import com.revio.dto.SubmissionDtos.SubmissionResponse;
import com.revio.entity.ReviewSession;
import com.revio.entity.SessionStatus;
import com.revio.entity.Submission;
import com.revio.entity.SubmissionStatus;
import com.revio.github.GitHubGateway;
import com.revio.github.GitHubRepoRef;
import com.revio.repo.ReviewSessionRepository;
import com.revio.repo.SubmissionRepository;

@Service
public class SubmissionService {

    private static final Set<SubmissionStatus> OPEN_STATES = Set.of(SubmissionStatus.PENDING,
            SubmissionStatus.UNDER_REVIEW, SubmissionStatus.APPROVED, SubmissionStatus.CHANGES_REQUESTED);

    private final SubmissionRepository submissions;
    private final ReviewSessionRepository sessions;
    private final GitHubGateway github;
    private final AuditService audit;
    private final DiffSnapshotService diffs;
    private final TransactionTemplate tx;
    private final String defaultBaseBranch;
    private final boolean verifyOnSubmit;
    private final long maxDiffBytes;
    private final String frontendBaseUrl;

    public SubmissionService(SubmissionRepository submissions, ReviewSessionRepository sessions, GitHubGateway github,
            AuditService audit, DiffSnapshotService diffs, PlatformTransactionManager txm,
            @Value("${revio.github.default-base-branch:main}") String defaultBaseBranch,
            @Value("${revio.github.verify-on-submit:true}") boolean verifyOnSubmit,
            @Value("${revio.diff.max-bytes:3000000}") long maxDiffBytes,
            @Value("${revio.frontend-base-url:}") String frontendBaseUrl) {
        this.submissions = submissions;
        this.sessions = sessions;
        this.github = github;
        this.audit = audit;
        this.diffs = diffs;
        this.tx = new TransactionTemplate(txm);
        this.defaultBaseBranch = defaultBaseBranch;
        this.verifyOnSubmit = verifyOnSubmit;
        this.maxDiffBytes = maxDiffBytes;
        this.frontendBaseUrl = frontendBaseUrl;
    }

    // ------------------------------------------------------------------ create

    public SubmissionResponse create(CreateSubmissionRequest req, AuthenticatedUser caller) {
        boolean hasGithub = req.githubUrl() != null && !req.githubUrl().isBlank();
        boolean hasDiff = req.diffText() != null && !req.diffText().isBlank();
        if (hasGithub == hasDiff) {
            throw ApiException.badRequest("Provide either githubUrl + branchName, or diffText (not both, not neither)");
        }
        if (req.aiAssisted() != null && req.aiAssisted()
                && (req.aiVerificationNotes() == null || req.aiVerificationNotes().trim().length() < 10)) {
            throw ApiException.badRequest(
                    "If the work was AI-assisted, aiVerificationNotes (at least 10 characters) must say what you personally verified");
        }

        Submission s = new Submission();
        s.setTitle(req.title().trim());
        s.setDescription(req.description());
        s.setDeveloperId(caller.userId());
        s.setDeveloperEmail(caller.email());
        s.setStatus(SubmissionStatus.PENDING);
        s.setAiAssisted(req.aiAssisted() != null && req.aiAssisted());
        s.setAiTools(req.aiTools());
        s.setAiVerificationNotes(req.aiVerificationNotes());
        s.setPullRequestNumber(req.pullRequestNumber());

        if (hasGithub) {
            GitHubRepoRef ref = GitHubRepoRef.parse(req.githubUrl());
            if (ref == null) {
                throw ApiException.badRequest("githubUrl must look like https://github.com/<owner>/<repo>");
            }
            if (req.branchName() == null || req.branchName().isBlank()) {
                throw ApiException.badRequest("branchName is required with githubUrl");
            }
            s.setGithubUrl("https://github.com/" + ref.fullName());
            s.setRepoOwner(ref.owner());
            s.setRepoName(ref.repo());
            s.setBranchName(req.branchName().trim());
            s.setBaseBranch(req.baseBranch() == null || req.baseBranch().isBlank() ? defaultBaseBranch
                    : req.baseBranch().trim());
            if (verifyOnSubmit) {
                s.setHeadSha(github.resolveSha(ref, s.getBranchName())); // proves the branch exists, pins the commit
            }
        } else {
            if (req.diffText().length() > maxDiffBytes) {
                throw ApiException.unprocessable("DIFF_TOO_LARGE", "diffText exceeds the size limit");
            }
            diffs.parseOrReject(req.diffText()); // reject garbage early
            s.setManualDiff(req.diffText());
            s.setHeadSha(manualHeadSha(req.diffText()));
        }

        return tx.execute(status -> {
            Submission saved = submissions.save(s);
            audit.record("SUBMISSION_CREATED", caller.email(), "Submission", saved.getId(),
                    saved.isGithub() ? saved.getGithubUrl() + "@" + saved.getBranchName() : "manual diff");
            return SubmissionResponse.from(saved);
        });
    }

    // ------------------------------------------------------------------ reads

    public SubmissionResponse get(Long id, AuthenticatedUser caller) {
        return SubmissionResponse.from(loadVisible(id, caller));
    }

    public Submission loadVisible(Long id, AuthenticatedUser caller) {
        Submission s = submissions.findById(id).orElseThrow(() -> ApiException.notFound("Submission not found"));
        if (!canView(s, caller)) {
            // 404, not 403: do not reveal that someone else's submission exists
            throw ApiException.notFound("Submission not found");
        }
        return s;
    }

    public static boolean canView(Submission s, AuthenticatedUser caller) {
        return caller.isAdmin() || caller.hasRole("REVIEWER")
                || (s.getDeveloperId() != null && s.getDeveloperId() == caller.userId());
    }

    public PageResponse<SubmissionResponse> mine(AuthenticatedUser caller, int page, int size) {
        Page<Submission> p = submissions.findByDeveloperId(caller.userId(), pageRequest(page, size));
        return toPage(p);
    }

    public PageResponse<SubmissionResponse> queue(SubmissionStatus status, int page, int size) {
        SubmissionStatus st = status == null ? SubmissionStatus.PENDING : status;
        return toPage(submissions.findByStatus(st, pageRequest(page, size)));
    }

    // ------------------------------------------------------------------ resubmit

    public SubmissionResponse resubmit(Long id, ResubmitRequest req, AuthenticatedUser caller) {
        Submission current = submissions.findById(id).orElseThrow(() -> ApiException.notFound("Submission not found"));
        if (current.getDeveloperId() == null || current.getDeveloperId() != caller.userId()) {
            throw ApiException.notFound("Submission not found");
        }
        if (current.getStatus() != SubmissionStatus.CHANGES_REQUESTED) {
            throw ApiException.conflict(
                    "Only submissions with status CHANGES_REQUESTED can be resubmitted (current: " + current.getStatus() + ")");
        }
        String newSha;
        String newDiff = null;
        if (current.isGithub()) {
            newSha = github.resolveSha(new GitHubRepoRef(current.getRepoOwner(), current.getRepoName()),
                    current.getBranchName());
        } else {
            if (req == null || req.diffText() == null || req.diffText().isBlank()) {
                throw ApiException.badRequest("diffText with the updated changes is required for a manual submission");
            }
            if (req.diffText().length() > maxDiffBytes) {
                throw ApiException.unprocessable("DIFF_TOO_LARGE", "diffText exceeds the size limit");
            }
            diffs.parseOrReject(req.diffText());
            newDiff = req.diffText();
            newSha = manualHeadSha(newDiff);
        }
        final String sha = newSha;
        final String diff = newDiff;
        return tx.execute(status -> {
            Submission s = submissions.findByIdForUpdate(id).orElseThrow();
            if (diff != null) {
                s.setManualDiff(diff);
            }
            applyNewHead(s, sha, caller.email(), "resubmitted by author");
            s.setStatus(SubmissionStatus.PENDING);
            audit.record("SUBMISSION_RESUBMITTED", caller.email(), "Submission", id, "head " + sha);
            return SubmissionResponse.from(submissions.save(s));
        });
    }

    // ------------------------------------------------------------------ head changes (push, resubmit, session start)

    /**
     * Records a new head commit. Open review sessions become STALE (they measured a different diff),
     * and an existing approval/review state is reset to PENDING: an approval only ever applies to the
     * exact commit that was reviewed. Call inside a transaction with the submission row locked.
     *
     * @return true if the head actually changed
     */
    public boolean applyNewHead(Submission s, String newSha, String actor, String reason) {
        if (newSha == null || newSha.equals(s.getHeadSha())) {
            return false;
        }
        String old = s.getHeadSha();
        s.setHeadSha(newSha);
        List<ReviewSession> open = sessions.findBySubmissionIdAndStatus(s.getId(), SessionStatus.ACTIVE);
        for (ReviewSession rs : open) {
            rs.setStatus(SessionStatus.STALE);
        }
        sessions.saveAll(open);
        SubmissionStatus before = s.getStatus();
        if (before == SubmissionStatus.APPROVED || before == SubmissionStatus.UNDER_REVIEW
                || before == SubmissionStatus.CHANGES_REQUESTED) {
            s.setStatus(SubmissionStatus.PENDING);
        }
        submissions.save(s);
        audit.record("SUBMISSION_HEAD_CHANGED", actor, "Submission", s.getId(),
                reason + "; " + short7(old) + " -> " + short7(newSha) + "; status " + before + " -> " + s.getStatus());
        return true;
    }

    /** Webhook entry: a branch moved on GitHub. Returns how many submissions were affected. */
    public int onBranchUpdated(String fullName, String branch, String sha) {
        GitHubRepoRef ref = GitHubRepoRef.parse("https://github.com/" + fullName);
        if (ref == null) {
            return 0;
        }
        List<Submission> matches = submissions
                .findByRepoOwnerIgnoreCaseAndRepoNameIgnoreCaseAndBranchNameAndStatusIn(ref.owner(), ref.repo(),
                        branch, OPEN_STATES);
        int changed = 0;
        for (Submission m : matches) {
            Boolean did = tx.execute(status -> {
                Submission s = submissions.findByIdForUpdate(m.getId()).orElse(null);
                return s != null && applyNewHead(s, sha, "github-webhook", "new commits pushed to " + branch);
            });
            if (Boolean.TRUE.equals(did)) {
                changed++;
                github.publishStatus(ref, sha, GitHubGateway.StatusState.PENDING,
                        "Revio: new commits pushed, review required", targetUrl(m.getId()));
            }
        }
        return changed;
    }

    public String targetUrl(Long submissionId) {
        return frontendBaseUrl == null || frontendBaseUrl.isBlank() ? null
                : frontendBaseUrl.replaceAll("/+$", "") + "/submissions/" + submissionId;
    }

    // ------------------------------------------------------------------ helpers

    public static String manualHeadSha(String diff) {
        return Sha256.hex(diff).substring(0, 40);
    }

    private static String short7(String sha) {
        return sha == null ? "none" : sha.substring(0, Math.min(7, sha.length()));
    }

    private static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.max(0, page), AuditService.clamp(size), Sort.by("createdAt").descending());
    }

    private static PageResponse<SubmissionResponse> toPage(Page<Submission> p) {
        return PageResponse.of(p.getContent().stream().map(SubmissionResponse::from).toList(), p.getNumber(),
                p.getSize(), p.getTotalElements(), p.getTotalPages());
    }
}
