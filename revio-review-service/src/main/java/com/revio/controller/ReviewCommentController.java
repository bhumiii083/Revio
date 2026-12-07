package com.revio.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.revio.common.security.CurrentUser;
import com.revio.dto.CommentDtos.CommentResponse;
import com.revio.dto.CommentDtos.CreateCommentRequest;
import com.revio.service.ReviewCommentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/comments")
public class ReviewCommentController {

    private final ReviewCommentService service;

    public ReviewCommentController(ReviewCommentService service) {
        this.service = service;
    }

    @PostMapping("/{reviewId}")
    public ResponseEntity<CommentResponse> add(@PathVariable Long reviewId,
            @Valid @RequestBody CreateCommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.add(reviewId, request, CurrentUser.require()));
    }

    @GetMapping("/{reviewId}")
    public ResponseEntity<List<CommentResponse>> list(@PathVariable Long reviewId) {
        return ResponseEntity.ok(service.forReview(reviewId, CurrentUser.require()));
    }
}
