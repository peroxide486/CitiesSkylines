package com.github.peroxide486.citiesskylines.city;

import java.util.UUID;

/**
 * 兴趣点（POI）是 NPC 行为与具体地点之间的连接物，而不是 NPC 自身的字段。
 */
public record Poi(
        UUID id,
        UUID cityId,
        PoiType type,
        String name,
        String worldName,
        int x,
        int y,
        int z,
        int radius,
        int capacity
) {
}
