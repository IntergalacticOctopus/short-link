package ru.shortlink.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import ru.shortlink.config.ApplicationProperties;
import ru.shortlink.domain.ShortLink;
import ru.shortlink.repository.LinkRepository;
import ru.shortlink.service.exception.AccessDeniedException;
import ru.shortlink.service.exception.LinkExpiredException;
import ru.shortlink.service.exception.LinkLimitExceededException;
import ru.shortlink.service.exception.LinkNotFoundException;
import ru.shortlink.service.exception.ShortLinkException;
import ru.shortlink.service.exception.ValidationException;

@RequiredArgsConstructor
public class LinkService {

    static final int MAX_GENERATION_ATTEMPTS = 10;

    private final LinkRepository linkRepository;
    private final ShortCodeGenerator codeGenerator;
    private final NotificationService notificationService;
    private final ApplicationProperties properties;
    private final Clock clock;

    public synchronized ShortLink create(UUID ownerId, String url, Integer maxClicks) {
        String originalUrl = UrlValidator.normalize(url);
        int limit = maxClicks == null ? properties.getDefaultMaxClicks() : maxClicks;
        validateMaxClicks(limit, 0);

        Instant now = clock.instant();
        ShortLink link = ShortLink.builder()
            .code(generateUniqueCode())
            .originalUrl(originalUrl)
            .ownerId(ownerId)
            .createdAt(now)
            .expiresAt(now.plus(properties.getLinkTtl()))
            .maxClicks(limit)
            .build();
        return linkRepository.save(link);
    }

    public synchronized String open(String code) {
        ShortLink link = findActive(code);
        if (isLimitReached(link)) {
            throw new LinkLimitExceededException(code, link.getMaxClicks());
        }

        link.setClicks(link.getClicks() + 1);
        linkRepository.save(link);
        if (isLimitReached(link)) {
            notificationService.send(link.getOwnerId(), "Ссылка " + code + " исчерпала лимит переходов ("
                + link.getMaxClicks() + ") и заблокирована. Увеличьте лимит командой limit или создайте новую ссылку");
        }
        return link.getOriginalUrl();
    }

    public synchronized List<ShortLink> findAllByOwner(UUID ownerId) {
        return linkRepository.findAllByOwnerId(ownerId);
    }

    public synchronized ShortLink updateMaxClicks(UUID userId, String code, int newMaxClicks) {
        ShortLink link = findOwn(userId, code);
        validateMaxClicks(newMaxClicks, link.getClicks());
        link.setMaxClicks(newMaxClicks);
        return linkRepository.save(link);
    }

    public synchronized ShortLink updateUrl(UUID userId, String code, String newUrl) {
        ShortLink link = findOwn(userId, code);
        link.setOriginalUrl(UrlValidator.normalize(newUrl));
        return linkRepository.save(link);
    }

    public synchronized void delete(UUID userId, String code) {
        findOwn(userId, code);
        linkRepository.deleteById(code);
    }

    public synchronized void deleteExpired() {
        linkRepository.findAll().stream()
            .filter(this::isExpired)
            .forEach(this::deleteAsExpired);
    }

    public synchronized LinkStatistics getStatistics(UUID ownerId) {
        List<ShortLink> links = linkRepository.findAllByOwnerId(ownerId);
        return new LinkStatistics(
            links.size(),
            links.stream().mapToInt(ShortLink::getClicks).sum(),
            links.stream().filter(this::isLimitReached).count(),
            links.stream().max(Comparator.comparingInt(ShortLink::getClicks)).orElse(null)
        );
    }

    public boolean isLimitReached(ShortLink link) {
        return link.getClicks() >= link.getMaxClicks();
    }

    private ShortLink findOwn(UUID userId, String code) {
        ShortLink link = findActive(code);
        if (!link.getOwnerId().equals(userId)) {
            throw new AccessDeniedException(code);
        }
        return link;
    }

    private ShortLink findActive(String code) {
        ShortLink link = linkRepository.findById(code)
            .orElseThrow(() -> new LinkNotFoundException(code));
        if (isExpired(link)) {
            deleteAsExpired(link);
            throw new LinkExpiredException(code);
        }
        return link;
    }

    private boolean isExpired(ShortLink link) {
        return !clock.instant().isBefore(link.getExpiresAt());
    }

    private void deleteAsExpired(ShortLink link) {
        linkRepository.deleteById(link.getCode());
        notificationService.send(link.getOwnerId(), "Срок жизни ссылки " + link.getCode() + " ("
            + link.getOriginalUrl() + ") истёк, ссылка удалена. Создайте новую командой create");
    }

    private void validateMaxClicks(int maxClicks, int clicks) {
        int lowerBound = Math.max(1, clicks);
        int upperBound = properties.getMaxClicksUpperBound();
        if (maxClicks < lowerBound || maxClicks > upperBound) {
            throw new ValidationException("Лимит переходов должен быть от " + lowerBound + " до " + upperBound);
        }
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            String code = codeGenerator.generate();
            if (linkRepository.findById(code).isEmpty()) {
                return code;
            }
        }
        throw new ShortLinkException("Не удалось сгенерировать уникальный код ссылки");
    }
}
