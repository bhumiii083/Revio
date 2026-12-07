package com.revio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.revio.common.json.MiniJson;

@SpringBootTest(properties = {
        "revio.jwt.secret=test-secret-test-secret-test-secret-0123456789",
        "spring.datasource.url=jdbc:h2:mem:authtest;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "eureka.client.enabled=false",
        "revio.bootstrap.admin-email=boss@example.com",
        "revio.bootstrap.admin-password=BossPassw0rd!!",
        "revio.auth.max-failed-logins=3" })
class AuthFlowTest {

    @Autowired
    private WebApplicationContext ctx;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
    }

    private String json(Object... kv) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return MiniJson.canonical(m);
    }

    private String body(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    private Map<String, Object> login(String email, String pw) throws Exception {
        var r = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", email, "password", pw))).andExpect(status().isOk());
        return MiniJson.parseObject(body(r));
    }

    @Test
    void registrationRulesAndLoginFlow() throws Exception {
        // weak password rejected
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Dev", "email", "dev@example.com", "password", "short"))).andExpect(status().isBadRequest());

        // ADMIN cannot be self-registered
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Evil", "email", "evil@example.com", "password", "Passw0rd123", "role", "ADMIN")))
                .andExpect(status().isForbidden());

        // normal registration + duplicate
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Dev", "email", "dev@example.com", "password", "Passw0rd123", "role", "DEVELOPER")))
                .andExpect(status().isCreated());
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Dev", "email", "DEV@example.com", "password", "Passw0rd123")))
                .andExpect(status().isConflict());

        Map<String, Object> tokens = login("dev@example.com", "Passw0rd123");
        String access = (String) tokens.get("accessToken");
        assertNotNull(access);
        assertEquals(access, tokens.get("token")); // backward-compatible field

        // protected endpoint: no token -> 401, token -> 200
        mvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + access)).andExpect(status().isOk());
        mvc.perform(get("/auth/me").header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized());

        // a developer must not list users
        mvc.perform(get("/users").header("Authorization", "Bearer " + access)).andExpect(status().isForbidden());

        // wrong password is a generic 401
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", "dev@example.com", "password", "WrongPass1"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", "nobody@example.com", "password", "WrongPass1"))).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokensRotateAndReuseIsDetected() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Rev", "email", "rev@example.com", "password", "Passw0rd123", "role", "REVIEWER")))
                .andExpect(status().isCreated());
        Map<String, Object> first = login("rev@example.com", "Passw0rd123");
        String r1 = (String) first.get("refreshToken");

        var second = mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(json("refreshToken", r1))).andExpect(status().isOk());
        String r2 = (String) MiniJson.parseObject(body(second)).get("refreshToken");
        assertTrue(!r1.equals(r2));

        // replaying the already-used token is rejected AND burns the new one too
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(json("refreshToken", r1))).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(json("refreshToken", r2))).andExpect(status().isUnauthorized());
    }

    @Test
    void adminBootstrapAndAdminOnlyEndpoints() throws Exception {
        Map<String, Object> admin = login("boss@example.com", "BossPassw0rd!!");
        String token = (String) admin.get("accessToken");
        mvc.perform(get("/users").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        // admin creates a BOT reviewer account
        mvc.perform(post("/users").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "AI Reviewer", "email", "ai@example.com", "password", "Passw0rd123", "role", "REVIEWER",
                        "actorType", "BOT")))
                .andExpect(status().isCreated());
    }

    @Test
    void repeatedFailuresLockTheAccount() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json("name", "Lock", "email", "lock@example.com", "password", "Passw0rd123")))
                .andExpect(status().isCreated());
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content(json("email", "lock@example.com", "password", "WrongPass1"))).andExpect(status().isUnauthorized());
        }
        // even the right password is refused while locked
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json("email", "lock@example.com", "password", "Passw0rd123"))).andExpect(status().isTooManyRequests());
    }
}
