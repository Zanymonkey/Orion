package org.orion.radar;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

final class PositionBook {
    private static final int MAX_POSITIONS = 100;
    record Asset(String symbol, String currency) {
        Asset {
            String canonical = HistorySelection.positionSymbol(symbol);
            if (canonical.isEmpty() || !canonical.equals(symbol) || currency == null || !currency.matches("[A-Z]{3}")) {
                throw new IllegalArgumentException("Indiquez PLACE:SYMBOLE et une devise ISO.");
            }
        }

        String key() { return symbol + " " + currency; }
    }

    record Quote(BigDecimal close, LocalDate date, String source, String sha256,
                 TwseDailyQuote.ComparisonHint comparison, boolean rawHistory) {
        Quote(BigDecimal close, LocalDate date, String source, String sha256, TwseDailyQuote.ComparisonHint comparison) {
            this(close, date, source, sha256, comparison, false);
        }
        Quote(BigDecimal close, LocalDate date, String source, String sha256) {
            this(close, date, source, sha256, TwseDailyQuote.ComparisonHint.UNKNOWN);
        }
        Quote {
            if (comparison == null || close.signum() <= 0 || !sha256.matches("[0-9a-f]{64}")
                    || source.trim().isEmpty() || source.length() > 500) {
                throw new IllegalArgumentException("Clôture invalide.");
            }
        }

        boolean isTwse() { return TwseDailyQuote.POSITION_SOURCE.equals(source); }

        LocalDate referenceDate(Instant now) {
            return isTwse() ? TwseDailyQuote.marketDate(now) : now.atZone(ZoneOffset.UTC).toLocalDate();
        }

        boolean historical(Instant now) {
            return PositionQuoteDates.historical(date, referenceDate(now));
        }

        boolean fresh(Instant now) {
            LocalDate today = referenceDate(now);
            if (!PositionQuoteDates.historical(date, today)) return false;
            if (isTwse()) return TwseDailyQuote.recent(date, today);
            long age = ChronoUnit.DAYS.between(date, today);
            return age >= 0 && age <= 7;
        }
    }

    record Position(Asset asset, BigDecimal quantity, BigDecimal entry, BigDecimal stop,
                    BigDecimal target, Quote quote, LocalDate twseBasisSession) {
        Position(Asset asset, BigDecimal quantity, BigDecimal entry, BigDecimal stop, BigDecimal target, Quote quote) {
            this(asset, quantity, entry, stop, target, quote, null);
        }
        Position {
            if (quantity.signum() <= 0 || stop.signum() <= 0 || entry.compareTo(stop) <= 0
                    || target.compareTo(entry) <= 0) {
                throw new IllegalArgumentException("Quantité positive et 0 < stop < entrée < objectif requis.");
            }
            if (twseBasisSession != null && (!TwseRefreshPolicy.eligible(asset.symbol(), asset.currency(),
                    quote != null && quote.isTwse()) || twseBasisSession.isAfter(quote.date())))
                throw new IllegalArgumentException("Confirmation de base TWSE invalide.");
        }

        // The exchange marker alone does not establish that the user's prices are comparable.
        String comparisonBlock() {
            String currencyBlock = HistorySelection.positionCurrencyBlock(asset.symbol(), asset.currency());
            if (currencyBlock != null) return currencyBlock;
            if (quote == null) return "Aucune clôture associée.";
            if (!quote.isTwse()) return quote.rawHistory() ? null : "Base de prix non confirmée.";
            if (quote.comparison() == TwseDailyQuote.ComparisonHint.NOT_COMPARED)
                return "Séance non comparée par TWSE.";
            if (quote.comparison() != TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC)
                return "Comparabilité de la séance TWSE inconnue.";
            if (!quote.date().equals(twseBasisSession))
                return "Base de prix à confirmer pour cette séance TWSE.";
            return null;
        }

        boolean canConfirmTwseBasis(Instant now) {
            return eligibleTwseRefresh(this) && quote.fresh(now)
                    && quote.comparison() == TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC
                    && !quote.date().equals(twseBasisSession);
        }

        BigDecimal unrealized(Instant now) {
            return comparisonBlock() == null && quote.historical(now)
                    ? quote.close().subtract(entry).multiply(quantity) : null;
        }

        String status(Instant now) {
            if (quote == null) return "Aucune clôture associée.";
            if (!quote.historical(now)) return "Date de clôture future ou invalide. Aucun constat de seuil.";
            if (!quote.fresh(now)) return "Clôture hors fenêtre de " + (quote.isTwse() ? "4" : "7") + " jours. Aucun constat de seuil actuel.";
            String block = comparisonBlock();
            if (block != null) return block + " Aucun constat de seuil.";
            if (quote.close().compareTo(stop) <= 0) return "Clôture au niveau ou sous le stop.";
            if (quote.close().compareTo(target) >= 0) return "Clôture au niveau ou au-dessus de l’objectif.";
            return "Clôture entre le stop et l’objectif.";
        }
    }

    private final SharedPreferences preferences;

    private final Context app;
    PositionBook(Context context) {
        app = context.getApplicationContext();
        preferences = context.getSharedPreferences("private_positions", Context.MODE_PRIVATE);
    }

    List<String> keys() {
        List<String> keys = new ArrayList<>(preferences.getAll().keySet());
        Collections.sort(keys);
        return keys;
    }

    String sessionReview(Position position, Instant now) {
        if (!eligibleTwseRefresh(position)) return null;
        try {
            var copies = TwseQuoteActivity.cachePrefs(app).getAll();
            var associated = position.quote();
            return TwseQuoteCache.reviewPositionSession(copies,
                    associated.date(), associated.close(),
                    associated.comparison(), TwseDailyQuote.marketDate(now));
        } catch (RuntimeException unavailable) {
            return "Historique TWSE indisponible. Vérifie la séance de référence.";
        }
    }

    String widgetSummary(Instant now) {
        PortfolioSummary summary = new PortfolioSummary();
        boolean pendingReview = false;
        for (String key : keys()) {
            try {
                Position position = get(key);
                if (position == null) continue;
                Quote q = position.quote();
                if (sessionReview(position, now) != null) {
                    pendingReview = true;
                    summary.unavailable();
                } else if (position.comparisonBlock() != null || !q.fresh(now)) summary.unavailable();
                else summary.add(q.close(), q.date(), position.stop(), position.target(), q.referenceDate(now));
            } catch (JSONException | RuntimeException e) {
                summary.unavailable();
            }
        }
        return summary.text() + (pendingReview ? "\nSéance à vérifier dans Positions" : "");
    }

    Position get(String key) throws JSONException {
        try {
            String saved = preferences.getString(key, null);
            if (saved == null) return null;
            Position position = decode(new JSONObject(saved));
            if (!position.asset().key().equals(key))
                throw new JSONException("Identité de position locale incohérente.");
            return position;
        } catch (RuntimeException e) {
            throw new JSONException("Position locale illisible.");
        }
    }

    private static Position decode(JSONObject data) throws JSONException {
        Asset asset = new Asset(PositionWire.requiredText(data.opt("symbol")), PositionWire.requiredText(data.opt("currency")));
        JSONObject mark = data.has("quote") ? data.getJSONObject("quote") : null;
        Quote quote = mark == null ? null : new Quote(quotedPrice(PositionWire.requiredText(mark.opt("close"))),
                LocalDate.parse(PositionWire.requiredText(mark.opt("date"))),
                PositionWire.requiredText(mark.opt("source")), PositionWire.requiredText(mark.opt("sha256")),
                TwseDailyQuote.ComparisonHint.stored(PositionWire.optionalText(mark.opt("twse_comparison"))),
                PositionWire.optionalBoolean(mark.opt("raw_history")));
        return new Position(asset, decimal(PositionWire.requiredText(data.opt("quantity"))),
                decimal(PositionWire.requiredText(data.opt("entry"))),
                decimal(PositionWire.requiredText(data.opt("stop"))),
                decimal(PositionWire.requiredText(data.opt("target"))), quote,
                data.has("twse_basis_session") ? LocalDate.parse(PositionWire.requiredText(data.opt("twse_basis_session"))) : null);
    }

    private static BigDecimal quotedPrice(String raw) {
        if (raw.length() > 40 || !raw.matches("[0-9]+(\\.[0-9]+)?([Ee][+-]?[0-9]{1,3})?"))
            throw new IllegalArgumentException("Clôture invalide.");
        BigDecimal value = new BigDecimal(raw);
        if (value.scale() < -400 || value.scale() > 400)
            throw new IllegalArgumentException("Clôture invalide.");
        return value;
    }

    private static JSONObject encode(Position position) throws JSONException {
        Quote quote = position.quote();
        JSONObject record = new JSONObject().put("symbol", position.asset().symbol())
                .put("currency", position.asset().currency()).put("quantity", position.quantity().toPlainString())
                .put("entry", position.entry().toPlainString()).put("stop", position.stop().toPlainString())
                .put("target", position.target().toPlainString());
        if (position.twseBasisSession() != null) record.put("twse_basis_session", position.twseBasisSession().toString());
        if (quote != null) record.put("quote", new JSONObject().put("close", quote.close().toString())
                .put("date", quote.date().toString()).put("source", quote.source()).put("sha256", quote.sha256())
                .put("twse_comparison", quote.isTwse() ? quote.comparison().name() : null)
                .put("raw_history", quote.rawHistory() ? Boolean.TRUE : null));
        return record;
    }

    boolean save(Position position) throws JSONException {
        synchronized (PositionSessionNotice.POSITION_LOCK) {
            String key = position.asset().key();
            if (!preferences.contains(key) && preferences.getAll().size() >= MAX_POSITIONS) {
                throw new IllegalArgumentException("La limite locale de 100 positions est atteinte.");
            }
            boolean saved = preferences.edit().putString(key, encode(position).toString()).commit();
            if (saved) PositionSessionNotice.positionChanged(app, key, position);
            return saved;
        }
    }

    // Erasing public copies must not turn a previously blocked comparison
    // into a confirmed threshold. Keep the private position and quote; revoke
    // only its manual basis confirmation when review evidence is being erased.
    boolean invalidateTwseBasisBeforeCacheErase(Instant now) {
        synchronized (PositionSessionNotice.POSITION_LOCK) {
            try {
                Position position = get("XTAI:2330 TWD");
                if (!eligibleTwseRefresh(position) || position.twseBasisSession() == null
                        || sessionReview(position, now) == null) return true;
                return save(new Position(position.asset(), position.quantity(), position.entry(),
                        position.stop(), position.target(), position.quote()));
            } catch (JSONException | RuntimeException unavailable) {
                return false;
            }
        }
    }

    static boolean eligibleTwseRefresh(Position position) {
        return position != null && TwseRefreshPolicy.eligible(position.asset().symbol(),
                position.asset().currency(), position.quote() != null && position.quote().isTwse());
    }

    // Called on the UI thread, as are the ordinary edit and deletion actions.
    // Compare the entire original snapshot so a concurrent user edit is never overwritten.
    boolean refreshTwse(Position expected, TwseDailyQuote quote, String hash, Instant now) throws JSONException {
        if (!eligibleTwseRefresh(expected) || quote == null || !"2330".equals(quote.code())
                || !quote.canAssociate(TwseDailyQuote.marketDate(now))
                || !TwseRefreshPolicy.newer(expected.quote().date(), quote.session(), TwseDailyQuote.marketDate(now))
                || !expected.equals(get(expected.asset().key()))) return false;
        Quote mark = new Quote(quote.close(), quote.session(), TwseDailyQuote.POSITION_SOURCE, hash, quote.comparison());
        return save(new Position(expected.asset(), expected.quantity(), expected.entry(),
                expected.stop(), expected.target(), mark, expected.twseBasisSession()));
    }

    // A user confirmation is anchored to the quoted session, not the phone's clock.
    boolean confirmTwseBasis(Position expected, Instant now) throws JSONException {
        if (expected == null || !expected.canConfirmTwseBasis(now) || sessionReview(expected, now) != null
                || !expected.equals(get(expected.asset().key()))) return false;
        return save(new Position(expected.asset(), expected.quantity(), expected.entry(), expected.stop(),
                expected.target(), expected.quote(), expected.quote().date()));
    }

    static TwseRefreshPolicy.ThresholdDecision unattendedThresholdDecision(Position position, TwseDailyQuote candidate,
            boolean primary, Instant now, TwseRefreshPolicy.VerifiedActions coverage) {
        if (!eligibleTwseRefresh(position) || candidate == null || !"2330".equals(candidate.code())
                || !candidate.canAssociate(TwseDailyQuote.marketDate(now)))
            return TwseRefreshPolicy.ThresholdDecision.NOT_ELIGIBLE;
        if (!primary || !TwseRefreshPolicy.newer(position.quote().date(), candidate.session(), TwseDailyQuote.marketDate(now)))
            return TwseRefreshPolicy.ThresholdDecision.NOT_ELIGIBLE;
        if (candidate.comparison() == TwseDailyQuote.ComparisonHint.NOT_COMPARED)
            return TwseRefreshPolicy.ThresholdDecision.SESSION_NOT_COMPARED;
        if (candidate.comparison() != TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC)
            return TwseRefreshPolicy.ThresholdDecision.COMPARISON_UNKNOWN;
        return TwseRefreshPolicy.thresholdDecision(position.asset().symbol(), position.asset().currency(), primary,
                position.quote().date(), candidate.session(), TwseDailyQuote.marketDate(now),
                position.twseBasisSession(), coverage);
    }

    JSONObject exportPositions() throws JSONException {
        JSONArray rows = new JSONArray();
        for (String key : keys()) {
            Position value = get(key);
            if (value != null) rows.put(encode(value));
        }
        return new JSONObject().put("format", "orion.positions.v1").put("positions", rows);
    }

    // Decryption authenticates the bytes, but does not establish an unambiguous
    // JSON representation. Reject invalid UTF-8 and duplicate fields before decoding.
    static List<Position> decodeBackup(byte[] plain, Instant now) throws IOException, JSONException {
        return decodeBackup(PublicFeedJson.parse(HistoryInput.decode(plain)), now);
    }

    static List<Position> decodeBackup(JSONObject backup, Instant now) throws JSONException {
        if (!"orion.positions.v1".equals(backup.opt("format")))
            throw new IllegalArgumentException("Format de sauvegarde inconnu.");
        JSONArray rows = backup.getJSONArray("positions");
        if (rows.length() > MAX_POSITIONS) throw new IllegalArgumentException("Trop de positions.");
        Map<String, Position> unique = new LinkedHashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            Position position = decode(rows.getJSONObject(i));
            Quote quote = position.quote();
            if (quote != null && (!quote.historical(now)
                    || quote.source().chars().anyMatch(Character::isISOControl)))
                throw new IllegalArgumentException("Clôture invalide.");
            if (unique.put(position.asset().key(), position) != null)
                throw new IllegalArgumentException("Position en double.");
        }
        return Collections.unmodifiableList(new ArrayList<>(unique.values()));
    }

    // Read-only comparison on the UI thread, like the ordinary position edits.
    // Equality deliberately includes the entire decoded record, not just the asset key.
    record BackupCoverage(int localCount, int identical, int different, int absent, int backupOnly) {
        boolean fitsLimit() { return localCount <= MAX_POSITIONS && backupOnly <= MAX_POSITIONS - localCount; }
    }

    // Keep an immutable, private in-memory snapshot of the exact local records.
    // Equal counts alone do not prove that the confirmed preview is still valid.
    record BackupPreview(BackupCoverage coverage, Map<String, Position> local) {}

    BackupCoverage backupCoverage(List<Position> verified) throws JSONException {
        return backupPreview(verified).coverage();
    }

    BackupPreview backupPreview(List<Position> verified) throws JSONException {
        Map<String, Position> byKey = new LinkedHashMap<>();
        for (Position row : verified) {
            if (byKey.put(row.asset().key(), row) != null)
                throw new IllegalArgumentException("Position en double.");
        }
        List<String> localKeys = keys();
        Map<String, Position> snapshot = new LinkedHashMap<>();
        int identical = 0, different = 0, absent = 0;
        for (String key : localKeys) {
            Position local = get(key);
            if (local == null) throw new JSONException("Position locale indisponible.");
            snapshot.put(key, local);
            Position saved = byKey.remove(key);
            if (saved == null) absent++;
            else if (local.equals(saved)) identical++;
            else different++;
        }
        BackupCoverage coverage = new BackupCoverage(localKeys.size(), identical, different, absent, byKey.size());
        return new BackupPreview(coverage, Collections.unmodifiableMap(snapshot));
    }

    // Called on the UI thread, like the other position writes. No change on mismatch.
    int restoreMissingIfUnchanged(List<Position> verified, BackupPreview expected) throws JSONException {
        BackupPreview current = backupPreview(verified);
        if (!current.equals(expected) || !current.coverage().fitsLimit()) return -1;
        return restoreMissing(verified);
    }

    int restoreMissing(List<Position> positions) throws JSONException {
        Map<String, String> staged = new LinkedHashMap<>();
        for (Position position : positions) {
            String key = position.asset().key();
            if (!preferences.contains(key)) staged.put(key, encode(position).toString());
        }
        if (preferences.getAll().size() + staged.size() > MAX_POSITIONS)
            throw new IllegalArgumentException("La restauration dépasserait 100 positions.");
        if (staged.isEmpty()) return 0;
        SharedPreferences.Editor transaction = preferences.edit();
        for (Map.Entry<String, String> entry : staged.entrySet())
            transaction.putString(entry.getKey(), entry.getValue());
        if (!transaction.commit()) throw new IllegalStateException("Restauration non confirmée sur le disque.");
        return staged.size();
    }

    boolean remove(String key) {
        synchronized (PositionSessionNotice.POSITION_LOCK) {
            boolean removed = preferences.edit().remove(key).commit();
            if (removed) PositionSessionNotice.positionChanged(app, key, null);
            return removed;
        }
    }

    static BigDecimal decimal(String raw) {
        String normalized = raw.trim().replace(',', '.');
        if (!normalized.matches("[0-9]{1,15}(\\.[0-9]{1,10})?")) {
            throw new IllegalArgumentException("Nombre attendu : au plus 15 chiffres et 10 décimales.");
        }
        return new BigDecimal(normalized);
    }
}
