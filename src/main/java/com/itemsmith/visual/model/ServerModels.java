package com.itemsmith.visual.model;

import com.itemsmith.Itemsmith;
import com.itemsmith.network.CustomModelPayload;
import com.itemsmith.visual.ItemSkin;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The models a server adds: {@code config/itemsmith/models/<name>.bbmodel}, with an optional
 * {@code <name>_glowmask.png} beside it for the parts that glow.
 *
 * <p>The folder is read when a player joins an empty server and again on {@code /reload};
 * each player is sent the models as they join, so nothing is installed on their side.</p>
 */
public final class ServerModels {

    /** A clientbound payload stops at a mebibyte; this leaves room for its envelope. */
    private static final int MAX_PACKET = 1_000_000;
    private static final long MAX_FILE = 4L * 1024 * 1024;
    private static final int MAX_MODELS = 64;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,32}");

    private static Map<String, byte[]> packed;

    private ServerModels() {}

    public static void onDatapackSync(OnDatapackSyncEvent event) {
        // No single player means /reload: read the folder again and tell everyone.
        if (event.getPlayer() == null || packed == null) reload();

        event.getRelevantPlayers().forEach(player -> {
            PacketDistributor.sendToPlayer(player, new CustomModelPayload("", new byte[0]));
            packed.forEach((name, data) ->
                    PacketDistributor.sendToPlayer(player, new CustomModelPayload(name, data)));
        });
    }

    /** Forgotten with the server, so the next world reads its folder again. */
    public static void clear() {
        packed = null;
    }

    private static void reload() {
        packed = new LinkedHashMap<>();
        Path folder = FMLPaths.CONFIGDIR.get().resolve(Itemsmith.MOD_ID).resolve("models");
        try {
            Files.createDirectories(folder);
            List<Path> files;
            try (Stream<Path> listing = Files.list(folder)) {
                files = new ArrayList<>(listing
                        .filter(path -> path.getFileName().toString().endsWith(".bbmodel"))
                        .sorted().toList());
            }
            for (Path file : files) {
                if (packed.size() >= MAX_MODELS) {
                    Itemsmith.LOGGER.warn("[Itemsmith] Only the first {} models are loaded.", MAX_MODELS);
                    break;
                }
                load(file);
            }
        } catch (IOException e) {
            Itemsmith.LOGGER.error("[Itemsmith] Could not read {}", folder, e);
        }
        Itemsmith.LOGGER.info("[Itemsmith] {} server model(s) loaded.", packed.size());
    }

    private static void load(Path file) {
        String filename = file.getFileName().toString();
        String name = filename.substring(0, filename.length() - ".bbmodel".length());
        if (!NAME.matcher(name).matches() || ItemSkin.isBuiltInId(name)) {
            Itemsmith.LOGGER.warn("[Itemsmith] {} skipped: the name must be a-z, 0-9 and _, "
                    + "32 at most, and not the name of a shipped model.", filename);
            return;
        }
        try {
            if (Files.size(file) > MAX_FILE) throw new IllegalArgumentException("file over 4 MB");
            ModelData data = BbModelReader.read(Files.readString(file, StandardCharsets.UTF_8));

            Path glow = file.resolveSibling(name + "_glowmask.png");
            if (Files.exists(glow)) {
                if (Files.size(glow) > MAX_FILE) throw new IllegalArgumentException("glowmask over 4 MB");
                byte[] png = Files.readAllBytes(glow);
                int[] size = ModelData.pngSize(png);
                if (size[0] > BbModelReader.MAX_TEXTURE_SIDE || size[1] > BbModelReader.MAX_TEXTURE_SIDE) {
                    throw new IllegalArgumentException("glowmask too large");
                }
                data = data.withGlow(png);
            }

            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            data.write(buf);
            byte[] bytes = Arrays.copyOf(buf.array(), buf.writerIndex());
            buf.release();
            if (bytes.length > MAX_PACKET) throw new IllegalArgumentException("too heavy to send");
            packed.put(name, bytes);
        } catch (IOException | RuntimeException e) {
            // Whatever is wrong with one file, the others still load and the server still starts.
            Itemsmith.LOGGER.warn("[Itemsmith] {} skipped: {}", filename, e.getMessage());
        }
    }
}
