package com.itemsmith.rule;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Enforces the standing rules: soulbinding, expiry and owner locking. */
public final class RuleHandlers {

    private RuleHandlers() {}

    /**
     * Items pulled out of death drops, waiting for the respawned player to claim them.
     *
     * <p>In memory only, and deliberately: the window between dying and respawning is
     * seconds. What matters is that the map is not simply dropped when the server stops --
     * the whole promise of a soulbound item is that it survives a death, and losing it to a
     * restart that happened to land in that window would break exactly the promise.</p>
     */
    private static final Map<UUID, List<ItemStack>> SOULBOUND_STASH = new HashMap<>();

    private static final int EXPIRY_SWEEP_TICKS = 20 * 30;
    private static int tickCounter;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onClone);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onRightClick);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onAttack);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onServerTick);
    }

    /**
     * Hands back anything still waiting, then forgets it.
     *
     * <p>Called as the server stops. Clearing the map outright would destroy items whose one
     * guarantee is that they come back.</p>
     */
    public static void returnStashed(net.minecraft.server.MinecraftServer server) {
        SOULBOUND_STASH.forEach((id, kept) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) return;

            for (ItemStack stack : kept) {
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
        });
        SOULBOUND_STASH.clear();
    }

    public static void clear() {
        SOULBOUND_STASH.clear();
    }

    // -- soulbound -----------------------------------------------------------

    private static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        List<ItemStack> kept = new ArrayList<>();
        event.getDrops().removeIf(itemEntity -> {
            ItemStack stack = itemEntity.getItem();
            if (!ItemRules.mayHaveRules(stack) || !ItemRules.soulbound(stack)) return false;

            kept.add(stack.copy());
            return true;
        });

        if (!kept.isEmpty()) SOULBOUND_STASH.put(player.getUUID(), kept);
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;

        List<ItemStack> kept = SOULBOUND_STASH.remove(event.getOriginal().getUUID());
        if (kept == null || kept.isEmpty()) return;

        Player player = event.getEntity();
        for (ItemStack stack : kept) {
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
    }

    // -- owner lock ----------------------------------------------------------

    private static void onRightClick(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide) return;
        if (denyIfNotOwner(event.getItemStack(), event.getEntity())) event.setCanceled(true);
    }

    private static void onAttack(AttackEntityEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (denyIfNotOwner(event.getEntity().getMainHandItem(), event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /**
     * Binds an unclaimed item to its first user, and refuses everyone else afterwards.
     *
     * @return true when the action must be cancelled
     */
    private static boolean denyIfNotOwner(ItemStack stack, Player player) {
        if (!ItemRules.mayHaveRules(stack) || !ItemRules.ownerLock(stack)) return false;

        String owner = ItemRules.owner(stack);
        if (owner.isEmpty()) {
            ItemRules.bindOwner(stack, player.getUUID());
            return false;
        }
        if (owner.equals(player.getUUID().toString())) return false;

        player.displayClientMessage(Component.translatable("itemsmith.rule.not_yours"), true);
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO,
                    SoundSource.PLAYERS, 0.6F, 1.0F);
        }
        return true;
    }

    // -- expiry --------------------------------------------------------------

    /**
     * Sweeps expired items out of online players' inventories.
     *
     * <p>Every thirty seconds rather than every tick: an expiry is configured in hours, so
     * half a minute of imprecision costs nothing and the scan stays off the tick loop.</p>
     */
    private static void onServerTick(ServerTickEvent.Post event) {
        if (++tickCounter < EXPIRY_SWEEP_TICKS) return;
        tickCounter = 0;

        long now = System.currentTimeMillis();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            var inventory = player.getInventory();

            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                if (!isExpired(inventory.getItem(slot), now)) continue;

                inventory.setItem(slot, ItemStack.EMPTY);
                player.sendSystemMessage(Component.translatable("itemsmith.rule.expired"));
            }
        }
    }

    private static boolean isExpired(ItemStack stack, long now) {
        if (!ItemRules.mayHaveRules(stack)) return false;

        int hours = ItemRules.expireHours(stack);
        if (hours <= 0) return false;

        CompoundTag stamp = ItemStamp.read(stack);
        if (stamp == null || !stamp.contains(ItemStamp.KEY_TIMESTAMP)) return false;

        return now - stamp.getLong(ItemStamp.KEY_TIMESTAMP) > hours * 3_600_000L;
    }
}
