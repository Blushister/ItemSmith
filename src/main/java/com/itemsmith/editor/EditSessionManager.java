package com.itemsmith.editor;

import com.itemsmith.config.ItemsmithConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds the open editor session of each player. One session per player: opening the editor
 * again replaces the previous session, which also invalidates the old session id.
 */
public final class EditSessionManager {

    private final Map<UUID, EditSession> sessions = new ConcurrentHashMap<>();

    public EditSession open(ServerPlayer player, int slot, ItemStack stack, Set<String> grantedNodes) {
        EditSession session = new EditSession(
                UUID.randomUUID(),
                slot,
                stack.copy(),
                Set.copyOf(grantedNodes),
                System.currentTimeMillis());
        sessions.put(player.getUUID(), session);
        return session;
    }

    /**
     * Looks up a session by player and id.
     *
     * <p>Returns empty when the ids do not match, which covers both a stale screen left open
     * after reopening the editor and a client submitting a made-up id.</p>
     */
    public Optional<EditSession> find(UUID playerId, UUID sessionId) {
        EditSession session = sessions.get(playerId);
        if (session == null || !session.id().equals(sessionId)) return Optional.empty();
        return Optional.of(session);
    }

    public void close(UUID playerId) {
        sessions.remove(playerId);
    }

    /** Drops sessions left open past the configured timeout. Called from the server tick. */
    public void purgeExpired() {
        if (sessions.isEmpty()) return;

        long now = System.currentTimeMillis();
        int timeout = ItemsmithConfig.INSTANCE.sessionTimeoutSeconds.get();
        sessions.entrySet().removeIf(entry -> entry.getValue().isExpired(now, timeout));
    }

    public void clear() {
        sessions.clear();
    }
}
