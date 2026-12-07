package com.revio.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.revio.common.security.CurrentUser;
import com.revio.common.web.PageResponse;
import com.revio.dto.ReviewDtos.CreateReviewRequest;
import com.revio.dto.ReviewDtos.ReviewResponse;
import com.revio.service.ReviewService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/reviews")
public class ReviewController {

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    /** Reviewer identity comes from the JWT, never from the request. */
    @PostMapping("/{submissionId}")
    @PreAuthorize("hasRole('REVIEWER')")
    public ResponseEntity<ReviewResponse> create(@PathVariable Long submissionId,
            @Valid @RequestBody CreateReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(submissionId, request, CurrentUser.require()));
    }

    /** This reviewer's review history. */
    @GetMapping("/my")
    @PreAuthorize("hasRole('REVIEWER')")
    public ResponseEntity<PageResponse<ReviewResponse>> mine(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.mine(CurrentUser.require(), page, size));
    }

    /** All reviews of a submission (visible to its developer, reviewers and admins). */
    @GetMapping("/{submissionId}")
    public ResponseEntity<List<ReviewResponse>> forSubmission(@PathVariable Long submissionId) {
        return ResponseEntity.ok(service.forSubmission(submissionId, CurrentUser.require()));
    }
}
