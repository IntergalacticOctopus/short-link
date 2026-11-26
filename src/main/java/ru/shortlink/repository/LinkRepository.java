package ru.shortlink.repository;

import java.util.List;
import java.util.UUID;

import ru.shortlink.domain.ShortLink;

public interface LinkRepository extends Repository<ShortLink, String> {

    List<ShortLink> findAllByOwnerId(UUID ownerId);
}
