package app.hopps.bankimport.service;

import app.hopps.bankimport.domain.BankImport;
import app.hopps.bankimport.domain.ImportFileReleasedEvent;
import app.hopps.bankimport.repository.BankImportRepository;
import app.hopps.shared.retention.RetentionConfig;
import app.hopps.shared.retention.RetentionResult;
import app.hopps.shared.retention.RetentionTask;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Deletes the uploaded file of every failed bank import that finished more than
 * {@link RetentionConfig#failedBankImportFiles()} ago. A failed import created no movements; its file serves only to
 * look into the failure. The import record (file name, date, importer, failure reason) stays; the file key is cleared
 * and the file is deleted after commit ({@link ImportFileReleasedEvent}).
 */
@ApplicationScoped
public class FailedBankImportFileRetention implements RetentionTask {

    @Inject
    RetentionConfig retentionConfig;

    @Inject
    BankImportRepository importRepository;

    @Inject
    Event<ImportFileReleasedEvent> importFileReleased;

    @Override
    public String name() {
        return "failed-bank-import-files";
    }

    @Override
    @Transactional
    public Optional<RetentionResult> prune(Instant now) {
        return retentionConfig.failedBankImportFiles().map(period -> {
            Instant cutoff = now.minus(period);
            List<BankImport> imports = importRepository.findFailedWithFileFinishedBefore(cutoff);
            for (BankImport job : imports) {
                importFileReleased.fire(new ImportFileReleasedEvent(job.getS3FileKey()));
                job.setS3FileKey(null);
            }
            return new RetentionResult(imports.size(), cutoff);
        });
    }
}
