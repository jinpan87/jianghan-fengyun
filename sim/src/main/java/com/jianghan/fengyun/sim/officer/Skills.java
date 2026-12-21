package com.jianghan.fengyun.sim.officer;

import java.util.Map;

/** 具名武将的技能指定（设计书 16.3）；其余按五维落入。 */
public final class Skills {

    private static final Map<String, Skill> NAMED = Map.ofEntries(
        Map.entry("p_guanyu", Skill.ASSAULT),
        Map.entry("p_zhangfei", Skill.ASSAULT),
        Map.entry("p_zhaoyun", Skill.CHARGE),
        Map.entry("p_machao", Skill.CHARGE),
        Map.entry("p_liu_4", Skill.VOLLEY),
        Map.entry("p_liu_3", Skill.ASSAULT),
        Map.entry("p_zhugeliang", Skill.CONFUSE),
        Map.entry("p_liu_5", Skill.CONFUSE),
        Map.entry("p_liu_6", Skill.INSIGHT),
        Map.entry("p_zhangliao", Skill.CHARGE),
        Map.entry("p_xuchu", Skill.ASSAULT),
        Map.entry("p_cao_3", Skill.ASSAULT),
        Map.entry("p_xiahoudun", Skill.ASSAULT),
        Map.entry("p_cao_7", Skill.CHARGE),
        Map.entry("p_caoren", Skill.HOLD),
        Map.entry("p_cao_6", Skill.HOLD),
        Map.entry("p_cao_2", Skill.SIEGE),
        Map.entry("p_cao_1", Skill.ASSAULT),
        Map.entry("p_yujin", Skill.HOLD),
        Map.entry("p_manchong", Skill.HOLD),
        Map.entry("p_xunyu", Skill.INSPIRE),
        Map.entry("p_cao_5", Skill.CONFUSE),
        Map.entry("p_cao_0", Skill.HOLD),
        Map.entry("p_cao_4", Skill.ASSAULT),
        Map.entry("p_zhouyu", Skill.FIRE),
        Map.entry("p_ganning", Skill.ASSAULT),
        Map.entry("p_taishici", Skill.VOLLEY),
        Map.entry("p_huanggai", Skill.FIRE),
        Map.entry("p_lvmeng", Skill.CONFUSE),
        Map.entry("p_luxun", Skill.FIRE),
        Map.entry("p_lusu", Skill.INSPIRE),
        Map.entry("p_sun_0", Skill.HOLD),
        Map.entry("p_sun_1", Skill.ASSAULT),
        Map.entry("p_sun_2", Skill.VOLLEY),
        Map.entry("p_sun_3", Skill.VOLLEY),
        Map.entry("p_sun_4", Skill.HOLD),
        Map.entry("p_sun_5", Skill.HEAL),
        Map.entry("p_sun_6", Skill.INSPIRE),
        Map.entry("p_sun_7", Skill.HOLD),
        Map.entry("p_mizhu", Skill.HEAL),
        Map.entry("p_liu_0", Skill.INSPIRE),
        Map.entry("p_liu_1", Skill.HEAL),
        Map.entry("p_liu_2", Skill.HEAL),
        Map.entry("p_liu_7", Skill.HEAL),
        Map.entry("p_liu_8", Skill.HOLD),
        Map.entry("p_xushu", Skill.INSIGHT),
        Map.entry("p_jiaxu", Skill.CONFUSE),
        Map.entry("p_simayi", Skill.CONFUSE),
        Map.entry("p_masu", Skill.INSPIRE),
        Map.entry("p_huangyueying", Skill.HEAL),
        Map.entry("p_zhugejin", Skill.INSPIRE),
        Map.entry("p_chengong", Skill.CONFUSE),
        Map.entry("p_xunyou", Skill.INSIGHT),
        Map.entry("p_tianfeng", Skill.CONFUSE)
    );

    private Skills() {
    }

    public static Skill of(Person person) {
        Skill named = NAMED.get(person.id());
        return named != null ? named : Skill.fallback(person.stats());
    }

    public static Person assign(Person person) {
        return person.withSkill(of(person));
    }

    /** 触发率：限(0.20, 0.70, 0.28+0.004×主属性)。 */
    public static double triggerRate(Officer officer) {
        Skill skill = officer.person().skill();
        return Math.max(0.20, Math.min(0.70, 0.28 + 0.004 * skill.power(officer.stats())));
    }
}
