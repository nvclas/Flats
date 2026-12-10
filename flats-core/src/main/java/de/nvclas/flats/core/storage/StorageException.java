package de.nvclas.flats.core.storage;

import org.jetbrains.annotations.NotNull;

/**
 * Thrown if the storage cannot be accessed.
 */
public class StorageException extends RuntimeException {

    public StorageException(@NotNull String message) {
        super(message);
    }

    public StorageException(@NotNull String message, @NotNull Throwable cause) {
        super(message, cause);
    }
}
