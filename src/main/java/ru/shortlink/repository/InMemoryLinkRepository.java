package ru.shortlink.repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import ru.shortlink.domain.ShortLink;

public class InMemoryLinkRepository implements LinkRepository {

    private final Map<String, ShortLink> links = new LinkedHashMap<>();

    @Override
    public ShortLink save(ShortLink link) {
        links.put(link.getCode(), link);
        return link;
    }

    @Override
    public Optional<ShortLink> findById(String code) {
        return Optional.ofNullable(links.get(code));
    }

    @Override
    public List<ShortLink> findAll() {
        return new ArrayList<>(links.values());
    }

    @Override
    public void deleteById(String code) {
        links.remove(code);
    }

    @Override
    public List<ShortLink> findAllByOwnerId(UUID ownerId) {
        return links.values().stream()
            .filter(link -> link.getOwnerId().equals(ownerId))
            .toList();
    }
}
