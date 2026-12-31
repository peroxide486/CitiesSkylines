package com.github.peroxide486.citiesskylines.city;

import java.util.UUID;

/**
 * 居民的权威档案。地图上的 FancyNpc 只是它的显示层，位置、职业与活动状态以这里为准。
 */
public final class Citizen {
    private final UUID id;
    private final String name;
    private final UUID cityId;
    private final UUID homePoiId;
    private final UUID workplacePoiId;
    private final JobType jobType;
    private CitizenActivity activity = CitizenActivity.IDLE;
    private double x;
    private double y;
    private double z;
    private long harvests;
    private String npcId;

    public Citizen(UUID id, String name, UUID cityId, UUID homePoiId, UUID workplacePoiId,
                   JobType jobType, double x, double y, double z, long harvests, String npcId) {
        this.id = id;
        this.name = name;
        this.cityId = cityId;
        this.homePoiId = homePoiId;
        this.workplacePoiId = workplacePoiId;
        this.jobType = jobType;
        this.x = x;
        this.y = y;
        this.z = z;
        this.harvests = harvests;
        this.npcId = npcId;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public UUID cityId() {
        return cityId;
    }

    public UUID homePoiId() {
        return homePoiId;
    }

    public UUID workplacePoiId() {
        return workplacePoiId;
    }

    public JobType jobType() {
        return jobType;
    }

    public CitizenActivity activity() {
        return activity;
    }

    public void setActivity(CitizenActivity activity) {
        this.activity = activity;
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

    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public long harvests() {
        return harvests;
    }

    public void addHarvest() {
        harvests++;
    }

    public String npcId() {
        return npcId;
    }

    public void setNpcId(String npcId) {
        this.npcId = npcId;
    }
}
