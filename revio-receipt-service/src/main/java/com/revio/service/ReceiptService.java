package com.revio.service;

import java.security.PublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.revio.common.error.ApiException;
import com.revio.common.json.MiniJson;
import com.revio.common.security.AuthenticatedUser;
import com.revio.dto.ReceiptDtos.ChainReport;
import com.revio.dto.ReceiptDtos.IssueReceiptRequest;
import com.revio.dto.ReceiptDtos.IssuedReceipt;
import com.revio.dto.ReceiptDtos.KeyEntry;
import com.revio.dto.ReceiptDtos.PublicKeyInfo;
import com.revio.dto.ReceiptDtos.ReceiptView;
import com.revio.dto.ReceiptDtos.VerifyResult;
import com.revio.entity.ChainState;
import com.revio.entity.Receipt;
import com.revio.entity.SigningKeyRecord;
import com.revio.repo.ChainStateRepository;
import com.revio.repo.ReceiptRepository;
import com.revio.repo.SigningKeyRepository;
import com.revio.signing.ReceiptChain;
import com.revio.signing.ReceiptCrypto;

@Service
public class ReceiptService {

    private final ReceiptRepository receipts;
    private final ChainStateRepository chain;
    private final SigningKeyRepository keys;
    private final SigningKeyProvider signer;

    public ReceiptService(ReceiptRepository receipts, ChainStateRepository chain, SigningKeyRepository keys,
            SigningKeyProvider signer) {
        this.receipts = receipts;
        this.chain = chain;
        this.keys = keys;
        this.signer = signer;
    }

    // ------------------------------------------------------------------ issue

    /** Idempotent: the same idempotencyKey always returns the same receipt. */
    @Transactional
    public IssuedReceipt issue(IssueReceiptRequest req) {
        Receipt existing = receipts.findByIdempotencyKey(req.idempotencyKey()).orElse(null);
        if (existing != null) {
            return toIssued(existing);
        }
        Map<String, Object> claims;
        try {
            claims = MiniJson.parseObject(req.claimsJson());
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("claimsJson is not a valid JSON object");
        }

        ChainState head = chain.lockHead().orElseThrow(() -> ApiException.unavailable("Chain not initialised"));
        // Re-check under the lock: a concurrent request with the same key may have just finished.
        existing = receipts.findByIdempotencyKey(req.idempotencyKey()).orElse(null);
        if (existing != null) {
            return toIssued(existing);
        }

        long seq = head.getLastSeq() + 1;
        String id = UUID.randomUUID().toString();
        Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        Map<String, Object> document = new LinkedHashMap<>();
        document.put("receiptId", id);
        document.put("seq", seq);
        document.put("issuedAt", issuedAt.toString());
        document.put("claims", claims);
        String payloadJson = MiniJson.canonical(document);

        String payloadHash = ReceiptChain.payloadHash(payloadJson);
        String prevHash = head.getLastChainHash();
        String chainHash = ReceiptChain.chainHash(prevHash, payloadHash);

        Receipt r = new Receipt();
        r.setId(id);
        r.setSeq(seq);
        r.setIdempotencyKey(req.idempotencyKey());
        r.setSubmissionId(req.submissionId());
        r.setReviewId(req.reviewId());
        r.setReviewerId(req.reviewerId());
        r.setDeveloperId(req.developerId());
        r.setActorType(req.actorType());
        r.setDecision(req.decision());
        r.setPayloadJson(payloadJson);
        r.setPayloadHash(payloadHash);
        r.setPrevHash(prevHash);
        r.setChainHash(chainHash);
        r.setSignature(signer.sign(chainHash));
        r.setKeyId(signer.keyId());
        r.setIssuedAt(issuedAt);
        receipts.save(r);

        head.setLastSeq(seq);
        head.setLastChainHash(chainHash);
        chain.save(head);
        return toIssued(r);
    }

    // ------------------------------------------------------------------ read

    @Transactional(readOnly = true)
    public ReceiptView get(String id, AuthenticatedUser caller) {
        Receipt r = receipts.findById(id).orElseThrow(() -> ApiException.notFound("Receipt not found"));
        assertCanRead(r, caller);
        return toView(r);
    }

    @Transactional(readOnly = true)
    public List<ReceiptView> forSubmission(Long submissionId, AuthenticatedUser caller) {
        return receipts.findBySubmissionIdOrderBySeqAsc(submissionId).stream()
                .filter(r -> canRead(r, caller)).map(this::toView).toList();
    }

    // ------------------------------------------------------------------ verify

    @Transactional(readOnly = true)
    public VerifyResult verify(String id) {
        Receipt r = receipts.findById(id).orElseThrow(() -> ApiException.notFound("Receipt not found"));
        VerifyResult core = verifyReceipt(r);
        Map<String, Object> claims = claimsOf(r);
        Object coverage = MiniJson.get(claims, "coverage");
        Double pct = null;
        Object p = MiniJson.get(coverage, "coveragePct");
        if (p instanceof Number n) {
            pct = n.doubleValue();
        }
        Object used = MiniJson.get(claims, "override", "used");
        return new VerifyResult(r.getId(), core.valid(), core.payloadHashMatches(), core.chainHashMatches(),
                core.signatureValid(), core.linkedToPreviousReceipt(), r.getKeyId(), r.getIssuedAt(),
                r.getSubmissionId(), r.getDecision(), r.getActorType(),
                MiniJson.getString(claims, "submission", "headSha"), pct,
                used instanceof Boolean b ? b : null);
    }

    private VerifyResult verifyReceipt(Receipt r) {
        PublicKey pk = keys.findById(r.getKeyId()).map(k -> ReceiptCrypto.loadPublic(k.getPublicKeyB64())).orElse(null);
        ReceiptChain.Checks c;
        if (pk == null) {
            c = new ReceiptChain.Checks(
                    ReceiptChain.payloadHash(r.getPayloadJson()).equals(r.getPayloadHash()),
                    ReceiptChain.chainHash(r.getPrevHash(), ReceiptChain.payloadHash(r.getPayloadJson()))
                            .equals(r.getChainHash()),
                    false);
        } else {
            c = ReceiptChain.verify(r.getPayloadJson(), r.getPayloadHash(), r.getPrevHash(), r.getChainHash(),
                    r.getSignature(), pk);
        }
        Boolean linked;
        if (r.getSeq() == 1) {
            linked = ReceiptChain.GENESIS.equals(r.getPrevHash());
        } else {
            Receipt prev = receipts.findBySeq(r.getSeq() - 1).orElse(null);
            linked = prev != null && prev.getChainHash().equals(r.getPrevHash());
        }
        boolean valid = c.allOk() && Boolean.TRUE.equals(linked);
        return new VerifyResult(r.getId(), valid, c.payloadHashMatches(), c.chainHashMatches(), c.signatureValid(),
                linked, r.getKeyId(), r.getIssuedAt(), r.getSubmissionId(), r.getDecision(), r.getActorType(), null,
                null, null);
    }

    /** Walks the whole chain in order. Detects edited, deleted, re-ordered and forged receipts. */
    @Transactional(readOnly = true)
    public ChainReport verifyChain() {
        long checked = 0;
        long expectedSeq = 1;
        String expectedPrev = ReceiptChain.GENESIS;
        long after = 0;
        while (true) {
            List<Receipt> batch = receipts.findBatchAfter(after, PageRequest.of(0, 200));
            if (batch.isEmpty()) {
                break;
            }
            for (Receipt r : batch) {
                if (r.getSeq() != expectedSeq) {
                    return new ChainReport(false, checked, expectedSeq,
                            "Missing receipt: expected seq " + expectedSeq + " but found " + r.getSeq());
                }
                if (!r.getPrevHash().equals(expectedPrev)) {
                    return new ChainReport(false, checked, r.getSeq(), "Chain link broken at seq " + r.getSeq());
                }
                VerifyResult v = verifyReceipt(r);
                if (!(v.payloadHashMatches() && v.chainHashMatches() && v.signatureValid())) {
                    return new ChainReport(false, checked, r.getSeq(),
                            "Receipt " + r.getId() + " failed verification (payload/hash/signature)");
                }
                expectedPrev = r.getChainHash();
                expectedSeq++;
                checked++;
                after = r.getSeq();
            }
        }
        ChainState head = chain.findById(1L).orElse(null);
        if (head != null && (head.getLastSeq() != checked || !head.getLastChainHash().equals(expectedPrev))) {
            return new ChainReport(false, checked, checked + 1,
                    "Chain head does not match stored receipts (receipts removed from the end?)");
        }
        return new ChainReport(true, checked, null, "All " + checked + " receipts verified");
    }

    // ------------------------------------------------------------------ public key

    @Transactional(readOnly = true)
    public PublicKeyInfo publicKeys() {
        List<KeyEntry> list = keys.findAll().stream()
                .map(k -> new KeyEntry(k.getKeyId(), k.getPublicKeyB64(), k.getCreatedAt())).toList();
        return new PublicKeyInfo(signer.keyId(), "Ed25519", "X.509 SubjectPublicKeyInfo, base64", list);
    }

    // ------------------------------------------------------------------ helpers

    private void assertCanRead(Receipt r, AuthenticatedUser caller) {
        if (!canRead(r, caller)) {
            throw ApiException.notFound("Receipt not found");
        }
    }

    private boolean canRead(Receipt r, AuthenticatedUser c) {
        return c.isAdmin()
                || (r.getReviewerId() != null && r.getReviewerId() == c.userId())
                || (r.getDeveloperId() != null && r.getDeveloperId() == c.userId());
    }

    private IssuedReceipt toIssued(Receipt r) {
        return new IssuedReceipt(r.getId(), r.getSeq(), r.getChainHash(), r.getKeyId(), r.getIssuedAt());
    }

    private ReceiptView toView(Receipt r) {
        return new ReceiptView(r.getId(), r.getSeq(), r.getIssuedAt(), r.getKeyId(), r.getPayloadHash(),
                r.getPrevHash(), r.getChainHash(), r.getSignature(), r.getPayloadJson(), MiniJson.parse(r.getPayloadJson()));
    }

    private Map<String, Object> claimsOf(Receipt r) {
        Object c = MiniJson.get(MiniJson.parse(r.getPayloadJson()), "claims");
        @SuppressWarnings("unchecked")
        Map<String, Object> m = c instanceof Map ? (Map<String, Object>) c : new LinkedHashMap<>();
        return m;
    }
}
