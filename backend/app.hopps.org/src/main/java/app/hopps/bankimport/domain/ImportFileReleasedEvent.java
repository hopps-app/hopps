package app.hopps.bankimport.domain;

/**
 * Fired when an uploaded bank import file is no longer needed. {@code ImportFileStorageService} deletes the file once
 * the transaction has committed.
 *
 * @param fileKey
 *            the storage key of the file
 */
public record ImportFileReleasedEvent(String fileKey) {
}
