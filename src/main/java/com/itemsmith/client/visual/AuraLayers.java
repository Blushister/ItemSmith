package com.itemsmith.client.visual;

import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Adds the measuring layer to every player renderer.
 *
 * <p>Both skin models, because a player is drawn by one or the other and an aura that only
 * worked for half of them would look like a bug in the item.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AuraLayers {

    private AuraLayers() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(AuraLayers::onAddLayers);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new ItemAuraLayer(renderer));
            }
        }
    }
}
