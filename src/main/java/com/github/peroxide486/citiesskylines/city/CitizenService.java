package com.github.peroxide486.citiesskylines.city;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * 居民档案的唯一业务入口。行为和导航只通过这里读档案，不直接触碰持久化。
 */
public final class CitizenService {
    private static final Pattern NAME_PATTERN = Pattern.compile("[\\p{L}\\p{N}_]{1,20}");

    private final CityService cityService;
    private final YamlStateStore store;
    private final Logger logger;
    private final Map<UUID, Citizen> citizens = new LinkedHashMap<>();
    private final Map<String, UUID> citizenByName = new LinkedHashMap<>();
    private boolean dirty;

    public CitizenService(CityService cityService, YamlStateStore store, Logger logger) {
        this.cityService = cityService;
        this.store = store;
        this.logger = logger;
        load();
    }

    public Collection<Citizen> all() {
        return List.copyOf(citizens.values());
    }

    public Optional<Citizen> find(UUID citizenId) {
        return Optional.ofNullable(citizens.get(citizenId));
    }

    public Optional<Citizen> findByName(String rawName) {
        UUID id = citizenByName.get(normalizeKey(rawName));
        return id == null ? Optional.empty() : find(id);
    }

    public List<Citizen> citizensOfCity(UUID cityId) {
        return citizens.values().stream().filter(citizen -> citizen.cityId().equals(cityId)).toList();
    }

    public Citizen hire(String cityName, String rawCitizenName, String rawHomeName, String rawFarmName) {
        String name = validateName(rawCitizenName);
        if (citizenByName.containsKey(normalizeKey(name))) {
            throw new IllegalArgumentException("已有同名居民");
        }
        City city = cityService.findCityByName(cityName)
                .orElseThrow(() -> new IllegalArgumentException("找不到城市：" + cityName));
        Poi home = cityService.findPoiByName(city.id(), rawHomeName)
                .orElseThrow(() -> new IllegalArgumentException("本城找不到住宅 POI：" + rawHomeName));
        Poi farm = cityService.findPoiByName(city.id(), rawFarmName)
                .orElseThrow(() -> new IllegalArgumentException("本城找不到农田 POI：" + rawFarmName));
        if (home.type() != PoiType.HOME || farm.type() != PoiType.FARM) {
            throw new IllegalArgumentException("雇佣顺序必须是住宅 POI 与农田 POI");
        }
        if (countByHome(home.id()) >= home.capacity()) {
            throw new IllegalArgumentException("住宅 " + home.name() + " 已满员");
        }
        if (countByWorkplace(farm.id()) >= farm.capacity()) {
            throw new IllegalArgumentException("农田 " + farm.name() + " 的岗位已满员");
        }
        Citizen citizen = new Citizen(
                UUID.randomUUID(),
                name,
                city.id(),
                home.id(),
                farm.id(),
                JobType.FARMER,
                home.x() + 0.5D,
                home.y(),
                home.z() + 0.5D,
                0L,
                null
        );
        citizens.put(citizen.id(), citizen);
        citizenByName.put(normalizeKey(name), citizen.id());
        markDirty();
        try {
            saveNow();
        } catch (RuntimeException ex) {
            citizens.remove(citizen.id());
            citizenByName.remove(normalizeKey(name));
            throw new IllegalStateException("居民登记已撤回：保存失败", ex);
        }
        return citizen;
    }

    public Citizen remove(String rawName) {
        Citizen citizen = findByName(rawName)
                .orElseThrow(() -> new IllegalArgumentException("找不到居民：" + rawName));
        citizens.remove(citizen.id());
        citizenByName.remove(normalizeKey(citizen.name()));
        try {
            saveNow();
        } catch (RuntimeException ex) {
            citizens.put(citizen.id(), citizen);
            citizenByName.put(normalizeKey(citizen.name()), citizen.id());
            throw new IllegalStateException("解雇已撤回：保存失败", ex);
        }
        return citizen;
    }

    public void markDirty() {
        dirty = true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void saveIfDirty() {
        if (dirty) {
            saveNow();
        }
    }

    public void saveNow() {
        store.saveCitizens(citizens.values());
        dirty = false;
    }

    private void load() {
        for (Citizen citizen : store.loadCitizens()) {
            if (!cityService.findCity(citizen.cityId()).isPresent()) {
                logger.warning("跳过居民 " + citizen.name() + "：所属城市不存在");
                continue;
            }
            if (!NAME_PATTERN.matcher(citizen.name()).matches()
                    || citizens.containsKey(citizen.id())
                    || citizenByName.containsKey(normalizeKey(citizen.name()))) {
                logger.warning("跳过名称非法或重复的居民：" + citizen.name());
                continue;
            }
            citizens.put(citizen.id(), citizen);
            citizenByName.put(normalizeKey(citizen.name()), citizen.id());
        }
    }

    private long countByHome(UUID homeId) {
        return citizens.values().stream().filter(citizen -> citizen.homePoiId().equals(homeId)).count();
    }

    private long countByWorkplace(UUID workplaceId) {
        return citizens.values().stream().filter(citizen -> citizen.workplacePoiId().equals(workplaceId)).count();
    }

    private String validateName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (!NAME_PATTERN.matcher(name).matches()) {
            throw new IllegalArgumentException("居民名只能包含 1 到 20 个字母、数字、汉字或下划线");
        }
        return name;
    }

    private static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
