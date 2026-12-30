package com.itemsmith.network;

import com.itemsmith.Itemsmith;
import com.itemsmith.editor.ApplyEditHandler;
import com.itemsmith.log.JournalHandler;
import com.itemsmith.ability.AbilityTestHandler;
import com.itemsmith.library.LibraryHandler;
import com.itemsmith.moderation.ModerationHandler;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.BiConsumer;

/**
 * Payload registration.
 *
 * <p>The two server-to-client handlers are injected by {@code ItemsmithClient} at startup
 * rather than referenced directly. That indirection is what keeps client-only classes off
 * a dedicated server's class path -- naming the screen here would drag Minecraft's client
 * classes into a server JVM and crash it on load.</p>
 */
public final class PacketHandler {

    private PacketHandler() {}

    private static final java.util.Set<String> WARNED_UNWIRED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Stands in for a client handler that has not been installed.
     *
     * <p>Warns once per payload rather than once in total. Sharing a single flag meant the
     * first unwired payload hid every other one, which is how two of them sat dead for a
     * whole feature: the screen simply never opened and nothing anywhere said why.</p>
     */
    private static <T> BiConsumer<T, IPayloadContext> unwired(String name) {
        return (payload, context) -> {
            if (WARNED_UNWIRED.add(name)) {
                Itemsmith.LOGGER.error(
                        "[Itemsmith] {} arrived with no client handler wired for it. "
                                + "This is a bug in PacketHandler.setClientHandlers.", name);
            }
        };
    }

    private static BiConsumer<OpenEditorPayload, IPayloadContext> clientOpenEditor =
            unwired("OpenEditorPayload");
    private static BiConsumer<EditResultPayload, IPayloadContext> clientEditResult =
            unwired("EditResultPayload");
    private static BiConsumer<OpenJournalPayload, IPayloadContext> clientOpenJournal =
            unwired("OpenJournalPayload");
    private static BiConsumer<LibraryPayloads.Open, IPayloadContext> clientOpenLibrary =
            unwired("LibraryPayloads.Open");
    private static BiConsumer<LibraryPayloads.Page, IPayloadContext> clientLibraryPage =
            unwired("LibraryPayloads.Page");
    private static BiConsumer<JournalPayloads.Page, IPayloadContext> clientJournalPage =
            unwired("JournalPage");
    private static BiConsumer<CustomModelPayload, IPayloadContext> clientCustomModel =
            unwired("CustomModelPayload");

    public static void setClientHandlers(
            BiConsumer<OpenEditorPayload, IPayloadContext> openEditor,
            BiConsumer<EditResultPayload, IPayloadContext> editResult,
            BiConsumer<OpenJournalPayload, IPayloadContext> openJournal,
            BiConsumer<LibraryPayloads.Open, IPayloadContext> openLibrary,
            BiConsumer<LibraryPayloads.Page, IPayloadContext> libraryPage,
            BiConsumer<JournalPayloads.Page, IPayloadContext> journalPage,
            BiConsumer<CustomModelPayload, IPayloadContext> customModel) {
        clientCustomModel = customModel;
        clientOpenEditor = openEditor;
        clientEditResult = editResult;
        clientOpenJournal = openJournal;
        clientOpenLibrary = openLibrary;
        clientLibraryPage = libraryPage;
        clientJournalPage = journalPage;
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(PacketHandler::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");

        registrar.playToClient(OpenEditorPayload.TYPE, OpenEditorPayload.STREAM_CODEC,
                (payload, context) -> clientOpenEditor.accept(payload, context));

        registrar.playToClient(EditResultPayload.TYPE, EditResultPayload.STREAM_CODEC,
                (payload, context) -> clientEditResult.accept(payload, context));

        registrar.playToServer(ApplyEditPayload.TYPE, ApplyEditPayload.STREAM_CODEC,
                ApplyEditHandler::handle);

        registrar.playToServer(JournalPayloads.Query.TYPE, JournalPayloads.Query.STREAM_CODEC,
                JournalHandler::handleQuery);

        registrar.playToServer(ModerationPayload.TYPE, ModerationPayload.STREAM_CODEC,
                ModerationHandler::handle);

        registrar.playToServer(TestAbilityPayload.TYPE, TestAbilityPayload.STREAM_CODEC,
                AbilityTestHandler::handle);

        registrar.playToServer(LibraryPayloads.Query.TYPE, LibraryPayloads.Query.STREAM_CODEC,
                LibraryHandler::handleQuery);
        registrar.playToServer(LibraryPayloads.Act.TYPE, LibraryPayloads.Act.STREAM_CODEC,
                LibraryHandler::handleAct);

        registrar.playToClient(LibraryPayloads.Open.TYPE, LibraryPayloads.Open.STREAM_CODEC,
                (payload, context) -> clientOpenLibrary.accept(payload, context));
        registrar.playToClient(LibraryPayloads.Page.TYPE, LibraryPayloads.Page.STREAM_CODEC,
                (payload, context) -> clientLibraryPage.accept(payload, context));

        registrar.playToClient(OpenJournalPayload.TYPE, OpenJournalPayload.STREAM_CODEC,
                (payload, context) -> clientOpenJournal.accept(payload, context));

        registrar.playToClient(CustomModelPayload.TYPE, CustomModelPayload.STREAM_CODEC,
                (payload, context) -> clientCustomModel.accept(payload, context));

        registrar.playToClient(JournalPayloads.Page.TYPE, JournalPayloads.Page.STREAM_CODEC,
                (payload, context) -> clientJournalPage.accept(payload, context));
    }
}
