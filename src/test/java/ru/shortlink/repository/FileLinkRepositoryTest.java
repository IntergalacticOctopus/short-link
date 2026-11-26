package ru.shortlink.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.shortlink.domain.ShortLink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileLinkRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @TempDir
    Path directory;

    private final UUID ownerId = UUID.randomUUID();

    @Test
    void shouldKeepLinksAfterRestart() throws IOException {
        Path file = directory.resolve("data").resolve("links.txt");
        ShortLink link = createLink("abc123");
        new FileLinkRepository(file).save(link);

        FileLinkRepository reloadedRepository = new FileLinkRepository(file);

        assertEquals(link, reloadedRepository.findById("abc123").orElseThrow());
        assertEquals(List.of(link), reloadedRepository.findAllByOwnerId(ownerId));
    }

    @Test
    void shouldRemoveDeletedLinkFromFile() throws IOException {
        Path file = directory.resolve("links.txt");
        FileLinkRepository repository = new FileLinkRepository(file);
        repository.save(createLink("keep01"));
        repository.save(createLink("drop01"));

        repository.deleteById("drop01");

        FileLinkRepository reloadedRepository = new FileLinkRepository(file);
        assertTrue(reloadedRepository.findById("keep01").isPresent());
        assertTrue(reloadedRepository.findById("drop01").isEmpty());
    }

    @Test
    void shouldSkipCorruptedLinesAndLoadTheRest() throws IOException {
        Path file = directory.resolve("links.txt");
        new FileLinkRepository(file).save(createLink("good01"));
        Files.writeString(file, Files.readString(file) + "not a valid line\n");

        FileLinkRepository repository = new FileLinkRepository(file);

        assertEquals(1, repository.findAll().size());
        assertTrue(repository.findById("good01").isPresent());
    }

    private ShortLink createLink(String code) {
        return ShortLink.builder()
            .code(code)
            .originalUrl("https://example.com/" + code)
            .ownerId(ownerId)
            .createdAt(NOW)
            .expiresAt(NOW.plusSeconds(3600))
            .maxClicks(5)
            .clicks(2)
            .build();
    }
}
