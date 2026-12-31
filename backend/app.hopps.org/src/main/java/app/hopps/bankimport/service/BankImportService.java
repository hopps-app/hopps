package app.hopps.bankimport.service;

import app.hopps.bankimport.audit.BankImportAuditor;
import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bankimport.domain.BankCsvSchema;
import app.hopps.bankimport.domain.BankImport;
import app.hopps.bankimport.domain.BankImportStatus;
import app.hopps.bankimport.domain.ImportFileReleasedEvent;
import app.hopps.bankimport.parser.Mt940Parser;
import app.hopps.bankimport.parser.PaypalCsvParser;
import app.hopps.bankimport.repository.BankImportRepository;
import app.hopps.bankimport.repository.BankTransactionRepository;
import app.hopps.shared.infrastructure.storage.StorageKeys;
import app.hopps.shared.security.OrganizationContext;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Coordinates the user-facing side of the import lifecycle: enqueueing a new job, listing per-account history, fetching
 * status, and rolling back transactions of a failed/unwanted import. The actual parsing happens in
 * {@link CsvImportService}, kicked off asynchronously by {@link BankImportWorker}.
 */
@ApplicationScoped
public class BankImportService {

    private static final Logger LOG = LoggerFactory.getLogger(BankImportService.class);

    @Inject
    BankImportAuditor importAuditor;

    @Inject
    BankAccountService bankAccountService;

    @Inject
    BankCsvSchemaService schemaService;

    @Inject
    BankImportRepository importRepository;

    @Inject
    BankTransactionRepository transactionRepository;

    @Inject
    ImportFileStorageService fileStorage;

    @Inject
    Event<ImportFileReleasedEvent> importFileReleased;

    @Inject
    OrganizationContext organizationContext;

    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    ImportFileCheckService importFileCheckService;

    @Inject
    PleoImportService pleoImportService;

    /**
     * Reads the uploaded file, validates the request, archives the original to S3 and enqueues a {@link BankImport}
     * record in {@code QUEUED} state. The worker will pick it up within a few seconds.
     *
     * @param includePending
     *            whether to import movements the bank has only announced, instead of skipping them (CSV files only)
     *
     * @throws BankImportRejectedException
     *             if the file's amounts are not in the account's currency
     */
    @Transactional
    public BankImport enqueueImport(Long bankAccountId, Long schemaId, String fileName, long fileSize,
            String contentType, Path tempFile, boolean includePending) {
        BankAccount account = bankAccountService.get(bankAccountId);
        if (account.isArchived()) {
            throw new BadRequestException("Cannot import into an archived account");
        }
        byte[] content;
        try {
            content = Files.readAllBytes(tempFile);
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file: " + e.getMessage());
        }

        // Detect file type. A PayPal export only fits a PayPal account, and a PayPal account takes nothing else.
        String fileType;
        BankCsvSchema schema = null;
        boolean paypalFile = !Mt940Parser.isMt940(content) && PaypalCsvParser.isPaypal(content);
        if (paypalFile != account.isPaypal()) {
            throw paypalFile ? BankImportRejectedException.paypalFileForBankAccount()
                    : BankImportRejectedException.bankFileForPaypalAccount();
        }
        if (paypalFile) {
            fileType = PaypalImportService.FILE_TYPE;
        } else if (Mt940Parser.isMt940(content)) {
            fileType = "MT940";
        } else {
            if (schemaId == null) {
                throw new BadRequestException("schemaId is required for CSV imports");
            }
            fileType = "CSV";
            schema = schemaService.get(schemaId);
        }

        String sha256 = DedupeHashService.sha256(content);
        if (importRepository.existsActiveBySha(bankAccountId, sha256)) {
            throw new BadRequestException("An identical file is already queued or processing for this account");
        }
        BankImport sameFile = importRepository.findOnOtherAccount(bankAccountId, sha256);
        if (sameFile != null) {
            throw BankImportRejectedException.alreadyImported(sameFile.getBankAccount());
        }

        // Last chance to stop a file in the wrong currency: once queued, the worker imports it unattended.
        importFileCheckService.verify(account, content, fileType, schema);

        // Bound the display name before the file goes to storage, so a name that does not fit the column cannot fail
        // the insert afterwards and leave the stored file orphaned.
        String displayName = StorageKeys.displayName(fileName, ImportFileStorageService.DEFAULT_FILE_NAME);

        Long orgId = organizationContext.getCurrentOrganizationId();
        String s3Key = fileStorage.storeImportFile(orgId, fileName, content, contentType);

        BankImport job = new BankImport();
        job.setOrganization(account.getOrganization());
        job.setBankAccount(account);
        job.setSchema(schema);
        job.setFileType(fileType);
        job.setFileName(displayName);
        job.setFileSize(fileSize);
        job.setFileSha256(sha256);
        job.setS3FileKey(s3Key);
        job.setIncludePending(includePending);
        job.setImportedBy(securityIdentity.getPrincipal().getName());
        job.setStatus(BankImportStatus.QUEUED);
        job.persist();
        LOG.info("Bank import queued: id={}, account={}, file={}, sha={}",
                job.getId(), bankAccountId, fileName, sha256);
        return job;
    }

    public List<BankImport> listForAccount(Long bankAccountId) {
        // Force the account-scoping check.
        bankAccountService.get(bankAccountId);
        return importRepository.listForAccount(bankAccountId);
    }

    public BankImport get(Long id) {
        BankImport job = importRepository.findByIdScoped(id);
        if (job == null) {
            throw new NotFoundException("Bank import not found");
        }
        return job;
    }

    /**
     * Deletes all {@link app.hopps.bankimport.domain.BankTransaction}s of a finished import, the import record and,
     * after commit, the uploaded file, so a wrong file can be taken back. Cannot be applied while the worker is still
     * processing, nor once a movement is linked to a transaction or ignored: bookkeeping rests on those, so they have
     * to be released one by one first, which is recorded on each of them.
     */
    @Transactional
    public void rollback(Long id) {
        BankImport job = get(id);
        if (job.getStatus() == BankImportStatus.PROCESSING || job.getStatus() == BankImportStatus.QUEUED) {
            throw new BadRequestException("Cannot rollback an import that is still in progress");
        }
        // A Pleo import created its own draft bookings; those go with it as long as nobody has confirmed them.
        if (PleoImportService.FILE_TYPE.equals(job.getFileType())) {
            pleoImportService.releaseDrafts(job);
            job = get(id);
        }
        if (!transactionRepository.findImportsInUse(List.of(job.getId())).isEmpty()) {
            throw BankImportRejectedException.importInUse();
        }
        // Recorded first: the import's movements, their statuses and links are gone once deleted.
        importAuditor.deleted(job,
                transactionRepository.countStatusesByImports(List.of(job.getId())).getOrDefault(job.getId(), Map.of()));
        long deleted = transactionRepository.deleteByImport(job.getId());
        String fileKey = job.getS3FileKey();
        importRepository.delete(job);
        if (fileKey != null) {
            importFileReleased.fire(new ImportFileReleasedEvent(fileKey));
        }
        LOG.info("Bank import {} rolled back, removed {} transactions", id, deleted);
    }

    @Transactional
    public BankImport markStarted(Long id) {
        BankImport job = get(id);
        if (job.getStatus() == BankImportStatus.QUEUED) {
            job.setStatus(BankImportStatus.PROCESSING);
            job.setStartedAt(Instant.now());
        }
        return job;
    }

    /**
     * Commits a progress snapshot in its own transaction, so a concurrent status poll can see it before the caller's
     * own long-running import transaction commits.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void reportProgress(Long importId, int progress, int importedRows, int duplicateRows, int errorRows) {
        BankImport.update("progress = ?1, importedRows = ?2, duplicateRows = ?3, errorRows = ?4 where id = ?5",
                progress, importedRows, duplicateRows, errorRows, importId);
    }
}
