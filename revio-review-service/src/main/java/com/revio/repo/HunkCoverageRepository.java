package com.revio.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.HunkCoverage;

public interface HunkCoverageRepository extends JpaRepository<HunkCoverage, Long> {

    List<HunkCoverage> findBySessionId(String sessionId);

    Optional<HunkCoverage> findBySessionIdAndHunkId(String sessionId, Long hunkId);
}
