package ru.shortlink.service;

import java.security.SecureRandom;
import java.util.Random;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ShortCodeGenerator {

    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private final Random random = new SecureRandom();
    private final int length;

    public String generate() {
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
