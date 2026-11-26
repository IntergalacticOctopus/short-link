package ru.shortlink.service;

import java.net.URI;
import java.net.URISyntaxException;

import lombok.experimental.UtilityClass;
import ru.shortlink.service.exception.ValidationException;

@UtilityClass
public class UrlValidator {

    private static final int MAX_LENGTH = 2048;

    public String normalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new ValidationException("Адрес не может быть пустым");
        }
        String url = rawUrl.strip();
        if (url.length() > MAX_LENGTH) {
            throw new ValidationException("Адрес слишком длинный: максимум " + MAX_LENGTH + " символов");
        }
        if (!url.contains("://")) {
            url = "https://" + url;
        }

        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new ValidationException("Некорректный адрес: " + url);
        }
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new ValidationException("Поддерживаются только адреса http и https: " + url);
        }
        if (uri.getHost() == null || !uri.getHost().contains(".")) {
            throw new ValidationException("В адресе не указан корректный домен: " + url);
        }
        return url;
    }
}
