package com.revio.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Endpoints accessible only to DEVELOPER role.
 * Developers submit their code for review and track feedback.
 */
@RestController
@RequestMapping("/developer")
@CrossOrigin
public class DeveloperController {

    // ----------------------------------------------------------------
    // Submit a new code review request
    // POST /developer/reviews/submit
    // Body: { "title": "...", "codeSnippet": "...", "language": "..." }
    // ----------------------------------------------------------------
    @PostMapping("/reviews/submit")
    public ResponseEntity<String> submitReview(@RequestBody Object request) {
        // TODO: wire to ReviewService.submit(request)
        return ResponseEntity.ok("Code submitted for review successfully.");
    }

    // ----------------------------------------------------------------
    // Get all reviews submitted by the logged-in developer
    // GET /developer/reviews/my
    // ----------------------------------------------------------------
    @GetMapping("/reviews/my")
    public ResponseEntity<String> getMyReviews() {
        // TODO: wire to ReviewService.getByDeveloper(currentUserId)
        return ResponseEntity.ok("Returning all reviews submitted by this developer.");
    }

    // ----------------------------------------------------------------
    // Get feedback/comments on a specific submission
    // GET /developer/reviews/{id}/feedback
    // ----------------------------------------------------------------
    @GetMapping("/reviews/{id}/feedback")
    public ResponseEntity<String> getFeedback(@PathVariable Long id) {
        // TODO: wire to ReviewService.getFeedback(id)
        return ResponseEntity.ok("Returning feedback for review ID: " + id);
    }

    // ----------------------------------------------------------------
    // Get status of a specific submission (PENDING / APPROVED / REJECTED)
    // GET /developer/reviews/{id}/status
    // ----------------------------------------------------------------
    @GetMapping("/reviews/{id}/status")
    public ResponseEntity<String> getReviewStatus(@PathVariable Long id) {
        // TODO: wire to ReviewService.getStatus(id)
        return ResponseEntity.ok("Returning status for review ID: " + id);
    }
}