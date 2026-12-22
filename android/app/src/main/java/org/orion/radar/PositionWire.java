package org.orion.radar;

/** Required position fields are encoded as strings, including exact decimal amounts. */
final class PositionWire {
    private PositionWire() {}

    static String requiredText(Object value) {
        if (!(value instanceof String text))
            throw new IllegalArgumentException("Champ de position invalide : texte requis.");
        return text;
    }
}
