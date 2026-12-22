package com.factory.collab.ppw;

import com.factory.collab.ppw.PpwDtos.ErpLine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
@Service
@RequiredArgsConstructor
public class PpwSyncService {
    private final LegacyErpProperties properties;
    private final LegacyErpReader reader;
    private final PpwStore store;
    private final ReentrantLock running = new ReentrantLock();

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${collab.legacy-erp.sync-interval}")
    public void scheduled() {
        if (properties.enabled()) sync();
    }

    /** Runs one sync, or returns at once if one is already running. Failures are recorded, not thrown. */
    public void sync() {
        if (!running.tryLock()) return;
        try {
            List<ErpLine> lines;
            try {
                lines = reader.openOrderLines();
            } catch (DataAccessException e) {
                log.warn("PPW sync could not read the old ERP", e);
                store.fail("failed", Instant.now());
                return;
            }
            // An ERP with no open order at all means a broken query or restore; do not blank the ledger.
            if (lines.isEmpty() && store.hasActiveRows()) {
                log.warn("PPW sync read no open orders; keeping the current ledger");
                store.fail("empty", Instant.now());
                return;
            }
            store.apply(lines, Instant.now());
            log.info("PPW sync read {} open order lines", lines.size());
        } finally {
            running.unlock();
        }
    }
}
