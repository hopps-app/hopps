package app.hopps.shared.infrastructure.storage;

import java.time.Instant;

/**
 * A stored file as returned by {@link FileStorage#list(String)}.
 *
 * @param key
 *            the storage key
 * @param lastModified
 *            when the file was last written
 */
public record StorageEntry(String key, Instant lastModified) {
}
