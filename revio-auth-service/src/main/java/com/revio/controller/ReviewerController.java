package com.revio.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Endpoints accessible only to REVIEWER role.
 * Reviewers view pending submissions and give feedback/verdicts.
 */
@RestController
@RequestMapping("/reviewer")
@CrossOrigin
public class ReviewerController {

    // ----------------------------------------------------------------
    // Get all pending reviews (not yet approved/rejected)
    // GET /reviewer/reviews/pending
    // ----------------------------------------------------------------
    @GetMapping("/reviews/pending")
    public ResponseEntity<String> getPendingReviews() {
        // TODO: wire to ReviewService.getAllPending()
        return ResponseEntity.ok("Returning all pending code reviews.");
    }

    // ----------------------------------------------------------------
    // Get a specific review's full details + code
    // GET /reviewer/reviews/{id}
    // ----------------------------------------------------------------
    @GetMapping("/reviews/{id}")
    public ResponseEntity<String> getReviewById(@PathVariable Long id) {
        // TODO: wire to ReviewService.getById(id)
        return ResponseEntity.ok("Returning full details for review ID: " + id);
    }

    // ----------------------------------------------------------------
    // Approve a submission
    // POST /reviewer/reviews/{id}/approve
    // Body: { "comment": "Looks good!" }
    // ----------------------------------------------------------------
    @PostMapping("/reviews/{id}/approve")
    public ResponseEntity<String> approveReview(@PathVariable Long id,
                                                @RequestBody Object request) {
        // TODO: wire to ReviewService.approve(id, comment, reviewerId)
        return ResponseEntity.ok("Review ID " + id + " approved.");
    }

    // ----------------------------------------------------------------
    // Reject a submission with a reason
    // POST /reviewer/reviews/{id}/reject
    // Body: { "comment": "Needs refactoring in lines 20-35." }
    // ----------------------------------------------------------------
    @PostMapping("/reviews/{id}/reject")
    public ResponseEntity<String> rejectReview(@PathVariable Long id,
                                               @RequestBody Object request) {
        // TODO: wire to ReviewService.reject(id, comment, reviewerId)
        return ResponseEntity.ok("Review ID " + id + " rejected with feedback.");
    }

    // ----------------------------------------------------------------
    // Add a comment without giving a final verdict yet
    // POST /reviewer/reviews/{id}/comment
    // Body: { "comment": "Consider using streams here." }
    // ----------------------------------------------------------------
    @PostMapping("/reviews/{id}/comment")
    public ResponseEntity<String> addComment(@PathVariable Long id,
                                             @RequestBody Object request) {
        // TODO: wire to ReviewService.addComment(id, comment, reviewerId)
        return ResponseEntity.ok("Comment added to review ID: " + id);
    }

    // ----------------------------------------------------------------
    // Get all reviews this reviewer has already handled
    // GET /reviewer/reviews/history
    // ----------------------------------------------------------------
    @GetMapping("/reviews/history")
    public ResponseEntity<String> getReviewHistory() {
        // TODO: wire to ReviewService.getByReviewer(currentUserId)
        return ResponseEntity.ok("Returning review history for this reviewer.");
    }
}