package com.jianghan.fengyun.sim.officer;

/** 武将五维：统率、武力、智力、政治、魅力，均为 1–100（设计书第 3 节）。 */
public record Stats5(int lead, int war, int intel, int pol, int cha) {

    public static final int MIN = 1;
    public static final int MAX = 100;

    public Stats5 {
        check("统率", lead);
        check("武力", war);
        check("智力", intel);
        check("政治", pol);
        check("魅力", cha);
    }

    private static void check(String name, int value) {
        if (value < MIN || value > MAX) {
            throw new IllegalArgumentException(name + " 必须在 1–100 之间: " + value);
        }
    }
}
