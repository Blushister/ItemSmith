package com.itemsmith.visual.model;

import net.minecraft.network.FriendlyByteBuf;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * A server model, ready to draw.
 *
 * @param textures     PNG files, as embedded in the Blockbench file
 * @param quads        four corners each, as x y z u v, in item model space
 * @param quadTextures the index in {@code textures} of each quad
 * @param bottom       where its lowest point sits, in blocks; below zero for a long grip
 * @param height       how tall the model stands, in blocks
 * @param glow         a PNG laid over the first texture and drawn full bright, or empty
 */
public record ModelData(List<byte[]> textures, List<float[]> quads, int[] quadTextures,
                        float bottom, float height, byte[] glow) {

    private static final int MAX_PNG_BYTES = 600_000;

    public ModelData(List<byte[]> textures, List<float[]> quads, int[] quadTextures,
                     float bottom, float height) {
        this(textures, quads, quadTextures, bottom, height, new byte[0]);
    }

    public ModelData withGlow(byte[] png) {
        return new ModelData(textures, quads, quadTextures, bottom, height, png);
    }

    /** Width and height out of a PNG header, without decoding the picture. */
    public static int[] pngSize(byte[] png) {
        if (png.length < 24 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') {
            throw new IllegalArgumentException("a texture is not a PNG");
        }
        ByteBuffer header = ByteBuffer.wrap(png, 16, 8);
        int width = header.getInt();
        int height = header.getInt();
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("a texture is empty");
        return new int[]{width, height};
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(textures.size());
        textures.forEach(buf::writeByteArray);
        buf.writeByteArray(glow);
        buf.writeFloat(bottom);
        buf.writeFloat(height);
        buf.writeVarInt(quads.size());
        for (int i = 0; i < quads.size(); i++) {
            buf.writeByte(quadTextures[i]);
            for (float value : quads.get(i)) buf.writeFloat(value);
        }
    }

    public static ModelData read(FriendlyByteBuf buf) {
        int textureCount = bounded(buf.readVarInt(), BbModelReader.MAX_TEXTURES);
        List<byte[]> textures = new ArrayList<>(textureCount);
        for (int i = 0; i < textureCount; i++) textures.add(buf.readByteArray(MAX_PNG_BYTES));
        byte[] glow = buf.readByteArray(MAX_PNG_BYTES);
        float bottom = buf.readFloat();
        float height = buf.readFloat();

        int count = bounded(buf.readVarInt(), BbModelReader.MAX_QUADS);
        List<float[]> quads = new ArrayList<>(count);
        int[] used = new int[count];
        for (int i = 0; i < count; i++) {
            used[i] = bounded(buf.readByte(), textureCount - 1);
            float[] quad = new float[20];
            for (int k = 0; k < quad.length; k++) quad[k] = buf.readFloat();
            quads.add(quad);
        }
        return new ModelData(textures, quads, used, bottom, height, glow);
    }

    private static int bounded(int value, int max) {
        if (value < 0 || value > max) throw new IllegalArgumentException("model data out of bounds: " + value);
        return value;
    }
}
