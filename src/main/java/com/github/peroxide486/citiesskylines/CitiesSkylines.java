package com.github.peroxide486.citiesskylines;

import com.github.peroxide486.citiesskylines.city.CitizenService;
import com.github.peroxide486.citiesskylines.city.CityService;
import com.github.peroxide486.citiesskylines.city.YamlStateStore;
import com.github.peroxide486.citiesskylines.command.CitizenCommand;
import com.github.peroxide486.citiesskylines.command.CityCommand;
import com.github.peroxide486.citiesskylines.hook.PlaceholderAPIHook;
import com.github.peroxide486.citiesskylines.npc.NavigationService;
import com.github.peroxide486.citiesskylines.npc.NpcDisplayService;
import com.github.peroxide486.citiesskylines.work.WorkService;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.logging.Level;

public final class CitiesSkylines extends JavaPlugin {
    private CityService cityService;
    private CitizenService citizenService;
    private NpcDisplayService npcDisplayService;
    private NavigationService navigationService;
    private WorkService workService;
    private BukkitTask engineTask;
    private BukkitTask autosaveTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        PluginSettings settings = PluginSettings.from(getConfig());
        YamlStateStore store = new YamlStateStore(getDataFolder(), getLogger());
        cityService = new CityService(settings, store);
        citizenService = new CitizenService(cityService, store, getLogger());
        npcDisplayService = new NpcDisplayService(this, cityService, citizenService, getLogger());
        navigationService = new NavigationService(settings, cityService, citizenService, npcDisplayService, getLogger());
        workService = new WorkService(settings, cityService, citizenService, navigationService, getLogger());

        registerCommands();
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new PlaceholderAPIHook(this, cityService, citizenService).register();
        } else {
            getLogger().warning("Could not find PlaceholderAPI! The relevant module has been disabled!");
        }

        // 导航与工作调度都在服务端主线程执行；只有纯内存 A* 搜索被 NavigationService 放到后台线程。
        long[] tick = {0L};
        engineTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            navigationService.tick();
            workService.tick(++tick[0]);
        }, 1L, 1L);
        autosaveTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            try {
                citizenService.saveIfDirty();
            } catch (RuntimeException ex) {
                getLogger().log(Level.WARNING, "居民档案自动保存失败；下个周期会重试", ex);
            }
        }, settings.autosaveIntervalTicks(), settings.autosaveIntervalTicks());
        npcDisplayService.startRestoringMissingDisplays();
        getLogger().info("CitiesSkylines 已启用：城市=" + cityService.allCities().size()
                + "，居民=" + citizenService.all().size());
    }

    @Override
    public void onDisable() {
        if (engineTask != null) {
            engineTask.cancel();
            engineTask = null;
        }
        if (autosaveTask != null) {
            autosaveTask.cancel();
            autosaveTask = null;
        }
        if (npcDisplayService != null) {
            npcDisplayService.shutdown();
        }
        if (navigationService != null) {
            navigationService.shutdown();
        }
        try {
            if (citizenService != null) {
                citizenService.saveNow();
            }
            if (cityService != null) {
                cityService.saveNow();
            }
        } catch (RuntimeException ex) {
            getLogger().log(Level.SEVERE, "插件卸载时保存城市数据失败", ex);
        }
    }

    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            event.registrar().register("city", "城市管理：建城、扩地、POI 与概览", new CityCommand(this));
            event.registrar().register("citizen", "居民管理：雇佣、解雇与列表", new CitizenCommand(this));
        });
    }

    public CityService cityService() {
        return cityService;
    }

    public CitizenService citizenService() {
        return citizenService;
    }

    public NpcDisplayService npcDisplayService() {
        return npcDisplayService;
    }

    public NavigationService navigationService() {
        return navigationService;
    }
}
