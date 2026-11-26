package ru.shortlink.service.exception;

public class StorageException extends ShortLinkException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
