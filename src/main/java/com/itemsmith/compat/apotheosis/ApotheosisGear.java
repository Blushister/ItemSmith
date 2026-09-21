package com.itemsmith.compat.apotheosis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What Itemsmith is willing to say about an item in Apotheosis' vocabulary.
 *
 * <p>Everything that makes an Apotheosis item an Apotheosis item: the rarity band that
 * colours it, the affixes that give it its bonuses, the sockets it carries and the gems in
 * them, and a bonus to how long it lasts. What is left out is the provenance Apotheosis
 * stamps on loot -- which chest it came from, whether malice has touched it -- because those
 * describe where an item has been, and an item handed out after an event has not been
 * anywhere.</p>
 *
 * <p>Deliberately made of strings and numbers rather than of Apotheosis' own types. It is
 * built on the client, travels in the edited stack, is checked on the server and only becomes
 * an affix at the last moment. Nothing on this path needs Apotheosis to be installed, which
 * is what lets an Itemsmith item keep its editor even on a server that has removed it.</p>
 *
 * @param rarity     the rarity id, for example {@code apotheosis:rare}, or empty for none
 * @param sockets    how many gem sockets, or {@code -1} to leave the item's own count alone
 * @param affixes    affix id to level, the level between 0 and 2 as Apotheosis defines it
 * @param gems       what sits in those sockets, in order, never more than the socket count
 * @param durability a bonus to the item's maximum damage, as a fraction, or 0 for none
 */
public record ApotheosisGear(String rarity, int sockets, Map<String, Float> affixes,
                             List<Socketed> gems, float durability) {

    /**
     * One gem in one socket.
     *
     * @param gem    the gem id, for example {@code apotheosis:ballast}
     * @param purity the purity name, for example {@code PERFECT}
     */
    public record Socketed(String gem, String purity) {

        public Socketed {
            gem = gem == null ? "" : gem.trim();
            purity = purity == null || purity.isBlank()
                    ? DEFAULT_PURITY : purity.trim().toUpperCase(Locale.ROOT);
        }
    }

    /**
     * The purity a gem gets when it is first dropped in.
     *
     * <p>Not the best one. A reward that arrives already perfect leaves nowhere to go, and
     * whoever is building it can raise it in one click if that is what they meant.</p>
     */
    public static final String DEFAULT_PURITY = "NORMAL";

    /** An item Itemsmith has said nothing about. */
    public static final ApotheosisGear NONE =
            new ApotheosisGear("", -1, Map.of(), List.of(), 0.0F);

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

    /**
     * The largest durability bonus the editor will write, as a fraction of the item's own.
     *
     * <p>Five times over is already absurd for a reward. Past that it is a netherite sword
     * that outlives the server it was handed out on.</p>
     */
    public static final float MAX_DURABILITY = 5.0F;

    public ApotheosisGear {
        rarity = rarity == null ? "" : rarity.trim();
        affixes = affixes == null ? Map.of() : Map.copyOf(affixes);
        gems = gems == null ? List.of() : List.copyOf(gems);
    }

    /** The three things that were editable before gems and durability joined them. */
    public ApotheosisGear(String rarity, int sockets, Map<String, Float> affixes) {
        this(rarity, sockets, affixes, List.of(), 0.0F);
    }

    public boolean isEmpty() {
        return rarity.isEmpty() && sockets < 0 && affixes.isEmpty()
                && gems.isEmpty() && durability <= 0.0F;
    }

    public boolean setsSockets() {
        return sockets >= 0;
    }

    public ApotheosisGear withRarity(String id) {
        return new ApotheosisGear(id, sockets, affixes, gems, durability);
    }

    /**
     * The same gear with a different number of sockets.
     *
     * <p>Gems past the new count go with them. Apotheosis ignores a gem in a socket that does
     * not exist, and an editor that keeps showing one is lying about the item.</p>
     */
    public ApotheosisGear withSockets(int count) {
        int room = Math.max(0, count);
        List<Socketed> kept = count < 0 ? List.of()
                : gems.size() <= room ? gems : List.copyOf(gems.subList(0, room));
        return new ApotheosisGear(rarity, count, affixes, kept, durability);
    }

    public ApotheosisGear withDurability(float bonus) {
        return new ApotheosisGear(rarity, sockets, affixes, gems, bonus);
    }

    /** The same gear with one more gem, in the first socket that has nothing in it. */
    public ApotheosisGear withGem(String gem, String purity) {
        if (freeSockets() <= 0) return this;

        List<Socketed> next = new ArrayList<>(gems);
        next.add(new Socketed(gem, purity));
        return new ApotheosisGear(rarity, sockets, affixes, next, durability);
    }

    /** The same gear with one socket changed, or emptied when {@code gem} is null. */
    public ApotheosisGear withGemAt(int socket, String gem, String purity) {
        if (socket < 0 || socket >= gems.size()) return this;

        List<Socketed> next = new ArrayList<>(gems);
        if (gem == null) {
            next.remove(socket);
        } else {
            next.set(socket, new Socketed(gem, purity));
        }
        return new ApotheosisGear(rarity, sockets, affixes, next, durability);
    }

    /** How many sockets have nothing in them. */
    public int freeSockets() {
        return Math.max(0, Math.max(sockets, 0) - gems.size());
    }

    /** The same gear with one affix added or its level changed. */
    public ApotheosisGear withAffix(String id, float level) {
        Map<String, Float> next = new LinkedHashMap<>(affixes);
        next.put(id, level);
        return new ApotheosisGear(rarity, sockets, next, gems, durability);
    }

    public ApotheosisGear withoutAffix(String id) {
        if (!affixes.containsKey(id)) return this;

        Map<String, Float> next = new LinkedHashMap<>(affixes);
        next.remove(id);
        return new ApotheosisGear(rarity, sockets, next, gems, durability);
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

        if (gems.size() > Math.max(sockets, 0)) {
            return gems.size() + " gems for " + Math.max(sockets, 0) + " sockets";
        }
        for (Socketed socketed : gems) {
            if (!isId(socketed.gem())) return "gem id " + socketed.gem() + " is not an id";
        }

        if (!(durability >= 0.0F && durability <= MAX_DURABILITY)) {
            return "durability bonus " + durability + ", outside 0 to " + MAX_DURABILITY;
        }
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
