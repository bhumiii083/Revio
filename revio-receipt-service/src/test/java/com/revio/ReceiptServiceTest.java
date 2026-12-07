package com.revio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.revio.common.json.MiniJson;
import com.revio.common.security.ActorType;
import com.revio.common.security.JwtTokenService;
import com.revio.dto.ReceiptDtos.IssueReceiptRequest;
import com.revio.service.ReceiptService;

@SpringBootTest(properties = {
        "revio.jwt.secret=test-secret-test-secret-test-secret-0123456789",
        "spring.datasource.url=jdbc:h2:mem:receipttest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "revio.receipt.signing.key-file=target/test-receipt-key.properties" })
class ReceiptServiceTest {

    @Autowired
    private ReceiptService service;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private WebApplicationContext ctx;
    @Autowired
    private JwtTokenService jwt;

    private IssueReceiptRequest req(String key, long reviewId, String decision) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("review", Map.of("id", reviewId, "decision", decision));
        claims.put("submission", Map.of("headSha", "abc123"));
        claims.put("coverage", Map.of("measured", true, "coveragePct", 91.5));
        claims.put("override", Map.of("used", false));
        return new IssueReceiptRequest(key, 10L, reviewId, 2L, "rev@example.com", 1L, "HUMAN", decision,
                MiniJson.canonical(claims));
    }

    @Test
    void issueVerifyAndDetectTampering() {
        var a = service.issue(req("review-1", 1, "APPROVED"));
        var b = service.issue(req("review-2", 2, "REJECTED"));
        var c = service.issue(req("review-3", 3, "APPROVED"));
        assertEquals(1, a.seq());
        assertEquals(3, c.seq());

        // idempotent
        assertEquals(b.receiptId(), service.issue(req("review-2", 2, "REJECTED")).receiptId());

        assertTrue(service.verify(a.receiptId()).valid());
        var pub = service.verify(b.receiptId());
        assertEquals("REJECTED", pub.decision());
        assertEquals(91.5, pub.coveragePct(), 0.0001);
        assertEquals("abc123", pub.headSha());
        assertTrue(service.verifyChain().valid());
        assertEquals(3, service.verifyChain().checked());

        // someone with database access flips a decision in receipt 2
        jdbc.update("update receipts set payload_json = replace(payload_json, 'REJECTED', 'APPROVED') where seq = 2");
        var tampered = service.verify(b.receiptId());
        assertFalse(tampered.valid());
        assertFalse(tampered.payloadHashMatches());
        assertTrue(service.verify(a.receiptId()).valid()); // untouched receipts still verify
        var report = service.verifyChain();
        assertFalse(report.valid());
        assertEquals(2L, report.firstFailureSeq());
    }

    @Test
    void internalIssueEndpointIsServiceOnly() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        String body = MiniJson.canonical(Map.of("idempotencyKey", "http-1", "submissionId", 5, "reviewId", 9,
                "reviewerId", 2, "actorType", "HUMAN", "decision", "APPROVED", "claimsJson", "{\"a\":1}"));

        mvc.perform(post("/receipts/internal/issue").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        String userToken = jwt.issueAccessToken(2L, "rev@example.com", "ADMIN", ActorType.HUMAN);
        mvc.perform(post("/receipts/internal/issue").header("Authorization", "Bearer " + userToken)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());

        String serviceToken = jwt.issueServiceToken("revio-review-service");
        mvc.perform(post("/receipts/internal/issue").header("Authorization", "Bearer " + serviceToken)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());

        // public key needs no login
        mvc.perform(get("/receipts/public-key")).andExpect(status().isOk());
    }
}
