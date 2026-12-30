package com.itemsmith.visual.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a Blockbench file into the quads a client draws.
 *
 * <p>Reads cubes, their rotations and the rotations of the groups they sit in, and the
 * textures embedded in the file. The model keeps the size it was drawn at, 16 units a block:
 * a dagger stays short and a lance long. It is centred, and only shrunk past four and a half
 * blocks. The hand closes on the pivot of a group named {@code grip}; without one, near the
 * foot of a short model and a third up a long one.</p>
 *
 * <p>The file comes from a server's disk, so every bound is checked: a model that is too
 * heavy is refused here with a reason rather than sent to every player.</p>
 */
public final class BbModelReader {

    public static final int MAX_QUADS = 6000;
    public static final int MAX_TEXTURES = 4;
    public static final int MAX_TEXTURE_SIDE = 1024;
    private static final int MAX_DEPTH = 32;

    /** The largest a model may be, in file units. */
    private static final double MAX_HEIGHT = 72.0D;
    private static final double MAX_WIDTH = 48.0D;
    /** Where the hand closes in the item model, in file units above its origin. */
    private static final double HAND = 6.0D;

    // Per face: screen right, screen down, outward normal, as axis vectors.
    private static final String[] SIDES = {"north", "south", "east", "west", "up", "down"};
    private static final int[][] NORMAL = {{0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
    private static final int[][] RIGHT = {{-1, 0, 0}, {1, 0, 0}, {0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {1, 0, 0}};
    private static final int[][] DOWN = {{0, -1, 0}, {0, -1, 0}, {0, -1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private BbModelReader() {}

    /** One rotation around one point: a cube's own, or a group's above it. */
    private record Turn(double[] origin, double[] degrees) {}

    public static ModelData read(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();

        List<byte[]> textures = new ArrayList<>();
        List<double[]> uvSizes = new ArrayList<>();
        readTextures(root, textures, uvSizes);

        Map<String, List<Turn>> parents = readGroups(root);

        List<float[]> quads = new ArrayList<>();
        List<Integer> quadTextures = new ArrayList<>();
        for (JsonElement entry : root.getAsJsonArray("elements")) {
            JsonObject cube = entry.getAsJsonObject();
            if (!cube.has("from") || !cube.has("faces")) continue;   // meshes, locators
            if (cube.has("export") && !cube.get("export").getAsBoolean()) continue;

            List<Turn> turns = new ArrayList<>();
            turns.add(new Turn(vector(cube, "origin"), vector(cube, "rotation")));
            if (cube.has("uuid")) {
                turns.addAll(parents.getOrDefault(cube.get("uuid").getAsString(), List.of()));
            }
            addCube(cube, turns, uvSizes, quads, quadTextures);
            if (quads.size() > MAX_QUADS) {
                throw new IllegalArgumentException("more than " + MAX_QUADS + " faces");
            }
        }
        if (quads.isEmpty()) throw new IllegalArgumentException("no textured cube");

        float[] span = place(quads, grip(root));
        int[] used = quadTextures.stream().mapToInt(Integer::intValue).toArray();
        return new ModelData(textures, quads, used, span[0], span[1]);
    }

    private static void readTextures(JsonObject root, List<byte[]> textures, List<double[]> uvSizes) {
        JsonObject resolution = root.has("resolution") ? root.getAsJsonObject("resolution") : null;
        JsonArray list = root.has("textures") ? root.getAsJsonArray("textures") : new JsonArray();
        if (list.isEmpty()) throw new IllegalArgumentException("no texture in the file");
        if (list.size() > MAX_TEXTURES) {
            throw new IllegalArgumentException("more than " + MAX_TEXTURES + " textures");
        }

        for (JsonElement entry : list) {
            JsonObject texture = entry.getAsJsonObject();
            String source = texture.has("source") ? texture.get("source").getAsString() : "";
            int comma = source.indexOf(',');
            if (!source.startsWith("data:image/png;base64") || comma < 0) {
                throw new IllegalArgumentException("a texture is not saved inside the file");
            }
            byte[] png = Base64.getDecoder().decode(source.substring(comma + 1));
            int[] size = ModelData.pngSize(png);
            if (size[0] > MAX_TEXTURE_SIDE || size[1] > MAX_TEXTURE_SIDE) {
                throw new IllegalArgumentException("a texture is larger than " + MAX_TEXTURE_SIDE);
            }
            textures.add(png);
            uvSizes.add(new double[]{
                    number(texture, "uv_width", number(resolution, "width", size[0])),
                    number(texture, "uv_height", number(resolution, "height", size[1]))});
        }
    }

    private static double number(JsonObject object, String key, double fallback) {
        return object != null && object.has(key) ? object.get(key).getAsDouble() : fallback;
    }

    /** For every cube uuid, the rotations of the groups around it, innermost first. */
    private static Map<String, List<Turn>> readGroups(JsonObject root) {
        // Blockbench 5 keeps group data in its own list and leaves only uuids in the tree.
        Map<String, JsonObject> groups = new HashMap<>();
        if (root.has("groups")) {
            for (JsonElement entry : root.getAsJsonArray("groups")) {
                JsonObject group = entry.getAsJsonObject();
                groups.put(group.get("uuid").getAsString(), group);
            }
        }
        Map<String, List<Turn>> out = new HashMap<>();
        if (root.has("outliner")) {
            walk(root.getAsJsonArray("outliner"), List.of(), groups, out, 0);
        }
        return out;
    }

    private static void walk(JsonArray nodes, List<Turn> above, Map<String, JsonObject> groups,
                             Map<String, List<Turn>> out, int depth) {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("groups nested too deep");

        for (JsonElement node : nodes) {
            if (node.isJsonPrimitive()) {
                out.put(node.getAsString(), above);
                continue;
            }
            JsonObject branch = node.getAsJsonObject();
            JsonObject data = branch.has("uuid")
                    ? groups.getOrDefault(branch.get("uuid").getAsString(), branch) : branch;

            List<Turn> inside = new ArrayList<>();
            inside.add(new Turn(vector(data, "origin"), vector(data, "rotation")));
            inside.addAll(above);
            if (branch.has("children")) {
                walk(branch.getAsJsonArray("children"), inside, groups, out, depth + 1);
            }
        }
    }

    private static double[] vector(JsonObject object, String key) {
        double[] out = new double[3];
        if (object.has(key)) {
            JsonArray array = object.getAsJsonArray(key);
            for (int i = 0; i < 3; i++) {
                out[i] = array.get(i).getAsDouble();
                if (!Double.isFinite(out[i])) throw new IllegalArgumentException("a number is not finite");
            }
        }
        return out;
    }

    private static void addCube(JsonObject cube, List<Turn> turns, List<double[]> uvSizes,
                                List<float[]> quads, List<Integer> quadTextures) {
        double[] from = vector(cube, "from");
        double[] to = vector(cube, "to");
        double inflate = number(cube, "inflate", 0.0D);
        double[] size = new double[3];
        double[] middle = new double[3];
        for (int k = 0; k < 3; k++) {
            size[k] = to[k] - from[k] + 2 * inflate;
            middle[k] = (to[k] + from[k]) / 2;
        }

        JsonObject faces = cube.getAsJsonObject("faces");
        for (int side = 0; side < SIDES.length; side++) {
            if (!faces.has(SIDES[side])) continue;
            JsonObject face = faces.getAsJsonObject(SIDES[side]);
            if (!face.has("texture") || face.get("texture").isJsonNull() || !face.has("uv")) continue;

            int texture = face.get("texture").getAsInt();
            if (texture < 0 || texture >= uvSizes.size()) continue;

            JsonArray uv = face.getAsJsonArray("uv");
            double u0 = uv.get(0).getAsDouble() / uvSizes.get(texture)[0];
            double v0 = uv.get(1).getAsDouble() / uvSizes.get(texture)[1];
            double u1 = uv.get(2).getAsDouble() / uvSizes.get(texture)[0];
            double v1 = uv.get(3).getAsDouble() / uvSizes.get(texture)[1];
            double[][] corners = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
            int shift = face.has("rotation") ? Math.floorMod(face.get("rotation").getAsInt() / 90, 4) : 0;

            float[] quad = new float[20];
            // Top left, bottom left, bottom right, top right: counter-clockwise from outside.
            int[][] steps = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
            for (int corner = 0; corner < 4; corner++) {
                double[] point = new double[3];
                for (int k = 0; k < 3; k++) {
                    double reach = Math.abs(NORMAL[side][k]) * size[k] / 2;
                    point[k] = middle[k] + NORMAL[side][k] * reach
                            + RIGHT[side][k] * steps[corner][0] * size[k] / 2
                            + DOWN[side][k] * steps[corner][1] * size[k] / 2;
                }
                for (Turn turn : turns) rotate(point, turn);

                double[] at = corners[Math.floorMod(corner + shift, 4)];
                for (int k = 0; k < 3; k++) quad[corner * 5 + k] = (float) point[k];
                quad[corner * 5 + 3] = (float) at[0];
                quad[corner * 5 + 4] = (float) at[1];
            }
            quads.add(quad);
            quadTextures.add(texture);
        }
    }

    /** Blockbench's order: around x, then y, then z. */
    private static void rotate(double[] p, Turn turn) {
        for (int axis = 0; axis < 3; axis++) {
            if (turn.degrees[axis] == 0.0D) continue;

            double angle = Math.toRadians(turn.degrees[axis]);
            double c = Math.cos(angle);
            double s = Math.sin(angle);
            int a = (axis + 1) % 3;
            int b = (axis + 2) % 3;
            double pa = p[a] - turn.origin[a];
            double pb = p[b] - turn.origin[b];
            p[a] = turn.origin[a] + pa * c - pb * s;
            p[b] = turn.origin[b] + pa * s + pb * c;
        }
    }

    /** The height of the pivot of the group named grip, or NaN. */
    private static double grip(JsonObject root) {
        for (String list : new String[]{"groups", "outliner"}) {
            if (!root.has(list)) continue;

            double y = find(root.getAsJsonArray(list), 0);
            if (!Double.isNaN(y)) return y;
        }
        return Double.NaN;
    }

    private static double find(JsonArray nodes, int depth) {
        for (JsonElement node : nodes) {
            if (!node.isJsonObject() || depth > MAX_DEPTH) continue;

            JsonObject group = node.getAsJsonObject();
            if (group.has("name") && group.get("name").getAsString().equalsIgnoreCase("grip")) {
                return vector(group, "origin")[1];
            }
            if (group.has("children")) {
                double y = find(group.getAsJsonArray("children"), depth + 1);
                if (!Double.isNaN(y)) return y;
            }
        }
        return Double.NaN;
    }

    /**
     * Moves the quads into item model space, one unit a block, with the grip in the hand.
     *
     * @return the bottom and the height of the placed model, in blocks
     */
    private static float[] place(List<float[]> quads, double grip) {
        double[] low = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
        double[] high = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (float[] quad : quads) {
            for (int corner = 0; corner < 4; corner++) {
                for (int k = 0; k < 3; k++) {
                    low[k] = Math.min(low[k], quad[corner * 5 + k]);
                    high[k] = Math.max(high[k], quad[corner * 5 + k]);
                }
            }
        }
        double height = Math.max(high[1] - low[1], 1.0E-3D);
        double width = Math.max(Math.max(high[0] - low[0], high[2] - low[2]), 1.0E-3D);
        double shrink = Math.min(1.0D, Math.min(MAX_HEIGHT / height, MAX_WIDTH / width));
        double fromFoot = Double.isNaN(grip)
                ? (height * shrink > 36.0D ? height * shrink / 3 : Math.min(HAND, height * shrink / 4))
                : (grip - low[1]) * shrink;

        double[] centre = {(low[0] + high[0]) / 2, low[1], (low[2] + high[2]) / 2};
        double[] home = {8.0D, HAND - fromFoot, 8.0D};
        for (float[] quad : quads) {
            for (int corner = 0; corner < 4; corner++) {
                for (int k = 0; k < 3; k++) {
                    int i = corner * 5 + k;
                    quad[i] = (float) (((quad[i] - centre[k]) * shrink + home[k]) / 16.0D);
                }
            }
        }
        return new float[]{(float) (home[1] / 16.0D), (float) (height * shrink / 16.0D)};
    }
}
