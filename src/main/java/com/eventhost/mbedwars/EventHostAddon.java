package com.eventhost.mbedwars;

import de.marcely.bedwars.api.BedwarsAddon;
import org.bukkit.plugin.Plugin;

public class EventHostAddon extends BedwarsAddon {

    public EventHostAddon(Plugin plugin) {
        super(plugin);
    }

    @Override
    public String getName() {
        return "EventHost";
    }

    @Override
    public String getVersion() {
        return getPlugin().getDescription().getVersion();
    }
}
