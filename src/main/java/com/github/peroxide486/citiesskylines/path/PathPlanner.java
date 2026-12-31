package com.github.peroxide486.citiesskylines.path;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * 只依赖 {@link WorldSnapshot} 的 A*。允许平面八向、上下各一格台阶；
 * 对角线必须先有两个直角边上的可行走格，避免从墙角穿过去。
 */
public final class PathPlanner {
    private static final int SNAP_RADIUS = 3;
    private static final double SQRT_TWO = Math.sqrt(2.0D);
    private static final double STEP_UP_COST = 0.8D;
    private static final double STEP_DOWN_COST = 0.2D;

    private PathPlanner() {
    }

    public static PathResult find(WorldSnapshot snapshot, BlockPoint requestedStart, BlockPoint requestedTarget,
                                  int maxExpansions) {
        BlockPoint start = snapshot.nearestStandable(requestedStart, SNAP_RADIUS);
        if (start == null) {
            return PathResult.failure("start_not_walkable", 0);
        }
        BlockPoint target = snapshot.nearestStandable(requestedTarget, SNAP_RADIUS);
        if (target == null) {
            return PathResult.failure("target_not_walkable", 0);
        }
        int startIndex = indexOf(snapshot, start);
        int targetIndex = indexOf(snapshot, target);
        if (startIndex == targetIndex) {
            return PathResult.success(List.of(start), 0);
        }

        int volume = snapshot.volume();
        double[] gScore = new double[volume];
        Arrays.fill(gScore, Double.POSITIVE_INFINITY);
        int[] parent = new int[volume];
        Arrays.fill(parent, -1);
        PriorityQueue<OpenEntry> open = new PriorityQueue<>(Comparator.comparingDouble(OpenEntry::fScore)
                .thenComparingDouble(OpenEntry::gScore));
        gScore[startIndex] = 0.0D;
        open.add(new OpenEntry(startIndex, heuristic(start, target), 0.0D));
        int expanded = 0;

        while (!open.isEmpty()) {
            OpenEntry entry = open.poll();
            int currentIndex = entry.index();
            BlockPoint current = snapshot.pointAt(currentIndex);
            double expectedF = gScore[currentIndex] + heuristic(current, target);
            if (entry.fScore() > expectedF + 1.0E-9D) {
                continue;
            }
            if (currentIndex == targetIndex) {
                return PathResult.success(reconstruct(snapshot, parent, targetIndex), expanded);
            }
            if (expanded >= maxExpansions) {
                return PathResult.failure("expansion_limit", expanded);
            }
            expanded++;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    for (int dy = -1; dy <= 1; dy++) {
                        if (dx != 0 && dz != 0 && dy != 0) {
                            continue;
                        }
                        BlockPoint next = new BlockPoint(current.x() + dx, current.y() + dy, current.z() + dz);
                        if (!snapshot.isStandable(next.x(), next.y(), next.z())) {
                            continue;
                        }
                        if (dx != 0 && dz != 0
                                && (!snapshot.isStandable(current.x() + dx, current.y(), current.z())
                                || !snapshot.isStandable(current.x(), current.y(), current.z() + dz))) {
                            continue;
                        }
                        double horizontal = dx != 0 && dz != 0 ? SQRT_TWO : 1.0D;
                        double step = dy > 0 ? STEP_UP_COST : dy < 0 ? STEP_DOWN_COST : 0.0D;
                        double tentativeG = gScore[currentIndex] + horizontal + step;
                        int nextIndex = indexOf(snapshot, next);
                        if (tentativeG + 1.0E-9D >= gScore[nextIndex]) {
                            continue;
                        }
                        gScore[nextIndex] = tentativeG;
                        parent[nextIndex] = currentIndex;
                        open.add(new OpenEntry(nextIndex, tentativeG + heuristic(next, target), tentativeG));
                    }
                }
            }
        }
        return PathResult.failure("path_not_found", expanded);
    }

    private static int indexOf(WorldSnapshot snapshot, BlockPoint point) {
        return snapshot.index(point.x() - snapshot.minX(), point.y() - snapshot.minY(), point.z() - snapshot.minZ());
    }

    private static List<BlockPoint> reconstruct(WorldSnapshot snapshot, int[] parent, int targetIndex) {
        ArrayList<BlockPoint> reversed = new ArrayList<>();
        int cursor = targetIndex;
        while (cursor != -1) {
            reversed.add(snapshot.pointAt(cursor));
            cursor = parent[cursor];
        }
        Collections.reverse(reversed);
        return reversed;
    }

    private static double heuristic(BlockPoint from, BlockPoint to) {
        int dx = Math.abs(from.x() - to.x());
        int dy = Math.abs(from.y() - to.y());
        int dz = Math.abs(from.z() - to.z());
        int diagonal = Math.min(dx, dz);
        int straight = Math.max(dx, dz) - diagonal;
        // 每格下降只花 0.2，所以竖直启发用 0.2 才能保持可采纳。
        return straight + diagonal * SQRT_TWO + dy * STEP_DOWN_COST;
    }

    private record OpenEntry(int index, double fScore, double gScore) {
    }
}
