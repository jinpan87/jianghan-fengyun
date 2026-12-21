package com.jianghan.fengyun.sim.campaign;

/** 稳定检定：同一种子、同一关键字永远得到同一个 0–1 小数。 */
public final class Dice {

    private Dice() {
    }

    public static double roll(Campaign campaign, String key) {
        long h = campaign.seed();
        h = h * 1103515245L + campaign.decade() * 12345L + campaign.dayInDecade() * 97L;
        h ^= key.hashCode() * 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h & 0xFFFFFFL) / (double) 0x1000000L;
    }
}
