package com.github.peroxide486.citiesskylines.work;

import com.github.peroxide486.citiesskylines.PluginSettings;
import com.github.peroxide486.citiesskylines.city.Citizen;
import com.github.peroxide486.citiesskylines.city.CitizenActivity;
import com.github.peroxide486.citiesskylines.city.CitizenService;
import com.github.peroxide486.citiesskylines.city.City;
import com.github.peroxide486.citiesskylines.city.CityService;
import com.github.peroxide486.citiesskylines.city.JobType;
import com.github.peroxide486.citiesskylines.city.Poi;
import com.github.peroxide486.citiesskylines.city.PoiType;
import com.github.peroxide486.citiesskylines.npc.NavigationService;
import com.github.peroxide486.citiesskylines.path.BlockPoint;
import com.github.peroxide486.citiesskylines.path.PathIntent;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 居民工作调度：城市激活、昼夜、是否到达共同决定活动；真正产生世界改动的只有到岗后的职业行为。
 */
public final class WorkService {
    private final PluginSettings settings;
    private final CityService cityService;
    private final CitizenService citizenService;
    private final NavigationService navigation;
    private final Logger logger;
    private final FarmHarvestBehavior farmBehavior = new FarmHarvestBehavior();

    public WorkService(PluginSettings settings, CityService cityService, CitizenService citizenService,
                       NavigationService navigation, Logger logger) {
        this.settings = settings;
        this.cityService = cityService;
        this.citizenService = citizenService;
        this.navigation = navigation;
        this.logger = logger;
    }

    public void tick(long currentTick) {
        if (currentTick % settings.workScheduleIntervalTicks() == 0L) {
            scheduleAll();
        }
        if (currentTick % settings.workActionIntervalTicks() == 0L) {
            processFarmers();
        }
    }

    private void scheduleAll() {
        for (Citizen citizen : citizenService.all()) {
            if (citizen.jobType() != JobType.FARMER) {
                continue;
            }
            try {
                schedule(citizen);
            } catch (RuntimeException ex) {
                // 单个居民的数据异常不能让整次调度中断。
                logger.log(Level.WARNING, "调度居民 " + citizen.name() + " 失败", ex);
            }
        }
    }

    private void schedule(Citizen citizen) {
        City city = cityService.findCity(citizen.cityId()).orElse(null);
        if (city == null) {
            return;
        }
        if (!cityService.isActive(city)) {
            navigation.stop(citizen.id());
            citizen.setActivity(CitizenActivity.IDLE);
            return;
        }
        World world = Bukkit.getWorld(city.worldName());
        Poi home = cityService.findPoi(citizen.homePoiId()).orElse(null);
        Poi work = cityService.findPoi(citizen.workplacePoiId()).orElse(null);
        if (world == null || home == null || work == null
                || home.type() != PoiType.HOME || work.type() != PoiType.FARM
                || !home.cityId().equals(city.id()) || !work.cityId().equals(city.id())) {
            navigation.stop(citizen.id());
            citizen.setActivity(CitizenActivity.IDLE);
            return;
        }

        boolean shouldWork = isWorkTime(world.getTime());
        if (shouldWork) {
            if (at(citizen, work)) {
                navigation.stop(citizen.id());
                citizen.setActivity(CitizenActivity.WORKING);
                return;
            }
            if (citizen.activity() == CitizenActivity.GOING_TO_WORK && navigation.isMoving(citizen.id())) {
                return;
            }
            if (!world.isChunkLoaded(work.x() >> 4, work.z() >> 4)) {
                navigation.stop(citizen.id());
                citizen.setActivity(CitizenActivity.IDLE);
                return;
            }
            NavigationService.MoveOutcome outcome = navigation.moveTo(citizen, point(work), PathIntent.WORK);
            citizen.setActivity(switch (outcome) {
                case ACCEPTED, ALREADY_MOVING, TELEPORTED -> CitizenActivity.GOING_TO_WORK;
                default -> CitizenActivity.IDLE;
            });
        } else {
            if (at(citizen, home)) {
                navigation.stop(citizen.id());
                citizen.setActivity(CitizenActivity.RESTING);
                return;
            }
            if (citizen.activity() == CitizenActivity.GOING_HOME && navigation.isMoving(citizen.id())) {
                return;
            }
            if (!world.isChunkLoaded(home.x() >> 4, home.z() >> 4)) {
                navigation.stop(citizen.id());
                citizen.setActivity(CitizenActivity.IDLE);
                return;
            }
            NavigationService.MoveOutcome outcome = navigation.moveTo(citizen, point(home), PathIntent.RETURN_HOME);
            citizen.setActivity(switch (outcome) {
                case ACCEPTED, ALREADY_MOVING, TELEPORTED -> CitizenActivity.GOING_HOME;
                default -> CitizenActivity.IDLE;
            });
        }
    }

    private void processFarmers() {
        for (Citizen citizen : citizenService.all()) {
            if (citizen.jobType() != JobType.FARMER || citizen.activity() != CitizenActivity.WORKING) {
                continue;
            }
            try {
                City city = cityService.findCity(citizen.cityId()).orElse(null);
                if (city == null || !cityService.isActive(city)) {
                    continue;
                }
                World world = Bukkit.getWorld(city.worldName());
                Poi farm = cityService.findPoi(citizen.workplacePoiId()).orElse(null);
                if (world == null || farm == null || farm.type() != PoiType.FARM || !isWorkTime(world.getTime())) {
                    continue;
                }
                if (!world.isChunkLoaded(farm.x() >> 4, farm.z() >> 4) || !at(citizen, farm)) {
                    continue;
                }
                if (farmBehavior.harvestOne(world, farm)) {
                    citizen.addHarvest();
                    citizenService.markDirty();
                }
            } catch (RuntimeException ex) {
                logger.log(Level.WARNING, "农夫 " + citizen.name() + " 执行收获时出错", ex);
            }
        }
    }

    private boolean isWorkTime(long worldTime) {
        int time = (int) Math.floorMod(worldTime, 24000L);
        int start = settings.workdayStart();
        int end = settings.workdayEnd();
        if (start == end) {
            return true;
        }
        return start < end ? time >= start && time < end : time >= start || time < end;
    }

    private boolean at(Citizen citizen, Poi poi) {
        double dx = citizen.x() - (poi.x() + 0.5D);
        double dy = citizen.y() - poi.y();
        double dz = citizen.z() - (poi.z() + 0.5D);
        return dx * dx + dy * dy + dz * dz <= settings.workReach() * settings.workReach();
    }

    private static BlockPoint point(Poi poi) {
        return new BlockPoint(poi.x(), poi.y(), poi.z());
    }
}
