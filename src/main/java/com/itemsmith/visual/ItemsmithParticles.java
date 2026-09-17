package com.itemsmith.visual;

import com.itemsmith.Itemsmith;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/**
 * Particles of our own.
 *
 * <p>Vanilla's are the reason every mod's effects look alike: there are a few dozen of them,
 * everyone reaches for the same handful, and almost none can be recoloured -- an end rod is
 * the colour an end rod is. Both problems have the same fix, which is to own the sprites.</p>
 *
 * <p>Every type here is a {@link ColorParticleOption}, so the colour is part of what is
 * spawned rather than baked into the texture. Six shapes times any colour is a different
 * proposition from six particles, and it is what makes the tint in the editor mean
 * something.</p>
 *
 * <p>The sprites are deliberately plain white figures. A texture with its own colour in it
 * cannot be tinted convincingly, so the shape is all they carry.</p>
 */
public final class ItemsmithParticles {

    private ItemsmithParticles() {}

    private static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(BuiltInRegistries.PARTICLE_TYPE, Itemsmith.MOD_ID);

    /** A soft round point. The everyday one. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> MOTE =
            TYPES.register("mote", ItemsmithParticles::coloured);

    /** A point smeared upward, as if rising. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> EMBER =
            TYPES.register("ember", ItemsmithParticles::coloured);

    /** A four-pointed sparkle. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> STAR =
            TYPES.register("star", ItemsmithParticles::coloured);

    /** A hollow circle, which reads as a figure rather than as a speck. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> RING =
            TYPES.register("ring", ItemsmithParticles::coloured);

    /** An angular sliver. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> SHARD =
            TYPES.register("shard", ItemsmithParticles::coloured);

    /** A small rune. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> GLYPH =
            TYPES.register("glyph", ItemsmithParticles::coloured);

    // -- second batch: figures, mostly, rather than specks --------------------

    /** Six arms, where {@link #STAR} has four. Reads as magic where the star reads as shine. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> SPARK =
            TYPES.register("spark", ItemsmithParticles::coloured);

    /** A zigzag. The one shape nothing in vanilla offers at particle size. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> BOLT =
            TYPES.register("bolt", ItemsmithParticles::coloured);

    /** Six barbed arms. Frost, without being tied to a colour the way vanilla snow is. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> FLAKE =
            TYPES.register("flake", ItemsmithParticles::coloured);

    /** A hollow hexagon. Geometry reads as constructed, which is half of looking arcane. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> HEX =
            TYPES.register("hex", ItemsmithParticles::coloured);

    /** An arc. Gives a ring pattern a sense of direction a symmetrical sprite cannot. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> CRESCENT =
            TYPES.register("crescent", ItemsmithParticles::coloured);

    /** A head with a tail: the one sprite here that points somewhere. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> WISP =
            TYPES.register("wisp", ItemsmithParticles::coloured);

    /** A ring around a point. Small enough to be a mote, structured enough not to read as one. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> SIGIL =
            TYPES.register("sigil", ItemsmithParticles::coloured);

    /** Three slashes. For the moments an effect should look like damage rather than magic. */
    public static final DeferredHolder<ParticleType<?>, ParticleType<ColorParticleOption>> SCRATCH =
            TYPES.register("scratch", ItemsmithParticles::coloured);

    /** Their ids, for the editor's shortlist. Ours come first: they are the good ones. */
    public static final List<String> IDS = List.of(
            "itemsmith:mote",
            "itemsmith:spark",
            "itemsmith:star",
            "itemsmith:glyph",
            "itemsmith:sigil",
            "itemsmith:hex",
            "itemsmith:ring",
            "itemsmith:crescent",
            "itemsmith:wisp",
            "itemsmith:bolt",
            "itemsmith:flake",
            "itemsmith:ember",
            "itemsmith:shard",
            "itemsmith:scratch");

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    /**
     * A particle type whose payload is a colour.
     *
     * <p>{@code ColorParticleOption} is generic over the type it belongs to, so the codecs can
     * be borrowed wholesale instead of writing a serialiser per sprite.</p>
     */
    private static ParticleType<ColorParticleOption> coloured() {
        return new ParticleType<>(false) {
            @Override
            public MapCodec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                return ColorParticleOption.streamCodec(this);
            }
        };
    }
}
