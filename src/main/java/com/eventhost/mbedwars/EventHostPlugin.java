package com.eventhost.mbedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Level;

public class EventHostPlugin extends JavaPlugin {

    private EventHostAddon addon;
    private EventManager eventManager;
    private FileConfiguration addonConfig;
    private File addonConfigFile;

    @Override
    public void onEnable() {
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

        saveDefaultConfig();
        reloadConfig();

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

    public File getAddonDataFolder() {
        if (this.addon != null && this.addon.isRegistered()) {
            File folder = this.addon.getDataFolder();
            if (folder != null) {
                return folder;
            }
        }
        return super.getDataFolder();
    }

    @Override
    public FileConfiguration getConfig() {
        if (this.addonConfig == null) {
            reloadConfig();
        }
        return this.addonConfig;
    }

    @Override
    public void reloadConfig() {
        File folder = getAddonDataFolder();
        if (!folder.exists()) {
            folder.mkdirs();
        }
        this.addonConfigFile = new File(folder, "config.yml");
        this.addonConfig = YamlConfiguration.loadConfiguration(this.addonConfigFile);

        try (InputStream defaultStream = getResource("config.yml")) {
            if (defaultStream != null) {
                YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
                this.addonConfig.setDefaults(defaultConfig);
            }
        } catch (IOException ex) {
            getLogger().log(Level.WARNING, "Could not load default config.yml", ex);
        }
    }

    @Override
    public void saveDefaultConfig() {
        File folder = getAddonDataFolder();
        if (!folder.exists()) {
            folder.mkdirs();
        }
        File targetFile = new File(folder, "config.yml");
        if (targetFile.exists()) {
            return;
        }
        try (InputStream in = getResource("config.yml")) {
            if (in != null) {
                Files.copy(in, targetFile.toPath());
            }
        } catch (IOException ex) {
            getLogger().log(Level.WARNING, "Could not save default config.yml to " + targetFile.getPath(), ex);
        }
    }

    @Override
    public void saveConfig() {
        if (this.addonConfig == null || this.addonConfigFile == null) {
            return;
        }
        try {
            this.addonConfig.save(this.addonConfigFile);
        } catch (IOException ex) {
            getLogger().log(Level.SEVERE, "Could not save config to " + this.addonConfigFile, ex);
        }
    }

    public EventManager getEventManager() {
        return this.eventManager;
    }

    public String formatMessage(String key, String... replacements) {
        String prefix = getConfig().getString("messages.prefix", "&8[&bEvent&8] &r");
        String raw = getConfig().getString("messages." + key, key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            String keyToken = replacements[i];
            String value = replacements[i + 1] != null ? replacements[i + 1] : "";
            raw = raw.replace(keyToken, value);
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
