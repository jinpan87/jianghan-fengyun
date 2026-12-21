package com.jianghan.fengyun.sim.world;

/** 确定性值噪声：同样的参数永远得到同样的结果，不依赖随机数状态。 */
final class Noise {

    private Noise() {
    }

    /** 多层值噪声，结果约在 0..1。baseFreq 越大，起伏越密。 */
    static double fbm(double x, double y, long seed, double baseFreq, int octaves) {
        double sum = 0;
        double amp = 0.5;
        double total = 0;
        double freq = baseFreq;
        for (int i = 0; i < octaves; i++) {
            sum += amp * value(x * freq, y * freq, seed + i * 131L);
            total += amp;
            amp *= 0.5;
            freq *= 2.0;
        }
        return sum / total;
    }

    private static double value(double x, double y, long seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = smooth(x - x0);
        double fy = smooth(y - y0);
        double a = hash(x0, y0, seed);
        double b = hash(x0 + 1, y0, seed);
        double c = hash(x0, y0 + 1, seed);
        double d = hash(x0 + 1, y0 + 1, seed);
        double top = a + (b - a) * fx;
        double bottom = c + (d - c) * fx;
        return top + (bottom - top) * fy;
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double hash(int x, int y, long seed) {
        long h = seed * 0x9E3779B97F4A7C15L;
        h ^= x * 0xC2B2AE3D27D4EB4FL;
        h ^= y * 0x165667B19E3779F9L;
        h ^= (h >>> 33);
        h *= 0xFF51AFD7ED558CCDL;
        h ^= (h >>> 33);
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= (h >>> 33);
        return (h >>> 11) / (double) (1L << 53);
    }
}
