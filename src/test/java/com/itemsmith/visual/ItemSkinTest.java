package com.itemsmith.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A skin needs a model, and the model needs every texture it names.
 *
 * <p>None of that is checked at build time: a missing texture stitches as the chequerboard,
 * a missing model bakes as the missing model -- which the renderer then discards, so the item
 * silently keeps its own shape and nothing anywhere says a skin was asked for. The check
 * follows each model's texture references rather than assuming one PNG per skin, so a
 * multi-texture or animated model dropped in later is covered without touching the test.</p>
 */
class ItemSkinTest {

    private static final Path MODELS =
            Path.of("src/main/resources/assets/itemsmith/models/item/skins");
    private static final Path TEXTURES =
            Path.of("src/main/resources/assets/itemsmith/textures/item/skins");
    private static final String PREFIX = "itemsmith:item/skins/";

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The textures a model names, as paths relative to the skins texture folder. */
    private static Set<String> referencedTextures(ItemSkin skin) throws IOException {
        Path model = MODELS.resolve(skin.id() + ".json");
        assertTrue(Files.exists(model), skin + " has no model file");

        JsonObject root = JsonParser.parseString(Files.readString(model)).getAsJsonObject();
        Set<String> refs = new HashSet<>();

        JsonObject textures = root.getAsJsonObject("textures");
        if (textures != null) {
            for (Map.Entry<String, JsonElement> entry : textures.entrySet()) {
                String ref = entry.getValue().getAsString();
                if (ref.startsWith("#")) continue;
                assertTrue(ref.startsWith(PREFIX),
                        skin + " names a texture outside our namespace: " + ref);
                refs.add(ref.substring(PREFIX.length()));
            }
        }

        // A sprite skin has a vanilla parent and must say so; a volumetric one carries its own
        // elements and display block, or it renders at the origin of the hand.
        boolean flat = root.has("parent");
        boolean volumetric = (root.has("elements") || root.has("loader")) && root.has("display");
        assertTrue(flat || volumetric,
                skin + " needs either a vanilla parent or its own elements and display");
        return refs;
    }

    @Test
    @DisplayName("every texture a skin names exists on disk")
    void everyReferencedTextureExists() throws IOException {
        for (ItemSkin skin : ItemSkin.ALL) {
            Set<String> refs = referencedTextures(skin);
            assertTrue(!refs.isEmpty(), skin + " names no texture at all");

            for (String ref : refs) {
                assertTrue(Files.exists(TEXTURES.resolve(ref + ".png")),
                        skin + " names " + ref + " but textures/item/skins/" + ref + ".png is missing");
            }
        }
    }

    @Test
    @DisplayName("nothing is shipped that no skin refers to")
    void noOrphanAssets() throws IOException {
        Set<String> referenced = new HashSet<>();
        for (ItemSkin skin : ItemSkin.ALL) referenced.addAll(referencedTextures(skin));

        Set<String> known = new HashSet<>();
        for (ItemSkin skin : ItemSkin.ALL) known.add(skin.id());

        try (Stream<Path> files = Files.walk(TEXTURES)) {
            files.filter(Files::isRegularFile).forEach(path -> {
                String rel = TEXTURES.relativize(path).toString().replace('\\', '/');

                if (rel.endsWith(".png.mcmeta")) {
                    // An animation file with no picture under it is a leftover, not an asset.
                    String png = rel.substring(0, rel.length() - ".mcmeta".length());
                    assertTrue(Files.exists(TEXTURES.resolve(png)), rel + " has no texture");
                    return;
                }
                assertTrue(rel.endsWith(".png"), rel + " is not a texture");
                assertTrue(referenced.contains(rel.substring(0, rel.length() - 4)),
                        rel + " is shipped but no skin's model names it");
            });
        }

        try (Stream<Path> files = Files.list(MODELS)) {
            files.forEach(path -> {
                String name = path.getFileName().toString();
                assertTrue(name.endsWith(".json")
                                && known.contains(name.substring(0, name.length() - 5)),
                        path + " is not a known skin");
            });
        }
    }

    @Test
    @DisplayName("no model leaves the box the game will load")
    void elementsStayInsideTheLoadableBox() throws IOException {
        // A model whose element leaves -16..32 on any axis is discarded by the loader, and
        // the item then renders as the missing model: the pink and black cube. Nothing at
        // build time says so, and in a screenshot it looks like a missing texture, so the
        // check belongs here rather than in anyone's memory.
        for (ItemSkin skin : ItemSkin.ALL) {
            Path model = MODELS.resolve(skin.id() + ".json");
            JsonObject root = JsonParser.parseString(Files.readString(model)).getAsJsonObject();
            JsonArray elements = root.getAsJsonArray("elements");
            if (elements == null) continue;

            for (int i = 0; i < elements.size(); i++) {
                JsonObject element = elements.get(i).getAsJsonObject();
                for (String corner : new String[]{"from", "to"}) {
                    JsonArray point = element.getAsJsonArray(corner);
                    for (int axis = 0; axis < 3; axis++) {
                        double v = point.get(axis).getAsDouble();
                        assertTrue(v >= -16.0D && v <= 32.0D,
                                skin + " element " + i + " " + corner + "[" + axis + "] = " + v
                                        + ", outside the -16..32 the loader accepts");
                    }
                }
                JsonObject faces = element.getAsJsonObject("faces");
                for (Map.Entry<String, JsonElement> face : faces.entrySet()) {
                    JsonArray uv = face.getValue().getAsJsonObject().getAsJsonArray("uv");
                    if (uv == null) continue;
                    for (int k = 0; k < uv.size(); k++) {
                        double v = uv.get(k).getAsDouble();
                        assertTrue(v >= 0.0D && v <= 16.0D,
                                skin + " element " + i + " face " + face.getKey()
                                        + " has uv " + v + ", outside 0..16");
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("every skin has a measured axis with some length to it")
    void everySkinHasAnAxis() {
        for (ItemSkin skin : ItemSkin.ALL) {
            float[] h = skin.hilt();
            float[] t = skin.tip();
            double length = Math.sqrt(
                    Math.pow(t[0] - h[0], 2) + Math.pow(t[1] - h[1], 2) + Math.pow(t[2] - h[2], 2));

            // Zero length would make the aura's frame degenerate and scatter its particles.
            assertTrue(length > 0.1D, skin + " has a degenerate axis of length " + length);
        }
    }

    @Test
    @DisplayName("a skin survives a round trip and comes off cleanly")
    void skinRoundTrip() {
        ItemStack stack = new ItemStack(Items.STICK);

        SkinStorage.write(stack, ItemSkin.TROPHY);
        assertEquals(ItemSkin.TROPHY, SkinStorage.read(stack));

        SkinStorage.write(stack, null);
        assertNull(SkinStorage.read(stack));
        assertNull(stack.get(DataComponents.CUSTOM_DATA),
                "removing the only thing under the root must remove the root and the component");
    }

    @Test
    @DisplayName("a plain item is rejected without reading a tag, and an empty write leaves no trace")
    void plainItemsStayPlain() {
        ItemStack plain = new ItemStack(Items.STONE);
        ItemStack before = plain.copy();

        assertNull(SkinStorage.read(plain));
        SkinStorage.write(plain, null);

        assertTrue(ItemStack.matches(before, plain));
    }
}
