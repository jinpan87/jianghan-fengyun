package com.jianghan.fengyun.sim.officer;

/** 专长，首版每人一个（设计书第 3 节）。 */
public enum Specialty {
    NONE("无", "没有专长"),
    FARMER("农师", "农业工作量 +10%"),
    MERCHANT("商才", "商业工作量 +10%"),
    DRILLMASTER("教头", "训练工作量 +10%"),
    DEFENDER("善守", "守城防御修正 +0.05"),
    MARCHER("强行", "每日移动点 +0.5"),
    SCHEMER("善谋", "扰乱/埋伏/火攻/水淹成功率 +5 个百分点");

    private final String label;
    private final String effect;

    Specialty(String label, String effect) {
        this.label = label;
        this.effect = effect;
    }

    public String label() {
        return label;
    }

    public String effect() {
        return effect;
    }
}
