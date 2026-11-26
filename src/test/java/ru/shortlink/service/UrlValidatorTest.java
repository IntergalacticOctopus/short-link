package ru.shortlink.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.shortlink.service.exception.ValidationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrlValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "https://www.baeldung.com/java-9-http-client",
        "http://example.com",
        "https://example.com/path?query=1&b=2#anchor"
    })
    void shouldAcceptHttpAndHttpsUrls(String url) {
        assertEquals(url, UrlValidator.normalize(url));
    }

    @Test
    void shouldAddHttpsWhenSchemeIsMissing() {
        assertEquals("https://ru.stackoverflow.com", UrlValidator.normalize("  ru.stackoverflow.com "));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "ftp://example.com", "https://", "https://exa mple.com", "just-text"})
    void shouldRejectInvalidUrls(String url) {
        assertThrows(ValidationException.class, () -> UrlValidator.normalize(url));
    }

    @Test
    void shouldRejectTooLongUrl() {
        String url = "https://example.com/" + "a".repeat(2048);

        assertThrows(ValidationException.class, () -> UrlValidator.normalize(url));
    }
}
