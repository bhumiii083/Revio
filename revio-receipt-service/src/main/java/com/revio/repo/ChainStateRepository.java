package com.revio.repo;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.revio.entity.ChainState;

import jakarta.persistence.LockModeType;

public interface ChainStateRepository extends JpaRepository<ChainState, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ChainState c where c.id = 1")
    Optional<ChainState> lockHead();
}
