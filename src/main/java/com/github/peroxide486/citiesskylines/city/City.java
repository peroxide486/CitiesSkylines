package com.github.peroxide486.citiesskylines.city;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 城市聚合根：一个市长、一个维度与一组由 long 区块键组成的领地。
 */
public final class City {
    private final UUID id;
    private String name;
    private final UUID mayorId;
    private final String mayorName;
    private final String worldName;
    private final Set<Long> chunks = new LinkedHashSet<>();

    public City(UUID id, String name, UUID mayorId, String mayorName, String worldName, Set<Long> chunks) {
        this.id = id;
        this.name = name;
        this.mayorId = mayorId;
        this.mayorName = mayorName;
        this.worldName = worldName;
        this.chunks.addAll(chunks);
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public UUID mayorId() {
        return mayorId;
    }

    public String mayorName() {
        return mayorName;
    }

    public String worldName() {
        return worldName;
    }

    public Set<Long> chunks() {
        return Collections.unmodifiableSet(chunks);
    }

    public boolean ownsChunk(long packedChunk) {
        return chunks.contains(packedChunk);
    }

    void addChunk(long packedChunk) {
        chunks.add(packedChunk);
    }

    void removeChunk(long packedChunk) {
        chunks.remove(packedChunk);
    }
}
