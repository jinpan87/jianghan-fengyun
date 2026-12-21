package com.jianghan.fengyun.sim.city;

/** 城内五个设施（设计书 4.4）；每个设施可常驻一名监管武将，旬末自动办事。 */
public enum Facility {
    FARM("农田", "农业 · 季产粮"),
    MARKET("集市", "商业 · 月税金"),
    OFFICE("府署", "民心 · 人口"),
    DRILL("校场", "训练 · 征兵"),
    TOWER("城楼", "城墙");

    private final String label;
    private final String effect;

    Facility(String label, String effect) {
        this.label = label;
        this.effect = effect;
    }

    public String label() {
        return label;
    }

    /** 监管加成与自动办事作用的对象，界面提示用。 */
    public String effect() {
        return effect;
    }
}
