package ru.shortlink.service;

import ru.shortlink.domain.ShortLink;

public record LinkStatistics(int linksCount, int totalClicks, long blockedCount, ShortLink mostPopular) {
}
