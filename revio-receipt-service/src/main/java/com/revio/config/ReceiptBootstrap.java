package com.revio.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.revio.entity.ChainState;
import com.revio.entity.SigningKeyRecord;
import com.revio.repo.ChainStateRepository;
import com.revio.repo.SigningKeyRepository;
import com.revio.service.SigningKeyProvider;
import com.revio.signing.ReceiptChain;

/** On startup: make sure the chain head row exists and the active public key is registered. */
@Component
public class ReceiptBootstrap implements ApplicationRunner {

    private final ChainStateRepository chain;
    private final SigningKeyRepository keys;
    private final SigningKeyProvider provider;

    public ReceiptBootstrap(ChainStateRepository chain, SigningKeyRepository keys, SigningKeyProvider provider) {
        this.chain = chain;
        this.keys = keys;
        this.provider = provider;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (chain.findById(1L).isEmpty()) {
            ChainState s = new ChainState();
            s.setLastSeq(0);
            s.setLastChainHash(ReceiptChain.GENESIS);
            chain.save(s);
        }
        if (!keys.existsById(provider.keyId())) {
            keys.save(new SigningKeyRecord(provider.keyId(), provider.publicKeyB64()));
        }
    }
}
