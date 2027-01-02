package org.orion.radar;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import static org.orion.radar.OrionUi.*;

/** Read-only projection of the native analysis and position guards. No orders, jobs or inferred holdings. */
final class InvestmentCard {
    static final int CORAL = 0xffff818c, SKY = 0xff81c4ff;

    private InvestmentCard() {}

    static String shortPrice(double n) {
        if (!Double.isFinite(n)) return "—";
        BigDecimal value = BigDecimal.valueOf(n).round(new MathContext(6, RoundingMode.HALF_UP)).stripTrailingZeros();
        String plain = value.toPlainString();
        return (plain.length() > 12 ? value.toString() : plain).replace('.', ',');
    }

    private static String exact(BigDecimal n) {
        return n.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String pct(BigDecimal close, BigDecimal entry) {
        BigDecimal move = close.subtract(entry).multiply(BigDecimal.valueOf(100))
                .divide(entry, 2, RoundingMode.HALF_UP);
        return (move.signum() > 0 ? "+" : "") + move.toPlainString().replace('.', ',') + " %";
    }

    private static LinearLayout panel(LinearLayout parent) {
        Context c = parent.getContext();
        LinearLayout card = add(parent, box(c, false), 12);
        card.setBackground(shape(c, SURFACE, 20, LINE));
        pad(card, 16, 16);
        return card;
    }

    static void badge(LinearLayout card, String status, int color) {
        Context c = card.getContext();
        TextView tag = text(c, status, 12, INK, true);
        tag.setLetterSpacing(.04f);
        tag.setBackground(shape(c, color, 8, 0));
        pad(tag, 10, 6);
        card.addView(tag, WRAP, WRAP);
    }

    static void fact(LinearLayout card, String label, String value, int color) {
        if (value.isEmpty()) return;
        Context c = card.getContext();
        LinearLayout row = add(card, box(c, true), 10);
        row.setGravity(Gravity.TOP);
        TextView key = text(c, label, 14, color, true);
        row.addView(key, dp(c, 76), WRAP);
        fill(row, text(c, value, 14, WHITE, false));
    }

    private static void metric(LinearLayout row, String label, String value, int color) {
        Context c = row.getContext();
        LinearLayout column = box(c, false);
        column.addView(text(c, label, 12, SOFT, false));
        add(column, text(c, value, 16, color, true), 3);
        fill(row, column);
    }

    private static String reason(PriceResearch.Analysis analysis, int n) {
        return switch (analysis.reason()) {
            case NOT_ENOUGH_BARS -> "Seulement " + n + " séances sur les 60 nécessaires.";
            case NO_RANGE -> "Volatilité insuffisante pour calculer un stop.";
            case TREND -> "La moyenne sur 20 séances ne dépasse pas celle sur 50.";
            case PRICE_OUTSIDE_RANGE -> "Le cours n’est pas entre le support et la résistance.";
            case INVALID_STOP -> "Le stop calculé n’est pas positif.";
            case LOW_REWARD_TO_RISK -> "La marge jusqu’à la résistance ne couvre pas deux fois le risque.";
            case CANDIDATE -> "Tendance haussière et marge suffisante avant la résistance.";
        };
    }

    static LinearLayout event(LinearLayout parent, PublicAlertInbox.Entry e) {
        Context c = parent.getContext();
        LinearLayout card = panel(parent);
        var b = e.brief();
        String priority = switch (e.priority()) {
            case "high" -> "PRIORITÉ HAUTE";
            case "medium" -> "À SURVEILLER";
            default -> "INFORMATION";
        };
        badge(card, priority, "high".equals(e.priority()) ? AMBER : SKY);
        String code = String.join(", ", e.hints());
        add(card, text(c, (code.isEmpty() ? "" : code + "  ·  ") + local(e.date()), 13, SOFT, true), 10);
        if (!b.tags().isEmpty()) add(card, text(c, b.tags(), 14, SKY, true), 6);
        add(card, text(c, e.title(), 18, WHITE, true), 10);
        fact(card, "Atout", b.upside(), MINT);
        if (!b.downside().isEmpty()) fact(card, "Risque", b.downside(), CORAL);
        else if (!b.risks().isEmpty()) {
            TextView risk = add(card, text(c, "Risques · " + b.risks(), 14, CORAL, false), 9);
            risk.setMaxLines(2);
            risk.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        fact(card, "Horizon", b.horizon(), SOFT);
        return card;
    }

    static void analysis(LinearLayout parent, PriceHistory history, PriceResearch.Analysis analysis,
                         LocalDate day, String tracking) {
        Context c = parent.getContext();
        var bars = history.bars();
        var last = bars.get(bars.size()-1);
        long age = ChronoUnit.DAYS.between(last.date(), day);
        var plan = PriceResearchAudit.currentCandidate(history.adjusted(), age, analysis);
        boolean dated = age >= 0 && age <= 7;
        boolean eligible = dated && history.adjusted();
        LinearLayout card = panel(parent);
        badge(card, plan != null ? "ACHAT À ÉTUDIER" : !dated ? "DATE À VÉRIFIER"
                : !eligible ? "OBSERVATION" : "ATTENDRE", plan != null ? MINT : AMBER);
        AssetProfile.identify(card, history.symbol(), history.currency());
        // The decision and its freshness must be readable before the plot.
        String lead = age < 0 ? "Clôture future. Aucun signal."
                : !dated ? "Clôture ancienne. Aucun signal actuel."
                : !eligible ? "Série non ajustée ou inconnue. Aucun plan."
                : plan != null ? "Tendance haussière · marge suffisante."
                : reason(analysis, bars.size());
        add(card, text(c, lead, 14, plan != null ? MINT : AMBER, true), 5);
        if (plan != null) add(card, text(c, "Risque : stop non garanti.", 13, CORAL, true), 3);
        add(card, text(c, "Clôture du " + last.date() + (history.adjusted() ? " · Ajustée déclarée" : " · Non ajustée ou inconnue"),
                12, SOFT, false), 4);
        add(card, text(c, tracking, 13, SKY, true), 4);
        if (age < 0) return;
        add(card, text(c, shortPrice(last.close()) + " " + history.currency(), 25, WHITE, true), 12);
        // Keep the actionable scenario levels before the observed history, even on a short screen.
        if (plan != null) {
            LinearLayout levels = add(card, box(c, true), 14);
            metric(levels, "Entrée ≈", shortPrice(plan.entry()), WHITE);
            metric(levels, "Stop ≈", shortPrice(plan.stop()), CORAL);
            metric(levels, "Objectif ≈", shortPrice(plan.target()), MINT);
        }
        PricePlot.history(card, bars);
        var i = analysis.indicators();
        LinearLayout stats = add(card, box(c, true), 13);
        metric(stats, "RSI 14", String.format(Locale.FRANCE, "%.1f", i.rsi()), WHITE);
        metric(stats, "Moy. 20", shortPrice(i.sma20()), WHITE);
        metric(stats, "Moy. 50", shortPrice(i.sma50()), WHITE);
        if (!history.adjusted()) {
            fact(card, "Limite", "Plan indisponible. Série non déclarée ajustée.", AMBER);
        }
        if (!dated) fact(card, "Ancien", "Dernière clôture il y a " + age + " jours. Aucun signal actuel.", AMBER);
        if (plan != null) {
            fact(card, "Atout", "La moyenne sur 20 séances dépasse celle sur 50. La marge avant résistance couvre au moins deux fois le risque.", MINT);
            fact(card, "Risque", "Écart au stop " + PriceResearchAudit.percent((plan.entry()-plan.stop())/plan.entry()) + ". Exécution non garantie.", CORAL);
        } else if (eligible) {
            if (i.sma20() > i.sma50()) fact(card, "Atout", "Moyenne sur 20 séances au-dessus de celle sur 50.", MINT);
            fact(card, "Frein", reason(analysis, bars.size()), AMBER);
        }
        add(card, text(c, "Scénario technique expérimental · Source déclarée · Aucun ordre", 12, SOFT, false), 12);
    }

    static String tracking(Context c, PriceHistory history) {
        String symbol = history.symbol();
        if (symbol.isEmpty() || !symbol.equals(HistorySelection.positionSymbol(symbol)))
            return "Suivi non vérifiable · Identifiant incomplet";
        try {
            var position = new PositionBook(c).get(symbol + " " + history.currency());
            return position == null ? "Aucune position locale pour ce code et cette devise"
                    : "Position enregistrée · Suivi local";
        } catch (Exception unreadable) {
            return "Suivi local à vérifier";
        }
    }

    static LinearLayout position(LinearLayout parent, PositionBook.Position position, Instant now, String review) {
        Context c = parent.getContext();
        var quote = position.quote();
        var asset = position.asset();
        boolean comparable = review == null && quote != null && quote.fresh(now) && position.comparisonBlock() == null;
        boolean stopped = comparable && quote.close().compareTo(position.stop()) <= 0;
        boolean met = comparable && quote.close().compareTo(position.target()) >= 0;
        int color = !comparable ? AMBER : stopped ? CORAL : met ? MINT : SKY;
        LinearLayout card = panel(parent);
        badge(card, !comparable ? "À VÉRIFIER" : stopped ? "SORTIE À EXAMINER"
                : met ? "OBJECTIF ATTEINT" : "EN SUIVI", color);
        AssetProfile.identify(card, asset.symbol(), asset.currency());
        String why = review == null ? position.status(now) : review + " Aucun constat de seuil.";
        String lead = review != null ? "Séance à confirmer. Aucun constat de seuil."
                : quote == null ? "Aucune clôture associée."
                : !quote.historical(now) ? "Date invalide. Aucun constat de seuil."
                : !quote.fresh(now) ? "Clôture ancienne. Aucun constat de seuil."
                : why;
        add(card, text(c, lead, 14, color, true), 5);
        if (quote != null) add(card, text(c, "Clôture du " + quote.date() + " · Référence locale", 12, SOFT, false), 4);
        add(card, text(c, "Suivi local · " + exact(position.quantity()) + " unités · " + asset.currency(), 13, SKY, true), 4);
        if (comparable) {
            add(card, text(c, exact(quote.close()) + " " + asset.currency(), 25, WHITE, true), 12);
            BigDecimal pnl = position.unrealized(now);
            add(card, text(c, pct(quote.close(), position.entry()) + "   ·   " + exact(pnl) + " " + asset.currency() + " hors frais",
                    16, pnl.signum() < 0 ? CORAL : pnl.signum() > 0 ? MINT : WHITE, true), 5);
        }
        LinearLayout levels = add(card, box(c, true), comparable ? 10 : 14);
        metric(levels, "Stop", exact(position.stop()), CORAL);
        metric(levels, "Entrée", exact(position.entry()), WHITE);
        metric(levels, "Objectif", exact(position.target()), MINT);
        if (comparable) PricePlot.thresholds(card, position, color);
        if (!lead.equals(why)) fact(card, "Motif", why, color);
        if (stopped) fact(card, "Risque", "Ton seuil de perte est atteint. Vérifie le cours avant toute vente.", CORAL);
        else if (met) fact(card, "Sortie", "Ton objectif est atteint. Vérifie le cours avant de prendre un bénéfice.", MINT);
        else if (comparable) fact(card, "Risque", "Écart au stop " + pct(position.stop(), quote.close()) + " depuis la clôture.", CORAL);
        return card;
    }
}
