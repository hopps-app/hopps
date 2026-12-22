package app.hopps.bankimport.service;

import app.hopps.bankimport.repository.BankImportRepository;
import app.hopps.shared.infrastructure.storage.FileStorage;
import app.hopps.shared.infrastructure.storage.StorageEntry;
import app.hopps.shared.retention.RetentionResult;
import app.hopps.shared.retention.RetentionTask;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * Deletes bank import files that no import points to, for example those left behind by imports undone before the file
 * was deleted along with them. Files younger than {@link #GRACE} are skipped: an upload stores its file before the
 * import record is committed.
 */
@ApplicationScoped
public class BankImportFileLeftoverCleanup implements RetentionTask {

    static final Duration GRACE = Duration.ofDays(1);

    @Inject
    FileStorage fileStorage;

    @Inject
    BankImportRepository importRepository;

    @Override
    public String name() {
        return "bank-import-file-leftovers";
    }

    @Override
    @Transactional
    public Optional<RetentionResult> prune(Instant now) {
        Instant cutoff = now.minus(GRACE);
        Set<String> referenced = importRepository.findAllFileKeys();
        long deleted = 0;
        for (StorageEntry entry : fileStorage.list(ImportFileStorageService.KEY_PREFIX)) {
            if (entry.lastModified().isBefore(cutoff) && !referenced.contains(entry.key())) {
                fileStorage.delete(entry.key());
                deleted++;
            }
        }
        return Optional.of(new RetentionResult(deleted, cutoff));
    }
}
