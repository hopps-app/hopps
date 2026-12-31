package app.hopps.bankimport.service;

import app.hopps.bankimport.domain.ImportFileReleasedEvent;
import app.hopps.shared.infrastructure.storage.FileStorage;
import app.hopps.shared.infrastructure.storage.StorageKeys;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Wraps {@link FileStorage} with bank-import-specific key conventions. Uploaded files are stored under
 * {@code bank-imports/{orgId}/{uuid}/{filename}}. A file is deleted when its import is undone, and for a failed import
 * after the retention period ({@link FailedBankImportFileRetention}), both through {@link ImportFileReleasedEvent}.
 */
@ApplicationScoped
public class ImportFileStorageService {

    static final String DEFAULT_FILE_NAME = "import.csv";

    /** First key segment of every bank import file. */
    static final String KEY_PREFIX = "bank-imports";
    private static final String DEFAULT_CONTENT_TYPE = "text/csv";

    private static final Logger LOG = LoggerFactory.getLogger(ImportFileStorageService.class);

    @Inject
    FileStorage fileStorage;

    public String storeImportFile(Long organizationId, String fileName, byte[] content, String contentType) {
        String key = buildKey(organizationId, fileName);
        fileStorage.put(key, content, contentType != null ? contentType : DEFAULT_CONTENT_TYPE);
        return key;
    }

    public byte[] readImportFile(String fileKey) {
        return fileStorage.getBytes(fileKey);
    }

    /**
     * Deletes a released file once the transaction that released it has committed. A file that cannot be deleted stays
     * in storage and is logged.
     */
    void onReleased(@Observes(during = TransactionPhase.AFTER_SUCCESS) ImportFileReleasedEvent event) {
        try {
            fileStorage.delete(event.fileKey());
        } catch (RuntimeException e) {
            LOG.warn("Could not delete released bank import file {}", event.fileKey(), e);
        }
    }

    private String buildKey(Long organizationId, String fileName) {
        String safeName = StorageKeys.sanitizeFileName(fileName, DEFAULT_FILE_NAME);
        return KEY_PREFIX + "/" + organizationId + "/" + UUID.randomUUID() + "/" + safeName;
    }
}
