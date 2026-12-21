package com.jianghan.fengyun.sim.army;

import java.util.Objects;

/** 出征编成的一个阵位：兵种、人数，以及可选的带队武将（设计书 4A.4、16.2）。 */
public record SlotPlan(SlotId slot, TroopType troop, int men, String officerId) {
    public SlotPlan {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(troop, "troop");
    }

    public SlotPlan(SlotId slot, TroopType troop, int men) {
        this(slot, troop, men, null);
    }
}