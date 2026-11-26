package ru.shortlink.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApplicationPropertiesTest {

    @Test
    void shouldLoadApplicationProperties() throws ConfigurationException {
        ApplicationProperties properties = ApplicationProperties.load();

        assertEquals("clck.ru/", properties.getBaseUrl());
        assertEquals(6, properties.getCodeLength());
        assertEquals(Duration.ofDays(1), properties.getLinkTtl());
        assertEquals(1, properties.getCleanupIntervalSeconds());
        assertEquals(10, properties.getDefaultMaxClicks());
        assertEquals(1000, properties.getMaxClicksUpperBound());
        assertEquals(Path.of("data", "links.txt"), properties.getLinksFile());
    }

    @ParameterizedTest
    @CsvSource({
        "link.code-length, six",
        "link.ttl-minutes, 0",
        "link.cleanup-interval-seconds, 0",
        "link.default-max-clicks, 1001",
        "link.default-max-clicks, -5",
        "link.base-url, ' '"
    })
    void shouldRejectInvalidParameter(String key, String value) {
        Properties properties = validProperties();
        properties.setProperty(key, value);

        ConfigurationException error = assertThrows(
            ConfigurationException.class,
            () -> ApplicationProperties.fromProperties(properties)
        );
        assertTrue(error.getMessage().contains(key));
    }

    @Test
    void shouldRejectMissingParameter() {
        Properties properties = validProperties();
        properties.remove("storage.links-file");

        assertThrows(ConfigurationException.class, () -> ApplicationProperties.fromProperties(properties));
    }

    private static Properties validProperties() {
        Properties properties = new Properties();
        properties.setProperty("link.base-url", "clck.ru/");
        properties.setProperty("link.code-length", "6");
        properties.setProperty("link.ttl-minutes", "1440");
        properties.setProperty("link.cleanup-interval-seconds", "1");
        properties.setProperty("link.default-max-clicks", "10");
        properties.setProperty("link.max-clicks-upper-bound", "1000");
        properties.setProperty("storage.links-file", "data/links.txt");
        properties.setProperty("storage.user-file", "data/user.txt");
        return properties;
    }
}
