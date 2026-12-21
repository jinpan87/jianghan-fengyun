package com.jianghan.fengyun.sim.army;

/** 阵型模板（设计书 4A.1）：各阵位兵力占比与攻防、行军修正。 */
public enum Formation {
    BALANCED("均衡", 0.0, 0.0, 0),
    WEDGE("锋矢", 0.12, -0.10, 0),
    GUARD("固守", -0.10, 0.15, -1),
    CRANE("鹤翼", 0.0, 0.0, 0);

    private final String label;
    private final double atk;
    private final double def;
    private final int move;

    Formation(String label, double atk, double def, int move) {
        this.label = label;
        this.atk = atk;
        this.def = def;
        this.move = move;
    }

    public String label() {
        return label;
    }

    /** 套用该阵型模板时，各兵种优先编入的阵位（设计书 4A.4）。 */
    public SlotId slotFor(TroopType t) {
        return switch (this) {
            case BALANCED -> switch (t) {
                case INFANTRY -> SlotId.VANGUARD;
                case SPEAR -> SlotId.LEFT;
                case CAVALRY -> SlotId.RIGHT;
                case ARCHER -> SlotId.REAR;
                case SIEGE -> SlotId.CENTER;
            };
            case WEDGE -> switch (t) {
                case CAVALRY -> SlotId.VANGUARD;
                case INFANTRY -> SlotId.CENTER;
                case SPEAR -> SlotId.LEFT;
                case ARCHER -> SlotId.REAR;
                case SIEGE -> SlotId.RIGHT;
            };
            case GUARD -> switch (t) {
                case SPEAR -> SlotId.VANGUARD;
                case INFANTRY -> SlotId.LEFT;
                case ARCHER -> SlotId.CENTER;
                case CAVALRY -> SlotId.REAR;
                case SIEGE -> SlotId.RIGHT;
            };
            case CRANE -> switch (t) {
                case ARCHER -> SlotId.VANGUARD;
                case INFANTRY -> SlotId.CENTER;
                case SPEAR -> SlotId.LEFT;
                case CAVALRY -> SlotId.RIGHT;
                case SIEGE -> SlotId.REAR;
            };
        };
    }

    public double atk() {
        return atk;
    }

    public double def() {
        return def;
    }

    /** 每日移动点修正（固守 −1，不低于 1）。 */
    public int move() {
        return move;
    }
}