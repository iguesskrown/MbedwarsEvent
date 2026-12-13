package com.eventhost.mbedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class EventHostPlugin extends JavaPlugin {

    private EventHostAddon addon;
    private EventManager eventManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.addon = new EventHostAddon(this);
        try {
            if (!this.addon.register()) {
                getLogger().warning("Could not register MBedwars addon (name conflict or cancelled).");
            }
        } catch (IllegalStateException ex) {
            getLogger().severe("Failed to register MBedwars addon: " + ex.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.eventManager = new EventManager(this);

        PluginCommand command = getCommand("event");
        if (command != null) {
            EventCommand executor = new EventCommand(this, this.eventManager);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().severe("Command 'event' is missing from plugin.yml!");
        }

        Bukkit.getPluginManager().registerEvents(new EventListener(this, this.eventManager), this);
        getLogger().info("MBedwarsEventHost enabled.");
    }

    @Override
    public void onDisable() {
        if (this.eventManager != null) {
            this.eventManager.cleanupOnDisable();
        }
        if (this.addon != null && this.addon.isRegistered()) {
            this.addon.unregister();
        }
    }

    public EventManager getEventManager() {
        return this.eventManager;
    }

    public String formatMessage(String key, String... replacements) {
        String prefix = getConfig().getString("messages.prefix", "&8[&bEvent&8] &r");
        String raw = getConfig().getString("messages." + key, key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            raw = raw.replace(replacements[i], replacements[i + 1]);
        }
        return ChatColor.translateAlternateColorCodes('&', prefix + raw);
    }

    public String formatRaw(String key) {
        String raw = getConfig().getString("messages." + key, key);
        return ChatColor.translateAlternateColorCodes('&', raw);
    }

    public void sendMessage(CommandSender sender, String key, String... replacements) {
        sender.sendMessage(formatMessage(key, replacements));
    }
}
