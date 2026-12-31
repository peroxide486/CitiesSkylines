package com.github.peroxide486.citiesskylines.city;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * 城市/POI 与居民档案的 YAML 存储。
 *
 * <p>当前版本缺少数据库和迁移设施，因此用两个独立文件、临时文件替换写来换取足够简单且不半写的落盘；
 * 所有写入只由服务端主线程发起。以后需要并发查询、流水或版本迁移时应整体替换为数据库实现。
 */
public final class YamlStateStore {
    private final Path dataDirectory;
    private final Logger logger;
    private final Path citiesFile;
    private final Path citizensFile;

    public YamlStateStore(File dataFolder, Logger logger) {
        this.dataDirectory = dataFolder.toPath();
        this.logger = logger;
        this.citiesFile = dataDirectory.resolve("cities.yml");
        this.citizensFile = dataDirectory.resolve("citizens.yml");
    }

    public List<City> loadCities() {
        YamlConfiguration root = load(citiesFile);
        List<City> cities = new ArrayList<>();
        for (Map<?, ?> raw : root.getMapList("cities")) {
            try {
                Map<String, Object> map = stringKeys(raw);
                UUID id = UUID.fromString(String.valueOf(map.get("id")));
                UUID mayorId = UUID.fromString(String.valueOf(map.get("mayorId")));
                List<Long> chunks = new ArrayList<>();
                Object rawChunks = map.get("chunks");
                if (rawChunks instanceof Collection<?> collection) {
                    for (Object value : collection) {
                        if (value instanceof Number number) {
                            chunks.add(number.longValue());
                        }
                    }
                }
                cities.add(new City(
                        id,
                        String.valueOf(map.get("name")),
                        mayorId,
                        String.valueOf(map.get("mayorName")),
                        String.valueOf(map.get("world")),
                        new java.util.LinkedHashSet<>(chunks)
                ));
            } catch (RuntimeException ex) {
                logger.warning("跳过损坏的城市记录：" + ex.getMessage());
            }
        }
        return cities;
    }

    public List<Poi> loadPois() {
        YamlConfiguration root = load(citiesFile);
        List<Poi> pois = new ArrayList<>();
        for (Map<?, ?> raw : root.getMapList("pois")) {
            try {
                Map<String, Object> map = stringKeys(raw);
                pois.add(new Poi(
                        UUID.fromString(String.valueOf(map.get("id"))),
                        UUID.fromString(String.valueOf(map.get("cityId"))),
                        PoiType.valueOf(String.valueOf(map.get("type"))),
                        String.valueOf(map.get("name")),
                        String.valueOf(map.get("world")),
                        intValue(map.get("x")),
                        intValue(map.get("y")),
                        intValue(map.get("z")),
                        intValue(map.get("radius")),
                        intValue(map.get("capacity"))
                ));
            } catch (RuntimeException ex) {
                logger.warning("跳过损坏的 POI 记录：" + ex.getMessage());
            }
        }
        return pois;
    }

    public List<Citizen> loadCitizens() {
        YamlConfiguration root = load(citizensFile);
        List<Citizen> citizens = new ArrayList<>();
        for (Map<?, ?> raw : root.getMapList("citizens")) {
            try {
                Map<String, Object> map = stringKeys(raw);
                String npcId = map.get("npcId") == null ? null : String.valueOf(map.get("npcId"));
                if (npcId != null && npcId.isBlank()) {
                    npcId = null;
                }
                citizens.add(new Citizen(
                        UUID.fromString(String.valueOf(map.get("id"))),
                        String.valueOf(map.get("name")),
                        UUID.fromString(String.valueOf(map.get("cityId"))),
                        UUID.fromString(String.valueOf(map.get("homePoiId"))),
                        UUID.fromString(String.valueOf(map.get("workplacePoiId"))),
                        JobType.valueOf(String.valueOf(map.get("job"))),
                        doubleValue(map.get("x")),
                        doubleValue(map.get("y")),
                        doubleValue(map.get("z")),
                        longValue(map.get("harvests")),
                        npcId
                ));
            } catch (RuntimeException ex) {
                logger.warning("跳过损坏的居民记录：" + ex.getMessage());
            }
        }
        return citizens;
    }

    public void saveCityData(Collection<City> cities, Collection<Poi> pois) {
        YamlConfiguration root = new YamlConfiguration();
        List<Map<String, Object>> cityRows = new ArrayList<>();
        for (City city : cities) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", city.id().toString());
            row.put("name", city.name());
            row.put("mayorId", city.mayorId().toString());
            row.put("mayorName", city.mayorName());
            row.put("world", city.worldName());
            row.put("chunks", new ArrayList<>(city.chunks()));
            cityRows.add(row);
        }
        List<Map<String, Object>> poiRows = new ArrayList<>();
        for (Poi poi : pois) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", poi.id().toString());
            row.put("cityId", poi.cityId().toString());
            row.put("type", poi.type().name());
            row.put("name", poi.name());
            row.put("world", poi.worldName());
            row.put("x", poi.x());
            row.put("y", poi.y());
            row.put("z", poi.z());
            row.put("radius", poi.radius());
            row.put("capacity", poi.capacity());
            poiRows.add(row);
        }
        root.set("cities", cityRows);
        root.set("pois", poiRows);
        writeAtomically(citiesFile, root);
    }

    public void saveCitizens(Collection<Citizen> citizens) {
        YamlConfiguration root = new YamlConfiguration();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Citizen citizen : citizens) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", citizen.id().toString());
            row.put("name", citizen.name());
            row.put("cityId", citizen.cityId().toString());
            row.put("homePoiId", citizen.homePoiId().toString());
            row.put("workplacePoiId", citizen.workplacePoiId().toString());
            row.put("job", citizen.jobType().name());
            row.put("x", citizen.x());
            row.put("y", citizen.y());
            row.put("z", citizen.z());
            row.put("harvests", citizen.harvests());
            row.put("npcId", citizen.npcId() == null ? "" : citizen.npcId());
            rows.add(row);
        }
        root.set("citizens", rows);
        writeAtomically(citizensFile, root);
    }

    private YamlConfiguration load(Path file) {
        if (!Files.exists(file)) {
            return new YamlConfiguration();
        }
        try {
            return YamlConfiguration.loadConfiguration(file.toFile());
        } catch (RuntimeException ex) {
            throw new IllegalStateException("无法读取 " + file.getFileName() + "，为避免覆盖旧数据已停止加载", ex);
        }
    }

    private void writeAtomically(Path target, YamlConfiguration root) {
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(dataDirectory);
            Files.writeString(temp, root.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("保存 " + target.getFileName() + " 失败", ex);
        }
    }

    private static Map<String, Object> stringKeys(Map<?, ?> raw) {
        Map<String, Object> result = new LinkedHashMap<>();
        raw.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private static int intValue(Object value) {
        return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
    }

    private static long longValue(Object value) {
        return value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
    }

    private static double doubleValue(Object value) {
        return value instanceof Number number ? number.doubleValue() : Double.parseDouble(String.valueOf(value));
    }
}
