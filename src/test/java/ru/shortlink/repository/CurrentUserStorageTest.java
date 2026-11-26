package ru.shortlink.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CurrentUserStorageTest {

    @TempDir
    Path directory;

    @Test
    void shouldSaveLoadAndClearUserId() {
        CurrentUserStorage storage = new CurrentUserStorage(directory.resolve("data").resolve("user.txt"));
        UUID userId = UUID.randomUUID();

        assertTrue(storage.load().isEmpty());
        storage.save(userId);
        assertEquals(Optional.of(userId), storage.load());
        storage.clear();
        assertTrue(storage.load().isEmpty());
    }

    @Test
    void shouldIgnoreCorruptedFile() throws IOException {
        Path file = directory.resolve("user.txt");
        Files.writeString(file, "not-a-uuid");

        assertTrue(new CurrentUserStorage(file).load().isEmpty());
    }
}
