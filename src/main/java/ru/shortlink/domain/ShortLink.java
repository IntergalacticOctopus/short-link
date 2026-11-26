package ru.shortlink.domain;

import java.time.Instant;
import java.util.UUID;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ShortLink {

    private String code;

    private String originalUrl;

    private UUID ownerId;

    private Instant createdAt;

    private Instant expiresAt;

    private int maxClicks;

    private int clicks;

}
