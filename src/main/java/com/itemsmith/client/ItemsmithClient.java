package com.itemsmith.client;

import com.itemsmith.Itemsmith;
import com.itemsmith.client.gui.EditorScreen;
import com.itemsmith.client.visual.AuraLayers;
import com.itemsmith.client.visual.SkinModels;
import com.itemsmith.client.visual.AuraParticleProviders;
import com.itemsmith.client.visual.AuraRenderer;
import com.itemsmith.client.gui.JournalDetailScreen;
import com.itemsmith.client.gui.JournalScreen;
import com.itemsmith.network.JournalPayloads;
import com.itemsmith.network.OpenJournalPayload;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.network.EditResultPayload;
import com.itemsmith.network.OpenEditorPayload;
import com.itemsmith.network.PacketHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.LinkedHashSet;

/**
 * Client entry point.
 *
 * <p>Reached by name from the mod class so that nothing here is ever linked on a dedicated
 * server. Its only job is to turn incoming payloads into screen work.</p>
 */
public final class ItemsmithClient {

    private ItemsmithClient() {}

    public static void init(net.neoforged.bus.api.IEventBus modBus) {
        PacketHandler.setClientHandlers(
                ItemsmithClient::onOpenEditor, ItemsmithClient::onEditResult,
                ItemsmithClient::onOpenJournal,
                ItemsmithClient::onOpenLibrary, ItemsmithClient::onLibraryPage,
                ItemsmithClient::onJournalPage,
                (payload, context) -> context.enqueueWork(() ->
                        com.itemsmith.client.visual.CustomSkinModels.accept(payload.name(), payload.data())));
        AbilityTooltip.register();
        LabelFrame.register();
        com.itemsmith.client.tooltip.LabelPanels.register(modBus);
        AuraRenderer.register();
        AuraParticleProviders.register(modBus);
        AuraLayers.register(modBus);
        SkinModels.register(modBus);
        Itemsmith.LOGGER.info("[Itemsmith] Client hooks ready.");
    }

    private static void onOpenEditor(OpenEditorPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            EditorState state = new EditorState(
                    payload.sessionId(),
                    payload.stack(),
                    new LinkedHashSet<>(payload.grantedNodes()));
            Minecraft.getInstance().setScreen(new EditorScreen(state));
        });
    }

    private static void onOpenJournal(OpenJournalPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Minecraft.getInstance().setScreen(new JournalScreen()));
    }

    private static void onOpenLibrary(com.itemsmith.network.LibraryPayloads.Open payload,
                                      IPayloadContext context) {
        context.enqueueWork(() ->
                Minecraft.getInstance().setScreen(new com.itemsmith.client.gui.LibraryScreen()));
    }

    private static void onLibraryPage(com.itemsmith.network.LibraryPayloads.Page payload,
                                      IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().screen
                    instanceof com.itemsmith.client.gui.LibraryScreen screen) {
                screen.accept(payload);
            }
        });
    }

    /** A page only lands if the journal is still the screen in front of the player. */
    private static void onJournalPage(JournalPayloads.Page payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            // Either journal screen may be in front: the list opens the detail view from a
            // page, and the detail view refreshes itself from one after every action.
            if (Minecraft.getInstance().screen instanceof JournalScreen screen) {
                screen.accept(payload);
            } else if (Minecraft.getInstance().screen instanceof JournalDetailScreen detail) {
                detail.accept(payload);
            }
        });
    }

    private static void onEditResult(EditResultPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(Minecraft.getInstance().screen instanceof EditorScreen screen)) return;

            Component message = payload.detail().isEmpty()
                    ? Component.translatable(payload.messageKey())
                    : Component.translatable(payload.messageKey(), payload.detail());

            screen.showResult(payload.success(), message);
        });
    }
}
