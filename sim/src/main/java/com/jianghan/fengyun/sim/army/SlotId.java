package com.jianghan.fengyun.sim.army;

/** 军内阵位：前锋、中军、后军、左翼、右翼（设计书 4A）。 */
public enum SlotId {
    VANGUARD("前锋"),
    LEFT("左翼"),
    RIGHT("右翼"),
    CENTER("中军"),
    REAR("后军");

    private final String label;

    SlotId(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}