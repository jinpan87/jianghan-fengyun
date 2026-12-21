package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.world.Hex;
import java.util.Objects;

/**
 * 部队任务（设计书 5A）。任务在每日行动中展开成移动、建造或攻击意图。
 *
 * @param kind        任务类型
 * @param target      目标格：到达点、工事格、城池格；攻击部队时为目标最近一次所在格
 * @param targetArmy  攻击部队时的目标军 id，其余为 null
 * @param armyStance  攻击部队的处置：歼灭、防守、驱逐
 * @param cityStance  攻击城池的处置：强攻、围而不攻
 */
public record Mission(MissionKind kind, Hex target, String targetArmy, ArmyStance armyStance, CityStance cityStance) {

    /** 任务类型。 */
    public enum MissionKind {
        MOVE_TO("到达"),
        BUILD_CAMP("修军营"),
        BUILD_FERRY("修渡口"),
        BUILD_HOLD("建城塞"),
        ATTACK_ARMY("攻击部队"),
        ATTACK_CITY("攻城"),
        FOLLOW("跟进");

        private final String label;

        MissionKind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 对敌方部队的处置。 */
    public enum ArmyStance {
        ANNIHILATE("歼灭", "每日追击直到该军被消灭、投降或入城"),
        DEFEND("防守", "据守，敌军接近则迎击，敌军撤退不追"),
        EXPEL("驱逐", "追击直到敌军退出我军领地范围，然后停止");

        private final String label;
        private final String help;

        ArmyStance(String label, String help) {
            this.label = label;
            this.help = help;
        }

        public String label() {
            return label;
        }

        public String help() {
            return help;
        }
    }

    /** 对敌方城池的处置。 */
    public enum CityStance {
        ASSAULT("强攻", "行军至城旁，每日攻城破墙"),
        BESIEGE("围而不攻", "占据城旁，断其通商，每日损坏集市与城墙，不主动交战"),
        SURRENDER("劝降", "相邻兵力达守军十倍时可劝开城");

        private final String label;
        private final String help;

        CityStance(String label, String help) {
            this.label = label;
            this.help = help;
        }

        public String label() {
            return label;
        }

        public String help() {
            return help;
        }
    }

    public Mission {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(target, "target");
    }

    public static Mission moveTo(Hex target) {
        return new Mission(MissionKind.MOVE_TO, target, null, null, null);
    }

    public static Mission buildCamp(Hex target) {
        return new Mission(MissionKind.BUILD_CAMP, target, null, null, null);
    }

    public static Mission buildFerry(Hex target) {
        return new Mission(MissionKind.BUILD_FERRY, target, null, null, null);
    }

    public static Mission buildHold(Hex target) {
        return new Mission(MissionKind.BUILD_HOLD, target, null, null, null);
    }

    public static Mission attackArmy(String armyId, Hex lastSeen, ArmyStance stance) {
        return new Mission(MissionKind.ATTACK_ARMY, lastSeen, Objects.requireNonNull(armyId), stance, null);
    }

    public static Mission attackCity(Hex cityHex, CityStance stance) {
        return new Mission(MissionKind.ATTACK_CITY, cityHex, null, null, stance);
    }

    public static Mission follow(String armyId, Hex lastSeen) {
        return new Mission(MissionKind.FOLLOW, lastSeen, Objects.requireNonNull(armyId), null, null);
    }

    /** 同一任务换一个目标格（追击时更新）。 */
    public Mission withTarget(Hex hex) {
        return new Mission(kind, hex, targetArmy, armyStance, cityStance);
    }

    /** 界面上的一句话。 */
    public String describe() {
        return switch (kind) {
            case MOVE_TO -> "前往指定位置";
            case BUILD_CAMP -> "修建军营";
            case BUILD_FERRY -> "修建渡口";
            case BUILD_HOLD -> "修建城塞";
            case ATTACK_ARMY -> "攻击部队 · " + armyStance.label();
            case ATTACK_CITY -> "攻城 · " + cityStance.label();
            case FOLLOW -> "跟进先头";
        };
    }
}