package com.github.peroxide486.citiesskylines.command;

import com.github.peroxide486.citiesskylines.CitiesSkylines;
import com.github.peroxide486.citiesskylines.city.Citizen;
import com.github.peroxide486.citiesskylines.city.CitizenActivity;
import com.github.peroxide486.citiesskylines.city.City;
import com.github.peroxide486.citiesskylines.npc.NpcDisplayService;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /citizen：雇佣、解雇与查看居民。由市长（或控制台）操作，显示同步和导航由各自的服务负责。
 */
public final class CitizenCommand implements BasicCommand {
    private final CitiesSkylines plugin;

    public CitizenCommand(CitiesSkylines plugin) {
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
                case "hire" -> hire(source, args);
                case "fire" -> fire(source, args);
                case "list" -> list(source);
                default -> usage(source);
            }
        } catch (IllegalArgumentException | IllegalStateException ex) {
            source.sendFailure(Component.text(ex.getMessage(), NamedTextColor.RED));
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack source, String[] args) {
        if (args.length == 0) {
            return List.of("hire", "fire", "list");
        }
        if (args.length == 1) {
            return filter(List.of("hire", "fire", "list"), args[0]);
        }
        if (args[0].equalsIgnoreCase("hire")) {
            return switch (args.length) {
                case 2 -> filter(plugin.cityService().allCities().stream().map(City::name).toList(), args[1]);
                case 5 -> filter(plugin.citizenService().all().stream().map(Citizen::name).toList(), "");
                default -> List.of();
            };
        }
        if (args[0].equalsIgnoreCase("fire") && args.length == 2) {
            return filter(plugin.citizenService().all().stream().map(Citizen::name).toList(), args[1]);
        }
        return List.of();
    }

    private void hire(CommandSourceStack source, String[] args) {
        if (args.length != 5) {
            source.sendFailure(Component.text("用法：/citizen hire <城市名> <居民名> <住宅POI> <农田POI>"));
            return;
        }
        City city = plugin.cityService().findCityByName(args[1]).orElseThrow(
                () -> new IllegalArgumentException("找不到城市：" + args[1]));
        if (!canManage(source.getSender(), city.mayorId())) {
            source.sendFailure(Component.text("只有该市市长或控制台可以雇佣居民。", NamedTextColor.RED));
            return;
        }
        Citizen citizen = plugin.citizenService().hire(args[1], args[2], args[3], args[4]);
        NpcDisplayService.EnsureOutcome outcome = plugin.npcDisplayService().ensureDisplay(citizen);
        if (outcome == NpcDisplayService.EnsureOutcome.CREATED) {
            plugin.citizenService().saveNow();
        }
        String displayNote = outcome == NpcDisplayService.EnsureOutcome.NOT_READY
                ? "（FancyNpcs 尚未加载完成，显示会自动补齐）" : "";
        source.sendSuccess(Component.text("已雇佣居民「" + citizen.name() + "」为农夫；"
                + "默认由住宅前往农田，日落后回家。" + displayNote, NamedTextColor.GREEN), false);
    }

    private void fire(CommandSourceStack source, String[] args) {
        if (args.length != 2) {
            source.sendFailure(Component.text("用法：/citizen fire <居民名>"));
            return;
        }
        Citizen citizen = plugin.citizenService().findByName(args[1]).orElseThrow(
                () -> new IllegalArgumentException("找不到居民：" + args[1]));
        City city = plugin.cityService().findCity(citizen.cityId()).orElse(null);
        if (city == null) {
            throw new IllegalStateException("居民所属城市已丢失");
        }
        if (!canManage(source.getSender(), city.mayorId())) {
            source.sendFailure(Component.text("只有该市市长或控制台可以解雇居民。", NamedTextColor.RED));
            return;
        }
        plugin.navigationService().stop(citizen.id());
        if (!plugin.npcDisplayService().removeDisplay(citizen)) {
            source.sendFailure(Component.text("FancyNpcs 尚未加载完成，请稍后再试。"));
            return;
        }
        plugin.citizenService().remove(citizen.name());
        source.sendSuccess(Component.text("已解雇居民「" + citizen.name() + "」并移除显示对象。", NamedTextColor.GREEN), false);
    }

    private void list(CommandSourceStack source) {
        if (plugin.citizenService().all().isEmpty()) {
            source.sendSuccess(Component.text("当前没有居民。", NamedTextColor.GRAY), false);
            return;
        }
        for (Citizen citizen : plugin.citizenService().all()) {
            source.sendSuccess(Component.text(citizen.name() + " | " + citizen.jobType()
                    + " | " + activity(citizen.activity())
                    + " | 收获=" + citizen.harvests()
                    + String.format(Locale.ROOT, " | 位置=%.1f,%.1f,%.1f", citizen.x(), citizen.y(), citizen.z()), NamedTextColor.GRAY), false);
        }
    }

    private static boolean canManage(CommandSender sender, UUID mayorId) {
        return !(sender instanceof Player player) || player.getUniqueId().equals(mayorId);
    }

    private static String activity(CitizenActivity activity) {
        return switch (activity) {
            case IDLE -> "空闲";
            case GOING_TO_WORK -> "上班途中";
            case WORKING -> "工作中";
            case GOING_HOME -> "回家途中";
            case RESTING -> "休息";
        };
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }

    private static void usage(CommandSourceStack source) {
        source.sendFailure(Component.text("用法：/citizen hire <城市> <居民> <住宅POI> <农田POI> | fire <居民> | list"));
    }
}
