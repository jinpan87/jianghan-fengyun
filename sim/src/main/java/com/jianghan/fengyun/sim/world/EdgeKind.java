package com.jianghan.fengyun.sim.world;

/**
 * 格边类型。设计书规定大河属于格边，不是格：通行规则放在边上，
 * 不能把渡河惩罚错误地施加在整片沿岸（设计书第 5 节与第 9 节）。
 */
public enum EdgeKind {
    /** 普通河流。 */
    RIVER("河流", 1),
    /** 大河（长江、黄河）：大船水军无桥无渡口不可整军上岸。 */
    GREAT_RIVER("大河", 2);

    private final String label;
    private final int rank;

    EdgeKind(String label, int rank) {
        this.label = label;
        this.rank = rank;
    }

    public String label() {
        return label;
    }

    /** 同一条边被多条河经过时，取等级高的。 */
    public int rank() {
        return rank;
    }
}
