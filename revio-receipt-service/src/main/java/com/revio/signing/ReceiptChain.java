package com.revio.signing;

import java.security.PublicKey;

/**
 * Tamper evidence in two layers:
 *  1. Each receipt's chainHash = sha256(prevHash ":" payloadHash) is signed with Ed25519, so any
 *     edit to a stored receipt breaks its hash or its signature.
 *  2. Each receipt commits to the previous receipt's chainHash, so deleting or reordering receipts
 *     breaks the chain.
 */
public final class ReceiptChain {

    public static final String GENESIS = "0".repeat(64);

    public record Checks(boolean payloadHashMatches, boolean chainHashMatches, boolean signatureValid) {
        public boolean allOk() {
            return payloadHashMatches && chainHashMatches && signatureValid;
        }
    }

    private ReceiptChain() {}

    public static String payloadHash(String payloadJson) {
        return Hashing.sha256Hex(payloadJson);
    }

    public static String chainHash(String prevHash, String payloadHash) {
        return Hashing.sha256Hex(prevHash + ":" + payloadHash);
    }

    /** Re-derives everything from the stored payload text; trusts nothing stored beside it. */
    public static Checks verify(String payloadJson, String storedPayloadHash, String prevHash,
            String storedChainHash, String signatureB64, PublicKey publicKey) {
        String recomputedPayload = payloadHash(payloadJson);
        boolean payloadOk = recomputedPayload.equals(storedPayloadHash);
        String recomputedChain = chainHash(prevHash, recomputedPayload);
        boolean chainOk = recomputedChain.equals(storedChainHash);
        boolean sigOk = ReceiptCrypto.verify(publicKey, recomputedChain, signatureB64);
        return new Checks(payloadOk, chainOk, sigOk);
    }
}
