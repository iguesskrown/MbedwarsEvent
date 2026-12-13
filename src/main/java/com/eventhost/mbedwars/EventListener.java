package com.eventhost.mbedwars;

import de.marcely.bedwars.api.arena.AddPlayerCause;
import de.marcely.bedwars.api.arena.AddPlayerIssue;
import de.marcely.bedwars.api.arena.Arena;
import de.marcely.bedwars.api.arena.ArenaStatus;
import de.marcely.bedwars.api.event.arena.ArenaLobbyCountdownCancelEvent;
import de.marcely.bedwars.api.event.arena.ArenaLobbyCountdownStartEvent;
import de.marcely.bedwars.api.event.arena.ArenaStatusChangeEvent;
import de.marcely.bedwars.api.event.arena.RoundEndEvent;
import de.marcely.bedwars.api.event.arena.RoundStartEvent;
import de.marcely.bedwars.api.event.player.PlayerJoinArenaEvent;
import de.marcely.bedwars.api.event.player.PlayerQuitArenaEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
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

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLobbyCountdownCancel(ArenaLobbyCountdownCancelEvent event) {
        EventSession session = this.eventManager.getActiveSession();
        if (session != null && session.getArena().equals(event.getArena())
                && event.getArena().getStatus() == ArenaStatus.LOBBY) {
            session.setStartRequested(false);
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

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoinArenaAccepted(PlayerJoinArenaEvent event) {
        if (event.hasIssues()) {
            return;
        }
        EventSession session = this.eventManager.getActiveSession();
        if (session == null) {
            return;
        }
        if (session.isLobbyHost(event.getPlayer().getUniqueId())) {
            this.eventManager.releaseLobbyHostOnExternalJoin(event.getPlayer());
        } else if (session.getArena().equals(event.getArena())
                && event.getArena().getStatus() == ArenaStatus.LOBBY) {
            Arena arena = event.getArena();
            Player player = event.getPlayer();
            Bukkit.getScheduler().runTask(this.plugin, () ->
                    this.eventManager.showLobbyHostsToPlayer(arena, player));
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
        ArenaStatus previous = event.getOldStatus();
        if (next == ArenaStatus.RESETTING
                || next == ArenaStatus.STOPPED
                || (next == ArenaStatus.LOBBY && previous != ArenaStatus.STOPPED && previous != ArenaStatus.LOBBY)) {
            this.eventManager.handleSessionEnded(arena);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuitArena(PlayerQuitArenaEvent event) {
        Arena arena = event.getArena();
        if (!this.eventManager.isEventArena(arena)) {
            return;
        }

        Bukkit.getScheduler().runTask(this.plugin, () ->
                this.eventManager.checkEmptyLobbyReset(arena));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.eventManager.handleLobbyHostQuit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        EventSession session = getLobbyHostSession(player);
        if (session == null) {
            return;
        }
        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            this.eventManager.teleportHostToLobby(session.getArena(), player);
            player.setAllowFlight(true);
            player.setFlying(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player damager && getLobbyHostSession(damager) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostHunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && getLobbyHostSession(player) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostDropItem(PlayerDropItemEvent event) {
        if (getLobbyHostSession(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostPickupItem(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && getLobbyHostSession(player) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostBlockBreak(BlockBreakEvent event) {
        if (getLobbyHostSession(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLobbyHostBlockPlace(BlockPlaceEvent event) {
        if (getLobbyHostSession(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    private EventSession getLobbyHostSession(Player player) {
        EventSession session = this.eventManager.getActiveSession();
        if (session == null || !session.isLobbyHost(player.getUniqueId())) {
            return null;
        }
        return session;
    }
}
