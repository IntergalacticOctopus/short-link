package ru.shortlink;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.time.Clock;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import ru.shortlink.config.ApplicationProperties;
import ru.shortlink.config.ConfigurationException;
import ru.shortlink.console.ConsoleController;
import ru.shortlink.repository.CurrentUserStorage;
import ru.shortlink.repository.FileLinkRepository;
import ru.shortlink.service.LinkService;
import ru.shortlink.service.NotificationService;
import ru.shortlink.service.ShortCodeGenerator;
import ru.shortlink.service.exception.StorageException;

public class ShortLinkApp {

    public static void main(String[] args) {
        try {
            ApplicationProperties properties = ApplicationProperties.load();
            NotificationService notificationService = new NotificationService();
            LinkService linkService = new LinkService(
                new FileLinkRepository(properties.getLinksFile()),
                new ShortCodeGenerator(properties.getCodeLength()),
                notificationService,
                properties,
                Clock.systemDefaultZone()
            );

            ConsoleController console = new ConsoleController(
                linkService,
                notificationService,
                new CurrentUserStorage(properties.getUserFile()),
                uri -> Desktop.getDesktop().browse(uri),
                properties.getBaseUrl(),
                new BufferedReader(new InputStreamReader(System.in)),
                System.out
            );
            runWithCleanup(console, linkService, properties.getCleanupIntervalSeconds());
        } catch (ConfigurationException e) {
            System.err.println("Ошибка в настройках: " + e.getMessage());
        } catch (StorageException e) {
            System.err.println("Ошибка записи данных: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Ошибка чтения данных: " + e.getMessage());
        }
    }

    private static void runWithCleanup(
        ConsoleController console, LinkService linkService, int intervalSeconds
    ) throws IOException {
        try (ScheduledExecutorService cleanup = Executors.newSingleThreadScheduledExecutor()) {
            cleanup.scheduleWithFixedDelay(() -> {
                try {
                    linkService.deleteExpired();
                } catch (StorageException e) {
                    System.err.println("Ошибка очистки просроченных ссылок: " + e.getMessage());
                }
            }, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
            console.run();
        }
    }
}
