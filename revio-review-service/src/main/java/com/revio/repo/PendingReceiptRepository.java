package com.revio.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.PendingReceipt;
import com.revio.entity.ReceiptStatus;

public interface PendingReceiptRepository extends JpaRepository<PendingReceipt, Long> {

    List<PendingReceipt> findByStatusAndNextAttemptAtBeforeOrderByIdAsc(ReceiptStatus status, Instant before,
            Pageable pageable);

    Optional<PendingReceipt> findByReviewId(Long reviewId);
}
