package com.revio.controller;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.revio.common.error.ApiException;
import com.revio.common.json.MiniJson;
import com.revio.github.WebhookSignature;
import com.revio.service.SubmissionService;

/**
 * GitHub -> Revio. Public path (no JWT) but every call must carry a valid HMAC signature made with
 * GITHUB_WEBHOOK_SECRET. When a branch under review gets new commits, any approval of the old commit
 * is voided and open review sessions go stale: an approval only ever covers the commit that was reviewed.
 */
@RestController
@RequestMapping("/github")
public class GitHubWebhookController {

    private static final Set<String> PR_ACTIONS = Set.of("opened", "reopened", "synchronize");

    private final SubmissionService submissions;
    private final String secret;

    public GitHubWebhookController(SubmissionService submissions,
            @Value("${revio.github.webhook-secret:}") String secret) {
        this.submissions = submissions;
        this.secret = secret;
    }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> receive(@RequestBody byte[] body,
            @RequestHeader(value = "X-GitHub-Event", required = false) String event,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature) {
        if (secret == null || secret.isBlank()) {
            throw ApiException.unavailable("GitHub webhook is disabled: set GITHUB_WEBHOOK_SECRET");
        }
        if (!WebhookSignature.isValid(secret, body, signature)) {
            throw ApiException.unauthorized("Invalid webhook signature");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        if ("ping".equals(event)) {
            result.put("message", "pong");
            return ResponseEntity.ok(result);
        }
        Map<String, Object> payload;
        try {
            payload = MiniJson.parseObject(new String(body, java.nio.charset.StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Webhook body is not valid JSON");
        }

        int updated = 0;
        if ("push".equals(event)) {
            String ref = MiniJson.getString(payload, "ref");
            String after = MiniJson.getString(payload, "after");
            String repo = MiniJson.getString(payload, "repository", "full_name");
            boolean deleted = Boolean.TRUE.equals(MiniJson.get(payload, "deleted"));
            if (ref != null && ref.startsWith("refs/heads/") && after != null && repo != null && !deleted
                    && !after.matches("^0+$")) {
                updated = submissions.onBranchUpdated(repo, ref.substring("refs/heads/".length()), after);
            }
        } else if ("pull_request".equals(event)) {
            String action = MiniJson.getString(payload, "action");
            String branch = MiniJson.getString(payload, "pull_request", "head", "ref");
            String sha = MiniJson.getString(payload, "pull_request", "head", "sha");
            String repo = MiniJson.getString(payload, "pull_request", "head", "repo", "full_name");
            if (action != null && PR_ACTIONS.contains(action) && branch != null && sha != null && repo != null) {
                updated = submissions.onBranchUpdated(repo, branch, sha);
            }
        } else {
            result.put("ignored", event);
            return ResponseEntity.ok(result);
        }
        result.put("handled", event);
        result.put("updatedSubmissions", updated);
        return ResponseEntity.ok(result);
    }
}
