package com.jianghan.fengyun.core.map;

import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;

/**
 * 格坐标与 libGDX 世界坐标互转。
 * 逻辑像素 y 向下，libGDX 世界 y 向上，这里统一翻转；绘制与点击共用同一投影。
 */
public final class HexLayout {

    private final float size;

    public HexLayout(float size) {
        this.size = size;
    }

    public float size() {
        return size;
    }

    public float centerX(Hex h) {
        return (float) HexMath.toPixel(h, size)[0];
    }

    public float centerY(Hex h) {
        return (float) -HexMath.toPixel(h, size)[1];
    }

    /** 世界坐标（y 向上）所在的格。 */
    public Hex hexAt(float worldX, float worldY) {
        return HexMath.fromPixel(worldX, -worldY, size);
    }
}
