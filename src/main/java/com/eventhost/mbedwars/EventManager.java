package com.eventhost.mbedwars;

import de.marcely.bedwars.api.GameAPI;
import de.marcely.bedwars.api.arena.AddPlayerCause;
import de.marcely.bedwars.api.arena.AddPlayerIssue;
import de.marcely.bedwars.api.arena.Arena;
import de.marcely.bedwars.api.arena.ArenaStatus;
import de.marcely.bedwars.api.arena.KickReason;
import de.marcely.bedwars.api.game.spectator.KickSpectatorReason;
import de.marcely.bedwars.api.game.spectator.SpectateReason;
import de.marcely.bedwars.api.game.spectator.Spectator;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class EventManager {

    public enum CreatorRole {
        HOST,
        PLAYER
    }

    private final EventHostPlugin plugin;
    private EventSession activeSession;

    public EventManager(EventHostPlugin plugin) {
        this.plugin = plugin;
    }

    public EventSession getActiveSession() {
        if (this.activeSession != null && !this.activeSession.getArena().exists()) {
            restoreAllLobbyHosts(this.activeSession, true);
            this.activeSession = null;
        }
        return this.activeSession;
    }

    public boolean isEventArena(Arena arena) {
        EventSession session = getActiveSession();
        return session != null && session.getArena().equals(arena);
    }

    public void createEvent(Player admin, String arenaName, CreatorRole role) {
        EventSession existing = getActiveSession();
        if (existing != null) {
            ArenaStatus status = existing.getArena().getStatus();
            if (status == ArenaStatus.LOBBY || status == ArenaStatus.RUNNING || status == ArenaStatus.END_LOBBY) {
                this.plugin.sendMessage(admin, "event-already-active", "{arena}", existing.getArena().getName());
                return;
            }
            restoreAllLobbyHosts(existing, true);
            this.activeSession = null;
        }

        Arena arena = GameAPI.get().getArenaByName(arenaName);
        if (arena == null) {
            this.plugin.sendMessage(admin, "arena-not-found", "{arena}", arenaName);
            return;
        }

        if (!arena.getIssues().isEmpty()) {
            this.plugin.sendMessage(admin, "arena-has-issues", "{arena}", arena.getName());
            return;
        }

        if (arena.getStatus() == ArenaStatus.STOPPED) {
            try {
                arena.setStatus(ArenaStatus.LOBBY);
            } catch (IllegalStateException ex) {
                this.plugin.sendMessage(admin, "arena-not-waiting",
                        "{arena}", arena.getName(),
                        "{status}", arena.getStatus().name());
                return;
            }
        }

        if (arena.getStatus() != ArenaStatus.LOBBY) {
            this.plugin.sendMessage(admin, "arena-not-waiting",
                    "{arena}", arena.getName(),
                    "{status}", arena.getStatus().name());
            return;
        }

        if (this.plugin.getConfig().getBoolean("clear-existing-lobby-on-create", true)) {
            arena.kickAllPlayers(KickReason.ARENA_STOP);
            arena.kickAllSpectators(KickSpectatorReason.PLUGIN);
        }

        removeFromAnyArena(admin);

        EventSession session = new EventSession(arena);
        this.activeSession = session;

        if (role == CreatorRole.HOST) {
            placeHostInLobby(session, admin);
            this.plugin.sendMessage(admin, "event-created-host", "{arena}", arena.getName());
        } else {
            AddPlayerIssue issue = arena.addPlayer(admin, null, AddPlayerCause.PLUGIN);
            if (issue != null) {
                this.activeSession = null;
                this.plugin.sendMessage(admin, "player-join-failed",
                        "{player}", admin.getName(),
                        "{arena}", arena.getName(),
                        "{reason}", issue.getId());
                return;
            }
            this.plugin.sendMessage(admin, "event-created-player", "{arena}", arena.getName());
        }
    }

    public void addHost(CommandSender sender, Player target) {
        EventSession session = getActiveSession();
        if (session == null) {
            this.plugin.sendMessage(sender, "no-active-event");
            return;
        }

        Arena arena = session.getArena();
        ArenaStatus status = arena.getStatus();

        if (status != ArenaStatus.LOBBY && status != ArenaStatus.RUNNING) {
            this.plugin.sendMessage(sender, "arena-not-waiting",
                    "{arena}", arena.getName(),
                    "{status}", status.name());
            return;
        }

        if (session.isHost(target.getUniqueId()) && (status == ArenaStatus.LOBBY || arena.isSpectating(target))) {
            this.plugin.sendMessage(sender, "already-in-event", "{player}", target.getName());
            return;
        }

        if (arena.isPlaying(target)) {
            arena.kickPlayer(target, KickReason.SPECTATE);
        } else {
            removeFromOtherArena(target, arena);
        }
        session.removeInvite(target.getUniqueId());

        if (status == ArenaStatus.LOBBY) {
            placeHostInLobby(session, target);
            this.plugin.sendMessage(sender, "host-added-lobby", "{player}", target.getName());
            if (!sender.equals(target)) {
                this.plugin.sendMessage(target, "host-target-notify", "{arena}", arena.getName());
            }
        } else {
            Spectator spectator = arena.addSpectator(target, SpectateReason.PLUGIN);
            if (spectator == null && !arena.isSpectating(target)) {
                this.plugin.sendMessage(sender, "player-join-failed",
                        "{player}", target.getName(),
                        "{arena}", arena.getName(),
                        "{reason}", "Could not add as spectator");
                return;
            }
            session.addHost(target.getUniqueId());
            this.plugin.sendMessage(sender, "host-added-running", "{player}", target.getName());
            if (!sender.equals(target)) {
                this.plugin.sendMessage(target, "host-target-notify", "{arena}", arena.getName());
            }
        }
    }

    public void addPlayer(CommandSender sender, Player target) {
        EventSession session = getActiveSession();
        if (session == null) {
            this.plugin.sendMessage(sender, "no-active-event");
            return;
        }

        Arena arena = session.getArena();
        if (arena.getStatus() != ArenaStatus.LOBBY) {
            this.plugin.sendMessage(sender, "cannot-add-player-running");
            return;
        }

        if (arena.isPlaying(target)) {
            this.plugin.sendMessage(sender, "already-in-event", "{player}", target.getName());
            return;
        }

        session.removeInvite(target.getUniqueId());
        if (!joinPlayerIntoLobby(session, target, sender)) {
            return;
        }

        this.plugin.sendMessage(sender, "player-added", "{player}", target.getName());
        if (!sender.equals(target)) {
            this.plugin.sendMessage(target, "player-target-notify", "{arena}", arena.getName());
        }
    }

    public void invitePlayer(CommandSender sender, Player target) {
        EventSession session = getActiveSession();
        if (session == null) {
            this.plugin.sendMessage(sender, "no-active-event");
            return;
        }

        Arena arena = session.getArena();
        if (arena.getStatus() != ArenaStatus.LOBBY) {
            this.plugin.sendMessage(sender, "cannot-add-player-running");
            return;
        }

        if (arena.isPlaying(target)) {
            this.plugin.sendMessage(sender, "already-in-event", "{player}", target.getName());
            return;
        }

        int expireSeconds = Math.max(5, this.plugin.getConfig().getInt("invite-expire-seconds", 60));
        session.addInvite(target.getUniqueId(), System.currentTimeMillis() + (expireSeconds * 1000L));

        String inviteText = this.plugin.formatMessage("invite-received",
                "{sender}", sender.getName(),
                "{arena}", arena.getName());
        String buttonText = this.plugin.formatRaw("invite-button");
        String hoverText = ChatColor.translateAlternateColorCodes('&',
                this.plugin.getConfig().getString("messages.invite-hover", "&aClick to join the event on &e{arena}")
                        .replace("{arena}", arena.getName()));

        TextComponent message = new TextComponent();
        message.addExtra(TextComponent.fromLegacy(inviteText));

        TextComponent button = new TextComponent(TextComponent.fromLegacy(buttonText));
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/event accept"));
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new Text(new BaseComponent[]{TextComponent.fromLegacy(hoverText)})));
        message.addExtra(button);

        target.spigot().sendMessage(message);
        this.plugin.sendMessage(sender, "player-invited",
                "{player}", target.getName(),
                "{seconds}", String.valueOf(expireSeconds));
    }

    public void acceptInvite(Player player) {
        EventSession session = getActiveSession();
        if (session == null) {
            this.plugin.sendMessage(player, "no-active-event");
            return;
        }

        Arena arena = session.getArena();
        if (arena.getStatus() != ArenaStatus.LOBBY) {
            this.plugin.sendMessage(player, "cannot-add-player-running");
            return;
        }

        if (arena.isPlaying(player)) {
            session.removeInvite(player.getUniqueId());
            this.plugin.sendMessage(player, "already-in-event", "{player}", player.getName());
            return;
        }

        if (!session.hasValidInvite(player.getUniqueId())) {
            this.plugin.sendMessage(player, "no-pending-invite");
            return;
        }

        if (!joinPlayerIntoLobby(session, player, player)) {
            return;
        }

        session.removeInvite(player.getUniqueId());
        this.plugin.sendMessage(player, "player-target-notify", "{arena}", arena.getName());
    }

    private boolean joinPlayerIntoLobby(EventSession session, Player target, CommandSender feedbackReceiver) {
        Arena arena = session.getArena();
        boolean wasHost = session.isHost(target.getUniqueId());
        EventSession.SavedPlayerState savedHostState = null;

        if (wasHost) {
            savedHostState = session.removeLobbyHostState(target.getUniqueId());
            if (savedHostState != null) {
                savedHostState.restoreAttributes(target);
                savedHostState.restoreLocation(target);
            } else {
                target.setGameMode(GameMode.SURVIVAL);
            }
        } else {
            removeFromOtherArena(target, arena);
        }

        AddPlayerIssue issue = arena.addPlayer(target, null, AddPlayerCause.PLUGIN);
        if (issue != null) {
            if (wasHost) {
                if (savedHostState != null) {
                    session.putLobbyHostState(target.getUniqueId(), savedHostState);
                } else {
                    session.saveLobbyHostState(target);
                }
                teleportHostToLobby(arena, target);
                applyLobbyHostMode(target);
                showHostToArenaPlayers(session, target);
            }
            this.plugin.sendMessage(feedbackReceiver, "player-join-failed",
                    "{player}", target.getName(),
                    "{arena}", arena.getName(),
                    "{reason}", issue.getId());
            return false;
        }

        if (wasHost) {
            session.removeHost(target.getUniqueId());
        }
        return true;
    }

    public void startEvent(CommandSender sender) {
        EventSession session = getActiveSession();
        if (session == null) {
            this.plugin.sendMessage(sender, "no-active-event");
            return;
        }

        Arena arena = session.getArena();
        if (arena.getStatus() != ArenaStatus.LOBBY) {
            this.plugin.sendMessage(sender, "arena-not-waiting",
                    "{arena}", arena.getName(),
                    "{status}", arena.getStatus().name());
            return;
        }

        if (arena.getPlayers().isEmpty()) {
            this.plugin.sendMessage(sender, "no-players-to-start");
            return;
        }

        int countdownSeconds = Math.max(0, this.plugin.getConfig().getInt("start-countdown-seconds", 0));
        session.setStartRequested(true);

        if (countdownSeconds <= 0) {
            forceStartArena(sender, session, arena);
        } else {
            boolean applied = arena.setLobbyTimeRemaining(countdownSeconds, true);
            if (!applied) {
                forceStartArena(sender, session, arena);
            } else {
                this.plugin.sendMessage(sender, "event-countdown-started",
                        "{arena}", arena.getName(),
                        "{seconds}", String.valueOf(countdownSeconds));
            }
        }
    }

    private void forceStartArena(CommandSender sender, EventSession session, Arena arena) {
        try {
            arena.setStatus(ArenaStatus.RUNNING);
            this.plugin.sendMessage(sender, "event-started", "{arena}", arena.getName());
        } catch (IllegalStateException ex) {
            session.setStartRequested(false);
            this.plugin.sendMessage(sender, "event-start-failed",
                    "{arena}", arena.getName(),
                    "{reason}", ex.getMessage() != null ? ex.getMessage() : "Conditions not met");
        }
    }

    public void promoteWaitingHostsToSpectators(Arena arena) {
        EventSession session = getActiveSession();
        if (session == null || !session.getArena().equals(arena)) {
            return;
        }
        if (arena.getStatus() != ArenaStatus.RUNNING) {
            return;
        }

        List<UUID> hostIds = new ArrayList<>(session.getHosts());
        for (UUID uuid : hostIds) {
            Player host = Bukkit.getPlayer(uuid);
            if (host == null || !host.isOnline()) {
                session.removeLobbyHostState(uuid);
                continue;
            }

            EventSession.SavedPlayerState saved = session.removeLobbyHostState(uuid);
            if (arena.isSpectating(host)) {
                continue;
            }

            if (saved != null) {
                saved.restoreAttributes(host);
                saved.restoreLocation(host);
            }

            Spectator spectator = arena.addSpectator(host, SpectateReason.PLUGIN);
            if (spectator == null && !arena.isSpectating(host)) {
                session.removeHost(uuid);
                this.plugin.getLogger().warning("Could not promote waiting host " + host.getName()
                        + " to spectator in arena " + arena.getName());
                if (GameAPI.get().getHubPosition() != null) {
                    GameAPI.get().sendToHub(host, false);
                }
            }
        }
    }

    public void handleLobbyHostQuit(Player player) {
        restoreAndRemoveLobbyHost(player);
    }

    public void releaseLobbyHostOnExternalJoin(Player player) {
        restoreAndRemoveLobbyHost(player);
    }

    private void restoreAndRemoveLobbyHost(Player player) {
        EventSession session = getActiveSession();
        if (session == null) {
            return;
        }
        EventSession.SavedPlayerState saved = session.removeLobbyHostState(player.getUniqueId());
        if (saved != null) {
            session.removeHost(player.getUniqueId());
            saved.restoreAttributes(player);
            saved.restoreLocation(player);
            checkEmptyLobbyReset(session.getArena());
        }
    }

    public void checkEmptyLobbyReset(Arena arena) {
        EventSession session = getActiveSession();
        if (session == null || !session.getArena().equals(arena)) {
            return;
        }
        if (arena.getStatus() == ArenaStatus.LOBBY
                && arena.getPlayers().isEmpty()
                && session.getLobbyHostStates().isEmpty()) {
            handleSessionEnded(arena);
        }
    }

    public void cancelEvent(CommandSender sender) {
        EventSession session = getActiveSession();
        if (session == null) {
            this.plugin.sendMessage(sender, "no-active-event");
            return;
        }

        Arena arena = session.getArena();
        ArenaStatus status = arena.getStatus();
        if (status == ArenaStatus.LOBBY || status == ArenaStatus.RUNNING || status == ArenaStatus.END_LOBBY) {
            arena.kickAllPlayers(KickReason.ARENA_STOP);
            arena.kickAllSpectators(KickSpectatorReason.PLUGIN);
        }

        handleSessionEnded(arena);
        this.plugin.sendMessage(sender, "event-cancelled", "{arena}", arena.getName());
    }

    public void handleSessionEnded(Arena arena) {
        EventSession session = getActiveSession();
        if (session == null || !session.getArena().equals(arena)) {
            return;
        }
        restoreAllLobbyHosts(session, true);
        this.activeSession = null;
    }

    public void cleanupOnDisable() {
        EventSession session = getActiveSession();
        if (session != null) {
            restoreAllLobbyHosts(session, false);
            this.activeSession = null;
        }
    }

    private void placeHostInLobby(EventSession session, Player host) {
        session.addHost(host.getUniqueId());
        session.saveLobbyHostState(host);

        teleportHostToLobby(session.getArena(), host);
        applyLobbyHostMode(host);
        showHostToArenaPlayers(session, host);

        Bukkit.getScheduler().runTask(this.plugin, () -> {
            EventSession current = getActiveSession();
            if (current == session && host.isOnline()
                    && current.isLobbyHost(host.getUniqueId())
                    && current.getArena().getStatus() == ArenaStatus.LOBBY) {
                applyLobbyHostMode(host);
                showHostToArenaPlayers(current, host);
            }
        });
    }

    public void teleportHostToLobby(Arena arena, Player host) {
        Location lobbyLocation = arena.getLobbyLocation();
        if (lobbyLocation != null && lobbyLocation.getWorld() != null) {
            host.teleport(lobbyLocation);
        } else {
            arena.teleportHere(host, false);
        }
        host.setFallDistance(0f);
        host.setFireTicks(0);
    }

    private void applyLobbyHostMode(Player host) {
        host.setGameMode(GameMode.ADVENTURE);
        host.setAllowFlight(true);
        host.setFlying(true);
        host.setCollidable(false);
        host.setFallDistance(0f);
        host.setFireTicks(0);
    }

    public void showLobbyHostsToPlayer(Arena arena, Player viewer) {
        EventSession session = getActiveSession();
        if (session == null || !session.getArena().equals(arena) || !viewer.isOnline()) {
            return;
        }
        for (UUID hostId : session.getLobbyHostStates().keySet()) {
            Player host = Bukkit.getPlayer(hostId);
            if (host != null && host.isOnline() && !host.equals(viewer)) {
                ensureVisiblePair(viewer, host);
            }
        }
    }

    private void showHostToArenaPlayers(EventSession session, Player host) {
        if (!host.isOnline()) {
            return;
        }
        for (Player player : session.getArena().getPlayers()) {
            if (player.isOnline() && !player.equals(host)) {
                ensureVisiblePair(player, host);
            }
        }
        for (UUID otherId : session.getLobbyHostStates().keySet()) {
            Player other = Bukkit.getPlayer(otherId);
            if (other != null && other.isOnline() && !other.equals(host)) {
                ensureVisiblePair(other, host);
            }
        }
    }

    private void ensureVisiblePair(Player a, Player b) {
        revealPlayer(a, b);
        revealPlayer(b, a);
    }

    private void revealPlayer(Player viewer, Player target) {
        viewer.showPlayer(this.plugin, target);
        if (!viewer.canSee(target)) {
            Plugin mbedwars = Bukkit.getPluginManager().getPlugin("MBedwars");
            if (mbedwars != null) {
                viewer.showPlayer(mbedwars, target);
            }
        }
    }

    private void restoreAllLobbyHosts(EventSession session, boolean preferHub) {
        List<UUID> uuids = new ArrayList<>(session.getLobbyHostStates().keySet());
        for (UUID uuid : uuids) {
            EventSession.SavedPlayerState saved = session.removeLobbyHostState(uuid);
            Player host = Bukkit.getPlayer(uuid);
            if (host == null || !host.isOnline() || saved == null) {
                continue;
            }

            saved.restoreAttributes(host);
            if (preferHub && GameAPI.get().getHubPosition() != null) {
                GameAPI.get().sendToHub(host, false);
            } else {
                saved.restoreLocation(host);
            }
        }
    }

    private void removeFromAnyArena(Player player) {
        Arena current = GameAPI.get().getArenaByPlayer(player);
        if (current != null) {
            current.kickPlayer(player, KickReason.PLUGIN);
        }
        Spectator spectator = GameAPI.get().getSpectatorByPlayer(player);
        if (spectator != null) {
            spectator.kick(KickSpectatorReason.PLUGIN);
        }
    }

    private void removeFromOtherArena(Player player, Arena targetArena) {
        Arena current = GameAPI.get().getArenaByPlayer(player);
        if (current != null && !current.equals(targetArena)) {
            current.kickPlayer(player, KickReason.PLUGIN);
        }
        Spectator spectator = GameAPI.get().getSpectatorByPlayer(player);
        if (spectator != null && !spectator.getArena().equals(targetArena)) {
            spectator.kick(KickSpectatorReason.PLUGIN);
        }
    }
}
