package com.itemsmith.compat.apotheosis;

import com.itemsmith.Itemsmith;
import com.itemsmith.compat.Reflect;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lets Itemsmith speak to Apotheosis without depending on it.
 *
 * <p>Almost none of this is reflection, which is the point. Apotheosis keeps an item's rarity,
 * sockets and affixes in ordinary data components, and a data component can be found in the
 * game's own registry by its id and read or written through its own codec. So the parts that
 * matter -- reading what an item already has, and writing what a staff member chose -- go
 * through Minecraft's API and work on any version of Apotheosis whose components still carry
 * those ids.</p>
 *
 * <p>Reflection is used for one thing only: listing what exists. Which rarities and affixes a
 * pack has loaded lives in Apotheosis' own reload registries and is nowhere in the game's. A
 * failure there costs the editor its dropdowns, never its ability to apply an edit.</p>
 */
public final class ApotheosisCompat {

    private ApotheosisCompat() {}

    public static final String MOD_ID = "apotheosis";

    private static final String AFFIX_REGISTRY = "dev.shadowsoffire.apotheosis.affix.AffixRegistry";
    private static final String RARITY_REGISTRY = "dev.shadowsoffire.apotheosis.loot.RarityRegistry";
    private static final String DYNAMIC_REGISTRY = "dev.shadowsoffire.placebo.reload.DynamicRegistry";
    private static final String LOOT_RARITY = "dev.shadowsoffire.apotheosis.loot.LootRarity";

    /** Cached, because the editor asks on every keystroke and the answer cannot change. */
    private static Boolean present;

    private static List<String> rarityIds;
    private static List<String> affixIds;

    /**
     * Whether Apotheosis is installed and still keeps its data where Itemsmith expects.
     *
     * <p>Both halves matter. The mod being loaded is not enough: if a future version renames
     * its components, every lookup here returns nothing and the right answer is to hide the
     * whole feature rather than to offer a tab that silently does nothing.</p>
     */
    public static boolean available() {
        if (present != null) return present;

        boolean loaded = Reflect.modPresent(MOD_ID);
        present = loaded && component("rarity") != null && component("affixes") != null;

        if (loaded && !present) {
            Itemsmith.LOGGER.warn("[Itemsmith] Apotheosis is installed but its item components "
                    + "are not where Itemsmith expects them. Apotheosis editing is off.");
        }
        return present;
    }

    /** One of Apotheosis' item components, or null when this build does not have it. */
    private static DataComponentType<?> component(String path) {
        return BuiltInRegistries.DATA_COMPONENT_TYPE.get(
                ResourceLocation.fromNamespaceAndPath(MOD_ID, path));
    }

    /** The components Itemsmith writes, for the permission policy to charge to a node. */
    public static List<DataComponentType<?>> editedComponents() {
        List<DataComponentType<?>> types = new ArrayList<>(3);
        for (String path : List.of("rarity", "sockets", "affixes")) {
            DataComponentType<?> type = component(path);
            if (type != null) types.add(type);
        }
        return types;
    }

    // -- reading --------------------------------------------------------------

    /** What Apotheosis currently says about this stack, in Itemsmith's own terms. */
    public static ApotheosisGear read(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !available()) return ApotheosisGear.NONE;

        String rarity = "";
        Tag rarityTag = encoded(stack, "rarity");
        if (rarityTag instanceof StringTag text) rarity = text.getAsString();

        int sockets = -1;
        Tag socketTag = encoded(stack, "sockets");
        if (socketTag instanceof NumericTag number) sockets = number.getAsInt();

        Map<String, Float> affixes = new LinkedHashMap<>();
        if (encoded(stack, "affixes") instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys()) {
                if (compound.get(key) instanceof NumericTag level) {
                    affixes.put(key, level.getAsFloat());
                }
            }
        }

        return new ApotheosisGear(rarity, sockets, affixes);
    }

    /**
     * A component's value, run back through its own codec into plain NBT.
     *
     * <p>Going through the codec rather than reading the value directly is what keeps this
     * free of Apotheosis' classes: an affix map comes back as a compound of ids to numbers
     * whatever the objects behind it are.</p>
     */
    private static Tag encoded(ItemStack stack, String path) {
        DataComponentType<?> type = component(path);
        if (type == null) return null;

        Object value = stack.get(type);
        if (value == null) return null;

        Codec<?> codec = type.codec();
        if (codec == null) return null;

        @SuppressWarnings("unchecked")
        Codec<Object> raw = (Codec<Object>) codec;
        return raw.encodeStart(NbtOps.INSTANCE, value).result().orElse(null);
    }

    // -- writing --------------------------------------------------------------

    /**
     * Writes the gear onto the stack, in place.
     *
     * <p>The gear is a complete description of what the item should say, not a list of
     * changes: it was read from the item in the first place, so an empty rarity means the item
     * has none and the component is removed. Anything else would make taking an affix off
     * impossible, and an editor that can only ever add is not an editor.</p>
     *
     * @return true when everything asked for was written
     */
    public static boolean apply(ItemStack stack, ApotheosisGear gear) {
        if (stack == null || stack.isEmpty() || gear == null || !available()) return false;
        if (gear.problem() != null) return false;

        boolean complete = true;

        if (gear.rarity().isEmpty()) {
            clear(stack, "rarity");
        } else {
            complete &= write(stack, "rarity", StringTag.valueOf(gear.rarity()));
        }

        if (!gear.setsSockets()) {
            clear(stack, "sockets");
        } else {
            complete &= write(stack, "sockets", net.minecraft.nbt.IntTag.valueOf(gear.sockets()));
        }

        if (gear.affixes().isEmpty()) {
            clear(stack, "affixes");
        } else {
            CompoundTag affixes = new CompoundTag();
            for (Map.Entry<String, Float> entry : gear.affixes().entrySet()) {
                affixes.putFloat(entry.getKey(), entry.getValue());
            }
            complete &= write(stack, "affixes", affixes);
        }

        return complete;
    }

    /** Takes a component off the stack, for the gear that no longer mentions it. */
    private static void clear(ItemStack stack, String path) {
        DataComponentType<?> type = component(path);
        if (type != null) stack.remove(type);
    }

    /** Parses NBT through the component's codec and sets it, or says it could not. */
    private static boolean write(ItemStack stack, String path, Tag tag) {
        DataComponentType<?> type = component(path);
        if (type == null) return false;

        Codec<?> codec = type.codec();
        if (codec == null) return false;

        Object value = codec.parse(NbtOps.INSTANCE, tag).result().orElse(null);
        if (value == null) {
            // Almost always an id that no longer exists: a pack that dropped an affix, or a
            // library item built against a different pack. Not worth failing the whole edit.
            Itemsmith.LOGGER.warn("[Itemsmith] Apotheosis refused the value for {}: {}", path, tag);
            return false;
        }

        @SuppressWarnings("unchecked")
        DataComponentType<Object> raw = (DataComponentType<Object>) type;
        stack.set(raw, value);
        return true;
    }

    // -- listing what the pack has --------------------------------------------

    /** Every rarity this pack loaded, sorted, or empty when Apotheosis will not say. */
    public static List<String> rarityIds() {
        if (rarityIds == null) rarityIds = keysOf(RARITY_REGISTRY);
        return rarityIds;
    }

    /** Every affix this pack loaded, sorted, or empty when Apotheosis will not say. */
    public static List<String> affixIds() {
        if (affixIds == null) affixIds = keysOf(AFFIX_REGISTRY);
        return affixIds;
    }

    /**
     * The ids in one of Apotheosis' reload registries.
     *
     * <p>Empty before a world is loaded, because these registries are filled from datapacks.
     * The editor only ever asks while a world is open, so that costs nothing; the caching
     * above is reset for the same reason when the editor is opened afresh.</p>
     */
    private static List<String> keysOf(String registryClass) {
        if (!available()) return List.of();

        Object instance = Reflect.staticField(registryClass, "INSTANCE");
        Method getKeys = Reflect.method(DYNAMIC_REGISTRY, "getKeys");
        if (instance == null || getKeys == null) return List.of();

        Object keys = Reflect.call(getKeys, instance);
        if (!(keys instanceof Iterable<?> iterable)) return List.of();

        List<String> ids = new ArrayList<>();
        for (Object key : iterable) {
            if (key != null) ids.add(key.toString());
        }
        ids.sort(String::compareTo);
        return List.copyOf(ids);
    }

    /** Forgets the cached lists, so a datapack reload is picked up next time. */
    public static void forgetLists() {
        rarityIds = null;
        affixIds = null;
    }

    /**
     * The colour Apotheosis paints a rarity, for the editor to show beside its name.
     *
     * <p>Falls back to a neutral grey rather than to nothing: a swatch that is sometimes
     * missing reads as a broken editor, while a grey one reads as a rarity without a colour.</p>
     */
    public static int rarityColour(String id) {
        int fallback = 0xAAAAAA;
        if (id == null || id.isEmpty() || !available()) return fallback;

        Object registry = Reflect.staticField(RARITY_REGISTRY, "INSTANCE");
        Method getValue = Reflect.method(DYNAMIC_REGISTRY, "getValue", ResourceLocation.class);
        if (registry == null || getValue == null) return fallback;

        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null) return fallback;

        Object rarity = Reflect.call(getValue, registry, key);
        if (rarity == null) return fallback;

        Object colour = Reflect.call(Reflect.method(LOOT_RARITY, "color"), rarity);
        if (colour instanceof net.minecraft.network.chat.TextColor text) return text.getValue();
        return fallback;
    }
}
