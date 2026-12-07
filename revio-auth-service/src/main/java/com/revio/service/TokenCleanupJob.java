package com.revio.service;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.revio.repo.RefreshTokenRepository;

@Component
public class TokenCleanupJob {

    private final RefreshTokenRepository repo;

    public TokenCleanupJob(RefreshTokenRepository repo) {
        this.repo = repo;
    }

    @Scheduled(cron = "0 15 3 * * *")
    @Transactional
    public void purgeExpired() {
        repo.deleteByExpiresAtBefore(Instant.now().minusSeconds(86400));
    }
}
