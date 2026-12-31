package com.github.peroxide486.citiesskylines.hook;

import com.github.peroxide486.citiesskylines.CitiesSkylines;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.jetbrains.annotations.NotNull;

public class PlaceholderAPIHook extends PlaceholderExpansion {
    private final CitiesSkylines plugin;

    public PlaceholderAPIHook(CitiesSkylines plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "citiesskylines";
    }

    @Override
    public @NotNull String getAuthor() {
        return "peroxide486";
    }

    @Override
    public @NotNull String getVersion() {
        return "0.1.0";
    }
}
