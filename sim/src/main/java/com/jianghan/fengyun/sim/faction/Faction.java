package com.jianghan.fengyun.sim.faction;

import java.util.Objects;

/**
 * 势力。
 *
 * @param colorRgb 标识色 0xRRGGBB，仅用于表现
 */
public record Faction(String id, String name, int colorRgb, Personality personality, boolean isPlayer) {

    public Faction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(personality, "personality");
    }
}
