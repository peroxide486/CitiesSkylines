package com.github.peroxide486.citiesskylines.command;

import com.github.peroxide486.citiesskylines.CitiesSkylines;
import com.github.peroxide486.citiesskylines.city.Citizen;
import com.github.peroxide486.citiesskylines.city.CitizenActivity;
import com.github.peroxide486.citiesskylines.city.City;
import com.github.peroxide486.citiesskylines.city.Poi;
import com.github.peroxide486.citiesskylines.city.PoiType;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * /city：建城、扩地、登记 POI 与查看城市概览。参数只做解析，规则全部委托 CityService。
 */
public final class CityCommand implements BasicCommand {
    private final CitiesSkylines plugin;

    public CityCommand(CitiesSkylines plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSourceStack source, String[] args) {
        if (args.length == 0) {
            usage(source);
            return;
        }
        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "create" -> create(source, args);
                case "claim" -> claim(source);
                case "info" -> info(source, args);
                case "poi" -> poi(source, args);
                default -> usage(source);
            }
        } catch (IllegalArgumentException | IllegalStateException ex) {
            source.sendFailure(Component.text(ex.getMessage(), NamedTextColor.RED));
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack source, String[] args) {
        if (args.length == 0) {
            return List.of("create", "claim", "info", "poi");
        }
        if (args.length == 1) {
            return filter(List.of("create", "claim", "info", "poi"), args[0]);
        }
        if (args[0].equalsIgnoreCase("poi")) {
            if (args.length == 2) {
                return filter(List.of("add", "list"), args[1]);
            }
            if (args.length == 3 && args[1].equalsIgnoreCase("add")) {
                return filter(List.of("home", "farm"), args[2]);
            }
        }
        if (args[0].equalsIgnoreCase("info") && args.length == 2) {
            return filter(plugin.cityService().allCities().stream().map(City::name).toList(), args[1]);
        }
        return List.of();
    }

    private void create(CommandSourceStack source, String[] args) {
        Player player = requirePlayer(source);
        if (player == null) {
            return;
        }
        if (args.length != 2) {
            source.sendFailure(Component.text("用法：/city create <城市名>"));
            return;
        }
        City city = plugin.cityService().createCity(
                player.getUniqueId(), player.getName(), args[1], player.getWorld().getName(),
                player.getLocation().getBlockX() >> 4, player.getLocation().getBlockZ() >> 4
        );
        source.sendSuccess(Component.text("已创建城市「" + city.name() + "」，初始 3×3 区块领地生效。", NamedTextColor.GREEN), false);
    }

    private void claim(CommandSourceStack source) {
        Player player = requirePlayer(source);
        if (player == null) {
            return;
        }
        City city = plugin.cityService().claimChunk(
                player.getUniqueId(), player.getWorld().getName(),
                player.getLocation().getBlockX() >> 4, player.getLocation().getBlockZ() >> 4
        );
        source.sendSuccess(Component.text("已认领当前区块；「" + city.name() + "」现有 " + city.chunks().size() + " 个区块。", NamedTextColor.GREEN), false);
    }

    private void info(CommandSourceStack source, String[] args) {
        City city;
        if (args.length >= 2) {
            city = plugin.cityService().findCityByName(args[1]).orElse(null);
        } else if (source.getSender() instanceof Player player) {
            city = plugin.cityService().findCityByMayor(player.getUniqueId()).orElse(null);
        } else {
            city = null;
        }
        if (city == null) {
            source.sendFailure(Component.text("找不到城市。用法：/city info [城市名]"));
            return;
        }
        List<Citizen> residents = plugin.citizenService().citizensOfCity(city.id());
        long working = residents.stream().filter(citizen -> citizen.activity() == CitizenActivity.WORKING).count();
        source.sendSuccess(Component.text("城市「" + city.name() + "」 市长=" + city.mayorName()
                + " 维度=" + city.worldName() + " 区块=" + city.chunks().size()
                + " 居民=" + residents.size() + " 在岗=" + working
                + " POI=" + plugin.cityService().poisOfCity(city.id()).size()
                + (plugin.cityService().isActive(city) ? " 状态=激活" : " 状态=休眠（市长离线）"), NamedTextColor.AQUA), false);
    }

    private void poi(CommandSourceStack source, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("list")) {
            Player player = requirePlayer(source);
            if (player == null) {
                return;
            }
            City city = plugin.cityService().findCityByMayor(player.getUniqueId()).orElse(null);
            if (city == null) {
                source.sendFailure(Component.text("你当前不是任何城市的市长。"));
                return;
            }
            if (plugin.cityService().poisOfCity(city.id()).isEmpty()) {
                source.sendSuccess(Component.text("本城尚未登记 POI。", NamedTextColor.GRAY), false);
                return;
            }
            for (Poi poi : plugin.cityService().poisOfCity(city.id())) {
                source.sendSuccess(Component.text(poi.type() + " " + poi.name() + " @ "
                        + poi.x() + "," + poi.y() + "," + poi.z() + " 半径=" + poi.radius()
                        + " 容量=" + poi.capacity(), NamedTextColor.GRAY), false);
            }
            return;
        }
        if (args.length < 4 || !args[1].equalsIgnoreCase("add")) {
            source.sendFailure(Component.text("用法：/city poi add <home|farm> <名称> [半径] 或 /city poi list"));
            return;
        }
        Player player = requirePlayer(source);
        if (player == null) {
            return;
        }
        PoiType type = switch (args[2].toLowerCase(Locale.ROOT)) {
            case "home" -> PoiType.HOME;
            case "farm" -> PoiType.FARM;
            default -> throw new IllegalArgumentException("POI 类型只能是 home 或 farm");
        };
        int radius = 0;
        if (args.length >= 5) {
            try {
                radius = Integer.parseInt(args[4]);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("农田半径必须是整数");
            }
        }
        Poi poi = plugin.cityService().addPoi(
                player.getUniqueId(), type, args[3], player.getWorld().getName(),
                player.getLocation().getBlockX(), player.getLocation().getBlockY(), player.getLocation().getBlockZ(), radius
        );
        source.sendSuccess(Component.text("已登记 " + poi.type() + " POI「" + poi.name() + "」"
                + (poi.type() == PoiType.FARM ? "，半径 " + poi.radius() : "") + "。", NamedTextColor.GREEN), false);
    }

    private static Player requirePlayer(CommandSourceStack source) {
        CommandSender sender = source.getSender();
        if (sender instanceof Player player) {
            return player;
        }
        source.sendFailure(Component.text("该子命令必须由玩家在游戏内执行，以便读取所在区块与站立位置。"));
        return null;
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }

    private static void usage(CommandSourceStack source) {
        source.sendFailure(Component.text("用法：/city create <名字> | claim | info [名字] | poi add <home|farm> <名字> [半径] | poi list"));
    }
}
