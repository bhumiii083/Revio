package com.revio.signing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.revio.common.json.MiniJson;

class ReceiptChainTest {

    private static String payload(String decision) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("decision", decision);
        m.put("coveragePct", 91.5);
        m.put("reviewerId", 7L);
        return MiniJson.canonical(m);
    }

    private record Stored(String payload, String payloadHash, String prev, String chain, String sig) {}

    private static Stored issue(PrivateKey key, String prev, String decision) {
        String p = payload(decision);
        String ph = ReceiptChain.payloadHash(p);
        String ch = ReceiptChain.chainHash(prev, ph);
        return new Stored(p, ph, prev, ch, ReceiptCrypto.sign(key, ch));
    }

    @Test
    void validReceiptVerifies() {
        var km = ReceiptCrypto.generate();
        PrivateKey priv = ReceiptCrypto.loadPrivate(km.privateKeyB64());
        PublicKey pub = ReceiptCrypto.loadPublic(km.publicKeyB64());
        Stored s = issue(priv, ReceiptChain.GENESIS, "APPROVED");
        assertTrue(ReceiptChain.verify(s.payload(), s.payloadHash(), s.prev(), s.chain(), s.sig(), pub).allOk());
        assertEquals(16, km.keyId().length());
    }

    @Test
    void editedPayloadIsDetected() {
        var km = ReceiptCrypto.generate();
        Stored s = issue(ReceiptCrypto.loadPrivate(km.privateKeyB64()), ReceiptChain.GENESIS, "REJECTED");
        String forged = s.payload().replace("REJECTED", "APPROVED");
        var checks = ReceiptChain.verify(forged, s.payloadHash(), s.prev(), s.chain(), s.sig(),
                ReceiptCrypto.loadPublic(km.publicKeyB64()));
        assertFalse(checks.payloadHashMatches());
        assertFalse(checks.allOk());
    }

    @Test
    void forgerWhoRecomputesHashesStillFailsSignature() {
        var km = ReceiptCrypto.generate();
        var attacker = ReceiptCrypto.generate();
        Stored genuine = issue(ReceiptCrypto.loadPrivate(km.privateKeyB64()), ReceiptChain.GENESIS, "REJECTED");
        // attacker rewrites payload and recomputes both hashes, but can only sign with their own key
        String forged = genuine.payload().replace("REJECTED", "APPROVED");
        String ph = ReceiptChain.payloadHash(forged);
        String ch = ReceiptChain.chainHash(ReceiptChain.GENESIS, ph);
        String sig = ReceiptCrypto.sign(ReceiptCrypto.loadPrivate(attacker.privateKeyB64()), ch);
        var checks = ReceiptChain.verify(forged, ph, ReceiptChain.GENESIS, ch, sig,
                ReceiptCrypto.loadPublic(km.publicKeyB64()));
        assertTrue(checks.payloadHashMatches());
        assertTrue(checks.chainHashMatches());
        assertFalse(checks.signatureValid());
    }

    @Test
    void changingThePreviousLinkIsDetected() {
        var km = ReceiptCrypto.generate();
        Stored s = issue(ReceiptCrypto.loadPrivate(km.privateKeyB64()), ReceiptChain.GENESIS, "APPROVED");
        String otherPrev = ReceiptChain.chainHash("x", "y");
        var checks = ReceiptChain.verify(s.payload(), s.payloadHash(), otherPrev, s.chain(), s.sig(),
                ReceiptCrypto.loadPublic(km.publicKeyB64()));
        assertFalse(checks.chainHashMatches());
    }

    @Test
    void garbageSignatureIsRejectedNotThrown() {
        var km = ReceiptCrypto.generate();
        assertFalse(ReceiptCrypto.verify(ReceiptCrypto.loadPublic(km.publicKeyB64()), "msg", "not-base64!!"));
    }
}
