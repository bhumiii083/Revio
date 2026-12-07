package com.revio.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.revio.common.error.ApiException;
import com.revio.common.security.ActorType;
import com.revio.common.security.JwtTokenService;
import com.revio.dto.AuthDtos.AuthResponse;
import com.revio.dto.AuthDtos.ChangePasswordRequest;
import com.revio.dto.AuthDtos.LoginRequest;
import com.revio.dto.AuthDtos.MessageResponse;
import com.revio.dto.AuthDtos.RefreshRequest;
import com.revio.dto.AuthDtos.RegisterRequest;
import com.revio.dto.UserDtos.UserResponse;
import com.revio.entity.RefreshToken;
import com.revio.entity.Role;
import com.revio.entity.User;
import com.revio.repo.RefreshTokenRepository;
import com.revio.repo.UserRepository;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtTokenService jwt;
    private final long refreshTtlDays;
    private final int maxFailedLogins;
    private final long lockMinutes;
    /** Used to spend the same time on unknown emails as on real ones (no user enumeration by timing). */
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder encoder,
            JwtTokenService jwt,
            @Value("${revio.auth.refresh-ttl-days:7}") long refreshTtlDays,
            @Value("${revio.auth.max-failed-logins:5}") int maxFailedLogins,
            @Value("${revio.auth.lock-minutes:15}") long lockMinutes) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.encoder = encoder;
        this.jwt = jwt;
        this.refreshTtlDays = refreshTtlDays;
        this.maxFailedLogins = maxFailedLogins;
        this.lockMinutes = lockMinutes;
        this.dummyHash = encoder.encode("revio-dummy-password-1");
    }

    // ------------------------------------------------------------------ register

    @Transactional
    public UserResponse register(RegisterRequest req) {
        Role role = req.role() == null ? Role.DEVELOPER : req.role();
        if (role == Role.ADMIN) {
            throw ApiException.forbidden("Admin accounts cannot be self-registered");
        }
        String email = normalize(req.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("Email already registered");
        }
        User u = new User();
        u.setName(req.name().trim());
        u.setEmail(email);
        u.setPassword(encoder.encode(req.password()));
        u.setRole(role);
        u.setActorType(ActorType.HUMAN); // self-registered accounts are always people; bots are admin-created
        u.setEnabled(true);
        return UserResponse.from(users.save(u));
    }

    // ------------------------------------------------------------------ login

    /** noRollbackFor: failed-attempt counters must persist even though we throw. */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse login(LoginRequest req) {
        String email = normalize(req.email());
        User user = users.findByEmail(email).orElse(null);
        if (user == null) {
            encoder.matches(req.password(), dummyHash);
            throw ApiException.unauthorized("Invalid email or password");
        }
        LocalDateTime now = LocalDateTime.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            throw ApiException.tooManyRequests("Account temporarily locked after repeated failed logins. Try again later.");
        }
        if (!encoder.matches(req.password(), user.getPassword())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            if (attempts >= maxFailedLogins) {
                user.setLockedUntil(now.plusMinutes(lockMinutes));
                attempts = 0;
            }
            user.setFailedLoginAttempts(attempts);
            users.save(user);
            throw ApiException.unauthorized("Invalid email or password");
        }
        if (!user.isEnabled()) {
            throw ApiException.forbidden("This account has been disabled");
        }
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        users.save(user);
        return issueTokens(user, "Login successful");
    }

    // ------------------------------------------------------------------ refresh / logout

    /** Rotating refresh tokens. Re-using an already-used token revokes the whole family (theft signal). */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse refresh(RefreshRequest req) {
        RefreshToken stored = refreshTokens.findByTokenHash(hash(req.refreshToken()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));
        if (stored.isRevoked()) {
            revokeAll(stored.getUserId());
            throw ApiException.unauthorized("Refresh token was already used; all sessions have been revoked");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Refresh token expired");
        }
        User user = users.findById(stored.getUserId())
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));
        if (!user.isEnabled()) {
            revokeAll(user.getId());
            throw ApiException.forbidden("This account has been disabled");
        }
        stored.setRevoked(true);
        refreshTokens.save(stored);
        return issueTokens(user, "Token refreshed");
    }

    @Transactional
    public MessageResponse logout(RefreshRequest req) {
        refreshTokens.findByTokenHash(hash(req.refreshToken())).ifPresent(t -> {
            t.setRevoked(true);
            refreshTokens.save(t);
        });
        return new MessageResponse("Logged out");
    }

    @Transactional
    public MessageResponse changePassword(long userId, ChangePasswordRequest req) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
        if (!encoder.matches(req.currentPassword(), user.getPassword())) {
            throw ApiException.unauthorized("Current password is incorrect");
        }
        user.setPassword(encoder.encode(req.newPassword()));
        users.save(user);
        revokeAll(userId);
        return new MessageResponse("Password changed. Please log in again on your other devices.");
    }

    /** Called by admin actions (disable account, role change) so old sessions stop working at refresh time. */
    @Transactional
    public void revokeAll(long userId) {
        List<RefreshToken> active = refreshTokens.findByUserIdAndRevokedFalse(userId);
        for (RefreshToken t : active) {
            t.setRevoked(true);
        }
        refreshTokens.saveAll(active);
    }

    // ------------------------------------------------------------------ helpers

    private AuthResponse issueTokens(User user, String message) {
        String access = jwt.issueAccessToken(user.getId(), user.getEmail(), user.getRole().name(), user.getActorType());
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        refreshTokens.save(new RefreshToken(user.getId(), hash(refresh),
                Instant.now().plusSeconds(refreshTtlDays * 86400)));
        return new AuthResponse(access, access, refresh, "Bearer", jwt.getAccessTtlSeconds(), message,
                UserResponse.from(user));
    }

    static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    static String hash(String token) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
