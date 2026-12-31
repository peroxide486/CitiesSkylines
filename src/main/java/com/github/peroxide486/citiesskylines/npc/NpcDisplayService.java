package com.github.peroxide486.citiesskylines.npc;

import com.github.peroxide486.citiesskylines.city.Citizen;
import com.github.peroxide486.citiesskylines.city.CitizenService;
import com.github.peroxide486.citiesskylines.city.City;
import com.github.peroxide486.citiesskylines.city.CityService;
import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.NpcManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * FancyNpcs 适配层。显示对象只负责“长在哪里”，居民档案才是位置和行为的唯一权威。
 */
public final class NpcDisplayService {
    private final Plugin plugin;
    private final CityService cityService;
    private final CitizenService citizenService;
    private final Logger logger;
    private BukkitTask restoreTask;

    public NpcDisplayService(Plugin plugin, CityService cityService, CitizenService citizenService, Logger logger) {
        this.plugin = plugin;
        this.cityService = cityService;
        this.citizenService = citizenService;
        this.logger = logger;
    }

    /**
     * 监听 FancyNpcs 的加载状态而不是固定等待若干秒。它的 NPC 尚未加载时，任何重建后的显示对象都延后补齐。
     */
    public void startRestoringMissingDisplays() {
        if (restoreTask != null) {
            return;
        }
        restoreTask = Bukkit.getScheduler().runTaskTimer(plugin, this::restoreTick, 20L, 40L);
    }

    public boolean isReady() {
        if (!Bukkit.getPluginManager().isPluginEnabled("FancyNpcs")) {
            return false;
        }
        try {
            NpcManager manager = FancyNpcsPlugin.get().getNpcManager();
            return manager != null && manager.isLoaded();
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    /**
     * 同步居民档案中的坐标到 FancyNpcs；显示插件尚未就绪时静默跳过，下一次恢复扫描会补齐。
     */
    public void syncPosition(Citizen citizen) {
        if (!isReady() || citizen.npcId() == null) {
            return;
        }
        Npc npc = FancyNpcsPlugin.get().getNpcManager().getNpcById(citizen.npcId());
        Location location = locationOf(citizen);
        if (npc == null || location == null) {
            return;
        }
        var data = npc.getData();
        if (data.getLocation() == null || data.getLocation().getWorld() != location.getWorld()
                || data.getLocation().distanceSquared(location) > 1.0E-6D) {
            data.setLocation(location);
            npc.moveForAll();
        }
    }

    public void shutdown() {
        if (restoreTask != null) {
            restoreTask.cancel();
            restoreTask = null;
        }
    }

    private void restoreTick() {
        if (!isReady()) {
            return;
        }
        NpcManager manager = FancyNpcsPlugin.get().getNpcManager();
        boolean idChanged = false;
        boolean allPresent = true;
        for (Citizen citizen : citizenService.all()) {
            try {
                EnsureOutcome outcome = ensureDisplay(citizen);
                if (outcome == EnsureOutcome.CREATED) {
                    idChanged = true;
                }
                if (outcome != EnsureOutcome.PRESENT && outcome != EnsureOutcome.CREATED) {
                    allPresent = false;
                }
            } catch (RuntimeException ex) {
                allPresent = false;
                logger.log(Level.WARNING, "为居民 " + citizen.name() + " 恢复 FancyNpcs 显示失败", ex);
            }
        }
        if (idChanged) {
            try {
                citizenService.saveNow();
            } catch (RuntimeException ex) {
                logger.log(Level.WARNING, "保存新生成的 FancyNpcs 显示 id 失败；下次加载会按名字重新认领", ex);
            }
        }
        if (allPresent && manager.isLoaded() && restoreTask != null) {
            restoreTask.cancel();
            restoreTask = null;
        }
    }

    /**
     * 幂等创建或认领显示对象。新对象注册后由 FancyNpcs 负责可见性刷新，不由导航层直接调用可见性内部状态。
     */
    public EnsureOutcome ensureDisplay(Citizen citizen) {
        if (!isReady()) {
            return EnsureOutcome.NOT_READY;
        }
        NpcManager manager = FancyNpcsPlugin.get().getNpcManager();
        Npc existing = null;
        if (citizen.npcId() != null) {
            existing = manager.getNpcById(citizen.npcId());
        }
        if (existing == null) {
            // 上次进程可能已注册但尚未来得及把随机 id 写回档案，用稳定内部名认领，避免重复生成同名 NPC。
            existing = manager.getNpc(internalName(citizen.id()));
            if (existing != null) {
                citizen.setNpcId(existing.getData().getId());
                citizenService.markDirty();
            }
        }
        if (existing != null) {
            syncPosition(citizen);
            return EnsureOutcome.PRESENT;
        }

        Location location = locationOf(citizen);
        if (location == null) {
            return EnsureOutcome.WORLD_MISSING;
        }
        NpcData data = new NpcData(internalName(citizen.id()), citizen.id(), location);
        data.setDisplayName(citizen.name());
        data.setShowInTab(false);
        data.setCollidable(false);
        data.setTurnToPlayer(false);
        Npc npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
        npc.create();
        manager.registerNpc(npc);
        npc.checkAndUpdateVisibilityForAll();
        citizen.setNpcId(data.getId());
        citizenService.markDirty();
        return EnsureOutcome.CREATED;
    }

    /**
     * 解雇前先移除显示对象，失败时保留居民档案让调用方可以重试。
     */
    public boolean removeDisplay(Citizen citizen) {
        if (!isReady()) {
            return false;
        }
        NpcManager manager = FancyNpcsPlugin.get().getNpcManager();
        Npc npc = citizen.npcId() != null ? manager.getNpcById(citizen.npcId()) : null;
        if (npc == null) {
            npc = manager.getNpc(internalName(citizen.id()));
        }
        if (npc != null) {
            npc.removeForAll();
            manager.removeNpc(npc);
        }
        citizen.setNpcId(null);
        citizenService.markDirty();
        return true;
    }

    private Location locationOf(Citizen citizen) {
        City city = cityService.findCity(citizen.cityId()).orElse(null);
        if (city == null) {
            return null;
        }
        World world = Bukkit.getWorld(city.worldName());
        return world == null ? null : new Location(world, citizen.x(), citizen.y(), citizen.z());
    }

    private static String internalName(UUID citizenId) {
        return "csk_" + citizenId.toString().replace("-", "").substring(0, 12);
    }

    public enum EnsureOutcome {
        PRESENT,
        CREATED,
        NOT_READY,
        WORLD_MISSING
    }
}
