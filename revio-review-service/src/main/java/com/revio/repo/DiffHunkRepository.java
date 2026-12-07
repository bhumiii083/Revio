package com.revio.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.DiffHunk;

public interface DiffHunkRepository extends JpaRepository<DiffHunk, Long> {

    List<DiffHunk> findBySnapshotIdOrderByFileIdAscHunkIndexAsc(Long snapshotId);
}
