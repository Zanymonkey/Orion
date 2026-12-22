package org.orion.radar;

/** Required position fields are encoded as strings, including exact decimal amounts. */
final class PositionWire {
    private PositionWire() {}

    static String requiredText(Object value) {
        if (!(value instanceof String text))
            throw new IllegalArgumentException("Champ de position invalide : texte requis.");
        return text;
    }
    // Missing legacy metadata is allowed; an explicit value must keep its type.
    static String optionalText(Object value) {
        return value == null ? "" : requiredText(value);
    }

    static boolean optionalBoolean(Object value) {
        if (value == null) return false;
        if (!(value instanceof Boolean flag))
            throw new IllegalArgumentException("Indicateur de position invalide : booléen requis.");
        return flag;
    }
}
