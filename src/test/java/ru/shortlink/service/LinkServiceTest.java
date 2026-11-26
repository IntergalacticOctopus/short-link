package ru.shortlink.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.shortlink.MutableClock;
import ru.shortlink.config.ApplicationProperties;
import ru.shortlink.domain.ShortLink;
import ru.shortlink.repository.InMemoryLinkRepository;
import ru.shortlink.repository.LinkRepository;
import ru.shortlink.service.exception.AccessDeniedException;
import ru.shortlink.service.exception.LinkExpiredException;
import ru.shortlink.service.exception.LinkLimitExceededException;
import ru.shortlink.service.exception.LinkNotFoundException;
import ru.shortlink.service.exception.ValidationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkServiceTest {

    private static final String URL = "https://www.baeldung.com/java-9-http-client";
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final Duration DEFAULT_TTL = Duration.ofDays(1);
    private static final int DEFAULT_MAX_CLICKS = 10;
    private static final int MAX_CLICKS_UPPER_BOUND = 100;

    private MutableClock clock;
    private LinkRepository linkRepository;
    private NotificationService notificationService;
    private LinkService linkService;

    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();

    @BeforeEach
    void initTest() {
        clock = new MutableClock(NOW);
        linkRepository = new InMemoryLinkRepository();
        notificationService = new NotificationService();
        linkService = createService(DEFAULT_TTL, new ShortCodeGenerator(6));
    }

    private LinkService createService(Duration ttl, ShortCodeGenerator codeGenerator) {
        ApplicationProperties properties = ApplicationProperties.builder()
            .linkTtl(ttl)
            .defaultMaxClicks(DEFAULT_MAX_CLICKS)
            .maxClicksUpperBound(MAX_CLICKS_UPPER_BOUND)
            .build();
        return new LinkService(linkRepository, codeGenerator, notificationService, properties, clock);
    }

    @Test
    void shouldGiveDifferentLinksToDifferentUsersForSameUrl() {
        ShortLink aliceLink = linkService.create(alice, URL, null);
        ShortLink bobLink = linkService.create(bob, URL, null);

        assertNotEquals(aliceLink.getCode(), bobLink.getCode());
        assertEquals(URL, linkService.open(aliceLink.getCode()));
        assertEquals(URL, linkService.open(bobLink.getCode()));
    }

    @Test
    void shouldKeepSeveralLinksOfOneUserSeparateFromOtherUsers() {
        ShortLink first = linkService.create(alice, "https://example.com/1", null);
        ShortLink second = linkService.create(alice, "https://example.com/2", null);
        linkService.create(bob, "https://example.com/3", null);

        assertEquals(List.of(first, second), linkService.findAllByOwner(alice));
        assertEquals(1, linkService.findAllByOwner(bob).size());
    }

    @Test
    void shouldUseDefaultLimitAndTtlFromProperties() {
        ShortLink link = linkService.create(alice, URL, null);

        assertEquals(DEFAULT_MAX_CLICKS, link.getMaxClicks());
        assertEquals(NOW.plus(DEFAULT_TTL), link.getExpiresAt());
    }

    @Test
    void shouldBlockLinkWhenLimitIsReached() {
        ShortLink link = linkService.create(alice, URL, 2);
        linkService.open(link.getCode());
        linkService.open(link.getCode());

        assertThrows(LinkLimitExceededException.class, () -> linkService.open(link.getCode()));
        assertEquals(2, link.getClicks(), "Заблокированный переход не должен учитываться");
    }

    @Test
    void shouldNotifyOwnerOnceWhenLimitIsReached() {
        ShortLink link = linkService.create(alice, URL, 1);

        linkService.open(link.getCode());
        assertThrows(LinkLimitExceededException.class, () -> linkService.open(link.getCode()));

        List<String> notifications = notificationService.receiveAll(alice);
        assertEquals(1, notifications.size());
        assertTrue(notifications.get(0).contains("исчерпала лимит"));
        assertTrue(notificationService.receiveAll(bob).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT1H", "PT24H"})
    void shouldDeleteLinkWhenTtlIsOver(String ttlValue) {
        Duration ttl = Duration.parse(ttlValue);
        linkService = createService(ttl, new ShortCodeGenerator(6));
        ShortLink link = linkService.create(alice, URL, null);

        clock.advance(ttl.minusSeconds(1));
        assertEquals(URL, linkService.open(link.getCode()), "До истечения срока ссылка работает");

        clock.advance(Duration.ofSeconds(1));
        assertThrows(LinkExpiredException.class, () -> linkService.open(link.getCode()));
        assertThrows(LinkNotFoundException.class, () -> linkService.open(link.getCode()));
    }

    @Test
    void shouldDeleteOnlyExpiredLinksAndNotifyOwners() {
        ShortLink oldLink = linkService.create(alice, "https://example.com/old", null);
        clock.advance(Duration.ofHours(12));
        ShortLink freshLink = linkService.create(bob, "https://example.com/fresh", null);
        clock.advance(Duration.ofHours(12));

        linkService.deleteExpired();

        assertTrue(linkRepository.findById(oldLink.getCode()).isEmpty());
        assertTrue(linkRepository.findById(freshLink.getCode()).isPresent());
        assertTrue(notificationService.receiveAll(alice).get(0).contains("истёк"));
        assertTrue(notificationService.receiveAll(bob).isEmpty());
    }

    @Test
    void shouldAllowOnlyOwnerToChangeAndDeleteLink() {
        ShortLink link = linkService.create(alice, URL, 5);

        assertThrows(AccessDeniedException.class, () -> linkService.updateMaxClicks(bob, link.getCode(), 50));
        assertThrows(AccessDeniedException.class, () -> linkService.updateUrl(bob, link.getCode(), "evil.com"));
        assertThrows(AccessDeniedException.class, () -> linkService.delete(bob, link.getCode()));
        assertEquals(5, link.getMaxClicks());
        assertEquals(URL, link.getOriginalUrl());

        linkService.delete(alice, link.getCode());
        assertTrue(linkRepository.findById(link.getCode()).isEmpty());
    }

    @Test
    void shouldUnblockLinkWhenLimitIsRaised() {
        ShortLink link = linkService.create(alice, URL, 1);
        linkService.open(link.getCode());

        linkService.updateMaxClicks(alice, link.getCode(), 3);

        assertEquals(URL, linkService.open(link.getCode()));
    }

    @Test
    void shouldNotSetLimitLowerThanClicksAlreadyMade() {
        ShortLink link = linkService.create(alice, URL, 5);
        linkService.open(link.getCode());
        linkService.open(link.getCode());

        assertThrows(ValidationException.class, () -> linkService.updateMaxClicks(alice, link.getCode(), 1));
        assertEquals(5, link.getMaxClicks());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, MAX_CLICKS_UPPER_BOUND + 1})
    void shouldRejectLimitOutOfBounds(int maxClicks) {
        assertThrows(ValidationException.class, () -> linkService.create(alice, URL, maxClicks));
        assertTrue(linkRepository.findAll().isEmpty());
    }

    @Test
    void shouldChangeUrlKeepingCodeAndClicks() {
        ShortLink link = linkService.create(alice, URL, 5);
        linkService.open(link.getCode());

        linkService.updateUrl(alice, link.getCode(), "ru.stackoverflow.com");

        assertEquals("https://ru.stackoverflow.com", linkService.open(link.getCode()));
        assertEquals(2, link.getClicks());
        assertThrows(ValidationException.class, () -> linkService.updateUrl(alice, link.getCode(), "ftp://a.ru"));
    }

    @Test
    void shouldCalculateStatistics() {
        ShortLink popular = linkService.create(alice, "https://example.com/popular", 3);
        ShortLink blocked = linkService.create(alice, "https://example.com/blocked", 1);
        linkService.create(alice, "https://example.com/unused", null);
        linkService.create(bob, "https://example.com/bob", null);
        linkService.open(popular.getCode());
        linkService.open(popular.getCode());
        linkService.open(blocked.getCode());

        LinkStatistics statistics = linkService.getStatistics(alice);

        assertEquals(3, statistics.linksCount());
        assertEquals(3, statistics.totalClicks());
        assertEquals(1, statistics.blockedCount());
        assertEquals(popular, statistics.mostPopular());
        assertNull(linkService.getStatistics(UUID.randomUUID()).mostPopular());
    }

    @Test
    void shouldGenerateNewCodeWhenGeneratedCodeIsTaken() {
        Iterator<String> codes = List.of("same", "same", "other").iterator();
        linkService = createService(DEFAULT_TTL, new ShortCodeGenerator(6) {
            @Override
            public String generate() {
                return codes.next();
            }
        });

        assertEquals("same", linkService.create(alice, URL, null).getCode());
        assertEquals("other", linkService.create(bob, URL, null).getCode());
    }
}
