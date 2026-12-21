package com.jianghan.fengyun.sim.economy;

/** 季节与产粮系数（设计书 4.3）：春夏秋冬 0.8 / 1.0 / 1.5 / 0.7，一年平均为 1。 */
public enum Season {
    SPRING("春", 0.8),
    SUMMER("夏", 1.0),
    AUTUMN("秋", 1.5),
    WINTER("冬", 0.7);

    private final String label;
    private final double grainFactor;

    Season(String label, double grainFactor) {
        this.label = label;
        this.grainFactor = grainFactor;
    }

    public String label() {
        return label;
    }

    public double grainFactor() {
        return grainFactor;
    }

    /** 第 1–3 月为春，依次类推。 */
    public static Season ofMonth(int month) {
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("月份必须在 1–12 之间: " + month);
        }
        return values()[(month - 1) / 3];
    }
}
