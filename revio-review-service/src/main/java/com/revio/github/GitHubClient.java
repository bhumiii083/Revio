package com.revio.github;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.revio.common.error.ApiException;
import com.revio.common.json.MiniJson;

/**
 * GitHub REST API client. Uses plain-text media types (vnd.github.sha / vnd.github.diff) so no JSON
 * parsing is needed for reads.
 */
@Component
public class GitHubClient implements GitHubGateway {

    private static final Logger log = LoggerFactory.getLogger(GitHubClient.class);
    private static final Pattern SHA = Pattern.compile("^[0-9a-f]{40}$");

    private final RestClient http;
    private final String apiBase;
    private final boolean hasToken;
    private final boolean publishStatuses;
    private final long maxDiffBytes;

    public GitHubClient(
            @Value("${revio.github.api-base-url:https://api.github.com}") String apiBase,
            @Value("${revio.github.token:}") String token,
            @Value("${revio.github.publish-status:true}") boolean publishStatuses,
            @Value("${revio.diff.max-bytes:3000000}") long maxDiffBytes) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        RestClient.Builder b = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader("User-Agent", "revio-review-service");
        if (token != null && !token.isBlank()) {
            b.defaultHeader("Authorization", "Bearer " + token.trim());
        }
        this.http = b.build();
        this.apiBase = apiBase.endsWith("/") ? apiBase.substring(0, apiBase.length() - 1) : apiBase;
        this.hasToken = token != null && !token.isBlank();
        this.publishStatuses = publishStatuses;
        this.maxDiffBytes = maxDiffBytes;
    }

    @Override
    public String resolveSha(GitHubRepoRef repo, String ref) {
        if (SHA.matcher(ref).matches()) {
            return ref;
        }
        URI uri = URI.create(apiBase + "/repos/" + enc(repo.owner()) + "/" + enc(repo.repo()) + "/commits/"
                + encRef(ref));
        try {
            String sha = http.get().uri(uri).header("Accept", "application/vnd.github.sha").retrieve()
                    .body(String.class);
            sha = sha == null ? "" : sha.trim();
            if (!SHA.matcher(sha).matches()) {
                throw ApiException.badGateway("GitHub returned an unexpected response while resolving '" + ref + "'");
            }
            return sha;
        } catch (RestClientResponseException e) {
            throw translate(e, repo, ref);
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw ApiException.badGateway("Could not reach GitHub: " + e.getMessage());
        }
    }

    @Override
    public String fetchDiff(GitHubRepoRef repo, String baseSha, String headSha) {
        URI uri = URI.create(apiBase + "/repos/" + enc(repo.owner()) + "/" + enc(repo.repo()) + "/compare/"
                + baseSha + "..." + headSha);
        try {
            String diff = http.get().uri(uri).header("Accept", "application/vnd.github.diff").retrieve()
                    .body(String.class);
            if (diff == null) {
                diff = "";
            }
            if (diff.length() > maxDiffBytes) {
                throw ApiException.unprocessable("DIFF_TOO_LARGE",
                        "The diff is larger than the " + maxDiffBytes + " byte limit; split the change into smaller submissions");
            }
            return diff;
        } catch (RestClientResponseException e) {
            throw translate(e, repo, baseSha + "..." + headSha);
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw ApiException.badGateway("Could not reach GitHub: " + e.getMessage());
        }
    }

    @Override
    public void publishStatus(GitHubRepoRef repo, String sha, StatusState state, String description,
            String targetUrl) {
        if (!publishStatuses || !hasToken || sha == null || !SHA.matcher(sha).matches()) {
            return;
        }
        try {
            Map<String, String> body = new LinkedHashMap<>();
            body.put("state", state.name().toLowerCase());
            body.put("context", "revio/review");
            body.put("description", description.length() > 140 ? description.substring(0, 140) : description);
            if (targetUrl != null && !targetUrl.isBlank()) {
                body.put("target_url", targetUrl);
            }
            URI uri = URI.create(apiBase + "/repos/" + enc(repo.owner()) + "/" + enc(repo.repo()) + "/statuses/" + sha);
            http.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(MiniJson.canonical(body)).retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException e) {
            log.warn("Could not publish GitHub commit status for {}@{}: {}", repo.fullName(), sha, e.getMessage());
        }
    }

    private ApiException translate(RestClientResponseException e, GitHubRepoRef repo, String what) {
        int code = e.getStatusCode().value();
        if (code == 404) {
            return ApiException.notFound("GitHub could not find '" + what + "' in " + repo.fullName()
                    + (hasToken ? "" : " (private repositories need GITHUB_TOKEN to be configured)"));
        }
        if (code == 401) {
            return ApiException.badGateway("GitHub rejected the configured token");
        }
        if (code == 403 || code == 429) {
            return ApiException.badGateway("GitHub denied the request (rate limit or missing permission)");
        }
        if (code == 422) {
            return ApiException.unprocessable("GITHUB_UNPROCESSABLE",
                    "GitHub cannot compare these commits (the branches may share no history)");
        }
        return ApiException.badGateway("GitHub returned HTTP " + code);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Branch names may contain '/', which must stay a path separator. */
    private static String encRef(String ref) {
        String[] parts = ref.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(enc(parts[i]));
        }
        return sb.toString();
    }
}
