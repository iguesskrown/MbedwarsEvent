package com.eventhost.mbedwars;

import de.marcely.bedwars.api.arena.Arena;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class EventSession {

    public record SavedPlayerState(
            Location location,
            GameMode gameMode,
            boolean allowFlight,
            boolean flying,
            boolean collidable
    ) {
        public static SavedPlayerState capture(Player player) {
            return new SavedPlayerState(
                    player.getLocation().clone(),
                    player.getGameMode(),
                    player.getAllowFlight(),
                    player.isFlying(),
                    player.isCollidable()
            );
        }

        public void restoreAttributes(Player player) {
            player.setGameMode(this.gameMode);
            player.setAllowFlight(this.allowFlight);
            if (this.allowFlight && this.flying) {
                player.setFlying(true);
            } else {
                player.setFlying(false);
            }
            player.setCollidable(this.collidable);
        }

        public void restoreLocation(Player player) {
            if (this.location != null && this.location.getWorld() != null) {
                player.teleport(this.location);
            }
        }
    }

    private final Arena arena;
    private final Set<UUID> hosts = new HashSet<>();
    private final Map<UUID, SavedPlayerState> lobbyHostStates = new HashMap<>();
    private final Map<UUID, Long> pendingInvites = new HashMap<>();
    private boolean startRequested = false;

    public EventSession(Arena arena) {
        this.arena = arena;
    }

    public Arena getArena() {
        return this.arena;
    }

    public boolean isStartRequested() {
        return this.startRequested;
    }

    public void setStartRequested(boolean startRequested) {
        this.startRequested = startRequested;
    }

    public boolean isHost(UUID uuid) {
        return this.hosts.contains(uuid);
    }

    public void addHost(UUID uuid) {
        this.hosts.add(uuid);
    }

    public void removeHost(UUID uuid) {
        this.hosts.remove(uuid);
    }

    public Set<UUID> getHosts() {
        return Collections.unmodifiableSet(this.hosts);
    }

    public void saveLobbyHostState(Player player) {
        this.lobbyHostStates.putIfAbsent(player.getUniqueId(), SavedPlayerState.capture(player));
    }

    public boolean isLobbyHost(UUID uuid) {
        return this.lobbyHostStates.containsKey(uuid);
    }

    public SavedPlayerState removeLobbyHostState(UUID uuid) {
        return this.lobbyHostStates.remove(uuid);
    }

    public void putLobbyHostState(UUID uuid, SavedPlayerState state) {
        if (state != null) {
            this.lobbyHostStates.put(uuid, state);
        }
    }

    public Map<UUID, SavedPlayerState> getLobbyHostStates() {
        return this.lobbyHostStates;
    }

    public void addInvite(UUID uuid, long expiresAtMillis) {
        this.pendingInvites.put(uuid, expiresAtMillis);
    }

    public void removeInvite(UUID uuid) {
        this.pendingInvites.remove(uuid);
    }

    public boolean hasValidInvite(UUID uuid) {
        Long expiresAt = this.pendingInvites.get(uuid);
        if (expiresAt == null) {
            return false;
        }
        if (System.currentTimeMillis() > expiresAt) {
            this.pendingInvites.remove(uuid);
            return false;
        }
        return true;
    }
}
