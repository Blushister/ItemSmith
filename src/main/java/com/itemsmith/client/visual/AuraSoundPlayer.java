package com.itemsmith.client.visual;

import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.visual.Aura;
import com.itemsmith.visual.AuraSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.EnumMap;
import java.util.Map;

/**
 * Plays an aura's sound layers, on the renderer's beat.
 *
 * <p>Client-side like everything else about an aura: the sound is started by the client that
 * can hear it, positioned at the item, and attenuated by the game's own distance model. The
 * server never knows. That is what makes it affordable to give every reward on an event a
 * voice.</p>
 *
 * <p>Each layer plays on its own interval, offset by a hash of the source position, so three
 * humming items in one room do not lock into phase and become one loud one. And there is a
 * ceiling on plays per pass: sound is the sense that turns from atmosphere into noise fastest.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraSoundPlayer {

    private AuraSoundPlayer() {}

    /** Beyond this an aura is inaudible anyway, and not worth resolving a sound event for. */
    private static final double RANGE_SQUARED = 14.0D * 14.0D;

    /** Plays started in one pass, across every source. */
    private static final int MAX_PLAYS = 6;

    private static final Map<AuraSound, SoundEvent> EVENTS = new EnumMap<>(AuraSound.class);

    private static int plays;

    static void begin() {
        plays = 0;
    }

    /** Plays whichever of the aura's layers are due this tick, at the source. */
    static void play(ClientLevel level, Aura aura, Vec3 at, long tick) {
        if (aura.sounds().isEmpty()) return;
        if (!ItemsmithConfig.INSTANCE.auraSoundsEnabled.get()) return;

        var player = Minecraft.getInstance().player;
        if (player == null || player.getEyePosition().distanceToSqr(at) > RANGE_SQUARED) return;

        // Different items land on different beats. Without this every hum on the server
        // starts on the same tick and the room breathes in unison, which is uncanny.
        long offset = Math.floorMod(at.hashCode(), 17);

        for (AuraSound layer : aura.sounds()) {
            if (plays >= MAX_PLAYS) return;
            if ((tick + offset) % layer.interval() != 0) continue;

            SoundEvent event = resolve(layer);
            if (event == null) continue;

            float pitch = layer.pitch()
                    + (level.random.nextFloat() * 2 - 1) * layer.wobble();

            level.playLocalSound(at.x, at.y, at.z, event, SoundSource.PLAYERS,
                    layer.volume(), Math.max(0.5F, Math.min(2.0F, pitch)), false);
            plays++;
        }
    }

    /** Looked up once per layer; a registry lookup per play would be needless work. */
    private static SoundEvent resolve(AuraSound layer) {
        return EVENTS.computeIfAbsent(layer, key -> {
            ResourceLocation id = ResourceLocation.tryParse(key.soundId());
            return id == null ? null : BuiltInRegistries.SOUND_EVENT.get(id);
        });
    }

    /** For the editor: a single play at the listener, so a toggle is heard as it is flipped. */
    public static void audition(AuraSound layer) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;

        SoundEvent event = resolve(layer);
        if (event == null) return;

        Vec3 at = minecraft.player.getEyePosition();
        minecraft.level.playLocalSound(at.x, at.y, at.z, event, SoundSource.PLAYERS,
                layer.volume() * 1.5F, layer.pitch(), false);
    }
}
