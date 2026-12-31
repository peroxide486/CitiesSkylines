package com.github.peroxide486.citiesskylines.city;

import com.github.peroxide486.citiesskylines.PluginSettings;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 城市、区块与 POI 的唯一业务入口。命令层不直接改集合，所有规则在本类校验后立即落盘。
 */
public final class CityService {
    private static final Pattern NAME_PATTERN = Pattern.compile("[\\p{L}\\p{N}_]{1,20}");
    private static final int HOME_CAPACITY = 4;
    private static final int FARM_CAPACITY = 2;

    private final PluginSettings settings;
    private final YamlStateStore store;
    private final Map<UUID, City> cities = new LinkedHashMap<>();
    private final Map<String, UUID> cityByName = new HashMap<>();
    private final Map<UUID, UUID> cityByMayor = new HashMap<>();
    private final Map<Long, UUID> chunkOwners = new HashMap<>();
    private final Map<UUID, Poi> pois = new LinkedHashMap<>();
    private final Map<UUID, List<UUID>> poisByCity = new HashMap<>();

    public CityService(PluginSettings settings, YamlStateStore store) {
        this.settings = settings;
        this.store = store;
        load();
    }

    public Collection<City> allCities() {
        return List.copyOf(cities.values());
    }

    public Optional<City> findCity(UUID cityId) {
        return Optional.ofNullable(cities.get(cityId));
    }

    public Optional<City> findCityByName(String rawName) {
        UUID id = cityByName.get(normalizeKey(rawName));
        return id == null ? Optional.empty() : findCity(id);
    }

    public Optional<City> findCityByMayor(UUID mayorId) {
        UUID id = cityByMayor.get(mayorId);
        return id == null ? Optional.empty() : findCity(id);
    }

    public Optional<City> findCityAtChunk(ChunkKey chunk) {
        UUID id = chunkOwners.get(chunk.packed());
        return id == null ? Optional.empty() : findCity(id);
    }

    public Optional<Poi> findPoi(UUID poiId) {
        return Optional.ofNullable(pois.get(poiId));
    }

    public Optional<Poi> findPoiByName(UUID cityId, String rawName) {
        String key = normalizeKey(rawName);
        return poisByCity.getOrDefault(cityId, List.of()).stream()
                .map(pois::get)
                .filter(poi -> normalizeKey(poi.name()).equals(key))
                .findFirst();
    }

    public List<Poi> poisOfCity(UUID cityId) {
        return poisByCity.getOrDefault(cityId, List.of()).stream()
                .map(pois::get)
                .sorted(Comparator.comparing(Poi::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public City createCity(UUID mayorId, String mayorName, String rawName, String worldName,
                           int centerChunkX, int centerChunkZ) {
        String name = validateName(rawName, "城市名");
        if (cityByMayor.containsKey(mayorId)) {
            throw new IllegalArgumentException("每位玩家只能创建一座城市");
        }
        if (cityByName.containsKey(normalizeKey(name))) {
            throw new IllegalArgumentException("已有同名城市");
        }
        List<Long> initialChunks = new ArrayList<>(9);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long packed = new ChunkKey(centerChunkX + dx, centerChunkZ + dz).packed();
                if (chunkOwners.containsKey(packed)) {
                    throw new IllegalArgumentException("初始 3×3 领地中存在已被其他城市占用的区块");
                }
                initialChunks.add(packed);
            }
        }
        City city = new City(UUID.randomUUID(), name, mayorId, mayorName, worldName, new java.util.LinkedHashSet<>(initialChunks));
        cities.put(city.id(), city);
        cityByName.put(normalizeKey(name), city.id());
        cityByMayor.put(mayorId, city.id());
        initialChunks.forEach(chunk -> chunkOwners.put(chunk, city.id()));
        try {
            saveNow();
        } catch (RuntimeException ex) {
            cities.remove(city.id());
            cityByName.remove(normalizeKey(name));
            cityByMayor.remove(mayorId);
            initialChunks.forEach(chunkOwners::remove);
            throw new IllegalStateException("城市已撤回：保存失败", ex);
        }
        return city;
    }

    public City claimChunk(UUID actorId, String actorWorld, int chunkX, int chunkZ) {
        City city = cityByMayor.get(actorId) == null ? null : cities.get(cityByMayor.get(actorId));
        if (city == null) {
            throw new IllegalArgumentException("只有市长可以扩地，且你当前不属于任何城市");
        }
        if (!city.worldName().equals(actorWorld)) {
            throw new IllegalArgumentException("只能在城市绑定的维度内扩地");
        }
        ChunkKey target = new ChunkKey(chunkX, chunkZ);
        if (chunkOwners.containsKey(target.packed())) {
            throw new IllegalArgumentException("该区块已有归属");
        }
        if (city.chunks().size() >= settings.maxCityChunks()) {
            throw new IllegalArgumentException("已达到单城领地上限 " + settings.maxCityChunks());
        }
        boolean adjacent = city.chunks().stream()
                .map(ChunkKey::unpack)
                .anyMatch(target::isCardinalNeighbourOf);
        if (!adjacent) {
            throw new IllegalArgumentException("只能认领与现有领地四向相邻的区块（斜角不算连通）");
        }
        city.addChunk(target.packed());
        chunkOwners.put(target.packed(), city.id());
        try {
            saveNow();
        } catch (RuntimeException ex) {
            city.removeChunk(target.packed());
            chunkOwners.remove(target.packed());
            throw new IllegalStateException("扩地已撤回：保存失败", ex);
        }
        return city;
    }

    public Poi addPoi(UUID actorId, PoiType type, String rawName, String worldName,
                      int x, int y, int z, int radius) {
        City city = cityByMayor.get(actorId) == null ? null : cities.get(cityByMayor.get(actorId));
        if (city == null) {
            throw new IllegalArgumentException("只有市长可以登记 POI，且你当前不属于任何城市");
        }
        if (!city.worldName().equals(worldName)) {
            throw new IllegalArgumentException("POI 必须与城市位于同一维度");
        }
        long packedChunk = ChunkKey.fromBlock(x, z).packed();
        if (!city.ownsChunk(packedChunk)) {
            throw new IllegalArgumentException("POI 必须位于本城已认领的区块内");
        }
        String name = validateName(rawName, "POI 名称");
        if (findPoiByName(city.id(), name).isPresent()) {
            throw new IllegalArgumentException("本城已有同名 POI");
        }
        int effectiveRadius = 0;
        int capacity = HOME_CAPACITY;
        if (type == PoiType.FARM) {
            effectiveRadius = radius == 0 ? settings.defaultFarmRadius() : radius;
            if (effectiveRadius < 1 || effectiveRadius > settings.maxFarmRadius()) {
                throw new IllegalArgumentException("农田半径必须在 1 到 " + settings.maxFarmRadius() + " 之间");
            }
            capacity = FARM_CAPACITY;
        }
        Poi poi = new Poi(UUID.randomUUID(), city.id(), type, name, worldName, x, y, z, effectiveRadius, capacity);
        pois.put(poi.id(), poi);
        poisByCity.computeIfAbsent(city.id(), ignored -> new ArrayList<>()).add(poi.id());
        try {
            saveNow();
        } catch (RuntimeException ex) {
            removePoiInMemory(poi);
            throw new IllegalStateException("POI 已撤回：保存失败", ex);
        }
        return poi;
    }

    /**
     * 城市只在市长在线时激活。与上游一样把活动度下放给运行时门面，但本版不引入恢复 ticket 与离线模拟。
     */
    public boolean isActive(City city) {
        if (city == null) {
            return false;
        }
        if (!settings.requireMayorOnline()) {
            return true;
        }
        Player mayor = Bukkit.getPlayer(city.mayorId());
        return mayor != null && mayor.isOnline();
    }

    public void saveNow() {
        store.saveCityData(cities.values(), pois.values());
    }

    private void load() {
        for (City city : store.loadCities()) {
            if (cities.containsKey(city.id())) {
                continue;
            }
            if (cityByName.containsKey(normalizeKey(city.name())) || cityByMayor.containsKey(city.mayorId())) {
                continue;
            }
            cities.put(city.id(), city);
            cityByName.put(normalizeKey(city.name()), city.id());
            cityByMayor.put(city.mayorId(), city.id());
            for (Long chunk : new ArrayList<>(city.chunks())) {
                if (chunkOwners.putIfAbsent(chunk, city.id()) != null) {
                    city.removeChunk(chunk);
                    Bukkit.getLogger().warning("城市 " + city.name() + " 的区块 " + chunk + " 与其他城市冲突，已从内存索引删除");
                }
            }
        }
        for (Poi poi : store.loadPois()) {
            if (!cities.containsKey(poi.cityId()) || pois.containsKey(poi.id())) {
                continue;
            }
            pois.put(poi.id(), poi);
            poisByCity.computeIfAbsent(poi.cityId(), ignored -> new ArrayList<>()).add(poi.id());
        }
    }

    private void removePoiInMemory(Poi poi) {
        pois.remove(poi.id());
        List<UUID> ids = poisByCity.get(poi.cityId());
        if (ids != null) {
            ids.remove(poi.id());
        }
    }

    private static String validateName(String rawName, String label) {
        String name = rawName == null ? "" : rawName.trim();
        if (!NAME_PATTERN.matcher(name).matches()) {
            throw new IllegalArgumentException(label + "只能包含 1 到 20 个字母、数字、汉字或下划线");
        }
        return name;
    }

    private static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
