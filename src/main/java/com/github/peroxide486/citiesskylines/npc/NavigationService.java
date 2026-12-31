package com.github.peroxide486.citiesskylines.npc;

import com.github.peroxide486.citiesskylines.PluginSettings;
import com.github.peroxide486.citiesskylines.city.Citizen;
import com.github.peroxide486.citiesskylines.city.CitizenService;
import com.github.peroxide486.citiesskylines.city.City;
import com.github.peroxide486.citiesskylines.city.CityService;
import com.github.peroxide486.citiesskylines.path.BlockPoint;
import com.github.peroxide486.citiesskylines.path.PathIntent;
import com.github.peroxide486.citiesskylines.path.PathPlanner;
import com.github.peroxide486.citiesskylines.path.PathResult;
import com.github.peroxide486.citiesskylines.path.Route;
import com.github.peroxide486.citiesskylines.path.WorldSnapshot;
import com.github.peroxide486.citiesskylines.path.WorldSnapshotSampler;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 居民寻路与移动的唯一入口：主线程采样和落地，后台只读不可变快照做 A*，每 tick 推进一步路线。
 */
public final class NavigationService {
    private final PluginSettings settings;
    private final CityService cityService;
    private final CitizenService citizenService;
    private final NpcDisplayService displayService;
    private final Logger logger;
    private final ExecutorService workers;
    private final Map<UUID, PendingSearch> pending = new HashMap<>();
    private final Map<UUID, ActiveRoute> active = new HashMap<>();

    public NavigationService(PluginSettings settings, CityService cityService, CitizenService citizenService,
                             NpcDisplayService displayService, Logger logger) {
        this.settings = settings;
        this.cityService = cityService;
        this.citizenService = citizenService;
        this.displayService = displayService;
        this.logger = logger;
        AtomicInteger threadNumber = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "CitiesSkylines-Path-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        this.workers = Executors.newFixedThreadPool(settings.pathThreads(), factory);
    }

    /**
     * 请求移动。已向同一目的地移动时幂等返回；接受新请求前会取消该居民旧的搜索/路线，避免两个目标互相争抢。
     */
    public MoveOutcome moveTo(Citizen citizen, BlockPoint target, PathIntent intent) {
        City city = cityService.findCity(citizen.cityId()).orElse(null);
        World world = city == null ? null : Bukkit.getWorld(city.worldName());
        if (world == null) {
            return MoveOutcome.REJECTED;
        }
        if (!world.isChunkLoaded(target.x() >> 4, target.z() >> 4)) {
            return MoveOutcome.TARGET_UNLOADED;
        }
        if (isMovingTo(citizen.id(), target, intent)) {
            return MoveOutcome.ALREADY_MOVING;
        }
        stop(citizen.id());

        double dx = citizen.x() - target.centerX();
        double dy = citizen.y() - target.y();
        double dz = citizen.z() - target.centerZ();
        if (dx * dx + dy * dy + dz * dz > settings.pathTeleportDistance() * settings.pathTeleportDistance()) {
            if (!intent.allowsTeleportFallback()) {
                return MoveOutcome.REJECTED;
            }
            return teleport(citizen, target) ? MoveOutcome.TELEPORTED : MoveOutcome.TARGET_UNLOADED;
        }
        if (pending.size() + active.size() >= settings.pathMaxActive()) {
            return MoveOutcome.REJECTED_LIMIT;
        }

        BlockPoint start = new BlockPoint(
                (int) Math.floor(citizen.x()),
                (int) Math.floor(citizen.y()),
                (int) Math.floor(citizen.z())
        );
        WorldSnapshot snapshot = WorldSnapshotSampler.sample(world, start, target, settings).orElse(null);
        if (snapshot == null) {
            // 快照超限或走廊有未加载区块时，按意图选择放弃或兜底归位。
            if (intent.allowsTeleportFallback()) {
                return teleport(citizen, target) ? MoveOutcome.TELEPORTED : MoveOutcome.TARGET_UNLOADED;
            }
            return MoveOutcome.REJECTED;
        }
        CompletableFuture<PathResult> future;
        try {
            future = CompletableFuture.supplyAsync(
                    () -> PathPlanner.find(snapshot, start, target, settings.pathMaxExpansions()), workers);
        } catch (RejectedExecutionException ex) {
            return MoveOutcome.REJECTED;
        }
        pending.put(citizen.id(), new PendingSearch(future, target, intent));
        return MoveOutcome.ACCEPTED;
    }

    public boolean isMoving(UUID citizenId) {
        return pending.containsKey(citizenId) || active.containsKey(citizenId);
    }

    /**
     * 每 tick 依次处理已完成搜索与正在进行的路线。单条路线异常只记录并丢弃该路线，不影响其他居民。
     */
    public void tick() {
        applyCompletedSearches();
        advanceRoutes();
    }

    public void stop(UUID citizenId) {
        PendingSearch removed = pending.remove(citizenId);
        if (removed != null) {
            removed.future().cancel(true);
        }
        active.remove(citizenId);
    }

    public void shutdown() {
        pending.values().forEach(search -> search.future().cancel(true));
        pending.clear();
        active.clear();
        workers.shutdownNow();
    }

    private void applyCompletedSearches() {
        Iterator<Map.Entry<UUID, PendingSearch>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, PendingSearch> entry = iterator.next();
            PendingSearch search = entry.getValue();
            if (!search.future().isDone()) {
                continue;
            }
            iterator.remove();
            PathResult result;
            try {
                result = search.future().get();
            } catch (CancellationException ex) {
                continue;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                continue;
            } catch (ExecutionException ex) {
                logger.log(Level.WARNING, "居民寻路任务异常：" + entry.getKey(), ex.getCause());
                continue;
            }
            Citizen citizen = citizenService.find(entry.getKey()).orElse(null);
            if (citizen == null) {
                continue;
            }
            if (!result.success()) {
                logger.log(Level.FINE, "居民 {0} 寻路失败：{1}", new Object[]{citizen.name(), result.failureReason()});
                if (search.intent().allowsTeleportFallback()) {
                    teleport(citizen, search.target());
                }
                continue;
            }
            Route route = new Route(citizen.x(), citizen.y(), citizen.z(), result.waypoints());
            if (route.isDone()) {
                displayService.syncPosition(citizen);
                citizenService.markDirty();
            } else {
                active.put(citizen.id(), new ActiveRoute(search.target(), search.intent(), route));
            }
        }
    }

    private void advanceRoutes() {
        Iterator<Map.Entry<UUID, ActiveRoute>> iterator = active.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ActiveRoute> entry = iterator.next();
            Citizen citizen = citizenService.find(entry.getKey()).orElse(null);
            if (citizen == null) {
                iterator.remove();
                continue;
            }
            Route route = entry.getValue().route();
            try {
                route.advance(settings.pathSpeed());
                citizen.setPosition(route.x(), route.y(), route.z());
                citizenService.markDirty();
                displayService.syncPosition(citizen);
            } catch (RuntimeException ex) {
                logger.log(Level.WARNING, "推进居民路线失败：" + citizen.name(), ex);
                iterator.remove();
                continue;
            }
            if (route.isDone()) {
                iterator.remove();
            }
        }
    }

    private boolean isMovingTo(UUID citizenId, BlockPoint target, PathIntent intent) {
        PendingSearch search = pending.get(citizenId);
        if (search != null) {
            return search.target().equals(target) && search.intent() == intent;
        }
        ActiveRoute route = active.get(citizenId);
        return route != null && route.target().equals(target) && route.intent() == intent;
    }

    private boolean teleport(Citizen citizen, BlockPoint target) {
        City city = cityService.findCity(citizen.cityId()).orElse(null);
        World world = city == null ? null : Bukkit.getWorld(city.worldName());
        if (world == null || !world.isChunkLoaded(target.x() >> 4, target.z() >> 4)) {
            return false;
        }
        citizen.setPosition(target.centerX(), target.y(), target.centerZ());
        citizenService.markDirty();
        displayService.syncPosition(citizen);
        return true;
    }

    private record PendingSearch(CompletableFuture<PathResult> future, BlockPoint target, PathIntent intent) {
    }

    private record ActiveRoute(BlockPoint target, PathIntent intent, Route route) {
    }

    public enum MoveOutcome {
        ACCEPTED,
        ALREADY_MOVING,
        TELEPORTED,
        TARGET_UNLOADED,
        REJECTED_LIMIT,
        REJECTED
    }
}
