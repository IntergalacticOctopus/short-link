package ru.shortlink.service.exception;

public class AccessDeniedException extends ShortLinkException {

    public AccessDeniedException(String code) {
        super("Ссылка " + code + " принадлежит другому пользователю. Изменять и удалять её может только создатель");
    }
}
