package com.revio.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.SigningKeyRecord;

public interface SigningKeyRepository extends JpaRepository<SigningKeyRecord, String> {
}
