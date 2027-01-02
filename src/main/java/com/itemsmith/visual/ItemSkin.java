package com.itemsmith.visual;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The shapes a reward can take.
 *
 * <p>Everything else the mod does -- aura, sound, tooltip -- works around a vanilla model it
 * is trying to make you forget. A skin replaces the model. A prize that is not shaped like a
 * diamond sword is unique before anyone reads its name.</p>
 *
 * <p>Every model here is original and redistributable: drawn as pixel art in the forge
 * script, turned into a stack of boxes so the taper is real geometry, and lit by an animated
 * overlay and animated ornaments. No purchased asset is shipped.</p>
 *
 * <p>Each skin carries the endpoints of its long axis in unit model space, so the aura can
 * lie along the item whatever way it is built. A sprite's runs along the diagonal.</p>
 *
 * <p>Beside the shipped shapes, a server adds its own from Blockbench files. Those are only
 * known to a client once the server has sent them: see {@link #replaceCustom}.</p>
 */
public final class ItemSkin {

    private static final Map<String, ItemSkin> BUILT_IN = new LinkedHashMap<>();

    /** The server's own shapes, by id, as last received. */
    private static volatile Map<String, ItemSkin> custom = Map.of();

    // -- forged here: original volumetric weapons, upright along +y ----------
    // -- and flat sprites: things that are pictures more than objects ----------

    public static final ItemSkin AURORE = builtIn("aurore",
            0.500F, -0.175F, 0.500F, 0.500F, 2.621F, 0.500F);
    public static final ItemSkin VESPER = builtIn("vesper",
            0.500F, -0.081F, 0.500F, 0.500F, 1.698F, 0.500F);
    public static final ItemSkin BRAISE = builtIn("braise",
            0.500F, -0.006F, 0.500F, 0.500F, 1.999F, 0.500F);
    public static final ItemSkin MAREE = builtIn("maree",
            0.500F, -1.000F, 0.500F, 0.500F, 3.504F, 0.500F);
    public static final ItemSkin GIVRE = builtIn("givre",
            0.500F, -1.000F, 0.500F, 0.500F, 3.487F, 0.500F);
    public static final ItemSkin FULGUR = builtIn("fulgur",
            0.500F, -0.250F, 0.500F, 0.500F, 3.429F, 0.500F);
    public static final ItemSkin RONCE = builtIn("ronce",
            0.500F, -0.244F, 0.500F, 0.500F, 2.004F, 0.500F);
    public static final ItemSkin ECLIPSE = builtIn("eclipse",
            0.500F, -1.125F, 0.500F, 0.500F, 3.106F, 0.500F);
    public static final ItemSkin SILLAGE = builtIn("sillage",
            0.500F, 0.119F, 0.500F, 0.500F, 1.438F, 0.500F);
    public static final ItemSkin COMETE = builtIn("comete",
            0.500F, -0.969F, 0.500F, 0.500F, 3.524F, 0.500F);
    public static final ItemSkin ROUE_DU_PAON = builtIn("roue_du_paon",
            0.500F, -0.696F, 0.500F, 0.500F, 3.789F, 0.500F);
    public static final ItemSkin DERNIER_TOUR = builtIn("dernier_tour",
            0.500F, -0.284F, 0.500F, 0.500F, 4.194F, 0.500F);
    public static final ItemSkin PLANETAIRE = builtIn("planetaire",
            0.500F, -0.558F, 0.500F, 0.500F, 3.921F, 0.500F);
    public static final ItemSkin TROPHY = builtIn("trophy",
            0.15F, 0.15F, 0.5F, 0.85F, 0.85F, 0.5F);
    public static final ItemSkin MEDAL = builtIn("medal",
            0.15F, 0.15F, 0.5F, 0.85F, 0.85F, 0.5F);
    public static final ItemSkin CROWN = builtIn("crown",
            0.15F, 0.15F, 0.5F, 0.85F, 0.85F, 0.5F);
    public static final ItemSkin CHALICE = builtIn("chalice",
            0.15F, 0.15F, 0.5F, 0.85F, 0.85F, 0.5F);
    public static final ItemSkin BADGE = builtIn("badge",
            0.15F, 0.15F, 0.5F, 0.85F, 0.85F, 0.5F);

    /** The shipped shapes, in display order. */
    public static final List<ItemSkin> ALL = List.copyOf(BUILT_IN.values());

    private final String id;
    private final boolean builtIn;
    private final float[] hilt;
    private final float[] tip;

    private ItemSkin(String id, boolean builtIn, float[] hilt, float[] tip) {
        this.id = id;
        this.builtIn = builtIn;
        this.hilt = hilt;
        this.tip = tip;
    }

    private static ItemSkin builtIn(String id, float hx, float hy, float hz,
                                    float tx, float ty, float tz) {
        ItemSkin skin = new ItemSkin(id, true, new float[]{hx, hy, hz}, new float[]{tx, ty, tz});
        BUILT_IN.put(id, skin);
        return skin;
    }

    /** A server shape, standing upright from {@code bottom} for {@code height} blocks. */
    public static ItemSkin custom(String id, float bottom, float height) {
        return new ItemSkin(id, false, new float[]{0.5F, bottom, 0.5F},
                new float[]{0.5F, bottom + height, 0.5F});
    }

    /** Installs the shapes the server sent. A shipped id always wins over a server file. */
    public static void replaceCustom(List<ItemSkin> skins) {
        Map<String, ItemSkin> next = new LinkedHashMap<>();
        for (ItemSkin skin : skins) {
            if (!BUILT_IN.containsKey(skin.id)) next.put(skin.id, skin);
        }
        custom = next;
    }

    public static List<ItemSkin> customSkins() {
        return new ArrayList<>(custom.values());
    }

    public static boolean isBuiltInId(String id) {
        return BUILT_IN.containsKey(id);
    }

    /** One end of the model's long axis, in unit model space. */
    public float[] hilt() {
        return hilt;
    }

    /** The other end. Which is which does not matter to the aura, which is symmetric. */
    public float[] tip() {
        return tip;
    }

    public boolean builtIn() {
        return builtIn;
    }

    /** The model path under our namespace, for a shipped shape. */
    public String modelPath() {
        return "item/skins/" + id;
    }

    public String id() {
        return id;
    }

    public Component label() {
        if (builtIn) return Component.translatable("itemsmith.skin." + id);

        String words = id.replace('_', ' ');
        return Component.literal(words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1));
    }

    /**
     * The shape with this id, or null when the id is empty.
     *
     * <p>An id nothing answers to still yields a skin, drawn as the item itself: a model file
     * can be removed from a server for an afternoon, and editing an item meanwhile must not
     * strip the choice off it.</p>
     */
    public static ItemSkin byId(String id) {
        if (id.isEmpty()) return null;

        ItemSkin skin = BUILT_IN.get(id);
        if (skin != null) return skin;

        skin = custom.get(id);
        return skin != null ? skin
                : new ItemSkin(id, false, new float[]{0.15F, 0.15F, 0.5F}, new float[]{0.85F, 0.85F, 0.5F});
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ItemSkin skin && skin.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id;
    }
}
