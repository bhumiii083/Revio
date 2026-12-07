package com.revio.diff;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Transparent, rule-based risk scoring (0-100). Heuristic, not a vulnerability scanner: its job is
 * to decide which parts of a diff a human must not skip, and to say why.
 */
public final class RiskScorer {

    public record Risk(int score, List<String> reasons) {}

    private static final Pattern AUTH_PATH = Pattern.compile(
            "(auth|security|jwt|oauth|crypto|password|secret|token|permission|acl|rbac|login|session)");
    private static final Pattern INFRA_PATH = Pattern.compile(
            "(dockerfile|docker-compose|\\.ya?ml$|\\.properties$|\\.env|(^|/)pom\\.xml$|build\\.gradle|(^|/)package\\.json$|\\.github/workflows|\\.tf$|terraform|k8s|helm)");
    private static final Pattern DB_PATH = Pattern.compile(
            "(migration|schema|\\.sql$|flyway|liquibase|(^|/)repositor|(^|/)dao/)");
    private static final Pattern MONEY_PATH = Pattern.compile("(payment|billing|invoice|checkout)");
    private static final Pattern TEST_PATH = Pattern.compile(
            "((^|/)tests?/|(^|/)__tests__/|test\\.java$|tests\\.java$|\\.spec\\.|\\.test\\.|_test\\.)");
    private static final Pattern DOC_PATH = Pattern.compile("(\\.md$|\\.txt$|\\.rst$|(^|/)docs?/)");
    private static final Pattern GENERATED_PATH = Pattern.compile(
            "(package-lock\\.json$|yarn\\.lock$|pnpm-lock|\\.min\\.(js|css)$|(^|/)generated/|\\.lock$)");

    private static final Pattern SECRET_WORDS = Pattern.compile(
            "(?i)(password|passwd|secret|api[_-]?key|private[_-]?key|access[_-]?token)");
    private static final Pattern EXEC_CALLS = Pattern.compile(
            "(eval\\(|exec\\(|Runtime\\.getRuntime|ProcessBuilder|os\\.system|subprocess|child_process)");
    private static final Pattern SQL_CONCAT = Pattern.compile(
            "(?i)\\b(select|insert\\s+into|update|delete\\s+from)\\b[^\\n]*[\"']\\s*\\+");
    private static final Pattern SECURITY_OFF = Pattern.compile(
            "(permitAll|csrf\\(\\)\\.disable|csrf\\.disable|verify\\s*=\\s*False|setHostnameVerifier|TrustAll|trustAll|NoopHostnameVerifier|--insecure|origins\\s*=\\s*\"\\*\")");
    private static final Pattern BROAD_CATCH = Pattern.compile(
            "(catch\\s*\\(\\s*(Exception|Throwable)\\b|except\\s*:|catch\\s*\\{\\s*\\})");
    private static final Pattern TODO = Pattern.compile("(TODO|FIXME|HACK)");
    private static final Pattern CONCURRENCY = Pattern.compile(
            "(synchronized|volatile|\\bThread\\b|\\bLock\\b|Atomic[A-Z]|\\basync\\b|\\bawait\\b)");

    private RiskScorer() {}

    /** Baseline risk implied by the file alone (path, size, change type). */
    public static Risk scoreFileBase(ParsedDiff.File f) {
        String p = f.path.toLowerCase(Locale.ROOT);
        int score = 10;
        Set<String> why = new LinkedHashSet<>();
        if (AUTH_PATH.matcher(p).find()) {
            score += 35;
            why.add("security-sensitive path");
        }
        if (INFRA_PATH.matcher(p).find()) {
            score += 25;
            why.add("build/config/infra file");
        }
        if (DB_PATH.matcher(p).find()) {
            score += 20;
            why.add("database/schema related");
        }
        if (MONEY_PATH.matcher(p).find()) {
            score += 30;
            why.add("payment/billing related");
        }
        if (TEST_PATH.matcher(p).find()) {
            score -= 25;
            why.add("test file (lower risk)");
        }
        if (DOC_PATH.matcher(p).find()) {
            score -= 30;
            why.add("documentation (lower risk)");
        }
        if (GENERATED_PATH.matcher(p).find()) {
            score -= 40;
            why.add("generated/lock file (lower risk)");
        }
        int size = f.additions + f.deletions;
        if (size > 300) {
            score += 15;
            why.add("very large change (" + size + " lines)");
        } else if (size > 100) {
            score += 8;
            why.add("large change (" + size + " lines)");
        }
        if (f.changeType == ParsedDiff.ChangeType.ADDED) {
            score += 5;
            why.add("new file");
        } else if (f.changeType == ParsedDiff.ChangeType.DELETED) {
            score += 5;
            why.add("deleted file");
        }
        return new Risk(clamp(score), new ArrayList<>(why));
    }

    /** Risk of one hunk = file baseline + signals found in its added lines. */
    public static Risk scoreHunk(ParsedDiff.File f, ParsedDiff.Hunk h) {
        Risk base = scoreFileBase(f);
        int score = base.score();
        Set<String> why = new LinkedHashSet<>(base.reasons());
        String added = addedLines(h);
        if (SECRET_WORDS.matcher(added).find()) {
            score += 15;
            why.add("mentions secrets/credentials");
        }
        if (EXEC_CALLS.matcher(added).find()) {
            score += 25;
            why.add("executes code or processes");
        }
        if (SQL_CONCAT.matcher(added).find()) {
            score += 20;
            why.add("possible SQL string concatenation");
        }
        if (SECURITY_OFF.matcher(added).find()) {
            score += 25;
            why.add("relaxes a security control");
        }
        if (BROAD_CATCH.matcher(added).find()) {
            score += 8;
            why.add("broad exception handling");
        }
        if (TODO.matcher(added).find()) {
            score += 5;
            why.add("unfinished marker (TODO/FIXME)");
        }
        if (CONCURRENCY.matcher(added).find()) {
            score += 5;
            why.add("concurrency primitives");
        }
        if (h.changedLines > 60) {
            score += 5;
            why.add("large hunk");
        }
        return new Risk(clamp(score), new ArrayList<>(why));
    }

    static String addedLines(ParsedDiff.Hunk h) {
        StringBuilder sb = new StringBuilder();
        for (String l : h.content.split("\n")) {
            if (l.startsWith("+")) {
                sb.append(l, 1, l.length()).append('\n');
            }
        }
        return sb.toString();
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }
}
