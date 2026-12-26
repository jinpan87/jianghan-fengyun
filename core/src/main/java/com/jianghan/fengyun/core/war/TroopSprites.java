package com.jianghan.fengyun.core.war;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.jianghan.fengyun.sim.army.TroopType;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** 兵种小图：优先读 {@code sprites/troop-{兵种}.png}，没有文件时由部队层回退程序绘制。 */
public final class TroopSprites {

    private static final Map<TroopType, Texture> FILES = new EnumMap<>(TroopType.class);
    private static final Map<TroopType, TextureRegion> REGIONS = new EnumMap<>(TroopType.class);
    private static final Set<TroopType> MISS = EnumSet.noneOf(TroopType.class);

    private TroopSprites() {
    }

    public static TextureRegion get(TroopType troop) {
        TextureRegion region = REGIONS.get(troop);
        if (region != null) {
            return region;
        }
        if (MISS.contains(troop) || Gdx.files == null) {
            return null;
        }
        String stem = troop.name().toLowerCase();
        FileHandle fh = Gdx.files.internal("sprites/troop-" + stem + ".png");
        if (!fh.exists()) {
            fh = Gdx.files.internal("sprites/troop-" + troop.label() + ".png");
        }
        if (!fh.exists()) {
            MISS.add(troop);
            return null;
        }
        Texture tex = new Texture(fh);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        region = new TextureRegion(tex);
        FILES.put(troop, tex);
        REGIONS.put(troop, region);
        return region;
    }

    public static void disposeAll() {
        for (Texture tex : FILES.values()) {
            tex.dispose();
        }
        FILES.clear();
        REGIONS.clear();
        MISS.clear();
    }
}
