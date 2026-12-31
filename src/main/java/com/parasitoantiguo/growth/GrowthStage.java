package com.parasitoantiguo.growth;

public enum GrowthStage {
    HATCHLING(1, 5, 0.65F, 16.0F),
    JUVENILE(6, 9, 1.35F, 28.0F),
    COLOSSUS(10, Integer.MAX_VALUE, 4.0F, 64.0F);

    private final int firstDay;
    private final int lastDay;
    private final float scale;
    private final float detectionRange;

    GrowthStage(int firstDay, int lastDay, float scale, float detectionRange) {
        this.firstDay = firstDay;
        this.lastDay = lastDay;
        this.scale = scale;
        this.detectionRange = detectionRange;
    }

    public int firstDay() { return firstDay; }
    public int lastDay() { return lastDay; }
    public float scale() { return scale; }
    public float detectionRange() { return detectionRange; }

    public static GrowthStage forDay(int day) {
        if (day <= 5) return HATCHLING;
        if (day <= 9) return JUVENILE;
        return COLOSSUS;
    }
}
