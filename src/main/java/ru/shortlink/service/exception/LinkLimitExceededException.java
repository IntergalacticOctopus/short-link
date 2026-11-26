package ru.shortlink.service.exception;

public class LinkLimitExceededException extends ShortLinkException {

    public LinkLimitExceededException(String code, int maxClicks) {
        super("Лимит переходов по ссылке " + code + " исчерпан (" + maxClicks + " из " + maxClicks
            + "). Создайте новую ссылку командой create");
    }
}
