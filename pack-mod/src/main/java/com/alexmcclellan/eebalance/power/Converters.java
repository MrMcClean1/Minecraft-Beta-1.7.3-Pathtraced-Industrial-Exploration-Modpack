package com.alexmcclellan.eebalance.power;

/**
 * The pack's power converters between IndustrialCraft 2 (EU) and BuildCraft (MJ), at 2.5 EU to 1 MJ (the rate the
 * later converter mods used), up to 32 EU a tick (IC2's low voltage, what a BatBox puts out).
 */
public final class Converters {
    private Converters() {}

    public static final double EU_PER_MJ = 2.5;
    public static final int MAX_EU_PER_TICK = 32;
    static final double MAX_MJ_PER_TICK = MAX_EU_PER_TICK / EU_PER_MJ;
    static final double BUFFER_MJ = 100;
}
