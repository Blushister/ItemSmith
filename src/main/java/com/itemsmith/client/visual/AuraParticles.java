package com.itemsmith.client.visual;

import com.itemsmith.visual.Aura;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns an aura's particle name into something the game can spawn.
 *
 * <p>Resolution is cached because the renderer asks for it several times a second per item,
 * and the answer only depends on two fields. The cache is cleared rather than evicted: it is
 * keyed by what staff have configured, so it is small in practice and a stampede of distinct
 * keys should cost a rebuild, not unbounded memory.</p>
 */
@OnlyIn(Dist.CLIENT)
final class AuraParticles {

    private AuraParticles() {}

    private static final int MAX_CACHED = 128;

    private static final Map<String, ParticleOptions> CACHE = new HashMap<>();

    /** The options for an aura, or null when its particle name names nothing. */
    static ParticleOptions resolve(Aura aura) {
        String key = aura.particle() + "#" + aura.color();

        ParticleOptions cached = CACHE.get(key);
        if (cached != null) return cached;

        ParticleOptions built = build(aura);
        if (built != null) {
            if (CACHE.size() >= MAX_CACHED) CACHE.clear();
            CACHE.put(key, built);
        }
        return built;
    }

    private static ParticleOptions build(Aura aura) {
        ResourceLocation id = ResourceLocation.tryParse(aura.particle());
        if (id == null) return null;

        ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.get(id);
        if (type == null) return null;

        int colour = aura.color();

        if (type == ParticleTypes.DUST) {
            return new DustParticleOptions(
                    colour == Aura.NO_COLOR ? new Vector3f(1, 1, 1) : vector(colour), 1.0F);
        }

        if (type == ParticleTypes.ENTITY_EFFECT) {
            return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT,
                    0xFF000000 | (colour == Aura.NO_COLOR ? 0xFFFFFF : colour));
        }

        // Ours: the colour is the payload, so any of them takes any tint.
        if (id.getNamespace().equals(com.itemsmith.Itemsmith.MOD_ID)) {
            @SuppressWarnings("unchecked")
            var ours = (net.minecraft.core.particles.ParticleType<ColorParticleOption>) type;
            return ColorParticleOption.create(ours,
                    0xFF000000 | (colour == Aura.NO_COLOR ? 0xFFFFFF : colour));
        }

        // Everything else takes no arguments. A type that needs some -- a block or item
        // particle, say -- cannot be built from a name alone, so it is simply not offered.
        return type instanceof SimpleParticleType simple ? simple : null;
    }

    private static Vector3f vector(int rgb) {
        return new Vector3f(
                ((rgb >> 16) & 0xFF) / 255.0F,
                ((rgb >> 8) & 0xFF) / 255.0F,
                (rgb & 0xFF) / 255.0F);
    }
}
