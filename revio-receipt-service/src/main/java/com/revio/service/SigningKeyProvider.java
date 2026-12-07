package com.revio.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.PrivateKey;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.revio.signing.ReceiptCrypto;

/**
 * Holds the Ed25519 signing key. Order of precedence: environment (both keys) -> key file -> generate
 * and save to the key file. In production set RECEIPT_SIGNING_PRIVATE_KEY / RECEIPT_SIGNING_PUBLIC_KEY
 * from a secret store; the private key must never be in the database or git.
 */
@Component
public class SigningKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(SigningKeyProvider.class);

    private final PrivateKey privateKey;
    private final String publicKeyB64;
    private final String keyId;

    public SigningKeyProvider(@Value("${revio.receipt.signing.private-key:}") String privB64,
            @Value("${revio.receipt.signing.public-key:}") String pubB64,
            @Value("${revio.receipt.signing.key-file:./data/receipt-signing-key.properties}") String keyFile) {
        String priv = privB64;
        String pub = pubB64;
        if (blank(priv) || blank(pub)) {
            Path path = Path.of(keyFile);
            Properties p = new Properties();
            if (Files.exists(path)) {
                try (InputStream in = Files.newInputStream(path)) {
                    p.load(in);
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot read signing key file " + path, e);
                }
                priv = p.getProperty("privateKey");
                pub = p.getProperty("publicKey");
            }
            if (blank(priv) || blank(pub)) {
                ReceiptCrypto.KeyMaterial km = ReceiptCrypto.generate();
                priv = km.privateKeyB64();
                pub = km.publicKeyB64();
                save(path, priv, pub);
                log.warn("Generated a NEW receipt signing key and saved it to {}. "
                        + "For production set RECEIPT_SIGNING_PRIVATE_KEY and RECEIPT_SIGNING_PUBLIC_KEY.", path);
            }
        }
        this.privateKey = ReceiptCrypto.loadPrivate(priv);
        ReceiptCrypto.loadPublic(pub); // fail fast if malformed
        this.publicKeyB64 = pub.trim();
        this.keyId = ReceiptCrypto.keyId(this.publicKeyB64);
        log.info("Receipt signing key id: {}", keyId);
    }

    private static void save(Path path, String priv, String pub) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Properties p = new Properties();
            p.setProperty("privateKey", priv);
            p.setProperty("publicKey", pub);
            try (OutputStream out = Files.newOutputStream(path)) {
                p.store(out, "Revio receipt signing key (Ed25519). KEEP SECRET. Never commit.");
            }
            try {
                Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException ignored) {
                // non-POSIX filesystem
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write signing key file " + path, e);
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    public String sign(String message) {
        return ReceiptCrypto.sign(privateKey, message);
    }

    public String keyId() {
        return keyId;
    }

    public String publicKeyB64() {
        return publicKeyB64;
    }
}
