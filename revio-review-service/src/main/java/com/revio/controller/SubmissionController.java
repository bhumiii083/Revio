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

import com.revio.common.security.CurrentUser;
import com.revio.common.web.PageResponse;
import com.revio.dto.SubmissionDtos.CreateSubmissionRequest;
import com.revio.dto.SubmissionDtos.ResubmitRequest;
import com.revio.dto.SubmissionDtos.SubmissionResponse;
import com.revio.entity.SubmissionStatus;
import com.revio.service.SubmissionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/submissions")
public class SubmissionController {

    private final SubmissionService service;

    public SubmissionController(SubmissionService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('DEVELOPER')")
    public ResponseEntity<SubmissionResponse> create(@Valid @RequestBody CreateSubmissionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, CurrentUser.require()));
    }

    /** The developer's own submissions. */
    @GetMapping("/my")
    @PreAuthorize("hasRole('DEVELOPER')")
    public ResponseEntity<PageResponse<SubmissionResponse>> mine(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.mine(CurrentUser.require(), page, size));
    }

    /** Review queue: submissions in a status (default PENDING). */
    @GetMapping
    @PreAuthorize("hasAnyRole('REVIEWER','ADMIN')")
    public ResponseEntity<PageResponse<SubmissionResponse>> queue(
            @RequestParam(required = false) SubmissionStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.queue(status, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SubmissionResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id, CurrentUser.require()));
    }

    /** After CHANGES_REQUESTED: the author says the changes are in (GitHub: re-reads the branch tip). */
    @PostMapping("/{id}/resubmit")
    @PreAuthorize("hasRole('DEVELOPER')")
    public ResponseEntity<SubmissionResponse> resubmit(@PathVariable Long id,
            @Valid @RequestBody(required = false) ResubmitRequest request) {
        return ResponseEntity.ok(service.resubmit(id, request, CurrentUser.require()));
    }
}
