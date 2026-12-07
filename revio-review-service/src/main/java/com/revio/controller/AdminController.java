package com.revio.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.revio.common.web.PageResponse;
import com.revio.dto.AuditDtos.AuditLogResponse;
import com.revio.service.AuditService;

/** Read-only. Audit entries are written by the services only; there is no endpoint to create them. */
@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AuditService audit;

    public AdminController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping("/logs")
    public ResponseEntity<PageResponse<AuditLogResponse>> logs(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(audit.page(page, size));
    }
}
