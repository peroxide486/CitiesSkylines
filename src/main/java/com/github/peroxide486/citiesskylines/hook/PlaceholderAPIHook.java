package com.github.peroxide486.citiesskylines.hook;

import com.github.peroxide486.citiesskylines.CitiesSkylines;
import com.github.peroxide486.citiesskylines.city.Citizen;
import com.github.peroxide486.citiesskylines.city.CitizenActivity;
import com.github.peroxide486.citiesskylines.city.CitizenService;
import com.github.peroxide486.citiesskylines.city.City;
import com.github.peroxide486.citiesskylines.city.CityService;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;

public class PlaceholderAPIHook extends PlaceholderExpansion {
    private final CitiesSkylines plugin;
    private final CityService cityService;
    private final CitizenService citizenService;

    public PlaceholderAPIHook(CitiesSkylines plugin, CityService cityService, CitizenService citizenService) {
        this.plugin = plugin;
        this.cityService = cityService;
        this.citizenService = citizenService;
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

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return null;
        }
        City city = cityService.findCityByMayor(player.getUniqueId()).orElse(null);
        if (city == null) {
            return "";
        }
        List<Citizen> residents = citizenService.citizensOfCity(city.id());
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "city_name" -> city.name();
            case "city_chunks" -> Integer.toString(city.chunks().size());
            case "city_citizens" -> Integer.toString(residents.size());
            case "city_working" -> Long.toString(residents.stream()
                    .filter(citizen -> citizen.activity() == CitizenActivity.WORKING).count());
            case "city_active" -> cityService.isActive(city) ? "yes" : "no";
            default -> null;
        };
    }
}
