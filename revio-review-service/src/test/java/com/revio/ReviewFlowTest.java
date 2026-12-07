package com.revio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.revio.common.json.MiniJson;
import com.revio.common.security.ActorType;
import com.revio.common.security.JwtTokenService;

/**
 * End-to-end flow of the review service using a manual diff (no GitHub needed).
 * The receipt service is intentionally unreachable here: the review must still succeed and the
 * receipt must stay PENDING in the outbox.
 */
@SpringBootTest(properties = {
        "revio.jwt.secret=test-secret-test-secret-test-secret-0123456789",
        "spring.datasource.url=jdbc:h2:mem:reviewtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "revio.receipt.base-url=http://localhost:1",
        "revio.receipt.retry-ms=3600000" })
class ReviewFlowTest {

    private static final String DIFF = String.join("\n",
            "diff --git a/src/Util.java b/src/Util.java",
            "--- a/src/Util.java",
            "+++ b/src/Util.java",
            "@@ -1,3 +1,3 @@",
            " class Util {",
            "-  int a = 1;",
            "+  int a = 2;",
            " }",
            "@@ -10,3 +10,3 @@",
            " void f() {",
            "-  x();",
            "+  y();",
            " }",
            "");

    @Autowired
    private WebApplicationContext ctx;
    @Autowired
    private JwtTokenService jwt;

    private MockMvc mvc;
    private String dev;
    private String otherDev;
    private String reviewer;
    private String bot;
    private String admin;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        dev = bearer(jwt.issueAccessToken(1L, "dev@example.com", "DEVELOPER", ActorType.HUMAN));
        otherDev = bearer(jwt.issueAccessToken(99L, "other@example.com", "DEVELOPER", ActorType.HUMAN));
        reviewer = bearer(jwt.issueAccessToken(2L, "rev@example.com", "REVIEWER", ActorType.HUMAN));
        bot = bearer(jwt.issueAccessToken(3L, "ai@example.com", "REVIEWER", ActorType.BOT));
        admin = bearer(jwt.issueAccessToken(4L, "admin@example.com", "ADMIN", ActorType.HUMAN));
    }

    private static String bearer(String t) {
        return "Bearer " + t;
    }

    private static String json(Map<String, Object> m) {
        return MiniJson.canonical(m);
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private Map<String, Object> parse(ResultActions r) throws Exception {
        return MiniJson.parseObject(r.andReturn().getResponse().getContentAsString());
    }

    private long createSubmission(String title) throws Exception {
        var r = mvc.perform(post("/submissions").header("Authorization", dev).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("title", title, "diffText", DIFF, "aiAssisted", true, "aiTools", "Copilot",
                        "aiVerificationNotes", "Ran the tests and read every changed line"))))
                .andExpect(status().isCreated());
        return ((Number) parse(r).get("id")).longValue();
    }

    private Map<String, Object> startSession(long submissionId) throws Exception {
        return parse(mvc.perform(post("/review-sessions").header("Authorization", reviewer)
                .contentType(MediaType.APPLICATION_JSON).content(json(map("submissionId", submissionId))))
                .andExpect(status().isCreated()));
    }

    @SuppressWarnings("unchecked")
    private List<Long> hunkIds(Map<String, Object> session) {
        List<Long> ids = new ArrayList<>();
        for (Object f : (List<Object>) session.get("files")) {
            for (Object h : (List<Object>) ((Map<String, Object>) f).get("hunks")) {
                ids.add(((Number) ((Map<String, Object>) h).get("id")).longValue());
            }
        }
        return ids;
    }

    @Test
    void approvalIsGatedByCoverageAndRecordsAPendingReceipt() throws Exception {
        long sid = createSubmission("Update Util");

        // AI declaration is mandatory detail
        mvc.perform(post("/submissions").header("Authorization", dev).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("title", "x", "diffText", DIFF, "aiAssisted", true)))).andExpect(status().isBadRequest());

        // role checks
        mvc.perform(post("/review-sessions").header("Authorization", dev).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("submissionId", sid)))).andExpect(status().isForbidden());
        mvc.perform(get("/submissions/" + sid).header("Authorization", otherDev)).andExpect(status().isNotFound());
        mvc.perform(get("/submissions/" + sid)).andExpect(status().isUnauthorized());

        Map<String, Object> session = startSession(sid);
        String sessionId = (String) session.get("id");
        List<Long> hunks = hunkIds(session);
        assertEquals(2, hunks.size());

        // nothing viewed yet -> approval refused with the policy error
        mvc.perform(post("/reviews/" + sid).header("Authorization", reviewer).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("decision", "APPROVED", "sessionId", sessionId))))
                .andExpect(status().isUnprocessableEntity());

        // reviewer reads both hunks
        List<Object> events = new ArrayList<>();
        for (Long h : hunks) {
            events.add(map("hunkId", h, "dwellMs", 2500));
        }
        var cov = parse(mvc.perform(post("/review-sessions/" + sessionId + "/events").header("Authorization", reviewer)
                .contentType(MediaType.APPLICATION_JSON).content(json(map("events", events))))
                .andExpect(status().isOk()));
        assertEquals(Boolean.TRUE, cov.get("meetsApprovalPolicy"));

        var review = parse(mvc.perform(post("/reviews/" + sid).header("Authorization", reviewer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(map("decision", "APPROVED", "sessionId", sessionId, "summary", "Looks good"))))
                .andExpect(status().isCreated()));
        assertEquals("APPROVED", review.get("decision"));
        assertEquals("HUMAN", review.get("actorType"));
        assertEquals(Boolean.FALSE, review.get("overridden"));
        assertEquals("PENDING", review.get("receiptStatus")); // receipt service is down -> outbox keeps it

        var sub = parse(mvc.perform(get("/submissions/" + sid).header("Authorization", dev)).andExpect(status().isOk()));
        assertEquals("APPROVED", sub.get("status"));

        // a finished submission cannot be reviewed again
        mvc.perform(post("/review-sessions").header("Authorization", reviewer).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("submissionId", sid)))).andExpect(status().isConflict());
    }

    @Test
    void overrideIsPossibleButMustBeJustifiedAndIsRecorded() throws Exception {
        long sid = createSubmission("Another change");
        Map<String, Object> session = startSession(sid);
        String sessionId = (String) session.get("id");

        mvc.perform(post("/reviews/" + sid).header("Authorization", reviewer).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("decision", "APPROVED", "sessionId", sessionId, "overrideReason", "short"))))
                .andExpect(status().isUnprocessableEntity());

        var review = parse(mvc.perform(post("/reviews/" + sid).header("Authorization", reviewer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(map("decision", "APPROVED", "sessionId", sessionId, "overrideReason",
                        "Trivial rename already covered by the compiler and tests"))))
                .andExpect(status().isCreated()));
        assertEquals(Boolean.TRUE, review.get("overridden"));
        assertTrue(((Number) review.get("coveragePct")).doubleValue() < 80.0);
    }

    @Test
    void botReviewIsRecordedButNeverDecidesTheSubmission() throws Exception {
        long sid = createSubmission("Bot reviewed");
        var review = parse(mvc.perform(post("/reviews/" + sid).header("Authorization", bot)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(map("decision", "APPROVED", "summary", "No issues found by static analysis"))))
                .andExpect(status().isCreated()));
        assertEquals("BOT", review.get("actorType"));

        var sub = parse(mvc.perform(get("/submissions/" + sid).header("Authorization", dev)).andExpect(status().isOk()));
        assertEquals("UNDER_REVIEW", sub.get("status")); // not APPROVED: a person must decide

        // bots cannot open interactive sessions
        mvc.perform(post("/review-sessions").header("Authorization", bot).contentType(MediaType.APPLICATION_JSON)
                .content(json(map("submissionId", sid)))).andExpect(status().isForbidden());
    }

    @Test
    void orderingModesAndAuditAccess() throws Exception {
        long sid = createSubmission("Ordering");
        Map<String, Object> session = startSession(sid);
        assertEquals("DEPENDENCY", session.get("order"));
        assertNotNull(session.get("policy"));
        String id = (String) session.get("id");
        mvc.perform(get("/review-sessions/" + id + "?order=RISK").header("Authorization", reviewer)).andExpect(status().isOk());
        mvc.perform(get("/review-sessions/" + id + "?order=NOPE").header("Authorization", reviewer)).andExpect(status().isBadRequest());

        // audit log: admin only, and there is no write endpoint
        mvc.perform(get("/admin/logs").header("Authorization", reviewer)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/logs").header("Authorization", admin)).andExpect(status().isOk());
        mvc.perform(post("/admin/logs").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is4xxClientError());
    }
}
