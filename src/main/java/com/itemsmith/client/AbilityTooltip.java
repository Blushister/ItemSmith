package com.itemsmith.client;

import com.itemsmith.ability.Ability;
import com.itemsmith.ability.AbilityPhrase;
import com.itemsmith.ability.AbilityStorage;
import com.itemsmith.ability.ItemRuntime;
import com.itemsmith.ability.Tuning;
import com.itemsmith.rule.ItemRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows an item's abilities, their live cooldowns and its standing rules.
 *
 * <p>Without this the whole system is invisible: two identical-looking swords, one of which
 * explodes. Cooldowns are read straight off the stack, which the server already syncs, so
 * the numbers tick down in the tooltip without a single extra packet.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class AbilityTooltip {

    private AbilityTooltip() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(AbilityTooltip::onTooltip);
    }

    private static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!AbilityStorage.mayHaveAbilities(stack)) return;
        if (!com.itemsmith.config.ItemsmithConfig.INSTANCE.tooltipsEnabled.get()) return;

        List<Component> lines = event.getToolTip();

        // What the item says about itself comes first: provenance is context for the rest.
        com.itemsmith.visual.ItemLabel label = com.itemsmith.visual.LabelStorage.read(stack);
        List<Component> spoken = LabelTooltip.lines(stack, label);
        if (!spoken.isEmpty()) {
            lines.add(Component.empty());
            lines.addAll(spoken);
        }

        List<Ability> abilities = AbilityStorage.read(stack);

        // A label can switch the ability list off without switching the abilities off: a
        // trophy may be meant to keep its trick a surprise.
        if (!abilities.isEmpty() && (label == null || label.showAbilities())) {
            lines.add(Component.empty());
            lines.add(Component.translatable("itemsmith.tooltip.abilities")
                    .withStyle(ChatFormatting.GOLD));

            long now = System.currentTimeMillis();
            for (int i = 0; i < abilities.size(); i++) {
                describe(stack, abilities.get(i), i, now, lines);
            }
        }

        appendRules(stack, lines);
    }

    /**
     * Two lines per ability: what it does, then how it is tuned.
     *
     * <p>The same wording as the editor, on purpose. Reading one sentence in the composer and
     * a different one in the tooltip is how a staff member ends up unsure which is true.</p>
     */
    private static void describe(ItemStack stack, Ability ability, int slot, long now,
                                 List<Component> lines) {
        lines.add(Component.literal(" ")
                .append(Component.translatable(ability.trigger().translationKey())
                        .withStyle(ChatFormatting.GRAY))
                .append(Component.literal(" → ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(AbilityPhrase.actions(ability))
                        .withStyle(ChatFormatting.YELLOW)));

        List<String> badges = new ArrayList<>(AbilityPhrase.badges(ability));

        int cooldown = (int) ability.tuning(Tuning.COOLDOWN);
        if (cooldown > 0) {
            int remaining = ItemRuntime.remainingSeconds(stack, "ability_" + slot, now);
            if (remaining > 0) {
                lines.add(Component.literal("   " + String.join(" · ", badges))
                        .withStyle(ChatFormatting.DARK_GRAY)
                        .append(Component.literal("  " + remaining + "s")
                                .withStyle(ChatFormatting.RED)));
                return;
            }
            badges.add(Component.translatable("itemsmith.tooltip.ready").getString());
        }

        if (!badges.isEmpty()) {
            lines.add(Component.literal("   " + String.join(" · ", badges))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static void appendRules(ItemStack stack, List<Component> lines) {
        if (!ItemRules.mayHaveRules(stack)) return;

        boolean soulbound = ItemRules.soulbound(stack);
        boolean ownerLock = ItemRules.ownerLock(stack);
        int expire = ItemRules.expireHours(stack);
        if (!soulbound && !ownerLock && expire <= 0) return;

        lines.add(Component.empty());

        if (soulbound) {
            lines.add(Component.translatable("itemsmith.rule.soulbound.tooltip")
                    .withStyle(ChatFormatting.AQUA));
        }
        if (ownerLock) {
            lines.add(Component.translatable("itemsmith.rule.owner_lock.tooltip")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (expire > 0) {
            lines.add(Component.translatable("itemsmith.rule.expire.tooltip", expire)
                    .withStyle(ChatFormatting.DARK_RED));
        }
    }
}
