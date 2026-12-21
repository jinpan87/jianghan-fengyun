package com.jianghan.fengyun.sim.city;

import com.jianghan.fengyun.sim.army.TroopType;

/**
 * 城内兵种池（设计书 4A.3）：按兵种记可战兵与伤兵，没有「驻城军队」实体。
 * 容量只看人数：sum(各兵种可战 + 各兵种伤兵) ≤ 驻军上限。
 */
public final class TroopPool {

    private final int[] ready = new int[TroopType.values().length];
    private final int[] wounded = new int[TroopType.values().length];

    public int ready(TroopType type) {
        return ready[type.ordinal()];
    }

    public int wounded(TroopType type) {
        return wounded[type.ordinal()];
    }

    public TroopPool setReady(TroopType type, int men) {
        requireNonNegative(men);
        ready[type.ordinal()] = men;
        return this;
    }

    public TroopPool setWounded(TroopType type, int men) {
        requireNonNegative(men);
        wounded[type.ordinal()] = men;
        return this;
    }

    public int totalReady() {
        return sum(ready);
    }

    public int totalWounded() {
        return sum(wounded);
    }

    /** 现役加伤兵，用于容量校验与军饷。 */
    public int total() {
        return totalReady() + totalWounded();
    }

    public TroopPool copy() {
        TroopPool p = new TroopPool();
        System.arraycopy(ready, 0, p.ready, 0, ready.length);
        System.arraycopy(wounded, 0, p.wounded, 0, wounded.length);
        return p;
    }

    private static int sum(int[] a) {
        int s = 0;
        for (int v : a) {
            s += v;
        }
        return s;
    }

    private static void requireNonNegative(int men) {
        if (men < 0) {
            throw new IllegalArgumentException("兵力不能为负: " + men);
        }
    }
}
