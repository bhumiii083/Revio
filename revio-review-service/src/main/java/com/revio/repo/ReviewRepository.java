package com.revio.repo;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.revio.entity.Review;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    List<Review> findBySubmissionIdOrderByReviewedAtDesc(Long submissionId);

    Page<Review> findByReviewerId(Long reviewerId, Pageable pageable);
}
