package com.itemsmith.ability;

import com.itemsmith.rule.ItemRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;

/**
 * Turns game events into ability triggers.
 *
 * <p>Every listener does the same three things: reject cheaply, find the abilities bound to
 * this trigger, hand each to {@link AbilityRunner}. No listener knows what an ability does --
 * which is why adding an action never means touching this file.</p>
 */
public final class AbilityHandlers {

    private AbilityHandlers() {}

    /** Held abilities are paced by their own cooldown; this is just how often we look. */
    private static final int HELD_INTERVAL_TICKS = 10;
    private static int heldCounter;

    /** Guards against a mining ability that breaks blocks re-entering its own trigger. */
    private static boolean mining;

    public static void register() {
        // Below the rule handlers on purpose: an owner-locked item that has just refused a
        // stranger must not then fire its abilities for them, and listener order is the only
        // thing that decides which of the two runs first.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW,
                AbilityHandlers::onAttack);
        NeoForge.EVENT_BUS.addListener(AbilityHandlers::onHurt);
        // Before onKill and everyone else who counts deaths: this one may not happen.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH,
                AbilityHandlers::onDying);
        NeoForge.EVENT_BUS.addListener(AbilityRunner::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(AbilityHandlers::onKill);
        NeoForge.EVENT_BUS.addListener(AbilityHandlers::onMine);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW,
                AbilityHandlers::onUse);
        NeoForge.EVENT_BUS.addListener(AbilityHandlers::onServerTick);
    }

    private static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || event.isCanceled()) return;

        fire(player, player.getMainHandItem(), Trigger.ON_HIT,
                AbilityRunner.Origin.of(event.getTarget()));
    }

    /**
     * Runs before mitigation, so an ability can shield its holder from the blow.
     *
     * <p>Every worn and held slot is checked, not just the main hand: a last-stand charm
     * belongs in a pocket, not in your sword arm.</p>
     */
    private static void onHurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        for (ItemStack stack : player.getAllSlots()) {
            if (!usable(stack, player)) continue;

            for (AbilityStorage.Slotted slotted : AbilityStorage.forTrigger(stack, Trigger.ON_HURT)) {
                Ability ability = slotted.ability();

                // Kept for the blow that kills, in onDying.
                if (savesFromDeath(ability)) continue;

                AbilityRunner.run(player.serverLevel(), player, stack, ability,
                        AbilityRunner.Origin.of(event.getSource().getEntity()), slotted.slot());
            }
        }
    }

    /**
     * Judged on the death itself: only then are armour, shields, absorption and a totem all
     * accounted for. The void and /kill still kill, as they do through a totem.
     */
    private static void onDying(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;

        for (ItemStack stack : player.getAllSlots()) {
            if (!usable(stack, player)) continue;

            for (AbilityStorage.Slotted slotted : AbilityStorage.forTrigger(stack, Trigger.ON_HURT)) {
                if (!savesFromDeath(slotted.ability())) continue;

                if (AbilityRunner.run(player.serverLevel(), player, stack, slotted.ability(),
                        AbilityRunner.Origin.of(event.getSource().getEntity()), slotted.slot())) {
                    event.setCanceled(true);
                    if (player.getHealth() <= 0) player.setHealth(1.0F);
                    return;
                }
            }
        }
    }

    private static boolean usable(ItemStack stack, Player player) {
        return AbilityStorage.mayHaveAbilities(stack)
                && !ItemRules.isStranger(stack, player.getUUID());
    }

    private static boolean savesFromDeath(Ability ability) {
        for (ActionStep step : ability.actions()) {
            if (step.action() == Action.CHEAT_DEATH) return true;
        }
        return false;
    }

    private static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof Player killer)) return;

        fire(killer, killer.getMainHandItem(), Trigger.ON_KILL,
                AbilityRunner.Origin.of(event.getEntity()));
    }

    private static void onMine(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (!(event.getLevel() instanceof ServerLevel) || event.isCanceled()) return;
        if (mining || AbilityRunner.isShattering()) return;

        // A shatter ability breaks blocks, which fires this event again for each of them.
        // The guard is what stops one swing from consuming the whole chunk.
        mining = true;
        try {
            fire(player, player.getMainHandItem(), Trigger.ON_MINE,
                    AbilityRunner.Origin.of(event.getPos(), event.getState()));
        } finally {
            mining = false;
        }
    }

    private static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide || event.isCanceled()) return;

        Player player = event.getEntity();
        Trigger trigger = player.isShiftKeyDown() ? Trigger.SNEAK_USE : Trigger.USE;

        if (fire(player, event.getItemStack(), trigger, AbilityRunner.Origin.none())) {
            event.setCanceled(true);
        }
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        // Every tick, unlike the held sweep below: a delayed step asked for a moment, and
        // rounding it to the nearest half-second would make timed effects feel loose.
        AbilitySchedule.tick();

        if (++heldCounter < HELD_INTERVAL_TICKS) return;
        heldCounter = 0;

        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            fire(player, player.getMainHandItem(), Trigger.WHILE_HELD, AbilityRunner.Origin.none());
        }
    }

    /**
     * Runs every ability bound to a trigger.
     *
     * @return true when at least one ability fired
     */
    private static boolean fire(Player player, ItemStack stack, Trigger trigger,
                                AbilityRunner.Origin origin) {
        if (!usable(stack, player)) return false;
        if (!(player.level() instanceof ServerLevel level)) return false;

        List<AbilityStorage.Slotted> abilities = AbilityStorage.forTrigger(stack, trigger);
        if (abilities.isEmpty()) return false;

        boolean any = false;
        for (AbilityStorage.Slotted slotted : abilities) {
            any |= AbilityRunner.run(level, player, stack, slotted.ability(), origin,
                    slotted.slot());
        }
        return any;
    }
}
