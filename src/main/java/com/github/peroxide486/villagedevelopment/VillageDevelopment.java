package com.github.peroxide486.villagedevelopment;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class VillageDevelopment extends JavaPlugin {

    @Override
    public void onEnable() {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            //Bukkit.getPluginManager().registerEvents(this, this);
        } else {
            getLogger().warning("Could not find PlaceholderAPI! The relevant module has been disabled!");
        }
    }

    @Override
    public void onDisable() {

    }
}
