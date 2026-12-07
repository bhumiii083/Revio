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
import com.revio.dto.ReceiptDtos.ChainReport;
import com.revio.dto.ReceiptDtos.IssueReceiptRequest;
import com.revio.dto.ReceiptDtos.IssuedReceipt;
import com.revio.dto.ReceiptDtos.PublicKeyInfo;
import com.revio.dto.ReceiptDtos.ReceiptView;
import com.revio.dto.ReceiptDtos.VerifyResult;
import com.revio.service.ReceiptService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/receipts")
public class ReceiptController {

    private final ReceiptService service;

    public ReceiptController(ReceiptService service) {
        this.service = service;
    }

    /** Only callable with a SERVICE token (issued by backend services, never to users). */
    @PostMapping("/internal/issue")
    @PreAuthorize("hasRole('SERVICE')")
    public ResponseEntity<IssuedReceipt> issue(@Valid @RequestBody IssueReceiptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.issue(request));
    }

    /** Public: the key(s) anyone can use to check receipt signatures offline. */
    @GetMapping("/public-key")
    public ResponseEntity<PublicKeyInfo> publicKey() {
        return ResponseEntity.ok(service.publicKeys());
    }

    /** Public: re-checks hash, chain link and signature of one receipt. */
    @GetMapping("/{id}/verify")
    public ResponseEntity<VerifyResult> verify(@PathVariable String id) {
        return ResponseEntity.ok(service.verify(id));
    }

    /** Admin: verifies every receipt and the whole chain. */
    @GetMapping("/admin/chain-verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ChainReport> chainVerify() {
        return ResponseEntity.ok(service.verifyChain());
    }

    /** Receipts of a submission the caller is allowed to see (admin, its reviewers, its developer). */
    @GetMapping
    public ResponseEntity<List<ReceiptView>> bySubmission(@RequestParam Long submissionId) {
        return ResponseEntity.ok(service.forSubmission(submissionId, CurrentUser.require()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReceiptView> get(@PathVariable String id) {
        return ResponseEntity.ok(service.get(id, CurrentUser.require()));
    }
}
