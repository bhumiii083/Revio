package com.revio.repo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.DiffSnapshot;

public interface DiffSnapshotRepository extends JpaRepository<DiffSnapshot, Long> {

    Optional<DiffSnapshot> findBySubmissionIdAndHeadSha(Long submissionId, String headSha);
}
