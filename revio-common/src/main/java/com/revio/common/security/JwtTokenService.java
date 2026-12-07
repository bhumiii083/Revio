package com.revio.common.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Single JWT implementation shared by the gateway and every service, so token rules are identical
 * everywhere. Only the auth service issues user tokens; everyone verifies.
 *
 * Claims: sub=email, uid, role, actor (HUMAN|BOT), typ (access|service), iss.
 */
public class JwtTokenService {

    public static final String TYPE_ACCESS = "access";
    public static final String TYPE_SERVICE = "service";

    private final SecretKey key;
    private final long accessTtlSeconds;
    private final String issuer;

    public JwtTokenService(String secret, long accessTtlSeconds, String issuer) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "revio.jwt.secret (env JWT_SECRET) must be set and at least 32 bytes long");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTtlSeconds = accessTtlSeconds;
        this.issuer = issuer;
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    public String issueAccessToken(long userId, String email, String role, ActorType actor) {
        if (Roles.SERVICE.equals(role)) {
            throw new IllegalArgumentException("SERVICE role cannot be issued to a user");
        }
        return build(userId, email, role, actor, TYPE_ACCESS, accessTtlSeconds);
    }

    /** Short-lived token one backend service uses to call another. */
    public String issueServiceToken(String serviceName) {
        return build(0L, serviceName, Roles.SERVICE, ActorType.BOT, TYPE_SERVICE, 60);
    }

    private String build(long uid, String subject, String role, ActorType actor, String type, long ttl) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", uid);
        claims.put("role", role);
        claims.put("actor", actor.name());
        claims.put("typ", type);
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(claims)
                .subject(subject)
                .issuer(issuer)
                .issuedAt(new Date(now))
                .expiration(new Date(now + ttl * 1000))
                .signWith(key)
                .compact();
    }

    /** Verifies signature, issuer and expiry. Throws JwtException on any problem. */
    public AuthenticatedUser parse(String token) {
        Claims c = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        String type = c.get("typ", String.class);
        String role = c.get("role", String.class);
        Number uid = c.get("uid", Number.class);
        String actor = c.get("actor", String.class);
        if (type == null || role == null || uid == null || c.getSubject() == null) {
            throw new JwtException("Token is missing required claims");
        }
        if (!TYPE_ACCESS.equals(type) && !TYPE_SERVICE.equals(type)) {
            throw new JwtException("Unknown token type");
        }
        // A user access token must never carry SERVICE, and a service token must carry only SERVICE.
        if (TYPE_ACCESS.equals(type) && Roles.SERVICE.equals(role)) {
            throw new JwtException("Access token cannot carry the SERVICE role");
        }
        if (TYPE_SERVICE.equals(type) && !Roles.SERVICE.equals(role)) {
            throw new JwtException("Service token must carry the SERVICE role");
        }
        ActorType actorType = ActorType.HUMAN;
        if (actor != null) {
            try {
                actorType = ActorType.valueOf(actor);
            } catch (IllegalArgumentException ex) {
                throw new JwtException("Unknown actor type");
            }
        }
        return new AuthenticatedUser(uid.longValue(), c.getSubject(), role, actorType, type);
    }
}
