package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.world.Hex;

/**
 * 旬内战事的事件流。表现层逐条取用并播放动画；战局数据在事件产生时已经结算好，
 * 事件里带着「之前/之后」的数值，用来驱动动画而不必回读已前进的模拟状态。
 */
public sealed interface WarEvent {

    /** 新的一天开始。 */
    record DayStart(int day, boolean raining) implements WarEvent {
    }

    /** 一般提示（缺粮、撤退等）。 */
    record Note(String text) implements WarEvent {
    }

    /**
     * 单挑结果。画面仍留在大地图；表现层用双方武将、胜负和挑衅字幕演出。
     */
    record Duel(
        String armyA, String armyB,
        String officerA, String officerB,
        String winnerId, String loserId,
        boolean captured, String text,
        String tauntA, String tauntB
    ) implements WarEvent {
    }

    /** 行军一步。 */
    record Move(String armyId, Hex from, Hex to) implements WarEvent {
    }

    /** 野战交锋：双方各出手一次。 */
    record Clash(
        String attackerId, String defenderId,
        Strike attackerHit, Strike defenderHit,
        int attackerBefore, int attackerAfter, int defenderBefore, int defenderAfter
    ) implements WarEvent {
    }

    /** 攻城一日：攻军攻城、守军反击。 */
    record Siege(
        String armyId, String cityId,
        Strike hit, Strike counter,
        int wallBefore, int wallAfter,
        int garrisonBefore, int garrisonAfter,
        int armyBefore, int armyAfter
    ) implements WarEvent {
    }

    /** 城池易主，攻军入城。 */
    record Capture(String armyId, String cityId, String oldFactionId, String newFactionId) implements WarEvent {
    }

    /** 部队入己方城池整编。 */
    record Enter(String armyId, String cityId) implements WarEvent {
    }

    /** 施工一日（营垒、渡口）。 */
    record Work(String armyId, com.jianghan.fengyun.sim.army.WorkSite.Kind kind, Hex at, int daysDone, int daysNeeded)
        implements WarEvent {
    }

    /** 工事建成。 */
    record WorkDone(String armyId, com.jianghan.fengyun.sim.army.WorkSite.Kind kind, Hex at) implements WarEvent {
    }

    /** 部队全军覆没。 */
    record Wiped(String armyId, String byFactionId, Hex at) implements WarEvent {
    }

    /** 粮尽且士气为零，部队溃散。 */
    record Rout(String armyId, Hex at) implements WarEvent {
    }

    /** 部队开始撤退。 */
    record Retreat(String armyId, String reason) implements WarEvent {
    }

    /** 旬末结算完成。 */
    record DecadeEnd(String summary) implements WarEvent {
    }

    /** 一方统一，战局结束。 */
    record GameOver(String winnerId, boolean playerWon) implements WarEvent {
    }
}