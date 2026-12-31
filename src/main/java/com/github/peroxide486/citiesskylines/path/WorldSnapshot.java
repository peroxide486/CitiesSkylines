package com.github.peroxide486.citiesskylines.path;

/**
 * 主线程采样出的不可变可行走格。后台搜索只读这个快照，不接触 Bukkit 世界或实体。
 */
public final class WorldSnapshot {
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final boolean[] standable;

    public WorldSnapshot(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, boolean[] standable) {
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) {
            throw new IllegalArgumentException("快照边界必须为正数");
        }
        if (standable.length != sizeX * sizeY * sizeZ) {
            throw new IllegalArgumentException("可行走格数量与边界不一致");
        }
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.standable = standable.clone();
    }

    public boolean isStandable(int x, int y, int z) {
        if (x < minX || x >= minX + sizeX || y < minY || y >= minY + sizeY || z < minZ || z >= minZ + sizeZ) {
            return false;
        }
        return standable[index(x - minX, y - minY, z - minZ)];
    }

    public boolean isStandableRelative(int lx, int ly, int lz) {
        if (lx < 0 || lx >= sizeX || ly < 0 || ly >= sizeY || lz < 0 || lz >= sizeZ) {
            return false;
        }
        return standable[index(lx, ly, lz)];
    }

    int index(int lx, int ly, int lz) {
        return (ly * sizeZ + lz) * sizeX + lx;
    }

    BlockPoint pointAt(int index) {
        int lx = index % sizeX;
        int rest = index / sizeX;
        int lz = rest % sizeZ;
        int ly = rest / sizeZ;
        return new BlockPoint(minX + lx, minY + ly, minZ + lz);
    }

    int volume() {
        return standable.length;
    }

    int minX() {
        return minX;
    }

    int minY() {
        return minY;
    }

    int minZ() {
        return minZ;
    }

    BlockPoint nearestStandable(BlockPoint requested, int radius) {
        BlockPoint best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int y = requested.y() - radius; y <= requested.y() + radius; y++) {
            for (int z = requested.z() - radius; z <= requested.z() + radius; z++) {
                for (int x = requested.x() - radius; x <= requested.x() + radius; x++) {
                    if (!isStandable(x, y, z)) {
                        continue;
                    }
                    double dx = x - requested.x();
                    double dy = y - requested.y();
                    double dz = z - requested.z();
                    double distance = dx * dx + dy * dy + dz * dz;
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = new BlockPoint(x, y, z);
                    }
                }
            }
        }
        return best;
    }
}
