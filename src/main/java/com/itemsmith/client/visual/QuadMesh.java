package com.itemsmith.client.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Vec3i;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The quads of one model, laid out so that a frame costs little.
 *
 * <p>The game's own path reads each quad back out of its integers and transforms every corner
 * and its normal, shared or not: about 0.1 µs a face. Here each distinct corner and normal is
 * transformed once, and the vertices come out bit for bit the same. Only for what every model
 * of this mod is made of: white, untinted quads.</p>
 */
@OnlyIn(Dist.CLIENT)
final class QuadMesh {

    /** Ints per vertex in a baked quad, and where each value sits. */
    private static final int STRIDE = 8;
    private static final int COLOR = 3;
    private static final int U = 4;
    private static final int V = 5;
    private static final int LIGHT = 6;
    private static final int NORMAL = 7;

    private final float[] points;
    private final float[] normals;
    /** Set for a normal taken from the quad's direction, which the game renormalises. */
    private final boolean[] fromDirection;
    /** Four per quad: the point and the texture position of each corner. */
    private final int[] corners;
    private final float[] uvs;
    /** One per quad. */
    private final int[] facing;
    private final int[] bakedLights;

    // Written by each draw; items are drawn on the render thread only.
    private final float[] placed;
    private final float[] turned;

    private record Normal(Vector3f value, boolean fromDirection) {}

    /** Whether these quads can be drawn from a mesh and look the same. */
    static boolean accepts(List<BakedQuad> quads) {
        for (BakedQuad quad : quads) {
            int[] data = quad.getVertices();
            if (quad.isTinted()) return false;
            for (int at = 0; at < data.length; at += STRIDE) {
                if (data[at + COLOR] != -1 || data[at + LIGHT] != data[LIGHT]) return false;
            }
        }
        return true;
    }

    QuadMesh(List<BakedQuad> quads) {
        Map<Vector3f, Integer> pointIds = new HashMap<>();
        Map<Normal, Integer> normalIds = new HashMap<>();
        corners = new int[quads.size() * 4];
        uvs = new float[quads.size() * 8];
        facing = new int[quads.size()];
        bakedLights = new int[quads.size()];

        for (int quad = 0; quad < quads.size(); quad++) {
            int[] data = quads.get(quad).getVertices();
            for (int corner = 0; corner < 4; corner++) {
                int at = corner * STRIDE;
                Vector3f point = new Vector3f(Float.intBitsToFloat(data[at]),
                        Float.intBitsToFloat(data[at + 1]), Float.intBitsToFloat(data[at + 2]));
                corners[quad * 4 + corner] = pointIds.computeIfAbsent(point, key -> pointIds.size());
                uvs[quad * 8 + corner * 2] = Float.intBitsToFloat(data[at + U]);
                uvs[quad * 8 + corner * 2 + 1] = Float.intBitsToFloat(data[at + V]);
            }
            bakedLights[quad] = data[LIGHT];
            facing[quad] = normalIds.computeIfAbsent(normal(quads.get(quad)), key -> normalIds.size());
        }
        points = flatten(pointIds);
        normals = new float[normalIds.size() * 3];
        fromDirection = new boolean[normalIds.size()];
        normalIds.forEach((normal, id) -> {
            put(normals, id, normal.value);
            fromDirection[id] = normal.fromDirection;
        });
        placed = new float[points.length];
        turned = new float[normals.length];
    }

    /** The baked normal, as NeoForge reads it back, or the quad's direction when it has none. */
    private static Normal normal(BakedQuad quad) {
        int packed = quad.getVertices()[NORMAL];
        byte x = (byte) packed;
        byte y = (byte) (packed >> 8);
        byte z = (byte) (packed >> 16);
        if (x != 0 || y != 0 || z != 0) {
            return new Normal(new Vector3f(x / 127.0F, y / 127.0F, z / 127.0F), false);
        }
        Vec3i side = quad.getDirection().getNormal();
        return new Normal(new Vector3f(side.getX(), side.getY(), side.getZ()), true);
    }

    private static float[] flatten(Map<Vector3f, Integer> ids) {
        float[] out = new float[ids.size() * 3];
        ids.forEach((value, id) -> put(out, id, value));
        return out;
    }

    private static void put(float[] out, int id, Vector3f value) {
        out[id * 3] = value.x;
        out[id * 3 + 1] = value.y;
        out[id * 3 + 2] = value.z;
    }

    void draw(PoseStack.Pose pose, VertexConsumer out, int packedLight, int overlay) {
        place(pose);
        for (int quad = 0; quad < facing.length; quad++) {
            // As NeoForge does: block and sky light each take the stronger of the two.
            int block = Math.max(packedLight & 0xFFFF, bakedLights[quad] & 0xFFFF);
            int sky = Math.max(packedLight >>> 16, bakedLights[quad] >>> 16);
            emit(quad, out, block | sky << 16, overlay);
        }
    }

    private void place(PoseStack.Pose pose) {
        Vector3f at = new Vector3f();
        for (int i = 0; i < points.length; i += 3) {
            pose.pose().transformPosition(points[i], points[i + 1], points[i + 2], at);
            placed[i] = at.x;
            placed[i + 1] = at.y;
            placed[i + 2] = at.z;
        }
        for (int i = 0; i < normals.length; i += 3) {
            if (fromDirection[i / 3]) pose.transformNormal(normals[i], normals[i + 1], normals[i + 2], at);
            else at.set(normals[i], normals[i + 1], normals[i + 2]).mul(pose.normal());
            turned[i] = at.x;
            turned[i + 1] = at.y;
            turned[i + 2] = at.z;
        }
    }

    private void emit(int quad, VertexConsumer out, int light, int overlay) {
        int normal = facing[quad] * 3;
        float nx = turned[normal];
        float ny = turned[normal + 1];
        float nz = turned[normal + 2];
        for (int corner = quad * 4; corner < quad * 4 + 4; corner++) {
            int point = corners[corner] * 3;
            out.addVertex(placed[point], placed[point + 1], placed[point + 2], -1,
                    uvs[corner * 2], uvs[corner * 2 + 1], overlay, light, nx, ny, nz);
        }
    }
}
