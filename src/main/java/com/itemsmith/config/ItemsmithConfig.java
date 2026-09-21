package com.itemsmith.config;

import com.itemsmith.compat.TooltipHost;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Common config. Holds the guard rails an operator may want to tighten without
 * recompiling: numeric ceilings, the op level used when LuckPerms is absent, and how long
 * an unfinished edit stays open.
 */
public final class ItemsmithConfig {

    public static final ModConfigSpec SPEC;
    public static final ItemsmithConfig INSTANCE;

    static {
        Pair<ItemsmithConfig, ModConfigSpec> pair =
                new ModConfigSpec.Builder().configure(ItemsmithConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    public final ModConfigSpec.IntValue fallbackOpLevel;
    public final ModConfigSpec.IntValue sessionTimeoutSeconds;
    public final ModConfigSpec.DoubleValue maxAttributeAmount;
    public final ModConfigSpec.IntValue maxEnchantmentLevel;
    public final ModConfigSpec.IntValue maxDurability;
    public final ModConfigSpec.BooleanValue auditLogEnabled;

    public final ModConfigSpec.BooleanValue libraryEnabled;
    public final ModConfigSpec.BooleanValue handoutLogEnabled;
    public final ModConfigSpec.BooleanValue abilitiesEnabled;
    public final ModConfigSpec.BooleanValue aurasEnabled;
    public final ModConfigSpec.BooleanValue tooltipsEnabled;
    public final ModConfigSpec.BooleanValue auraSoundsEnabled;
    public final ModConfigSpec.BooleanValue apotheosisEnabled;
    public final ModConfigSpec.EnumValue<TooltipHost.Preference> tooltipHost;

    private ItemsmithConfig(ModConfigSpec.Builder builder) {
        builder.comment("Itemsmith -- server-side guard rails.").push("permissions");

        fallbackOpLevel = builder
                .comment("Op level required when LuckPerms is absent or the node is undefined.",
                        "Applies to every itemsmith.* node.")
                .defineInRange("fallbackOpLevel", 2, 0, 4);

        builder.pop().push("limits");

        maxAttributeAmount = builder
                .comment("Highest absolute value allowed for a single attribute modifier.",
                        "An edit exceeding this is rejected as a whole.")
                .defineInRange("maxAttributeAmount", 100.0D, 0.0D, Double.MAX_VALUE);

        maxEnchantmentLevel = builder
                .comment("Highest enchantment level an editor may apply.")
                .defineInRange("maxEnchantmentLevel", 255, 1, 32767);

        maxDurability = builder
                .comment("Highest max_damage value an editor may apply.")
                .defineInRange("maxDurability", 65535, 1, Integer.MAX_VALUE);

        builder.pop().push("session");

        sessionTimeoutSeconds = builder
                .comment("An editor session left unapplied for this long is discarded.",
                        "The screen then refuses to apply and asks the staff member to reopen it.")
                .defineInRange("sessionTimeoutSeconds", 600, 30, 3600);

        builder.pop().push("features");

        // Each subsystem can be switched off outright. A server that wants the editor and
        // nothing else should not have to live with the rest of it, and a feature that cannot
        // be turned off is a feature an operator has to accept on faith.
        libraryEnabled = builder
                .comment("The library of saved items, and handing them out.")
                .define("library", true);

        handoutLogEnabled = builder
                .comment("Write a journal entry every time a copy is handed to somebody.")
                .define("handoutLog", true);

        abilitiesEnabled = builder
                .comment("Whether abilities on items fire at all.",
                        "Off makes every existing ability inert without editing any item.")
                .define("abilities", true);

        aurasEnabled = builder
                .comment("Whether item auras are drawn. Client-side; costs the server nothing.")
                .define("auras", true);

        tooltipsEnabled = builder
                .comment("Whether Itemsmith adds its own lines to item tooltips.")
                .define("tooltips", true);

        auraSoundsEnabled = builder
                .comment("Whether aura sound layers play. Client-side; costs the server nothing.")
                .define("auraSounds", true);

        apotheosisEnabled = builder
                .comment("Whether the editor may set Apotheosis rarity, sockets and affixes.",
                        "Has no effect unless Apotheosis is installed. Off hides the tab",
                        "outright, which is the honest answer on a server that has balanced",
                        "its loot around Apotheosis generating those numbers itself.")
                .define("apotheosis", true);

        tooltipHost = builder
                .comment("Which mod draws the window around an Itemsmith tooltip, for items",
                        "that do not choose one themselves. Each item can override this in",
                        "the editor's Tooltip tab.",
                        "ITEMSMITH is Itemsmith's own panel and its presets.",
                        "AUTO hands every such item to whichever tooltip mod is installed:",
                        "Simply Tooltips if present, then Legendary Tooltips.",
                        "Naming a mod that is not installed falls back to AUTO rather than",
                        "leaving items with no tooltip at all.")
                .defineEnum("tooltipHost", TooltipHost.Preference.ITEMSMITH);

        builder.pop().push("audit");

        auditLogEnabled = builder
                .comment("Write every applied edit and every refusal to the server log.")
                .define("auditLogEnabled", true);

        builder.pop();
    }
}
