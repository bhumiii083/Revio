package com.revio.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.revio.common.error.ApiException;
import com.revio.common.security.ActorType;
import com.revio.common.security.AuthenticatedUser;
import com.revio.coverage.CoveragePolicy;
import com.revio.diff.OrderMode;
import com.revio.dto.CommentDtos.CommentResponse;
import com.revio.dto.SessionDtos.CoverageSummary;
import com.revio.dto.SessionDtos.FileView;
import com.revio.dto.SessionDtos.HunkEvent;
import com.revio.dto.SessionDtos.HunkView;
import com.revio.dto.SessionDtos.PolicyView;
import com.revio.dto.SessionDtos.SessionCommentRequest;
import com.revio.dto.SessionDtos.SessionResponse;
import com.revio.entity.DiffFile;
import com.revio.entity.DiffHunk;
import com.revio.entity.DiffSnapshot;
import com.revio.entity.HunkCoverage;
import com.revio.entity.ReviewComment;
import com.revio.entity.ReviewSession;
import com.revio.entity.SessionStatus;
import com.revio.entity.Submission;
import com.revio.entity.SubmissionStatus;
import com.revio.github.GitHubGateway;
import com.revio.github.GitHubRepoRef;
import com.revio.repo.DiffFileRepository;
import com.revio.repo.DiffHunkRepository;
import com.revio.repo.DiffSnapshotRepository;
import com.revio.repo.HunkCoverageRepository;
import com.revio.repo.ReviewCommentRepository;
import com.revio.repo.ReviewSessionRepository;
import com.revio.repo.SubmissionRepository;

/**
 * Feature A (coverage tracking) and Feature D (dependency/risk ordering) live here.
 * A review session freezes the diff a reviewer is looking at, serves it in a smart order, and
 * accumulates how long each hunk was actually visible.
 */
@Service
public class ReviewSessionService {

    private record Started(String sessionId, boolean movedToUnderReview, GitHubRepoRef ref, String head, Long subId) {}

    private record EventOutcome(String problem, CoverageSummary summary) {}

    private final SubmissionRepository submissions;
    private final ReviewSessionRepository sessions;
    private final DiffSnapshotRepository snapshots;
    private final DiffFileRepository files;
    private final DiffHunkRepository hunks;
    private final HunkCoverageRepository coverageRepo;
    private final ReviewCommentRepository comments;
    private final GitHubGateway github;
    private final SubmissionService submissionService;
    private final DiffSnapshotService snapshotService;
    private final CoverageService coverage;
    private final AuditService audit;
    private final TransactionTemplate tx;
    private final long sessionMaxHours;

    public ReviewSessionService(SubmissionRepository submissions, ReviewSessionRepository sessions,
            DiffSnapshotRepository snapshots, DiffFileRepository files, DiffHunkRepository hunks,
            HunkCoverageRepository coverageRepo, ReviewCommentRepository comments, GitHubGateway github,
            SubmissionService submissionService, DiffSnapshotService snapshotService, CoverageService coverage,
            AuditService audit, PlatformTransactionManager txm,
            @Value("${revio.coverage.session-max-hours:8}") long sessionMaxHours) {
        this.submissions = submissions;
        this.sessions = sessions;
        this.snapshots = snapshots;
        this.files = files;
        this.hunks = hunks;
        this.coverageRepo = coverageRepo;
        this.comments = comments;
        this.github = github;
        this.submissionService = submissionService;
        this.snapshotService = snapshotService;
        this.coverage = coverage;
        this.audit = audit;
        this.tx = new TransactionTemplate(txm);
        this.sessionMaxHours = sessionMaxHours;
    }

    // ------------------------------------------------------------------ start

    public SessionResponse start(Long submissionId, AuthenticatedUser caller, OrderMode mode) {
        if (caller.actorType() == ActorType.BOT) {
            throw ApiException.forbidden(
                    "Automated reviewers do not use review sessions; post the review directly to POST /reviews/{submissionId}");
        }
        Submission s0 = submissions.findById(submissionId)
                .orElseThrow(() -> ApiException.notFound("Submission not found"));
        if (s0.getDeveloperId() != null && s0.getDeveloperId() == caller.userId()) {
            throw ApiException.forbidden("You cannot review your own submission");
        }
        requireReviewable(s0);

        // Network I/O happens before any database lock is taken.
        GitHubRepoRef ref = null;
        String head;
        String base;
        String diff = null;
        String source;
        if (s0.isGithub()) {
            ref = new GitHubRepoRef(s0.getRepoOwner(), s0.getRepoName());
            head = github.resolveSha(ref, s0.getBranchName());
            base = github.resolveSha(ref, s0.getBaseBranch());
            source = "GITHUB";
            if (snapshots.findBySubmissionIdAndHeadSha(submissionId, head).isEmpty()) {
                diff = github.fetchDiff(ref, base, head);
            }
        } else {
            head = s0.getHeadSha();
            base = "manual";
            source = "MANUAL";
            if (snapshots.findBySubmissionIdAndHeadSha(submissionId, head).isEmpty()) {
                diff = s0.getManualDiff();
            }
        }
        final GitHubRepoRef fref = ref;
        final String fHead = head;
        final String fBase = base;
        final String fDiff = diff;
        final String fSource = source;

        Started started = tx.execute(status -> {
            Submission s = submissions.findByIdForUpdate(submissionId).orElseThrow();
            requireReviewable(s);
            if (s.isGithub()) {
                submissionService.applyNewHead(s, fHead, caller.email(), "detected when review started");
                s.setBaseSha(fBase);
            }
            DiffSnapshot snap = snapshots.findBySubmissionIdAndHeadSha(submissionId, fHead).orElse(null);
            if (snap == null) {
                if (fDiff == null) {
                    throw ApiException.conflict("The diff changed while loading; please retry");
                }
                snap = snapshotService.create(submissionId, fBase, fHead, fDiff, fSource);
            }
            ReviewSession existing = sessions
                    .findFirstBySubmissionIdAndReviewerIdAndStatusOrderByStartedAtDesc(submissionId, caller.userId(),
                            SessionStatus.ACTIVE)
                    .orElse(null);
            ReviewSession rs = null;
            if (existing != null) {
                boolean expired = existing.getStartedAt().plus(Duration.ofHours(sessionMaxHours))
                        .isBefore(Instant.now());
                if (!expired && snap.getId().equals(existing.getSnapshotId())) {
                    rs = existing; // resume where the reviewer left off
                } else {
                    existing.setStatus(expired ? SessionStatus.EXPIRED : SessionStatus.STALE);
                    sessions.save(existing);
                }
            }
            if (rs == null) {
                rs = new ReviewSession();
                rs.setId(UUID.randomUUID().toString());
                rs.setSubmissionId(submissionId);
                rs.setSnapshotId(snap.getId());
                rs.setReviewerId(caller.userId());
                rs.setReviewerEmail(caller.email());
                rs.setHeadSha(fHead);
                sessions.save(rs);
                audit.record("REVIEW_SESSION_STARTED", caller.email(), "Submission", submissionId,
                        "session " + rs.getId() + " at " + fHead.substring(0, 7));
            }
            boolean moved = false;
            if (s.getStatus() == SubmissionStatus.PENDING) {
                s.setStatus(SubmissionStatus.UNDER_REVIEW);
                moved = true;
            }
            submissions.save(s);
            return new Started(rs.getId(), moved, fref, fHead, submissionId);
        });

        if (started.movedToUnderReview() && started.ref() != null) {
            github.publishStatus(started.ref(), started.head(), GitHubGateway.StatusState.PENDING,
                    "Revio: review in progress", submissionService.targetUrl(started.subId()));
        }
        return build(sessions.findById(started.sessionId()).orElseThrow(), mode);
    }

    // ------------------------------------------------------------------ read

    public SessionResponse get(String sessionId, AuthenticatedUser caller, OrderMode mode) {
        ReviewSession rs = sessions.findById(sessionId)
                .orElseThrow(() -> ApiException.notFound("Review session not found"));
        assertOwnerOrAdmin(rs, caller);
        return build(rs, mode);
    }

    public CoverageSummary coverage(String sessionId, AuthenticatedUser caller) {
        ReviewSession rs = sessions.findById(sessionId)
                .orElseThrow(() -> ApiException.notFound("Review session not found"));
        assertOwnerOrAdmin(rs, caller);
        return coverage.evaluate(rs).summary();
    }

    // ------------------------------------------------------------------ events (the attention signal)

    public CoverageSummary recordEvents(String sessionId, AuthenticatedUser caller, List<HunkEvent> events) {
        EventOutcome out = tx.execute(status -> {
            ReviewSession rs = sessions.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> ApiException.notFound("Review session not found"));
            if (rs.getReviewerId() != caller.userId()) {
                throw ApiException.notFound("Review session not found");
            }
            String problem = activeProblem(rs);
            if (problem != null) {
                sessions.save(rs); // persists a STALE/EXPIRED transition made by activeProblem
                return new EventOutcome(problem, null);
            }
            Set<Long> valid = new HashSet<>();
            for (DiffHunk h : hunks.findBySnapshotIdOrderByFileIdAscHunkIndexAsc(rs.getSnapshotId())) {
                valid.add(h.getId());
            }
            Instant now = Instant.now();
            long elapsed = Duration.between(rs.getStartedAt(), now).toMillis();
            long total = rs.getAcceptedDwellMs();
            long clamped = rs.getClampedDwellMs();
            CoveragePolicy policy = coverage.policy();
            for (HunkEvent e : events) {
                if (!valid.contains(e.hunkId())) {
                    throw ApiException.badRequest("hunkId " + e.hunkId() + " does not belong to this session's diff");
                }
                long accepted = policy.acceptDwell(elapsed, total, e.dwellMs());
                clamped += Math.max(0, e.dwellMs() - accepted);
                total += accepted;
                if (accepted > 0) {
                    HunkCoverage c = coverageRepo.findBySessionIdAndHunkId(sessionId, e.hunkId()).orElseGet(() -> {
                        HunkCoverage n = new HunkCoverage();
                        n.setSessionId(sessionId);
                        n.setHunkId(e.hunkId());
                        n.setFirstViewedAt(now);
                        return n;
                    });
                    c.setDwellMs(c.getDwellMs() + accepted);
                    c.setViewCount(c.getViewCount() + 1);
                    c.setLastViewedAt(now);
                    coverageRepo.save(c);
                }
            }
            rs.setAcceptedDwellMs(total);
            rs.setClampedDwellMs(clamped);
            rs.setLastActivityAt(now);
            sessions.save(rs);
            return new EventOutcome(null, coverage.evaluate(rs).summary());
        });
        if (out.problem() != null) {
            throw ApiException.conflict(out.problem());
        }
        return out.summary();
    }

    // ------------------------------------------------------------------ inline comments during a session

    public CommentResponse addComment(String sessionId, AuthenticatedUser caller, SessionCommentRequest req) {
        ReviewSession rs = sessions.findById(sessionId)
                .orElseThrow(() -> ApiException.notFound("Review session not found"));
        if (rs.getReviewerId() != caller.userId()) {
            throw ApiException.notFound("Review session not found");
        }
        if (rs.getStatus() != SessionStatus.ACTIVE) {
            throw ApiException.conflict("Review session is " + rs.getStatus());
        }
        String filePath = req.filePath();
        if (req.hunkId() != null) {
            DiffHunk h = hunks.findById(req.hunkId()).orElse(null);
            if (h == null || !h.getSnapshotId().equals(rs.getSnapshotId())) {
                throw ApiException.badRequest("hunkId does not belong to this session's diff");
            }
            if (filePath == null) {
                filePath = files.findById(h.getFileId()).map(DiffFile::getPath).orElse(null);
            }
        }
        ReviewComment c = new ReviewComment();
        c.setSessionId(sessionId);
        c.setSubmissionId(rs.getSubmissionId());
        c.setAuthorId(caller.userId());
        c.setAuthorEmail(caller.email());
        c.setCommentText(req.commentText().trim());
        c.setIssueType(req.issueType());
        c.setFilePath(filePath);
        c.setHunkId(req.hunkId());
        c.setLineNumber(req.lineNumber());
        return CommentResponse.from(comments.save(c));
    }

    // ------------------------------------------------------------------ helpers

    /** Returns a human-readable problem if the session can no longer accept activity, else null. */
    String activeProblem(ReviewSession rs) {
        if (rs.getStatus() != SessionStatus.ACTIVE) {
            return "Review session is " + rs.getStatus() + "; start a new session";
        }
        if (rs.getStartedAt().plus(Duration.ofHours(sessionMaxHours)).isBefore(Instant.now())) {
            rs.setStatus(SessionStatus.EXPIRED);
            return "Review session expired; start a new session";
        }
        Submission s = submissions.findById(rs.getSubmissionId()).orElse(null);
        if (s == null || !rs.getHeadSha().equals(s.getHeadSha())) {
            rs.setStatus(SessionStatus.STALE);
            return "The submission changed after this session started; start a new session";
        }
        return null;
    }

    private void requireReviewable(Submission s) {
        if (s.getStatus() != SubmissionStatus.PENDING && s.getStatus() != SubmissionStatus.UNDER_REVIEW) {
            throw ApiException.conflict("Submission is " + s.getStatus() + " and cannot be reviewed now");
        }
    }

    private void assertOwnerOrAdmin(ReviewSession rs, AuthenticatedUser caller) {
        if (!caller.isAdmin() && rs.getReviewerId() != caller.userId()) {
            throw ApiException.notFound("Review session not found");
        }
    }

    private SessionResponse build(ReviewSession rs, OrderMode mode) {
        DiffSnapshot snap = snapshots.findById(rs.getSnapshotId()).orElseThrow();
        CoverageService.Evaluation ev = coverage.evaluate(rs);
        Map<Long, List<DiffHunk>> hunksByFile = new HashMap<>();
        for (DiffHunk h : ev.hunksById().values()) {
            hunksByFile.computeIfAbsent(h.getFileId(), k -> new ArrayList<>()).add(h);
        }
        List<DiffFile> ordered = new ArrayList<>(ev.filesById().values());
        ordered.sort(Comparator.comparingInt(f -> orderIndex(f, mode)));

        List<FileView> fileViews = new ArrayList<>();
        for (DiffFile f : ordered) {
            List<DiffHunk> hs = hunksByFile.getOrDefault(f.getId(), List.of());
            List<HunkView> hv = hs.stream().sorted(Comparator.comparingInt(DiffHunk::getHunkIndex)).map(h -> {
                HunkCoverage c = ev.coverageByHunk().get(h.getId());
                long dwell = c == null ? 0 : c.getDwellMs();
                return new HunkView(h.getId(), h.getHunkIndex(), h.getHeader(), h.getOldStart(), h.getOldLines(),
                        h.getNewStart(), h.getNewLines(), h.getContent(), h.getChangedLines(), h.getRiskScore(),
                        reasons(h.getRiskReasons()), h.getRequiredDwellMs(), dwell, dwell >= h.getRequiredDwellMs());
            }).toList();
            fileViews.add(new FileView(f.getId(), f.getPath(), f.getOldPath(), f.getChangeType(), f.isBinary(),
                    f.getAdditions(), f.getDeletions(), f.getRiskScore(), reasons(f.getRiskReasons()),
                    orderIndex(f, mode), hv));
        }
        CoveragePolicy.Settings st = coverage.policy().settings();
        PolicyView policy = new PolicyView(st.minCoveragePct(), st.highRiskThreshold(), st.baseDwellMs(),
                st.msPerChangedLine(), st.maxRequiredDwellMs());
        return new SessionResponse(rs.getId(), rs.getSubmissionId(), rs.getStatus(), rs.getStartedAt(),
                rs.getHeadSha(), snap.getBaseSha(), mode.name(), policy, ev.summary(), fileViews);
    }

    private static int orderIndex(DiffFile f, OrderMode mode) {
        return switch (mode) {
            case DEPENDENCY -> f.getOrderDependency();
            case RISK -> f.getOrderRisk();
            case ALPHABETICAL -> f.getOrderAlpha();
        };
    }

    private static List<String> reasons(String joined) {
        if (joined == null || joined.isBlank()) {
            return List.of();
        }
        return List.of(joined.split(" \\| "));
    }
}
