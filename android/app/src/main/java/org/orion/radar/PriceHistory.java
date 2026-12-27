package org.orion.radar;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

record PriceHistory(String symbol, String currency, String source, boolean adjusted,
                    List<PriceResearch.Bar> bars, String sha256, boolean declaredRaw) {
    // Exact declared source emitted by export_twse_history.py. This is a format
    // check, not authentication of the file or of the original exchange bytes.
    static final String TWSE_ARCHIVE_SOURCE = "TWSE / FSC, jeu 11549 (2017), https://data.gov.tw/en/datasets/11549 ; "
            + "Open Government Data License v1.0, https://data.gov.tw/license ; "
            + "OHLC bruts non certifiés pour les seuils ; séances disponibles uniquement.";
    private static final int MAX_BYTES = 5_000_000;
    private static final int MAX_BARS = 20_000;

    static PriceHistory read(InputStream input) throws IOException, JSONException {
        return read(input, LocalDate.now(ZoneOffset.UTC));
    }

    static PriceHistory read(InputStream input, LocalDate today) throws IOException, JSONException {
        byte[] bytes = readBytes(input);
        // Apply the same strict structural boundary as the public feeds. Private
        // history bytes already have a separate 5 MB bound and strict UTF-8 decoding.
        String json = HistoryInput.decode(bytes);
        JSONObject data;
        try {
            data = PublicFeedJson.parse(json);
        } catch (IOException | JSONException | IllegalStateException invalid) {
            throw new IOException("Structure JSON invalide ou ambiguë.", invalid);
        }
        String symbol = text(data, "symbol", 100);
        String currency = text(data, "currency", 3);
        String source = text(data, "source", 500);
        if (!currency.matches("[A-Z]{3}")) throw new JSONException("Devise invalide.");
        boolean twseArchive = TWSE_ARCHIVE_SOURCE.equals(source);
        if (twseArchive && (!"TWD".equals(HistorySelection.historyCurrency(symbol))
                || !"TWD".equals(currency) || !Boolean.FALSE.equals(data.opt("adjusted"))
                || data.has("price_basis"))) {
            throw new JSONException("Métadonnées de l’archive TWSE incompatibles.");
        }
        JSONArray rows = data.getJSONArray("bars");
        if (rows.length() < 15 || rows.length() > MAX_BARS) {
            throw new JSONException("Le fichier doit contenir entre 15 et 20 000 séances.");
        }
        List<PriceResearch.Bar> bars = new ArrayList<>(rows.length());
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String date = text(row, "date", 10);
            LocalDate session = HistoryInput.sessionDate(date, today);
            if (twseArchive) {
                Object hash = row.opt("csv_sha256"), hint = row.opt("comparison_hint");
                if (session.isBefore(TwseDailyQuote.FIRST_LICENSED_SESSION)
                        || !(hash instanceof String digest && digest.matches("[0-9a-f]{64}"))
                        || !("unknown".equals(hint) || "not_compared".equals(hint)
                             || "unflagged_numeric".equals(hint))) {
                    throw new JSONException("Provenance ou séance de l’archive TWSE invalide.");
                }
            }
            bars.add(new PriceResearch.Bar(session, number(row, "open"),
                    number(row, "high"), number(row, "low"), number(row, "close")));
        }
        PriceResearch.validate(bars);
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
        if (TWSE_ARCHIVE_SOURCE.equals(cleanSource))
            throw new JSONException("L’archive TWSE documentée doit être importée au format JSON.");
        byte[] bytes = readBytes(input);
        return new PriceHistory(cleanSymbol, cleanCurrency, cleanSource, adjusted,
                CsvPriceHistory.parse(bytes, today), digest(bytes), declaredRaw);
    }

    boolean canAssociatePosition() {
        return declaredRaw && !adjusted && !TwseDailyQuote.POSITION_SOURCE.equals(source)
                && !TWSE_ARCHIVE_SOURCE.equals(source)
                && !HistorySelection.positionSymbol(symbol).isEmpty()
                && HistorySelection.acceptsCurrency("", symbol, currency);
    }

    private static byte[] readBytes(InputStream input) throws IOException {
        return HistoryInput.readBounded(input, MAX_BYTES);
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
