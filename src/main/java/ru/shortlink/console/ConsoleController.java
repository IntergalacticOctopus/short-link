package ru.shortlink.console;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import ru.shortlink.domain.ShortLink;
import ru.shortlink.repository.CurrentUserStorage;
import ru.shortlink.service.LinkService;
import ru.shortlink.service.LinkStatistics;
import ru.shortlink.service.NotificationService;
import ru.shortlink.service.exception.ShortLinkException;
import ru.shortlink.service.exception.ValidationException;

@RequiredArgsConstructor
public class ConsoleController {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
        .withZone(ZoneId.systemDefault());

    private static final String HELP = """
        Команды:
          create <url> [лимит]         создать короткую ссылку, лимит переходов необязателен
          open <короткая ссылка>       перейти по ссылке (откроется браузер)
          <короткая ссылка>            то же самое, что open
          list                         мои ссылки
          stats                        статистика по моим ссылкам
          limit <короткая ссылка> <n>  изменить лимит переходов моей ссылки
          edit <короткая ссылка> <url> изменить адрес, на который ведёт моя ссылка
          delete <короткая ссылка>     удалить мою ссылку
          login <uuid>                 войти под ранее выданным UUID
          logout                       выйти (при следующем create будет выдан новый UUID)
          exit                         выход

        Примеры:
          create https://www.baeldung.com/java-9-http-client 5
          %1$sAb3dE9
          limit %1$sAb3dE9 20
        """;

    private final LinkService linkService;
    private final NotificationService notificationService;
    private final CurrentUserStorage userStorage;
    private final Browser browser;
    private final String baseUrl;
    private final BufferedReader in;
    private final PrintStream out;

    private UUID currentUserId;

    public void run() throws IOException {
        out.println("Сервис коротких ссылок. Введите help, чтобы увидеть список команд.");
        currentUserId = userStorage.load().orElse(null);
        if (currentUserId != null) {
            out.println("Вы вошли как " + currentUserId + " (с прошлого запуска)");
        }
        linkService.deleteExpired();
        printNotifications();

        out.print("> ");
        String line;
        while ((line = in.readLine()) != null && execute(line)) {
            printNotifications();
            out.print("> ");
        }
    }

    boolean execute(String line) {
        String[] args = line.strip().split("\\s+");
        if (args[0].isEmpty()) {
            return true;
        }

        try {
            linkService.deleteExpired();
            switch (args[0].toLowerCase()) {
                case "create" -> create(args);
                case "open" -> open(argument(args, 1, "open <короткая ссылка>"));
                case "list" -> list();
                case "stats" -> stats();
                case "limit" -> updateLimit(args);
                case "edit" -> updateUrl(args);
                case "delete" -> delete(argument(args, 1, "delete <короткая ссылка>"));
                case "login" -> login(argument(args, 1, "login <uuid>"));
                case "logout" -> logout();
                case "help" -> out.print(HELP.formatted(baseUrl));
                case "exit" -> {
                    out.println("До свидания!");
                    return false;
                }
                default -> openOrReject(args);
            }
        } catch (ShortLinkException e) {
            out.println("Ошибка: " + e.getMessage());
        }
        return true;
    }

    private void create(String[] args) {
        String url = argument(args, 1, "create <url> [лимит]");
        Integer maxClicks = args.length > 2 ? parseNumber(args[2]) : null;

        boolean isNewUser = currentUserId == null;
        UUID userId = isNewUser ? UUID.randomUUID() : currentUserId;
        ShortLink link = linkService.create(userId, url, maxClicks);
        if (isNewUser) {
            changeUser(userId);
            out.println("Вам присвоен UUID: " + userId);
            out.println("Он сохранён, а для входа с другого места используйте: login " + userId);
        }
        out.println("Короткая ссылка: " + baseUrl + link.getCode());
        out.println("Лимит переходов: " + link.getMaxClicks()
            + ", действует до " + DATE_TIME_FORMATTER.format(link.getExpiresAt()));
    }

    private void open(String shortUrl) {
        String url = linkService.open(parseCode(shortUrl));
        out.println("Переход на " + url);
        try {
            browser.open(URI.create(url));
        } catch (IOException | RuntimeException e) {
            out.println("Не удалось открыть браузер. Откройте адрес вручную: " + url);
        }
    }

    private void list() {
        List<ShortLink> links = linkService.findAllByOwner(requireUser());
        if (links.isEmpty()) {
            out.println("У вас нет ссылок. Создайте новую: create <url> [лимит]");
            return;
        }
        for (ShortLink link : links) {
            out.printf("%s%s  переходов %d/%d  до %s%s  -> %s%n",
                baseUrl,
                link.getCode(),
                link.getClicks(),
                link.getMaxClicks(),
                DATE_TIME_FORMATTER.format(link.getExpiresAt()),
                linkService.isLimitReached(link) ? "  [лимит исчерпан]" : "",
                link.getOriginalUrl());
        }
    }

    private void stats() {
        LinkStatistics statistics = linkService.getStatistics(requireUser());
        if (statistics.linksCount() == 0) {
            out.println("У вас нет ссылок. Создайте новую: create <url> [лимит]");
            return;
        }
        ShortLink mostPopular = statistics.mostPopular();
        out.println("Ссылок: " + statistics.linksCount()
            + ", переходов всего: " + statistics.totalClicks()
            + ", заблокировано по лимиту: " + statistics.blockedCount());
        out.println("Самая популярная: " + baseUrl + mostPopular.getCode()
            + ", переходов: " + mostPopular.getClicks() + " -> " + mostPopular.getOriginalUrl());
    }

    private void updateLimit(String[] args) {
        String usage = "limit <короткая ссылка> <новый лимит>";
        String code = parseCode(argument(args, 1, usage));
        int maxClicks = parseNumber(argument(args, 2, usage));
        ShortLink link = linkService.updateMaxClicks(requireUser(), code, maxClicks);
        out.println("Лимит изменён: " + link.getClicks() + " из " + link.getMaxClicks() + " переходов");
    }

    private void updateUrl(String[] args) {
        String usage = "edit <короткая ссылка> <новый url>";
        String code = parseCode(argument(args, 1, usage));
        ShortLink link = linkService.updateUrl(requireUser(), code, argument(args, 2, usage));
        out.println("Ссылка " + baseUrl + code + " теперь ведёт на " + link.getOriginalUrl());
    }

    private void delete(String shortUrl) {
        String code = parseCode(shortUrl);
        linkService.delete(requireUser(), code);
        out.println("Ссылка " + baseUrl + code + " удалена");
    }

    private void login(String value) {
        UUID userId;
        try {
            userId = UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Некорректный UUID: " + value);
        }
        changeUser(userId);
        out.println("Вы вошли как " + userId + ". Ваших ссылок: " + linkService.findAllByOwner(userId).size());
    }

    private void logout() {
        currentUserId = null;
        userStorage.clear();
        out.println("Вы вышли. При следующем создании ссылки будет выдан новый UUID");
    }

    private void changeUser(UUID userId) {
        currentUserId = userId;
        userStorage.save(userId);
    }

    private void openOrReject(String[] args) {
        if (args.length == 1 && removeScheme(args[0]).startsWith(baseUrl)) {
            open(args[0]);
            return;
        }
        out.println("Неизвестная команда " + args[0] + ". Введите help, чтобы увидеть список команд");
    }

    private void printNotifications() {
        if (currentUserId != null) {
            notificationService.receiveAll(currentUserId)
                .forEach(message -> out.println("[Уведомление] " + message));
        }
    }

    private UUID requireUser() {
        if (currentUserId == null) {
            throw new ValidationException(
                "У вас ещё нет UUID. Создайте ссылку командой create или войдите: login <uuid>");
        }
        return currentUserId;
    }

    private String parseCode(String shortUrl) {
        String code = removeScheme(shortUrl);
        if (code.startsWith(baseUrl)) {
            code = code.substring(baseUrl.length());
        }
        if (!code.matches("[A-Za-z0-9]+")) {
            throw new ValidationException(
                "Некорректная короткая ссылка: " + shortUrl + ". Пример: " + baseUrl + "Ab3dE9");
        }
        return code;
    }

    private static String removeScheme(String url) {
        return url.replaceFirst("(?i)^https?://", "");
    }

    private static String argument(String[] args, int index, String usage) {
        if (args.length <= index) {
            throw new ValidationException("Не хватает аргументов. Использование: " + usage);
        }
        return args[index];
    }

    private static int parseNumber(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new ValidationException("Лимит переходов должен быть целым числом: " + value);
        }
    }
}
