package com.github.peroxide486.citiesskylines.path;

import java.util.List;

/**
 * 将一组路点按“每 tick 固定速度”推进的纯计算对象，不依赖 Bukkit，因此可直接单元测试。
 */
public final class Route {
    private static final double EPSILON = 1.0E-6D;
    private final List<BlockPoint> waypoints;
    private int nextIndex;
    private double x;
    private double y;
    private double z;
    private boolean done;

    public Route(double startX, double startY, double startZ, List<BlockPoint> waypoints) {
        this.x = startX;
        this.y = startY;
        this.z = startZ;
        this.waypoints = List.copyOf(waypoints);
        this.done = this.waypoints.isEmpty();
    }

    public void advance(double speed) {
        double remaining = Math.max(0.0D, speed);
        while (!done && remaining > EPSILON) {
            BlockPoint waypoint = waypoints.get(nextIndex);
            double targetX = waypoint.centerX();
            double targetY = waypoint.y();
            double targetZ = waypoint.centerZ();
            double dx = targetX - x;
            double dy = targetY - y;
            double dz = targetZ - z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance <= EPSILON) {
                nextIndex++;
                done = nextIndex >= waypoints.size();
                continue;
            }
            if (distance <= remaining + EPSILON) {
                x = targetX;
                y = targetY;
                z = targetZ;
                remaining -= distance;
                nextIndex++;
                done = nextIndex >= waypoints.size();
            } else {
                x += dx / distance * remaining;
                y += dy / distance * remaining;
                z += dz / distance * remaining;
                remaining = 0.0D;
            }
        }
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public boolean isDone() {
        return done;
    }
}
