package org.orion.radar;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

record PriceHistory(String symbol, String currency, String source, boolean adjusted,
                    List<PriceResearch.Bar> bars, String sha256, boolean declaredRaw) {
    private static final int MAX_BYTES = 5_000_000;
    private static final int MAX_BARS = 20_000;

    static PriceHistory read(InputStream input) throws IOException, JSONException {
        byte[] bytes = readBytes(input);
        JSONObject data = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        String symbol = text(data, "symbol", 100);
        String currency = text(data, "currency", 3);
        String source = text(data, "source", 500);
        if (!currency.matches("[A-Z]{3}")) throw new JSONException("Devise invalide.");
        JSONArray rows = data.getJSONArray("bars");
        if (rows.length() < 15 || rows.length() > MAX_BARS) {
            throw new JSONException("Le fichier doit contenir entre 15 et 20 000 séances.");
        }
        List<PriceResearch.Bar> bars = new ArrayList<>(rows.length());
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String date = text(row, "date", 10);
            if (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new JSONException("Date ISO requise.");
            try {
                bars.add(new PriceResearch.Bar(LocalDate.parse(date), number(row, "open"),
                        number(row, "high"), number(row, "low"), number(row, "close")));
            } catch (DateTimeParseException e) {
                throw new JSONException("Date de séance invalide.");
            }
        }
        HistoryPriceBasis basis = HistoryPriceBasis.fromJson(data.opt("adjusted"), data.opt("price_basis"));
        return new PriceHistory(symbol, currency, source, basis == HistoryPriceBasis.ADJUSTED,
                Collections.unmodifiableList(bars), digest(bytes), basis == HistoryPriceBasis.RAW);
    }

    static PriceHistory readCsv(InputStream input, String symbol, String currency, String source,
                                boolean adjusted, LocalDate today) throws IOException, JSONException {
        return readCsv(input, symbol, currency, source, adjusted, false, today);
    }

    static PriceHistory readCsv(InputStream input, String symbol, String currency, String source,
                                boolean adjusted, boolean declaredRaw, LocalDate today) throws IOException, JSONException {
        if (adjusted && declaredRaw) throw new JSONException("Base de prix contradictoire.");
        JSONObject metadata = new JSONObject().put("symbol", symbol).put("currency", currency).put("source", source);
        String cleanSymbol = text(metadata, "symbol", 100);
        String cleanCurrency = text(metadata, "currency", 3);
        String cleanSource = text(metadata, "source", 500);
        if (!cleanCurrency.matches("[A-Z]{3}")) throw new JSONException("Devise invalide.");
        byte[] bytes = readBytes(input);
        return new PriceHistory(cleanSymbol, cleanCurrency, cleanSource, adjusted,
                CsvPriceHistory.parse(bytes, today), digest(bytes), declaredRaw);
    }

    boolean canAssociatePosition() {
        return declaredRaw && !adjusted && !TwseDailyQuote.POSITION_SOURCE.equals(source);
    }

    private static byte[] readBytes(InputStream input) throws IOException {
        if (input == null) throw new IOException("Fichier indisponible.");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (count > MAX_BYTES - bytes.size()) throw new IOException("Fichier supérieur à 5 Mo.");
            bytes.write(buffer, 0, count);
        }
        return bytes.toByteArray();
    }

    private static String text(JSONObject object, String key, int maxLength) throws JSONException {
        if (object.opt(key) instanceof String value && !value.trim().isEmpty() && value.length() <= maxLength
                && value.chars().noneMatch(Character::isISOControl)) return value.trim();
        throw new JSONException("Champ texte invalide : " + key);
    }

    private static double number(JSONObject object, String key) throws JSONException {
        if (object.opt(key) instanceof Number number) return number.doubleValue();
        throw new JSONException("Valeur numérique requise : " + key);
    }

    private static String digest(byte[] bytes) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(64);
            for (byte value : hash) {
                hex.append(Character.forDigit((value & 0xff) >>> 4, 16));
                hex.append(Character.forDigit(value & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
