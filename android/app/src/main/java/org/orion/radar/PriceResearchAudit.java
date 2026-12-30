package org.orion.radar;

/** Explains an existing result without creating a new signal or trusting declared provenance. */
final class PriceResearchAudit {
    private static final String PROVENANCE =
            "\n\nLa source et l’ajustement sont déclarés. Le SHA-256 est l’empreinte du fichier, pas une preuve d’exactitude.";

    static PriceResearch.Plan currentCandidate(boolean adjusted, long age, PriceResearch.Analysis analysis) {
        return adjusted && age >= 0 && age <= 7 ? analysis.candidate() : null;
    }

    static String describe(boolean adjusted, long age, PriceResearch.Analysis analysis) {
        return describeDecision(adjusted, age, analysis) + PROVENANCE;
    }

    /** Same decision explanation for the report and the dedicated audit view. */
    static String describeDecision(boolean adjusted, long age, PriceResearch.Analysis analysis) {
        String body;
        if (!adjusted) {
            body = "Série non déclarée ajustée : description seulement, sans candidat technique.";
        } else if (age < 0) {
            body = "Dernière clôture datée dans le futur : aucun candidat courant.";
        } else if (age > 7) {
            body = "Dernière clôture vieille de " + age + " jours (maximum 7) : aucun candidat courant. "
                    + "Un backtest éventuel reste historique.";
        } else {
            body = switch (analysis.reason()) {
                case NOT_ENOUGH_BARS -> "Il faut au moins 60 séances pour chercher un candidat technique.";
                case NO_RANGE -> "L’amplitude moyenne (ATR 14) n’est pas positive. ATR 14 : "
                        + price(analysis.indicators().atr()) + ".";
                case TREND -> "La moyenne mobile des 20 séances ne dépasse pas celle des 50 séances."
                        + "\nMM20 : " + price(analysis.indicators().sma20())
                        + " · MM50 : " + price(analysis.indicators().sma50()) + ".";
                case PRICE_OUTSIDE_RANGE -> "La clôture n’est pas strictement entre le support et la résistance."
                        + describeRejectedRange(analysis);
                case INVALID_STOP -> "Le stop calculé n’est pas strictement positif."
                        + describeRejectedRange(analysis);
                case LOW_REWARD_TO_RISK -> "La distance jusqu’à la résistance est inférieure à deux fois le risque calculé."
                        + describeRejectedRange(analysis);
                case CANDIDATE -> {
                    var plan = analysis.candidate();
                    double atr = analysis.indicators().atr();
                    yield "Candidat expérimental, pas un ordre.\nSupport des séances précédentes : " + price(analysis.support())
                            + " · Résistance : " + price(plan.resistance())
                            + "\nEntrée = clôture : " + price(plan.entry()) + " · ATR 14 : " + price(atr)
                            + "\nStop = minimum(support, entrée − 2 × ATR) : " + price(plan.stop())
                            + "\nObjectif = entrée + 2 × (entrée − stop) : " + price(plan.target()) + "."
                            + "\n" + describeRisk(plan);
                }
            };
        }
        return body;
    }

    // Only the fresh adjusted-series decision path calls this diagnostic.
    private static String describeRejectedRange(PriceResearch.Analysis analysis) {
        var levels = analysis.rejected();
        if (levels == null) return "";
        String details = "\nCalcul rejeté, aucune entrée ni seuil proposé."
                + "\nClôture observée : " + price(levels.entry())
                + " · Support : " + price(levels.support())
                + " · Résistance : " + price(levels.resistance());
        if (analysis.reason() == PriceResearch.CandidateReason.INVALID_STOP)
            return details + "\nValeur du stop rejeté : " + price(levels.stop()) + ".";
        if (analysis.reason() == PriceResearch.CandidateReason.LOW_REWARD_TO_RISK)
            return details + "\nRatio du filtre rejeté : " + price(levels.ratio()) + " (minimum 2).";
        return details;
    }

    // Describe the plan already calculated, not a position size or a maximum loss.
    static String describeRisk(PriceResearch.Plan plan) {
        double risk = plan.entry() - plan.stop();
        if (!Double.isFinite(risk) || risk <= 0 || !Double.isFinite(plan.entry()) || plan.stop() <= 0)
            return "Distance au stop indisponible.";
        String description = "Distance au stop : " + price(risk) + " par unité (" + price(100 * (risk / plan.entry()))
                + " % de l’entrée). Risque brut théorique, hors frais et écarts d’exécution.";
        double reward = plan.target() - plan.entry();
        double ratio = reward / risk;
        String resistance = "\n" + describeResistance(plan);
        if (!Double.isFinite(reward) || reward <= 0 || !Double.isFinite(ratio) || ratio <= 0)
            return description + "\nRapport gain/risque brut indisponible." + resistance;
        return description + "\nDistance à l’objectif : " + price(reward) + " par unité. Rapport gain/risque brut : "
                + price(ratio) + " (objectif − entrée) / (entrée − stop), hors frais et écarts d’exécution." + resistance;
    }

    // Explain the existing entry filter, not an additional price objective.
    static String describeResistance(PriceResearch.Plan plan) {
        double risk = plan.entry() - plan.stop();
        double distance = plan.resistance() - plan.entry();
        double ratio = distance / risk;
        if (!Double.isFinite(risk) || risk <= 0 || !Double.isFinite(plan.entry()) || plan.stop() <= 0
                || !Double.isFinite(distance) || distance <= 0 || !Double.isFinite(ratio) || ratio <= 0)
            return "Marge jusqu’à la résistance indisponible.";
        return "Marge jusqu’à la résistance : " + price(distance) + " par unité (" + price(ratio)
                + " fois le risque brut). Seuil du filtre : 2 ; résistance observée, distincte de l’objectif théorique.";
    }

    /** Bounded local audit view; closed trades are already ordered by execution. */
    static String describeClosedTrades(java.util.List<PriceResearch.Trade> trades, String currency) {
        if (trades.isEmpty()) return "\nJournal des trades simulés : aucun trade clôturé.";
        int shown = Math.min(10, trades.size());
        StringBuilder report = new StringBuilder("\nJournal simulé : ").append(shown)
                .append(" / ").append(trades.size()).append(" trades clôturés (les plus récents d’abord, frais inclus)");
        for (int i = trades.size() - 1; i >= trades.size() - shown; i--) {
            PriceResearch.Trade trade = trades.get(i);
            report.append("\n").append(trade.opened()).append(" → ").append(trade.closed())
                    .append(" : ").append(price(trade.pnl())).append(" ").append(currency)
                    .append("\n  Quantité : ").append(price(trade.units()))
                    .append(" · Entrée : ").append(price(trade.entry())).append(" ").append(currency)
                    .append(" · Sortie : ").append(price(trade.exit())).append(" ").append(currency)
                    .append(" · ").append(switch (trade.reason()) {
                        case STOP_GAP -> "Stop franchi à l’ouverture (cours d’ouverture)";
                        case TARGET_GAP -> "Objectif franchi à l’ouverture (prix limité à l’objectif)";
                        case STOP -> "Stop touché en séance";
                        case TARGET -> "Objectif touché en séance";
                    });
        }
        if (shown < trades.size()) report.append("\nTrades plus anciens non affichés : ").append(trades.size() - shown);
        return report.toString();
    }

    /** The last open simulated trade is marked, never treated as realized PnL. */
    static String describeFinalTrade(PriceResearch.OpenTrade trade, String currency) {
        if (trade == null) return "";
        return "\nPosition simulée encore ouverte · entrée le " + trade.opened()
                + " · valorisation au " + trade.marked()
                + "\n  Quantité : " + price(trade.units())
                + " · Entrée : " + price(trade.entry()) + " " + currency
                + " · Dernière clôture importée : " + price(trade.lastClose()) + " " + currency
                + "\n  Stop historique : " + price(trade.stop()) + " " + currency
                + " · Objectif historique : " + price(trade.target()) + " " + currency
                + "\n  Valeur estimée nette de frais : " + price(trade.netValue()) + " " + currency
                + " · Résultat latent simulé : " + price(trade.netPnl()) + " " + currency
                + "\n  Non réalisé, exclu des trades clôturés ; aucune cotation actuelle ni instruction d’ordre.";
    }

    // Compare the two already-computed historical returns; never a new signal.
    static String describeBenchmark(double strategy, double benchmark) {
        double gap = strategy - benchmark;
        String difference = Double.isFinite(strategy) && Double.isFinite(benchmark) && Double.isFinite(gap)
                ? percent(gap).replace(" %", " points de pourcentage") : "indisponible";
        return "Écart stratégie − achat-conservation : " + difference
                + "\nRéférence : achat à la première ouverture simulée, valorisation à la dernière clôture, "
                + "capital entièrement investi (fractions admises), mêmes frais par côté. "
                + "La stratégie utilise des unités entières et peut conserver du cash. Pas un indice de marché.";
    }

    static String percent(double fraction) {
        if (!Double.isFinite(fraction)) return "—";
        if (fraction == 0) return "0,00 %";
        double magnitude = Math.abs(fraction);
        if (magnitude < 0.00005 || magnitude >= 1e12) {
            return java.math.BigDecimal.valueOf(fraction).scaleByPowerOfTen(2)
                    .stripTrailingZeros().toString().replace('.', ',') + " %";
        }
        return String.format(java.util.Locale.FRANCE, "%.2f %%", fraction * 100);
    }

    static String price(double value) {
        if (!Double.isFinite(value)) return "—";
        if (value == 0.0) return "0";
        // Preserve distinct computed levels instead of rounding them to six significant digits.
        String text = Double.toString(value);
        if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
        return text.replace(".0E", "E").replace('.', ',');
    }
}
