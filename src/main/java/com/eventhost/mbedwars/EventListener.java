package com.eventhost.mbedwars;

import de.marcely.bedwars.api.arena.AddPlayerCause;
import de.marcely.bedwars.api.arena.AddPlayerIssue;
import de.marcely.bedwars.api.arena.Arena;
import de.marcely.bedwars.api.arena.ArenaStatus;
import de.marcely.bedwars.api.event.arena.ArenaLobbyCountdownStartEvent;
import de.marcely.bedwars.api.event.arena.ArenaStatusChangeEvent;
import de.marcely.bedwars.api.event.arena.RoundEndEvent;
import de.marcely.bedwars.api.event.arena.RoundStartEvent;
import de.marcely.bedwars.api.event.player.PlayerJoinArenaEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public class EventListener implements Listener {

    private static final String EVENT_ONLY_ISSUE_ID = "EVENT_RESERVED";

    private final EventHostPlugin plugin;
    private final EventManager eventManager;

    public EventListener(EventHostPlugin plugin, EventManager eventManager) {
        this.plugin = plugin;
        this.eventManager = eventManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLobbyCountdownStart(ArenaLobbyCountdownStartEvent event) {
        if (!this.plugin.getConfig().getBoolean("prevent-auto-start", true)) {
            return;
        }

        EventSession session = this.eventManager.getActiveSession();
        if (session != null && session.getArena().equals(event.getArena()) && !session.isStartRequested()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoinArena(PlayerJoinArenaEvent event) {
        if (!this.plugin.getConfig().getBoolean("restrict-public-join", true)) {
            return;
        }

        EventSession session = this.eventManager.getActiveSession();
        if (session == null || !session.getArena().equals(event.getArena())) {
            return;
        }

        if (event.getArena().getStatus() == ArenaStatus.LOBBY && event.getCause() != AddPlayerCause.PLUGIN) {
            AddPlayerIssue issue = AddPlayerIssue.construct(
                    EVENT_ONLY_ISSUE_ID,
                    this.plugin.formatRaw("public-join-blocked")
            );
            event.addIssue(issue);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRoundStart(RoundStartEvent event) {
        Arena arena = event.getArena();
        if (!this.eventManager.isEventArena(arena)) {
            return;
        }

        Bukkit.getScheduler().runTask(this.plugin, () ->
                this.eventManager.promoteWaitingHostsToSpectators(arena));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRoundEnd(RoundEndEvent event) {
        if (this.eventManager.isEventArena(event.getArena())) {
            this.eventManager.handleSessionEnded(event.getArena());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onArenaStatusChange(ArenaStatusChangeEvent event) {
        Arena arena = event.getArena();
        if (!this.eventManager.isEventArena(arena)) {
            return;
        }

        ArenaStatus next = event.getNewStatus();
        if (next == ArenaStatus.RESETTING || next == ArenaStatus.STOPPED) {
            this.eventManager.handleSessionEnded(arena);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.eventManager.handleLobbyHostQuit(event.getPlayer());
    }
}
