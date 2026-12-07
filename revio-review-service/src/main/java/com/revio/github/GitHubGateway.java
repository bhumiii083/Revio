package com.revio.github;

/** Everything Revio needs from GitHub. An interface so tests can use a fake. */
public interface GitHubGateway {

    enum StatusState { PENDING, SUCCESS, FAILURE }

    /** Full commit SHA at the tip of a branch (also accepts a tag or SHA). Throws ApiException if not found. */
    String resolveSha(GitHubRepoRef repo, String ref);

    /** Unified diff of what head adds on top of base (merge-base comparison). */
    String fetchDiff(GitHubRepoRef repo, String baseSha, String headSha);

    /** Best effort: never throws. Posts a commit status so branch protection can require "revio/review". */
    void publishStatus(GitHubRepoRef repo, String sha, StatusState state, String description, String targetUrl);
}
