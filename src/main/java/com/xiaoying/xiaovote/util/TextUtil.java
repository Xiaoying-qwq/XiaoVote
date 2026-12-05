package com.xiaoying.xiaovote.util;

import io.papermc.paper.registry.data.dialog.body.DialogBody;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TextUtil {

    private static final DateTimeFormatter FULL_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter SHORT_TIME =
            DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private TextUtil() {
    }

    public static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() <= maxLength) {
            return trimmed;
        }
        if (maxLength <= 1) {
            return "…";
        }
        return trimmed.substring(0, maxLength - 1) + "…";
    }

    public static List<String> lines(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] split = normalized.split("\n", -1);
        List<String> result = new ArrayList<>(split.length);
        for (String line : split) {
            result.add(line);
        }
        return result;
    }

    public static List<DialogBody> plainMessages(String text, TextColor color, int width) {
        return plainMessages(text, false, color, width);
    }

    public static List<DialogBody> plainMessages(String text, boolean colorCodes, TextColor color, int width) {
        List<DialogBody> result = new ArrayList<>();
        for (String line : lines(text)) {
            result.add(DialogBody.plainMessage(text(line, colorCodes, color), width));
        }
        return result;
    }

    public static Component text(String text, boolean colorCodes, TextColor color) {
        if (text == null) {
            return Component.empty().color(color);
        }
        if (!colorCodes) {
            return Component.text(text, color);
        }
        return LEGACY.deserialize(text).colorIfAbsent(color);
    }

    public static String bar(double percentage) {
        int filled = (int) Math.round(Math.max(0.0, Math.min(100.0, percentage)) / 10.0);
        return "#".repeat(filled) + "-".repeat(10 - filled);
    }

    public static String formatPercent(double percentage) {
        return String.format(Locale.ROOT, "%.1f%%", percentage);
    }

    public static String formatTime(Long epochMillis) {
        return epochMillis == null ? "" : FULL_TIME.format(Instant.ofEpochMilli(epochMillis));
    }

    public static String formatShortTime(Long epochMillis) {
        return epochMillis == null ? "" : SHORT_TIME.format(Instant.ofEpochMilli(epochMillis));
    }
}
