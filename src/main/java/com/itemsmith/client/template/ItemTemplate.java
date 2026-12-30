package com.itemsmith.client.template;

import com.itemsmith.ability.Ability;
import com.itemsmith.ability.Action;
import com.itemsmith.ability.ActionStep;
import com.itemsmith.ability.Shape;
import com.itemsmith.ability.Trigger;
import com.itemsmith.ability.Tuning;
import com.itemsmith.client.state.EditorState;
import com.itemsmith.visual.Aura;
import com.itemsmith.visual.AuraPattern;
import com.itemsmith.visual.AuraSound;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.ItemSkin;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;
import java.util.function.Consumer;

/**
 * A finished item, ready to be adjusted.
 *
 * <p>Composing a good ability takes knowing what the grammar can do; handing an event host a
 * blank editor and a list of fifty actions is handing them homework. A template is a working
 * answer they can start from and then bend -- which is a different thing from a preset,
 * because nothing about it is locked once applied.</p>
 *
 * <p>Each one below uses the whole instrument: a shape that is not a vanilla item, an aura
 * with a voice, a tooltip that says where it came from, and abilities that lean on the parts
 * of the grammar a command block cannot express -- a delay, an echo, a wind-up, a stasis. An
 * "explosive sword" is what a datapack makes; these are meant to be what a datapack cannot.</p>
 *
 * <p>Client-side, and deliberately so: applying one only fills in the editor. What reaches
 * the server is an ordinary edit, checked against the same permissions and caps as any other.
 * A template can therefore never grant something its author was not allowed to make by
 * hand.</p>
 *
 * @param id     stable name, used for the translation keys
 * @param icon   registry id of the item shown beside it in the gallery
 * @param apply  fills the editor state in
 */
@OnlyIn(Dist.CLIENT)
public record ItemTemplate(String id, String icon, Consumer<EditorState> apply) {

    public String labelKey() {
        return "itemsmith.template." + id;
    }

    public String descriptionKey() {
        return "itemsmith.template." + id + ".desc";
    }

    // -- the gallery ---------------------------------------------------------

    public static final List<ItemTemplate> ALL = List.of(

            // A dagger that drinks. Each hit takes health for the wielder and a moment later
            // takes a little more -- the echo is what makes it feel like a bite that lingers.
            new ItemTemplate("void_fang", "minecraft:iron_sword", state -> {
                state.skin(ItemSkin.RONCE);
                state.abilities().add(ability(Trigger.ON_HIT, Shape.TARGET,
                        List.of(step(Action.SIPHON, 3, 0, ""),
                                step(Action.BREW, 1, 3, "minecraft:darkness"),
                                step(Action.ECHO, 1, 1, "")),
                        Tuning.COOLDOWN, 2.0D));
                aura(state, "itemsmith:wisp", AuraPattern.TRAIL, 4, 0.7D, 1.0D, 0x8A3FD1,
                        AuraSound.WHISPER);
                label(state, ItemLabel.Theme.ARCANE, 0x8A3FD1, "Il a soif.");
            }),

            // A hammer that owns the weather around it: everything is dragged in, the ground
            // rings outward, and one strike in three calls the sky down.
            new ItemTemplate("storm_maul", "minecraft:mace", state -> {
                state.skin(ItemSkin.FULGUR);
                state.abilities().add(ability(Trigger.ON_HIT, Shape.BLAST,
                        List.of(step(Action.VORTEX, 1.5, 0, ""),
                                step(Action.SHOCKWAVE, 3, 6, "itemsmith:bolt#ffe27a"),
                                step(Action.SMITE, 0, 0, "")),
                        Tuning.RADIUS, 3.0D, Tuning.CHANCE, 0.35D, Tuning.COOLDOWN, 4.0D));
                aura(state, "itemsmith:bolt", AuraPattern.ORBIT, 4, 0.8D, 1.6D, 0xFFE27A,
                        AuraSound.HUM, AuraSound.CRACKLE);
                label(state, ItemLabel.Theme.RELIC, 0xFFE27A, "Le tonnerre suit celui qui le porte.");
            }),

            // An axe that harvests: kills feed the wielder and shelter whoever stands near,
            // and every hit takes a share of the target's life rather than a fixed number.
            new ItemTemplate("autumn_reaper", "minecraft:iron_axe", state -> {
                state.skin(ItemSkin.VESPER);
                state.abilities().add(ability(Trigger.ON_HIT, Shape.TARGET,
                        List.of(step(Action.RUIN, 8, 0, ""))));
                state.abilities().add(ability(Trigger.ON_KILL, Shape.AURA,
                        List.of(step(Action.HEAL, 4, 0, ""),
                                step(Action.WARD, 6, 15, "")),
                        Tuning.RADIUS, 4.0D));
                aura(state, "itemsmith:shard", AuraPattern.RIBBON, 5, 0.8D, 0.8D, 0xE0A526,
                        AuraSound.RESONANCE);
                label(state, ItemLabel.Theme.FRAMED, 0xE0A526, "Ce qui tombe nourrit la terre.");
            }),

            // A spear with a wind-up: half a second of gathering light, then a line drawn
            // to whatever is looked at, which burns.
            new ItemTemplate("dawn_lance", "minecraft:trident", state -> {
                state.skin(ItemSkin.COMETE);
                state.abilities().add(ability(Trigger.USE, Shape.BEAM,
                        List.of(step(Action.TRACE, 0, 4, "itemsmith:spark#fff6d0"),
                                step(Action.DAMAGE, 5, 0, ""),
                                step(Action.IGNITE, 0, 3, ""),
                                step(Action.PILLAR, 1, 8, "itemsmith:ember#ffd27a")),
                        Tuning.RADIUS, 12.0D, Tuning.WINDUP, 10.0D, Tuning.COOLDOWN, 3.0D));
                aura(state, "itemsmith:spark", AuraPattern.COMET, 4, 0.9D, 1.3D, 0xFFF6D0,
                        AuraSound.SPARKLE);
                label(state, ItemLabel.Theme.RELIC, 0xFFD27A, "Elle pointe toujours vers le matin.");
            }),

            // A sword that stops time for the one it touches, waits a beat, and finishes
            // anything that was already close to the end.
            new ItemTemplate("silent_edge", "minecraft:netherite_sword", state -> {
                state.skin(ItemSkin.SILLAGE);
                state.abilities().add(ability(Trigger.ON_HIT, Shape.TARGET,
                        List.of(step(Action.STASIS, 0, 2, ""),
                                step(Action.DELAY, 0, 1, ""),
                                step(Action.EXECUTE, 25, 0, "")),
                        Tuning.COOLDOWN, 6.0D));
                aura(state, "itemsmith:sigil", AuraPattern.TORNADO, 5, 0.7D, 0.6D, 0x1E2434,
                        AuraSound.RESONANCE);
                label(state, ItemLabel.Theme.ARCANE, 0x7E8794, "Personne ne l'entend venir.");
            }),

            // A sceptre for the host who wants a stage: a rune written into the ground that
            // shrinks whoever stands in it, and a dome of light on demand.
            new ItemTemplate("eclipse_sceptre", "minecraft:blaze_rod", state -> {
                state.abilities().add(ability(Trigger.SNEAK_USE, Shape.ORB,
                        List.of(step(Action.RUNE, 2.5, 10, "itemsmith:glyph#9b4dff"),
                                step(Action.RESIZE, -0.5, 6, ""),
                                step(Action.IMPLODE, 3, 6, "itemsmith:glyph#9b4dff")),
                        Tuning.RADIUS, 6.0D, Tuning.COOLDOWN, 8.0D));
                state.abilities().add(ability(Trigger.USE, Shape.HOLDER,
                        List.of(step(Action.DOME, 4, 8, "itemsmith:mote#d9a6ff")),
                        Tuning.COOLDOWN, 2.0D));
                aura(state, "itemsmith:glyph", AuraPattern.CONSTELLATION, 6, 0.9D, 0.5D, 0x9B4DFF,
                        AuraSound.HUM, AuraSound.CHIME);
                label(state, ItemLabel.Theme.RELIC, 0x9B4DFF, "Ce qu'il éclaire, il le décide.");
            }),

            // A wand for mischief: swap places with whatever is looked at, or, sneaking, try
            // to take what they are holding.
            new ItemTemplate("trickster_wand", "minecraft:stick", state -> {
                state.abilities().add(ability(Trigger.USE, Shape.BEAM,
                        List.of(step(Action.TRADE_PLACES, 0, 0, ""),
                                step(Action.SPARK, 20, 0, "itemsmith:star#a9ecff")),
                        Tuning.RADIUS, 10.0D, Tuning.COOLDOWN, 5.0D));
                state.abilities().add(ability(Trigger.SNEAK_USE, Shape.BEAM,
                        List.of(step(Action.PLUNDER, 0, 0, "")),
                        Tuning.RADIUS, 4.0D, Tuning.CHANCE, 0.5D, Tuning.COOLDOWN, 10.0D));
                aura(state, "itemsmith:star", AuraPattern.COMET, 3, 0.6D, 1.8D, 0xA9ECFF,
                        AuraSound.CHIME);
                label(state, ItemLabel.Theme.PLAIN, 0xA9ECFF, "Ne le prêtez à personne.");
            }),

            // A key that opens the air: a short blink, with a ring left where you stood.
            new ItemTemplate("passage_key", "minecraft:tripwire_hook", state -> {
                state.abilities().add(ability(Trigger.USE, Shape.HOLDER,
                        List.of(step(Action.SPARK, 24, 0, "itemsmith:ring#ffe27a"),
                                step(Action.BLINK, 10, 0, ""),
                                step(Action.CHIME, 0, 0, "minecraft:entity.enderman.teleport")),
                        Tuning.COOLDOWN, 8.0D));
                aura(state, "itemsmith:ring", AuraPattern.RUNES, 6, 0.7D, 1.0D, 0xFFE27A,
                        AuraSound.SPARKLE);
                label(state, ItemLabel.Theme.FRAMED, 0xFFE27A, "Toute porte est une suggestion.");
            }),

            // An orb that refuses to let its bearer die: once, at the last moment, it takes
            // the blow, throws up a shield, and pulses.
            new ItemTemplate("storm_heart", "minecraft:heart_of_the_sea", state -> {
                state.abilities().add(ability(Trigger.ON_HURT, Shape.HOLDER,
                        List.of(step(Action.CHEAT_DEATH, 6, 0, ""),
                                step(Action.WARD, 8, 10, ""),
                                step(Action.SHOCKWAVE, 4, 8, "itemsmith:hex#d9a6ff")),
                        Tuning.COOLDOWN, 120.0D));
                aura(state, "itemsmith:hex", AuraPattern.HEARTBEAT, 4, 0.8D, 1.0D, 0xD9A6FF,
                        AuraSound.HEARTBEAT);
                label(state, ItemLabel.Theme.RELIC, 0xD9A6FF, "Il bat pour deux.");
            }),

            // A lantern that tends the people around it: sneaking, it cleanses and heals a
            // circle and marks everyone in it, so the group can find each other in the dark.
            new ItemTemplate("soul_lantern", "minecraft:lantern", state -> {
                state.abilities().add(ability(Trigger.SNEAK_USE, Shape.AURA,
                        List.of(step(Action.CLEANSE, 0, 0, ""),
                                step(Action.HEAL, 3, 0, ""),
                                step(Action.MARK, 0, 12, ""),
                                step(Action.DOME, 6, 8, "itemsmith:ember#ffd27a")),
                        Tuning.RADIUS, 6.0D, Tuning.COOLDOWN, 20.0D));
                aura(state, "itemsmith:ember", AuraPattern.MOTES, 5, 0.6D, 0.7D, 0xFFD27A,
                        AuraSound.CRACKLE);
                label(state, ItemLabel.Theme.ARCANE, 0xFFD27A, "Elle ne s'éteint pas.");
            }),

            // The trophy: no tricks, all ceremony. Bound to its winner, and it says so.
            new ItemTemplate("champion_trophy", "minecraft:gold_block", state -> {
                state.skin(ItemSkin.TROPHY);
                state.soulbound(true);
                aura(state, "itemsmith:star", AuraPattern.HALO, 6, 0.7D, 0.6D, 0xFFE27A,
                        AuraSound.SPARKLE);
                ItemLabel label = label(state, ItemLabel.Theme.RELIC, 0xFFE27A, "Remporté, pas reçu.");
                label.showOrigin(true);
                label.frame(true);
            }),

            // A refund. Nothing showy: a mark so the item is recognisable months later, by
            // someone who was not there. The one template that should look like nothing.
            new ItemTemplate("refund", "minecraft:paper", state -> {
                state.soulbound(true);
                ItemLabel label = state.labelOrNew();
                label.theme(ItemLabel.Theme.PLAIN);
                label.showOrigin(true);
                label.showAbilities(false);
            }));

    // -- construction helpers ------------------------------------------------

    private static ActionStep step(Action action, double power, int duration, String argument) {
        return new ActionStep(action, power, duration, argument);
    }

    /** Builds an ability, with tunings passed as alternating tuning/value pairs. */
    private static Ability ability(Trigger trigger, Shape shape, List<ActionStep> steps,
                                   Object... tunings) {
        Ability ability = Ability.blank();
        ability.trigger(trigger);
        ability.shape(shape);

        ability.actions().clear();
        ability.actions().addAll(steps);

        for (int i = 0; i + 1 < tunings.length; i += 2) {
            ability.tuning((Tuning) tunings[i], (Double) tunings[i + 1]);
        }
        return ability;
    }

    private static Aura aura(EditorState state, String particle, AuraPattern pattern,
                             int density, double radius, double speed, int colour,
                             AuraSound... voices) {
        Aura aura = state.auraOrNew();
        aura.shareAll();
        aura.particle(particle);
        aura.pattern(pattern);
        aura.density(density);
        aura.radius(radius);
        aura.speed(speed);
        aura.color(colour);
        for (AuraSound voice : voices) aura.sound(voice, true);
        return aura;
    }

    /** A themed tooltip with one line of flavour; the accent doubles as the window border. */
    private static ItemLabel label(EditorState state, ItemLabel.Theme theme, int accent,
                                   String line) {
        ItemLabel label = state.labelOrNew();
        label.theme(theme);
        label.color(accent);
        label.border(accent);
        if (!label.lines().contains(line)) label.lines().add(line);
        return label;
    }
}
