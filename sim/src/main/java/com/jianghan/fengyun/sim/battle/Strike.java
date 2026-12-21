package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.SlotId;
import com.jianghan.fengyun.sim.army.TroopType;

/**
 * 一次出手的结果，供表现层演出与战报使用。
 *
 * @param attackerSlot 出手方参与接战的阵位
 * @param defenderSlot 受击方被命中的阵位
 * @param applied      实际减员（含转伤兵）
 * @param wounded      其中转为伤兵的人数
 * @param wallDamage   对城墙的损伤，野战为 0
 * @param atk          出手方该阵位的攻击值
 * @param def          受击方该阵位的防御值
 */
public record Strike(
    SlotId attackerSlot,
    TroopType attackerTroop,
    SlotId defenderSlot,
    TroopType defenderTroop,
    int applied,
    int wounded,
    int wallDamage,
    double atk,
    double def
) {

    public static final Strike NONE = new Strike(SlotId.VANGUARD, TroopType.INFANTRY, SlotId.VANGUARD,
        TroopType.INFANTRY, 0, 0, 0, 0, 0);

    public int killed() {
        return applied - wounded;
    }
}