package com.itemsmith.visual;

import com.itemsmith.visual.model.BbModelReader;
import com.itemsmith.visual.model.ModelData;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BbModelReaderTest {

    /** A PNG header is all the reader looks at: signature, IHDR length and name, 16 by 16. */
    private static final String PNG = Base64.getEncoder().encodeToString(new byte[]{
            (byte) 137, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R',
            0, 0, 0, 16, 0, 0, 0, 16});

    /** A 2 x 8 x 2 post in a group turned a quarter turn around z: it ends up lying down. */
    private static String model(int groupTurn) {
        return """
                {"resolution":{"width":16,"height":16},
                 "textures":[{"source":"data:image/png;base64,%s"}],
                 "elements":[{"uuid":"a","from":[4,0,0],"to":[6,8,2],"origin":[0,0,0],
                   "faces":{"north":{"uv":[0,0,8,16],"texture":0},"south":{"uv":[0,0,8,16],"texture":0},
                            "up":{"uv":[0,0,0,0],"texture":null}}}],
                 "outliner":[{"uuid":"g","origin":[0,0,0],"rotation":[0,0,%d],"children":["a"]}]}
                """.formatted(PNG, groupTurn);
    }

    @Test
    @DisplayName("a model keeps its size, centred, with its foot near the hand")
    void placed() {
        ModelData data = BbModelReader.read(model(0));

        assertEquals(2, data.quads().size(), "a face without a texture is not drawn");
        assertEquals(0.5F, data.height(), 1.0E-4F, "8 units are half a block");
        assertEquals(0.25F, data.bottom(), 1.0E-4F, "the hand closes a quarter up a short model");
        for (float[] quad : data.quads()) {
            for (int corner = 0; corner < 4; corner++) {
                assertEquals(0.5F, quad[corner * 5], 0.063F);
                assertTrue(quad[corner * 5 + 3] <= 0.5F, "uv is scaled by the texture's own size");
            }
        }
    }

    @Test
    @DisplayName("a group's rotation turns its cubes")
    void groupRotation() {
        assertEquals(0.125F, BbModelReader.read(model(90)).height(), 1.0E-4F);
    }

    @Test
    @DisplayName("the group named grip says where the hand is")
    void namedGrip() {
        ModelData data = BbModelReader.read(model(0)
                .replace("\"uuid\":\"g\",", "\"uuid\":\"g\",\"name\":\"grip\",")
                .replace("\"origin\":[0,0,0],\"rotation\"", "\"origin\":[0,6,0],\"rotation\""));

        assertEquals(0.0F, data.bottom(), 1.0E-4F, "a grip 6 units up is where the hand is");
    }

    @Test
    @DisplayName("what is sent is what is read")
    void roundTrip() {
        ModelData sent = BbModelReader.read(model(30));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        sent.write(buf);
        ModelData read = ModelData.read(buf);

        assertEquals(sent.quads().size(), read.quads().size());
        assertArrayEquals(sent.quads().get(1), read.quads().get(1));
        assertArrayEquals(sent.textures().get(0), read.textures().get(0));
    }

    @Test
    @DisplayName("a file with no embedded texture is refused")
    void noTexture() {
        assertThrows(IllegalArgumentException.class,
                () -> BbModelReader.read("{\"textures\":[],\"elements\":[]}"));
    }
}
