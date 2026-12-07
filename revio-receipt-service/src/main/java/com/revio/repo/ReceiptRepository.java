package com.revio.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.revio.entity.Receipt;

public interface ReceiptRepository extends JpaRepository<Receipt, String> {

    Optional<Receipt> findByIdempotencyKey(String key);

    Optional<Receipt> findBySeq(Long seq);

    List<Receipt> findBySubmissionIdOrderBySeqAsc(Long submissionId);

    @Query("select r from Receipt r where r.seq > :after order by r.seq asc")
    List<Receipt> findBatchAfter(@Param("after") long after, Pageable pageable);
}
