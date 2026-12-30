package com.itemsmith;

import com.itemsmith.command.ItemsmithCommand;
import com.itemsmith.compat.luckperms.LuckPermsCompat;
import com.itemsmith.config.ItemsmithConfig;
import com.itemsmith.editor.EditSessionManager;
import com.itemsmith.log.EditJournal;
import com.itemsmith.moderation.ModerationHandler;
import com.itemsmith.moderation.RevocationRegistry;
import com.itemsmith.ability.AbilityHandlers;
import com.itemsmith.rule.RuleHandlers;
import com.itemsmith.network.PacketHandler;
import com.mojang.logging.LogUtils;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

@Mod(Itemsmith.MOD_ID)
public final class Itemsmith {

    public static final String MOD_ID = "itemsmith";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final EditSessionManager SESSIONS = new EditSessionManager();

    /** Sessions are purged on a slow cadence -- an expiry is measured in minutes. */
    private static final int PURGE_INTERVAL_TICKS = 20 * 30;
    private static int tickCounter;

    public Itemsmith(IEventBus modBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, ItemsmithConfig.SPEC);

        PacketHandler.register(modBus);
        com.itemsmith.visual.ItemsmithParticles.register(modBus);
        AbilityHandlers.register();
        RuleHandlers.register();
        ModerationHandler.register();

        NeoForge.EVENT_BUS.addListener(com.itemsmith.visual.model.ServerModels::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(Itemsmith::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(Itemsmith::onServerStarted);
        NeoForge.EVENT_BUS.addListener(Itemsmith::onServerStopped);
        NeoForge.EVENT_BUS.addListener(Itemsmith::onServerTick);
        NeoForge.EVENT_BUS.addListener(Itemsmith::onPlayerLoggedOut);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            // Reached by name rather than by import: touching the client class from here would
            // link Minecraft's client types, which do not exist in a dedicated server JVM.
            try {
                Class.forName("com.itemsmith.client.ItemsmithClient")
                        .getDeclaredMethod("init", IEventBus.class).invoke(null, modBus);
            } catch (ReflectiveOperationException e) {
                LOGGER.error("[Itemsmith] Failed to initialise client hooks", e);
            }
        }
    }

    public static EditSessionManager sessions() {
        return SESSIONS;
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        ItemsmithCommand.register(event.getDispatcher());
    }

    private static void onServerStarted(ServerStartedEvent event) {
        // Deferred to server start: LuckPerms only publishes its API once it has loaded.
        LuckPermsCompat.init();
        EditJournal.load(event.getServer());
        RevocationRegistry.load(event.getServer());
        com.itemsmith.moderation.DestructionLedger.load(event.getServer());
        com.itemsmith.library.ItemLibrary.load(event.getServer());
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        com.itemsmith.rule.RuleHandlers.returnStashed(event.getServer());

        EditJournal.save();
        EditJournal.clear();
        RevocationRegistry.save();
        RevocationRegistry.clear();
        com.itemsmith.moderation.DestructionLedger.save();
        com.itemsmith.moderation.DestructionLedger.clear();
        com.itemsmith.library.ItemLibrary.save();
        com.itemsmith.library.ItemLibrary.clear();
        ModerationHandler.clear();
        com.itemsmith.ability.AbilityTestHandler.clear();
        com.itemsmith.ability.AbilitySchedule.clear();
        SESSIONS.clear();
        RuleHandlers.clear();
        com.itemsmith.visual.model.ServerModels.clear();
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        if (++tickCounter < PURGE_INTERVAL_TICKS) return;
        tickCounter = 0;
        SESSIONS.purgeExpired();
        // Flushed on the same slow cadence: a crash should cost seconds of history, not a night.
        EditJournal.save();
        RevocationRegistry.save();
        com.itemsmith.moderation.DestructionLedger.save();
        com.itemsmith.library.ItemLibrary.save();
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.close(event.getEntity().getUUID());
    }
}
