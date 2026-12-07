package com.revio.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.DiffFile;

public interface DiffFileRepository extends JpaRepository<DiffFile, Long> {

    List<DiffFile> findBySnapshotId(Long snapshotId);
}
