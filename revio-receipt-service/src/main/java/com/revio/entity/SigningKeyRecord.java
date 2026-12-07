package com.revio.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Every public key ever used to sign, so old receipts stay verifiable after a key rotation. */
@Entity
@Table(name = "signing_keys")
public class SigningKeyRecord {

    @Id
    @Column(length = 32)
    private String keyId;

    @Column(nullable = false, length = 200)
    private String publicKeyB64;

    private Instant createdAt = Instant.now();

    public SigningKeyRecord() {
    }

    public SigningKeyRecord(String keyId, String publicKeyB64) {
        this.keyId = keyId;
        this.publicKeyB64 = publicKeyB64;
    }

    public String getKeyId() { return keyId; }
    public String getPublicKeyB64() { return publicKeyB64; }
    public Instant getCreatedAt() { return createdAt; }
}
