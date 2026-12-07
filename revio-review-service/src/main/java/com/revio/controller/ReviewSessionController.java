package com.revio.controller;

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

import com.revio.common.error.ApiException;
import com.revio.common.security.CurrentUser;
import com.revio.diff.OrderMode;
import com.revio.dto.CommentDtos.CommentResponse;
import com.revio.dto.SessionDtos.CoverageSummary;
import com.revio.dto.SessionDtos.RecordEventsRequest;
import com.revio.dto.SessionDtos.SessionCommentRequest;
import com.revio.dto.SessionDtos.SessionResponse;
import com.revio.dto.SessionDtos.StartSessionRequest;
import com.revio.service.ReviewSessionService;

import jakarta.validation.Valid;

/**
 * Review sessions: the reviewer's working view of a diff.
 * Flow: POST /review-sessions -> (frontend reports hunk visibility to /events while reading) ->
 * POST /reviews/{submissionId} with the sessionId.
 */
@RestController
@RequestMapping("/review-sessions")
@PreAuthorize("hasRole('REVIEWER')")
public class ReviewSessionController {

    private final ReviewSessionService service;

    public ReviewSessionController(ReviewSessionService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<SessionResponse> start(@Valid @RequestBody StartSessionRequest request,
            @RequestParam(defaultValue = "DEPENDENCY") String order) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.start(request.submissionId(), CurrentUser.require(), parseOrder(order)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SessionResponse> get(@PathVariable String id,
            @RequestParam(defaultValue = "DEPENDENCY") String order) {
        return ResponseEntity.ok(service.get(id, CurrentUser.require(), parseOrder(order)));
    }

    @GetMapping("/{id}/coverage")
    public ResponseEntity<CoverageSummary> coverage(@PathVariable String id) {
        return ResponseEntity.ok(service.coverage(id, CurrentUser.require()));
    }

    @PostMapping("/{id}/events")
    public ResponseEntity<CoverageSummary> events(@PathVariable String id,
            @Valid @RequestBody RecordEventsRequest request) {
        return ResponseEntity.ok(service.recordEvents(id, CurrentUser.require(), request.events()));
    }

    @PostMapping("/{id}/comments")
    public ResponseEntity<CommentResponse> comment(@PathVariable String id,
            @Valid @RequestBody SessionCommentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addComment(id, CurrentUser.require(), request));
    }

    private static OrderMode parseOrder(String order) {
        try {
            return OrderMode.parse(order);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());
        }
    }
}
