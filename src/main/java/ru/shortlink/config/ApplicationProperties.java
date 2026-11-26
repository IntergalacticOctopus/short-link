package ru.shortlink.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ApplicationProperties {

    private static final String FILE_NAME = "application.properties";

    private final String baseUrl;

    private final int codeLength;

    private final Duration linkTtl;

    private final int cleanupIntervalSeconds;

    private final int defaultMaxClicks;

    private final int maxClicksUpperBound;

    private final Path linksFile;

    private final Path userFile;

    public static ApplicationProperties load() throws ConfigurationException {
        Properties properties = new Properties();
        try (InputStream input = ApplicationProperties.class.getResourceAsStream("/" + FILE_NAME)) {
            if (input == null) {
                throw new ConfigurationException("Не найден файл " + FILE_NAME);
            }
            properties.load(input);
        } catch (IOException e) {
            throw new ConfigurationException("Не удалось прочитать файл " + FILE_NAME, e);
        }
        return fromProperties(properties);
    }

    static ApplicationProperties fromProperties(Properties properties) throws ConfigurationException {
        int defaultLimit = readPositiveInt(properties, "link.default-max-clicks");
        int upperBound = readPositiveInt(properties, "link.max-clicks-upper-bound");
        if (defaultLimit > upperBound) {
            throw new ConfigurationException("Параметр link.default-max-clicks превышает link.max-clicks-upper-bound");
        }
        return ApplicationProperties.builder()
            .baseUrl(readString(properties, "link.base-url"))
            .codeLength(readPositiveInt(properties, "link.code-length"))
            .linkTtl(Duration.ofMinutes(readPositiveInt(properties, "link.ttl-minutes")))
            .cleanupIntervalSeconds(readPositiveInt(properties, "link.cleanup-interval-seconds"))
            .defaultMaxClicks(defaultLimit)
            .maxClicksUpperBound(upperBound)
            .linksFile(Path.of(readString(properties, "storage.links-file")))
            .userFile(Path.of(readString(properties, "storage.user-file")))
            .build();
    }

    private static String readString(Properties properties, String key) throws ConfigurationException {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new ConfigurationException("В " + FILE_NAME + " не задан параметр " + key);
        }
        return value.strip();
    }

    private static int readPositiveInt(Properties properties, String key) throws ConfigurationException {
        String value = readString(properties, key);
        int number;
        try {
            number = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new ConfigurationException("Параметр " + key + " должен быть целым числом: " + value, e);
        }
        if (number <= 0) {
            throw new ConfigurationException("Параметр " + key + " должен быть больше нуля: " + value);
        }
        return number;
    }
}
