package com.revio.receipt;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.revio.common.json.MiniJson;
import com.revio.common.security.JwtTokenService;

/** Calls the receipt service as the "revio-review-service" identity using a short-lived SERVICE token. */
@Component
public class ReceiptClient {

    private final RestClient http;
    private final JwtTokenService jwt;

    public ReceiptClient(@Value("${revio.receipt.base-url:http://localhost:9006}") String baseUrl,
            JwtTokenService jwt) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(3));
        f.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().requestFactory(f)
                .baseUrl(baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl).build();
        this.jwt = jwt;
    }

    /** @return the issued receipt id. Throws on any failure (caller retries). Idempotent on idempotencyKey. */
    public String issue(String idempotencyKey, Long submissionId, Long reviewId, Long reviewerId,
            String reviewerEmail, Long developerId, String actorType, String decision, String claimsJson) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("idempotencyKey", idempotencyKey);
        body.put("submissionId", submissionId);
        body.put("reviewId", reviewId);
        body.put("reviewerId", reviewerId);
        body.put("reviewerEmail", reviewerEmail);
        body.put("developerId", developerId);
        body.put("actorType", actorType);
        body.put("decision", decision);
        body.put("claimsJson", claimsJson);

        String response = http.post().uri("/receipts/internal/issue")
                .header("Authorization", "Bearer " + jwt.issueServiceToken("revio-review-service"))
                .contentType(MediaType.APPLICATION_JSON).body(MiniJson.canonical(body)).retrieve().body(String.class);
        String id = MiniJson.getString(MiniJson.parseObject(response), "receiptId");
        if (id == null || id.isBlank()) {
            throw new IllegalStateException("Receipt service response had no receiptId");
        }
        return id;
    }
}
