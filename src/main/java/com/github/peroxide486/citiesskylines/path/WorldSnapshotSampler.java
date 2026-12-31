package com.github.peroxide486.citiesskylines.path;

import com.github.peroxide486.citiesskylines.PluginSettings;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * 在主线程把路径走廊采样成数组。只判断整格通行、液体/危险方块与上下两格净空，暂不模拟门、半砖或跳跃物理。
 */
public final class WorldSnapshotSampler {
    private static final Set<Material> HAZARDS = EnumSet.of(
            Material.WATER, Material.LAVA, Material.FIRE, Material.SOUL_FIRE,
            Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.MAGMA_BLOCK, Material.CACTUS,
            Material.POWDER_SNOW, Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE
    );

    private WorldSnapshotSampler() {
    }

    public static Optional<WorldSnapshot> sample(World world, BlockPoint start, BlockPoint target, PluginSettings settings) {
        int padXZ = settings.pathHorizontalPadding();
        int padY = settings.pathVerticalPadding();
        int minX = Math.min(start.x(), target.x()) - padXZ;
        int maxX = Math.max(start.x(), target.x()) + padXZ;
        int minZ = Math.min(start.z(), target.z()) - padXZ;
        int maxZ = Math.max(start.z(), target.z()) + padXZ;
        int minY = Math.min(start.y(), target.y()) - padY;
        int maxY = Math.max(start.y(), target.y()) + padY + 1;
        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        long volume = (long) sizeX * sizeY * sizeZ;
        if (volume > settings.pathMaxVolume()) {
            return Optional.empty();
        }
        for (int chunkX = Math.floorDiv(minX, 16); chunkX <= Math.floorDiv(maxX, 16); chunkX++) {
            for (int chunkZ = Math.floorDiv(minZ, 16); chunkZ <= Math.floorDiv(maxZ, 16); chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    return Optional.empty();
                }
            }
        }

        int count = (int) volume;
        boolean[] passable = new boolean[count];
        boolean[] solid = new boolean[count];
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    int index = ((y - minY) * sizeZ + (z - minZ)) * sizeX + (x - minX);
                    Block block = world.getBlockAt(x, y, z);
                    Material material = block.getType();
                    boolean hazard = HAZARDS.contains(material);
                    boolean liquid = block.isLiquid();
                    passable[index] = !material.isSolid() && !liquid && !hazard;
                    solid[index] = material.isSolid() && !hazard;
                }
            }
        }

        boolean[] standable = new boolean[count];
        for (int ly = 1; ly < sizeY - 1; ly++) {
            for (int lz = 0; lz < sizeZ; lz++) {
                for (int lx = 0; lx < sizeX; lx++) {
                    int index = (ly * sizeZ + lz) * sizeX + lx;
                    if (passable[index]
                            && passable[index + sizeX * sizeZ]
                            && solid[index - sizeX * sizeZ]) {
                        standable[index] = true;
                    }
                }
            }
        }
        return Optional.of(new WorldSnapshot(minX, minY, minZ, sizeX, sizeY, sizeZ, standable));
    }
}
