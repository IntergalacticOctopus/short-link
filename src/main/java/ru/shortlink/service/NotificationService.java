package ru.shortlink.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class NotificationService {

    private final Map<UUID, List<String>> notifications = new HashMap<>();

    public synchronized void send(UUID userId, String message) {
        notifications.computeIfAbsent(userId, id -> new ArrayList<>()).add(message);
    }

    public synchronized List<String> receiveAll(UUID userId) {
        List<String> messages = notifications.remove(userId);
        return messages == null ? List.of() : messages;
    }
}
