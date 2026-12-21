package com.jianghan.fengyun.sim.faction;

import java.util.Map;
import java.util.Set;

/** 君主性格：统一州郡、统一地方、统一全国（设计书第 32 节）。 */
public enum Personality {
    COMMANDERY("统一州郡"),
    REGION("统一地方"),
    NATION("统一全国");

    private static final Map<String, Set<String>> ADJACENT = Map.ofEntries(
        Map.entry("幽州", Set.of("冀州", "并州")),
        Map.entry("冀州", Set.of("幽州", "并州", "青州", "兖州", "司隶")),
        Map.entry("青州", Set.of("冀州", "兖州", "徐州")),
        Map.entry("并州", Set.of("幽州", "冀州", "司隶", "雍州")),
        Map.entry("徐州", Set.of("青州", "兖州", "豫州", "扬州")),
        Map.entry("兖州", Set.of("冀州", "青州", "徐州", "豫州", "司隶")),
        Map.entry("豫州", Set.of("兖州", "徐州", "司隶", "荆州", "扬州")),
        Map.entry("司隶", Set.of("冀州", "并州", "兖州", "豫州", "荆州", "雍州", "益州")),
        Map.entry("扬州", Set.of("徐州", "豫州", "荆州", "交州")),
        Map.entry("雍州", Set.of("并州", "司隶", "凉州", "益州")),
        Map.entry("凉州", Set.of("雍州", "益州")),
        Map.entry("益州", Set.of("司隶", "雍州", "凉州", "荆州", "交州")),
        Map.entry("荆州", Set.of("司隶", "豫州", "扬州", "益州", "交州")),
        Map.entry("交州", Set.of("扬州", "荆州", "益州")));

    private final String label;

    Personality(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 统一州郡与统一地方先守土，统一全国直接攻城。 */
    public boolean guardsLand() {
        return this != NATION;
    }

    /** 出征所需的最低民心。统一全国不受民心限制。 */
    public int sortieLoyalty() {
        return switch (this) {
            case COMMANDERY -> 70;
            case REGION -> 60;
            case NATION -> 0;
        };
    }

    /** 目标城所属州是否落在本性格的扩张范围内。 */
    public boolean allows(String targetProvince, Set<String> ownedProvinces) {
        if (this == NATION) {
            return true;
        }
        if (targetProvince == null || targetProvince.isEmpty() || ownedProvinces.isEmpty()) {
            return false;
        }
        if (ownedProvinces.contains(targetProvince)) {
            return true;
        }
        if (this == COMMANDERY) {
            return false;
        }
        for (String owned : ownedProvinces) {
            if (ADJACENT.getOrDefault(owned, Set.of()).contains(targetProvince)) {
                return true;
            }
        }
        return false;
    }
}
