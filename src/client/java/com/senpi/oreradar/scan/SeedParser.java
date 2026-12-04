package com.senpi.oreradar.scan;

import java.util.OptionalLong;

/** Parses a seed the way Minecraft's world creation does: a number, otherwise the text's hashCode. */
public final class SeedParser {
    private SeedParser() {}

    public static OptionalLong parse(String input) {
        if (input == null) return OptionalLong.empty();
        String s = input.trim();
        if (s.isEmpty()) return OptionalLong.empty();
        try {
            return OptionalLong.of(Long.parseLong(s));
        } catch (NumberFormatException e) {
            return OptionalLong.of(s.hashCode());
        }
    }
}
