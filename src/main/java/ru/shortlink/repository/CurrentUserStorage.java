package ru.shortlink.repository;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import ru.shortlink.service.exception.StorageException;

@RequiredArgsConstructor
public class CurrentUserStorage {

    private final Path file;

    public Optional<UUID> load() {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            return line == null ? Optional.empty() : Optional.of(UUID.fromString(line.strip()));
        } catch (IOException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public void save(UUID userId) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                writer.write(userId.toString());
            }
        } catch (IOException e) {
            throw new StorageException("Не удалось сохранить UUID в файл " + file, e);
        }
    }

    public void clear() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new StorageException("Не удалось удалить файл " + file, e);
        }
    }
}
