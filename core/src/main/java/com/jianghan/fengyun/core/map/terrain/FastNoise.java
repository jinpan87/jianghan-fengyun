package com.jianghan.fengyun.core.map.terrain;

/** 渲染用的快速值噪声（确定性，无状态）。结果约在 0..1。 */
final class FastNoise {

    private FastNoise() {
    }

    static float fbm(float x, float y, int seed, int octaves) {
        float sum = 0f;
        float amp = 0.5f;
        float total = 0f;
        for (int i = 0; i < octaves; i++) {
            sum += amp * value(x, y, seed + i * 101);
            total += amp;
            amp *= 0.5f;
            x *= 2.03f;
            y *= 2.03f;
        }
        return sum / total;
    }

    static float value(float x, float y, int seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float fx = x - x0;
        float fy = y - y0;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = hash(x0, y0, seed);
        float b = hash(x0 + 1, y0, seed);
        float c = hash(x0, y0 + 1, seed);
        float d = hash(x0 + 1, y0 + 1, seed);
        float top = a + (b - a) * fx;
        float bottom = c + (d - c) * fx;
        return top + (bottom - top) * fy;
    }

    /** 逐像素的颗粒噪声，0..1。 */
    static float hash(int x, int y, int seed) {
        int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ seed * 0x9e3779b1;
        h ^= h >>> 15;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        h *= 0xc2b2ae35;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }
}
