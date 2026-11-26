package ru.shortlink.repository;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

import ru.shortlink.domain.ShortLink;
import ru.shortlink.service.exception.StorageException;

public class FileLinkRepository extends InMemoryLinkRepository {

    private static final String SEPARATOR = "\t";
    private static final int FIELDS_COUNT = 7;

    private final Path file;

    public FileLinkRepository(Path file) throws IOException {
        this.file = file;
        if (Files.exists(file)) {
            load();
        }
    }

    @Override
    public ShortLink save(ShortLink link) {
        super.save(link);
        writeToFile();
        return link;
    }

    @Override
    public void deleteById(String code) {
        super.deleteById(code);
        writeToFile();
    }

    private void load() throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                try {
                    super.save(parse(line));
                } catch (IllegalArgumentException | DateTimeParseException e) {
                    System.err.println("Пропущена повреждённая строка " + lineNumber + " в файле " + file);
                }
            }
        }
    }

    private void writeToFile() {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                for (ShortLink link : findAll()) {
                    writer.write(format(link));
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            throw new StorageException("Не удалось сохранить ссылки в файл " + file, e);
        }
    }

    private static String format(ShortLink link) {
        return String.join(
            SEPARATOR,
            link.getCode(),
            link.getOwnerId().toString(),
            link.getCreatedAt().toString(),
            link.getExpiresAt().toString(),
            String.valueOf(link.getMaxClicks()),
            String.valueOf(link.getClicks()),
            link.getOriginalUrl()
        );
    }

    private static ShortLink parse(String line) {
        String[] fields = line.split(SEPARATOR, FIELDS_COUNT);
        if (fields.length != FIELDS_COUNT) {
            throw new IllegalArgumentException("Ожидалось " + FIELDS_COUNT + " полей: " + line);
        }
        return ShortLink.builder()
            .code(fields[0])
            .ownerId(UUID.fromString(fields[1]))
            .createdAt(Instant.parse(fields[2]))
            .expiresAt(Instant.parse(fields[3]))
            .maxClicks(Integer.parseInt(fields[4]))
            .clicks(Integer.parseInt(fields[5]))
            .originalUrl(fields[6])
            .build();
    }
}
