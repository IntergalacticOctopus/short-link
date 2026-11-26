package ru.shortlink.service.exception;

public class LinkExpiredException extends ShortLinkException {

    public LinkExpiredException(String code) {
        super("Срок жизни ссылки " + code + " истёк, ссылка удалена. Создайте новую командой create");
    }
}
