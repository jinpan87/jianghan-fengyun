package com.jianghan.fengyun.sim.officer;

/** 武将战斗技能（设计书 16.3）。与专长分开，每人一个。 */
public enum Skill {
    ASSAULT("突击", "该阵位近战攻击 +0.18", true),
    CHARGE("骑突", "骑兵阵位攻击 +0.20", true),
    VOLLEY("乱射", "弓兵阵位攻击 +0.20", true),
    HOLD("坚守", "该阵位防御 +0.16", true),
    SIEGE("攻城", "本军当日墙损 ×1.40", true),
    FIRE("火矢", "攻击 +0.12，对森林或城池再 +0.08", true),
    CONFUSE("混乱", "敌军士气 −5", false),
    INSPIRE("鼓舞", "本军士气 +5", false),
    HEAL("治愈", "本军疲劳 −6", false),
    INSIGHT("看破", "单挑战胜率 +0.08", false);

    private final String label;
    private final String effect;
    private final boolean warBased;

    Skill(String label, String effect, boolean warBased) {
        this.label = label;
        this.effect = effect;
        this.warBased = warBased;
    }

    public String label() {
        return label;
    }

    public String effect() {
        return effect;
    }

    /** 触发检定用的主属性：武力或智力。 */
    public int power(Stats5 stats) {
        return warBased ? stats.war() : stats.intel();
    }

    /** 未单独指定时，按五维落入技能。 */
    public static Skill fallback(Stats5 s) {
        if (s.war() >= 90 && s.war() >= s.intel()) {
            return ASSAULT;
        }
        if (s.intel() >= 90) {
            return CONFUSE;
        }
        if (s.war() >= 80) {
            return HOLD;
        }
        if (s.intel() >= 75) {
            return INSPIRE;
        }
        if (s.lead() >= 80) {
            return SIEGE;
        }
        return HEAL;
    }
}
