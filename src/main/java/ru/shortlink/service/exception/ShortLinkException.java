package ru.shortlink.service.exception;

public class ShortLinkException extends RuntimeException {

    public ShortLinkException(String message) {
        super(message);
    }

    public ShortLinkException(String message, Throwable cause) {
        super(message, cause);
    }
}
