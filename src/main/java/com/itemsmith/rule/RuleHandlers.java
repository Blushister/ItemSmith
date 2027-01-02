package com.itemsmith.rule;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Enforces the standing rules: soulbinding, expiry and owner locking. */
public final class RuleHandlers {

    private RuleHandlers() {}

    /**
     * Where a dead player's soulbound items wait for the respawn. Saved with the player, so
     * that quitting on the death screen or a server restart does not lose them.
     */
    private static final String KEY_STASH = "itemsmith_soulbound";

    private static final int EXPIRY_SWEEP_TICKS = 20 * 30;
    private static int tickCounter;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onLivingDrops);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> returnStash(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> returnStash(event));
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onRightClick);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onUseOnBlock);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onBreak);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onAttack);
        NeoForge.EVENT_BUS.addListener(RuleHandlers::onServerTick);
    }

    // -- soulbound -----------------------------------------------------------

    private static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        ListTag stash = persisted.getList(KEY_STASH, Tag.TAG_COMPOUND);

        event.getDrops().removeIf(itemEntity -> {
            ItemStack stack = itemEntity.getItem();
            if (!ItemRules.mayHaveRules(stack) || !ItemRules.soulbound(stack)) return false;

            try {
                stash.add(stack.save(player.registryAccess()));
                return true;
            } catch (RuntimeException e) {
                // On the ground is better than nowhere.
                return false;
            }
        });

        if (stash.isEmpty()) return;
        persisted.put(KEY_STASH, stash);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void returnStash(PlayerEvent event) {
        Player player = event.getEntity();
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!player.isAlive() || !persisted.contains(KEY_STASH)) return;

        ListTag stash = persisted.getList(KEY_STASH, Tag.TAG_COMPOUND);
        persisted.remove(KEY_STASH);
        for (Tag saved : stash) {
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), (CompoundTag) saved);
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
    }

    // -- owner lock ----------------------------------------------------------

    private static void onRightClick(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide) return;
        if (denyIfNotOwner(event.getItemStack(), event.getEntity())) event.setCanceled(true);
    }

    /** The block still answers: a stranger may open a chest with the item in hand. */
    private static void onUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        if (ItemRules.isStranger(event.getItemStack(), event.getEntity().getUUID())) {
            event.setUseItem(TriState.FALSE);
        }
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (ItemRules.isStranger(player.getMainHandItem(), player.getUUID())) {
            refuse(player);
            event.setCanceled(true);
        }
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

        refuse(player);
        return true;
    }

    private static void refuse(Player player) {
        player.displayClientMessage(Component.translatable("itemsmith.rule.not_yours"), true);
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO,
                    SoundSource.PLAYERS, 0.6F, 1.0F);
        }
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
