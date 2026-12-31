package com.github.peroxide486.citiesskylines;

import com.github.peroxide486.citiesskylines.hook.PlaceholderAPIHook;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class CitiesSkylines extends JavaPlugin {

    @Override
    public void onEnable() {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new PlaceholderAPIHook(this).register();
        } else {
            getLogger().warning("Could not find PlaceholderAPI! The relevant module has been disabled!");
        }
    }

    @Override
    public void onDisable() {

    }
}
