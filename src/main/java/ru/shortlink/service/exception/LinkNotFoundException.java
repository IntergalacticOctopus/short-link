package ru.shortlink.service.exception;

public class LinkNotFoundException extends ShortLinkException {

    public LinkNotFoundException(String code) {
        super("Ссылка " + code + " не найдена");
    }
}
