package com.itemsmith.visual;

import java.util.Locale;

/**
 * The sounds an aura can make.
 *
 * <p>Layers, not a choice: each is on or off independently, and an item can carry several. A
 * relic that hums and crackles is a different object from one that only hums, in the way a
 * chord is different from a note -- and the combinations are what stop every glowing sword on
 * a server from sounding like the same glowing sword.</p>
 *
 * <p>All vanilla sound events, played on a beat rather than looped. A looped sound has to be
 * started and stopped and tracked; a short sound played every so often needs none of that,
 * and a beat that drifts slightly between items is what keeps three of them in one room from
 * phasing into a drone.</p>
 *
 * @param soundId  the vanilla event
 * @param interval ticks between plays
 * @param volume   at the source; distance does the rest
 * @param pitch    centre pitch
 * @param wobble   how far the pitch strays each play, so repeats do not sound stamped
 */
public enum AuraSound {

    /** The beacon's ambient tone. The default "this is powerful" sound. */
    HUM("minecraft:block.beacon.ambient", 80, 0.30F, 1.0F, 0.05F),

    /** Fire, quietly. Reads as heat without needing flames. */
    CRACKLE("minecraft:block.fire.ambient", 28, 0.25F, 1.0F, 0.15F),

    /** Amethyst, on an irregular beat with a wandering pitch. Reads as enchanted. */
    CHIME("minecraft:block.amethyst_block.chime", 46, 0.40F, 1.0F, 0.50F),

    /** A soul slipping away. Reads as haunted. */
    WHISPER("minecraft:particle.soul_escape", 64, 0.55F, 0.8F, 0.20F),

    /** The conduit's underwater tone. Reads as deep, or as old. */
    RESONANCE("minecraft:block.conduit.ambient", 40, 0.35F, 0.9F, 0.05F),

    /** The warden's heart. Reads as alive, and slightly wrong. */
    HEARTBEAT("minecraft:entity.warden.heartbeat", 26, 0.45F, 1.0F, 0.00F),

    /** Experience being picked up, faint and high. Reads as sparks. */
    SPARKLE("minecraft:entity.experience_orb.pickup", 38, 0.18F, 1.4F, 0.40F);

    private final String soundId;
    private final int interval;
    private final float volume;
    private final float pitch;
    private final float wobble;

    AuraSound(String soundId, int interval, float volume, float pitch, float wobble) {
        this.soundId = soundId;
        this.interval = interval;
        this.volume = volume;
        this.pitch = pitch;
        this.wobble = wobble;
    }

    public String soundId() {
        return soundId;
    }

    public int interval() {
        return interval;
    }

    public float volume() {
        return volume;
    }

    public float pitch() {
        return pitch;
    }

    public float wobble() {
        return wobble;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "itemsmith.aura.sound." + id();
    }

    public String descriptionKey() {
        return "itemsmith.aura.sound." + id() + ".desc";
    }

    public static AuraSound byId(String id) {
        for (AuraSound sound : values()) {
            if (sound.id().equals(id)) return sound;
        }
        return null;
    }
}
