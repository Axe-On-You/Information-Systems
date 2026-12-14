package com.lab.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

final class Names {
    private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private Names() {}

    static void requireNonBlank(String name, String field) {
        if (name == null || normalize(name).isEmpty()) {
            throw new IllegalArgumentException(field + ": название не должно быть пустым");
        }
    }

    static String normalize(String name) {
        return SPACES.matcher(Normalizer.normalize(name, Normalizer.Form.NFC))
                .replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }
}
