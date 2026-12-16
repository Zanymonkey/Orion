package org.orion.radar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Bulletin labels are hints, not verified market identifiers. */
final class AlertSecurityHints {
    private static final Pattern CODE =
            Pattern.compile("(?:[A-Z0-9]{1,8}:)?[A-Z0-9][A-Z0-9.-]{0,15}");
    private AlertSecurityHints() {}

    static List<String> parse(Object raw) {
        if (!(raw instanceof String)) return Collections.emptyList();
        String text = (String) raw;
        if (text.isEmpty() || text.length() > 80 || !text.matches("[A-Za-z0-9.,: -]+")) return Collections.emptyList();
        String[] parts = text.toUpperCase(Locale.ROOT).split(",", -1);
        if (parts.length > 3) return Collections.emptyList();
        List<String> hints = new ArrayList<>(parts.length);
        for (String part : parts) {
            String hint = part.trim();
            if (!CODE.matcher(hint).matches()) return Collections.emptyList();
            if (!hints.contains(hint)) hints.add(hint);
        }
        return Collections.unmodifiableList(hints);
    }

    static String query(String hint) {
        if (hint == null || !CODE.matcher(hint).matches()) return "";
        return hint.substring(hint.indexOf(':') + 1);
    }
}
