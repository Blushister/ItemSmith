package com.itemsmith.compat.apotheosis;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What Itemsmith is willing to say about an item in Apotheosis' vocabulary.
 *
 * <p>Three things, because three is what a staff member actually reaches for: the rarity band
 * that colours the item and its name, the number of sockets it carries, and the affixes that
 * give it its bonuses. Everything else Apotheosis stamps on an item -- which chest it came
 * out of, whether malice has touched it -- describes where the item has been, and an item
 * handed out after an event has not been anywhere.</p>
 *
 * <p>Deliberately made of strings and numbers rather than of Apotheosis' own types. It is
 * built on the client, travels in the edited stack, is checked on the server and only becomes
 * an affix at the last moment. Nothing on this path needs Apotheosis to be installed, which
 * is what lets an Itemsmith item keep its editor even on a server that has removed it.</p>
 *
 * @param rarity  the rarity id, for example {@code apotheosis:rare}, or empty for none
 * @param sockets how many gem sockets, or {@code -1} to leave the item's own count alone
 * @param affixes affix id to level, the level between 0 and 2 as Apotheosis defines it
 */
public record ApotheosisGear(String rarity, int sockets, Map<String, Float> affixes) {

    /** An item Itemsmith has said nothing about. */
    public static final ApotheosisGear NONE = new ApotheosisGear("", -1, Map.of());

    /**
     * As many affixes as one item may carry.
     *
     * <p>Apotheosis' own generator rarely exceeds six. The ceiling is here because every affix
     * is a tooltip line and an attribute modifier, and an item with forty of them is a lag
     * source handed out to a player rather than a reward.</p>
     */
    public static final int MAX_AFFIXES = 12;

    /** Apotheosis draws a socket row per gem; past this the tooltip is taller than the screen. */
    public static final int MAX_SOCKETS = 8;

    /** The range Apotheosis' own codec accepts. A level outside it is refused, not clamped. */
    public static final float MIN_LEVEL = 0.0F;
    public static final float MAX_LEVEL = 2.0F;

    public ApotheosisGear {
        rarity = rarity == null ? "" : rarity.trim();
        affixes = affixes == null ? Map.of() : Map.copyOf(affixes);
    }

    public boolean isEmpty() {
        return rarity.isEmpty() && sockets < 0 && affixes.isEmpty();
    }

    public boolean setsSockets() {
        return sockets >= 0;
    }

    public ApotheosisGear withRarity(String id) {
        return new ApotheosisGear(id, sockets, affixes);
    }

    public ApotheosisGear withSockets(int count) {
        return new ApotheosisGear(rarity, count, affixes);
    }

    /** The same gear with one affix added or its level changed. */
    public ApotheosisGear withAffix(String id, float level) {
        Map<String, Float> next = new LinkedHashMap<>(affixes);
        next.put(id, level);
        return new ApotheosisGear(rarity, sockets, next);
    }

    public ApotheosisGear withoutAffix(String id) {
        if (!affixes.containsKey(id)) return this;

        Map<String, Float> next = new LinkedHashMap<>(affixes);
        next.remove(id);
        return new ApotheosisGear(rarity, sockets, next);
    }

    /**
     * Why this gear cannot be applied, or null when it can.
     *
     * <p>Returned as a reason rather than a boolean because it is shown to the person who
     * built it: an edit refused without saying what was wrong is an edit they will simply try
     * again. Kept here, beside the constants, so the client can say it before sending and the
     * server can say it again on arrival without the two drifting apart.</p>
     */
    public String problem() {
        if (sockets > MAX_SOCKETS) {
            return "sockets " + sockets + " over the limit of " + MAX_SOCKETS;
        }
        if (affixes.size() > MAX_AFFIXES) {
            return affixes.size() + " affixes, over the limit of " + MAX_AFFIXES;
        }
        for (Map.Entry<String, Float> entry : affixes.entrySet()) {
            float level = entry.getValue() == null ? Float.NaN : entry.getValue();
            if (!(level >= MIN_LEVEL && level <= MAX_LEVEL)) {
                return "affix " + entry.getKey() + " at level " + entry.getValue()
                        + ", outside " + MIN_LEVEL + " to " + MAX_LEVEL;
            }
            if (!isId(entry.getKey())) return "affix id " + entry.getKey() + " is not an id";
        }
        if (!rarity.isEmpty() && !isId(rarity)) return "rarity id " + rarity + " is not an id";
        return null;
    }

    /** A resource location's shape, checked here so a malformed id never reaches a codec. */
    private static boolean isId(String value) {
        if (value == null || value.isBlank() || value.length() > 256) return false;

        int colon = value.indexOf(':');
        if (colon <= 0 || colon == value.length() - 1) return false;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.' || c == '/' || c == ':';
            if (!ok) return false;
        }
        return value.indexOf(':', colon + 1) < 0;
    }
}
