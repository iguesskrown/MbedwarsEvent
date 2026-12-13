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
            arena.setStatus(ArenaStatus.LOBBY);
        }

        if (arena.getStatus() != ArenaStatus.LOBBY) {
            this.plugin.sendMessage(admin, "arena-not-waiting",
                    "{arena}", arena.getName(),
                    "{status}", arena.getStatus().name());
            return;
        }

        if (this.plugin.getConfig().getBoolean("clear-existing-lobby-on-create", true)) {
            arena.kickAllPlayers(KickReason.ARENA_STOP);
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
            session.addHost(target.getUniqueId());
            Spectator spectator = arena.addSpectator(target, SpectateReason.PLUGIN);
            if (spectator == null && !arena.isSpectating(target)) {
                this.plugin.sendMessage(sender, "player-join-failed",
                        "{player}", target.getName(),
                        "{arena}", arena.getName(),
                        "{reason}", "Could not add as spectator");
                return;
            }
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
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(hoverText)));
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
        if (session.isHost(target.getUniqueId())) {
            session.removeHost(target.getUniqueId());
            EventSession.SavedPlayerState saved = session.removeLobbyHostState(target.getUniqueId());
            if (saved != null) {
                saved.restoreAttributes(target);
            } else {
                target.setGameMode(GameMode.SURVIVAL);
            }
        } else {
            removeFromOtherArena(target, arena);
        }

        AddPlayerIssue issue = arena.addPlayer(target, null, AddPlayerCause.PLUGIN);
        if (issue != null) {
            this.plugin.sendMessage(feedbackReceiver, "player-join-failed",
                    "{player}", target.getName(),
                    "{arena}", arena.getName(),
                    "{reason}", issue.getId());
            return false;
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
            try {
                arena.setStatus(ArenaStatus.RUNNING);
                this.plugin.sendMessage(sender, "event-started", "{arena}", arena.getName());
            } catch (IllegalStateException ex) {
                session.setStartRequested(false);
                this.plugin.sendMessage(sender, "event-start-failed",
                        "{arena}", arena.getName(),
                        "{reason}", ex.getMessage() != null ? ex.getMessage() : "Conditions not met");
            }
        } else {
            boolean applied = arena.setLobbyTimeRemaining(countdownSeconds, true);
            if (!applied) {
                try {
                    arena.setStatus(ArenaStatus.RUNNING);
                    this.plugin.sendMessage(sender, "event-started", "{arena}", arena.getName());
                } catch (IllegalStateException ex) {
                    session.setStartRequested(false);
                    this.plugin.sendMessage(sender, "event-start-failed",
                            "{arena}", arena.getName(),
                            "{reason}", ex.getMessage() != null ? ex.getMessage() : "Conditions not met");
                }
            } else {
                this.plugin.sendMessage(sender, "event-countdown-started",
                        "{arena}", arena.getName(),
                        "{seconds}", String.valueOf(countdownSeconds));
            }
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
            if (saved != null) {
                saved.restoreAttributes(host);
            }

            if (!arena.isSpectating(host)) {
                arena.addSpectator(host, SpectateReason.PLUGIN);
            }
        }
    }

    public void handleLobbyHostQuit(Player player) {
        EventSession session = getActiveSession();
        if (session == null) {
            return;
        }
        EventSession.SavedPlayerState saved = session.removeLobbyHostState(player.getUniqueId());
        if (saved != null) {
            saved.restoreAttributes(player);
            if (saved.location() != null && saved.location().getWorld() != null) {
                player.teleport(saved.location());
            }
        }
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

        Arena arena = session.getArena();
        Location lobbyLocation = arena.getLobbyLocation();
        if (lobbyLocation != null && lobbyLocation.getWorld() != null) {
            host.teleport(lobbyLocation);
        } else {
            arena.teleportHere(host, false);
        }
        host.setGameMode(GameMode.SPECTATOR);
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
            } else if (saved.location() != null && saved.location().getWorld() != null) {
                host.teleport(saved.location());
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
