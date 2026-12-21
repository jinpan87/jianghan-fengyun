package com.jianghan.fengyun.sim.army;

import java.util.Objects;

/** 一个阵位：绑定一种主兵种，记可战兵与伤兵。 */
public final class FormationSlot {

    private final SlotId slot;
    private TroopType troop;
    private int men;
    private int wounded;

    public FormationSlot(SlotId slot, TroopType troop, int men, int wounded) {
        this.slot = Objects.requireNonNull(slot, "slot");
        this.troop = Objects.requireNonNull(troop, "troop");
        this.men = men;
        this.wounded = wounded;
    }

    public SlotId slot() {
        return slot;
    }

    public TroopType troop() {
        return troop;
    }

    public void setTroop(TroopType troop) {
        this.troop = troop;
    }

    public int men() {
        return men;
    }

    public void setMen(int men) {
        this.men = Math.max(0, men);
    }

    public int wounded() {
        return wounded;
    }

    public void setWounded(int wounded) {
        this.wounded = Math.max(0, wounded);
    }
}