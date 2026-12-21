package org.orion.radar;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** Shared input rules for private daily OHLC files. Never repairs invalid bytes or dates. */
final class HistoryInput {
    private HistoryInput() {}

    static String decode(byte[] raw) throws IOException {
        if (raw == null) throw new IOException("Fichier indisponible.");
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();
        return text.startsWith("\ufeff") ? text.substring(1) : text;
    }

    static LocalDate sessionDate(String text, LocalDate today) throws IOException {
        if (today == null || today.getYear() < 1 || today.getYear() > 9999)
            throw new IOException("Horloge de référence incohérente.");
        if (text == null || !text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IOException("Date ISO requise.");
        try {
            LocalDate day = LocalDate.parse(text);
            if (day.getYear() < 1 || day.isAfter(today)) throw new IOException("Date de séance invalide.");
            return day;
        } catch (DateTimeParseException e) {
            throw new IOException("Date de séance invalide.");
        }
    }
}
