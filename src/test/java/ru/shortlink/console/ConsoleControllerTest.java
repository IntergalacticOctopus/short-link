package ru.shortlink.console;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.shortlink.MutableClock;
import ru.shortlink.config.ApplicationProperties;
import ru.shortlink.repository.CurrentUserStorage;
import ru.shortlink.repository.InMemoryLinkRepository;
import ru.shortlink.repository.LinkRepository;
import ru.shortlink.service.LinkService;
import ru.shortlink.service.NotificationService;
import ru.shortlink.service.ShortCodeGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleControllerTest {

    private static final String BASE_URL = "clck.ru/";

    @TempDir
    Path directory;

    private MutableClock clock;
    private LinkRepository linkRepository;
    private NotificationService notificationService;
    private LinkService linkService;
    private CurrentUserStorage userStorage;
    private List<URI> openedUrls;
    private ByteArrayOutputStream output;

    @BeforeEach
    void initTest() {
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        linkRepository = new InMemoryLinkRepository();
        notificationService = new NotificationService();
        ApplicationProperties properties = ApplicationProperties.builder()
            .linkTtl(Duration.ofHours(1))
            .defaultMaxClicks(10)
            .maxClicksUpperBound(100)
            .build();
        linkService = new LinkService(linkRepository, sequentialCodes(), notificationService, properties, clock);
        userStorage = new CurrentUserStorage(directory.resolve("user.txt"));
        openedUrls = new ArrayList<>();
        output = new ByteArrayOutputStream();
    }

    @Test
    void shouldCreateLinkOpenItInBrowserAndBlockAfterLimit() throws IOException {
        String text = run(
            "create https://ru.stackoverflow.com 2",
            "clck.ru/code01",
            "open https://clck.ru/code01",
            "open clck.ru/code01",
            "exit"
        );

        assertTrue(text.contains("Вам присвоен UUID"));
        assertTrue(text.contains("Короткая ссылка: clck.ru/code01"));
        assertEquals(2, openedUrls.size());
        assertEquals(URI.create("https://ru.stackoverflow.com"), openedUrls.get(0));
        assertTrue(text.contains("[Уведомление] Ссылка code01 исчерпала лимит переходов (2)"));
        assertTrue(text.contains("Ошибка: Лимит переходов по ссылке code01 исчерпан"));
    }

    @Test
    void shouldNotLetOtherUserChangeOrDeleteLink() throws IOException {
        String text = run(
            "create https://example.com",
            "logout",
            "create https://example.com",
            "limit clck.ru/code01 50",
            "edit clck.ru/code01 evil.com",
            "delete clck.ru/code01",
            "list"
        );

        assertTrue(text.contains("Короткая ссылка: clck.ru/code02"));
        assertTrue(text.contains("Ссылка code01 принадлежит другому пользователю"));
        assertTrue(text.contains("clck.ru/code02  переходов 0/10"));
        assertFalse(text.contains("clck.ru/code01  переходов"));
        assertEquals("https://example.com", linkRepository.findById("code01").orElseThrow().getOriginalUrl());
    }

    @Test
    void shouldLetOwnerManageLinksAfterLogin() throws IOException {
        UUID ownerId = UUID.randomUUID();
        linkService.create(ownerId, "https://example.com/one", 3);
        linkService.create(ownerId, "https://example.com/two", 3);

        String text = run(
            "login " + ownerId,
            "limit clck.ru/code01 20",
            "edit clck.ru/code01 ru.stackoverflow.com",
            "delete clck.ru/code02",
            "list"
        );

        assertTrue(text.contains("Ваших ссылок: 2"));
        assertTrue(text.contains("Лимит изменён: 0 из 20 переходов"));
        assertTrue(text.contains("Ссылка clck.ru/code01 теперь ведёт на https://ru.stackoverflow.com"));
        assertTrue(text.contains("Ссылка clck.ru/code02 удалена"));
        assertTrue(text.contains("clck.ru/code01  переходов 0/20"));
    }

    @Test
    void shouldRememberUserAfterRestart() throws IOException {
        run("create https://example.com");

        output.reset();
        String text = run("list");

        assertTrue(text.contains("(с прошлого запуска)"));
        assertTrue(text.contains("clck.ru/code01  переходов 0/10"));
    }

    @Test
    void shouldShowStatistics() throws IOException {
        String text = run(
            "create https://example.com/a",
            "create https://example.com/b 1",
            "clck.ru/code02",
            "clck.ru/code01",
            "clck.ru/code01",
            "stats"
        );

        assertTrue(text.contains("Ссылок: 2, переходов всего: 3, заблокировано по лимиту: 1"));
        assertTrue(text.contains("Самая популярная: clck.ru/code01, переходов: 2 -> https://example.com/a"));
    }

    @Test
    void shouldDeleteExpiredLinkBeforeNextCommandAndNotifyOwner() throws IOException {
        UUID ownerId = UUID.randomUUID();
        linkService.create(ownerId, "https://example.com", null);
        clock.advance(Duration.ofHours(1));

        String text = run("login " + ownerId, "clck.ru/code01");

        assertTrue(linkRepository.findAll().isEmpty());
        assertTrue(text.contains("[Уведомление] Срок жизни ссылки code01 (https://example.com) истёк"));
        assertTrue(text.contains("Ошибка: Ссылка code01 не найдена"));
        assertTrue(openedUrls.isEmpty());
    }

    @Test
    void shouldExplainInvalidInput() throws IOException {
        String text = run(
            "help",
            "foo",
            "create",
            "create ftp://example.com",
            "create https://example.com abc",
            "list",
            "login not-a-uuid",
            "open clck.ru/bad-code"
        );

        assertTrue(text.contains("Команды:"));
        assertTrue(text.contains("Неизвестная команда foo"));
        assertTrue(text.contains("Использование: create <url> [лимит]"));
        assertTrue(text.contains("Поддерживаются только адреса http и https"));
        assertTrue(text.contains("Лимит переходов должен быть целым числом: abc"));
        assertTrue(text.contains("У вас ещё нет UUID"), "При ошибке создания UUID не выдаётся");
        assertTrue(text.contains("Некорректный UUID: not-a-uuid"));
        assertTrue(text.contains("Некорректная короткая ссылка: clck.ru/bad-code"));
    }

    private String run(String... lines) throws IOException {
        new ConsoleController(
            linkService,
            notificationService,
            userStorage,
            openedUrls::add,
            BASE_URL,
            new BufferedReader(new StringReader(String.join("\n", lines))),
            new PrintStream(output, true, StandardCharsets.UTF_8)
        ).run();
        return output.toString(StandardCharsets.UTF_8);
    }

    private static ShortCodeGenerator sequentialCodes() {
        return new ShortCodeGenerator(6) {
            private int counter;

            @Override
            public String generate() {
                counter++;
                return String.format("code%02d", counter);
            }
        };
    }
}
