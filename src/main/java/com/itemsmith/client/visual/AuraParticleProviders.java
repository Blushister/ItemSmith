package com.itemsmith.client.visual;

import com.itemsmith.Itemsmith;
import com.itemsmith.visual.ItemsmithParticles;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * Binds each of our particle types to the sprite set its json names.
 *
 * <p>On the mod bus rather than the game bus: providers are registered once during client
 * setup, not in response to anything happening in a world.</p>
 *
 * <p>The bus is handed in rather than looked up. Asking {@code ModList} for our own container
 * while our own constructor is still running finds nothing, and the failure is silent -- the
 * listener is simply never added and every custom particle quietly refuses to spawn.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraParticleProviders {

    private AuraParticleProviders() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(AuraParticleProviders::onRegister);
    }

    private static void onRegister(RegisterParticleProvidersEvent event) {
        bind(event, ItemsmithParticles.MOTE.get());
        bind(event, ItemsmithParticles.EMBER.get());
        bind(event, ItemsmithParticles.STAR.get());
        bind(event, ItemsmithParticles.RING.get());
        bind(event, ItemsmithParticles.SHARD.get());
        bind(event, ItemsmithParticles.GLYPH.get());
        bind(event, ItemsmithParticles.SPARK.get());
        bind(event, ItemsmithParticles.BOLT.get());
        bind(event, ItemsmithParticles.FLAKE.get());
        bind(event, ItemsmithParticles.HEX.get());
        bind(event, ItemsmithParticles.CRESCENT.get());
        bind(event, ItemsmithParticles.WISP.get());
        bind(event, ItemsmithParticles.SIGIL.get());
        bind(event, ItemsmithParticles.SCRATCH.get());
    }

    @SuppressWarnings("unchecked")
    private static void bind(RegisterParticleProvidersEvent event, ParticleType<?> type) {
        event.registerSpriteSet((ParticleType<ColorParticleOption>) type,
                AuraParticle.Provider::new);
    }
}
