package com.eventhost.mbedwars;

import de.marcely.bedwars.api.GameAPI;
import de.marcely.bedwars.api.arena.Arena;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class EventCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "create", "host", "add", "invite", "accept", "start", "cancel"
    );

    private final EventHostPlugin plugin;
    private final EventManager eventManager;

    public EventCommand(EventHostPlugin plugin, EventManager eventManager) {
        this.plugin = plugin;
        this.eventManager = eventManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!hasAnyAdminPerm(sender)) {
                this.plugin.sendMessage(sender, "no-permission");
                return true;
            }
            sender.sendMessage(this.plugin.formatRaw("usage"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "create":
                return handleCreate(sender, args);
            case "host":
                return handleHost(sender, args);
            case "add":
                return handleAdd(sender, args);
            case "invite":
                return handleInvite(sender, args);
            case "accept":
                return handleAccept(sender);
            case "start":
                return handleStart(sender);
            case "cancel":
                return handleCancel(sender);
            default:
                if (!hasAnyAdminPerm(sender)) {
                    this.plugin.sendMessage(sender, "no-permission");
                    return true;
                }
                sender.sendMessage(this.plugin.formatRaw("usage"));
                return true;
        }
    }

    private boolean handleCreate(CommandSender sender, String[] args) {
        if (!hasPerm(sender, "mbedwarsevent.create")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        if (!(sender instanceof Player admin)) {
            this.plugin.sendMessage(sender, "player-only");
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(this.plugin.formatRaw("usage"));
            return true;
        }

        String arenaName = args[1];
        String roleStr = args[2].toLowerCase(Locale.ROOT);
        EventManager.CreatorRole role;
        if (roleStr.equals("host")) {
            role = EventManager.CreatorRole.HOST;
        } else if (roleStr.equals("player")) {
            role = EventManager.CreatorRole.PLAYER;
        } else {
            sender.sendMessage(this.plugin.formatRaw("usage"));
            return true;
        }

        this.eventManager.createEvent(admin, arenaName, role);
        return true;
    }

    private boolean handleHost(CommandSender sender, String[] args) {
        if (!hasPerm(sender, "mbedwarsevent.host")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        Player target = resolveTarget(sender, args);
        if (target == null) {
            return true;
        }
        this.eventManager.addHost(sender, target);
        return true;
    }

    private boolean handleAdd(CommandSender sender, String[] args) {
        if (!hasPerm(sender, "mbedwarsevent.add")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        Player target = resolveTarget(sender, args);
        if (target == null) {
            return true;
        }
        this.eventManager.addPlayer(sender, target);
        return true;
    }

    private boolean handleInvite(CommandSender sender, String[] args) {
        if (!hasPerm(sender, "mbedwarsevent.invite")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        Player target = resolveTarget(sender, args);
        if (target == null) {
            return true;
        }
        this.eventManager.invitePlayer(sender, target);
        return true;
    }

    private boolean handleAccept(CommandSender sender) {
        if (!hasPerm(sender, "mbedwarsevent.accept")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        if (!(sender instanceof Player player)) {
            this.plugin.sendMessage(sender, "player-only");
            return true;
        }
        this.eventManager.acceptInvite(player);
        return true;
    }

    private Player resolveTarget(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(this.plugin.formatRaw("usage"));
            return null;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            target = Bukkit.getPlayer(args[1]);
        }
        if (target == null || !target.isOnline()) {
            this.plugin.sendMessage(sender, "player-not-found", "{player}", args[1]);
            return null;
        }
        return target;
    }

    private boolean handleStart(CommandSender sender) {
        if (!hasPerm(sender, "mbedwarsevent.start")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        this.eventManager.startEvent(sender);
        return true;
    }

    private boolean handleCancel(CommandSender sender) {
        if (!hasPerm(sender, "mbedwarsevent.cancel")) {
            this.plugin.sendMessage(sender, "no-permission");
            return true;
        }
        this.eventManager.cancelEvent(sender);
        return true;
    }

    private boolean hasPerm(CommandSender sender, String permission) {
        return sender.hasPermission("mbedwarsevent.admin") || sender.hasPermission(permission);
    }

    private boolean hasAnyAdminPerm(CommandSender sender) {
        return hasPerm(sender, "mbedwarsevent.create")
                || hasPerm(sender, "mbedwarsevent.host")
                || hasPerm(sender, "mbedwarsevent.add")
                || hasPerm(sender, "mbedwarsevent.invite")
                || hasPerm(sender, "mbedwarsevent.start")
                || hasPerm(sender, "mbedwarsevent.cancel");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> matches = new ArrayList<>();
            for (String sub : SUBCOMMANDS) {
                if (hasPerm(sender, "mbedwarsevent." + sub) && startsWithIgnoreCase(sub, args[0])) {
                    matches.add(sub);
                }
            }
            return matches;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            if (sub.equals("create") && hasPerm(sender, "mbedwarsevent.create")) {
                List<String> arenas = new ArrayList<>();
                for (Arena arena : GameAPI.get().getArenas()) {
                    if (startsWithIgnoreCase(arena.getName(), args[1])) {
                        arenas.add(arena.getName());
                    }
                }
                return arenas;
            }
            if ((sub.equals("host") && hasPerm(sender, "mbedwarsevent.host"))
                    || (sub.equals("add") && hasPerm(sender, "mbedwarsevent.add"))
                    || (sub.equals("invite") && hasPerm(sender, "mbedwarsevent.invite"))) {
                List<String> players = new ArrayList<>();
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (startsWithIgnoreCase(online.getName(), args[1])) {
                        players.add(online.getName());
                    }
                }
                return players;
            }
        }

        if (args.length == 3 && sub.equals("create") && hasPerm(sender, "mbedwarsevent.create")) {
            List<String> roles = new ArrayList<>();
            for (String role : Arrays.asList("host", "player")) {
                if (startsWithIgnoreCase(role, args[2])) {
                    roles.add(role);
                }
            }
            return roles;
        }

        return Collections.emptyList();
    }

    private boolean startsWithIgnoreCase(String value, String prefix) {
        return value.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT));
    }
}
