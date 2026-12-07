package com.revio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Single row (id=1) holding the chain head. Locked while a receipt is appended so the chain stays linear. */
@Entity
@Table(name = "chain_state")
public class ChainState {

    @Id
    private Long id = 1L;

    private long lastSeq;

    @Column(length = 64)
    private String lastChainHash;

    public Long getId() { return id; }
    public long getLastSeq() { return lastSeq; }
    public void setLastSeq(long v) { this.lastSeq = v; }
    public String getLastChainHash() { return lastChainHash; }
    public void setLastChainHash(String v) { this.lastChainHash = v; }
}
