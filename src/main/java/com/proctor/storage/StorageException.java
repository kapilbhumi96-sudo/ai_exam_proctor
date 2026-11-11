package com.proctor.storage;

/** Something went wrong while reading or writing session data. */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
