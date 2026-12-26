package com.jianghan.fengyun.sim.officer;

import com.jianghan.fengyun.sim.army.TroopType;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * 人物定义（静态数据）。与「某一局里的武将」分开，避免一个存档改变另一个存档（设计书第 9 节）。
 *
 * @param ambition 志向 1–100，招揽概率会用到
 * @param affinity 相性 1–149
 * @param giri 义理 0–4
 * @param yabo 野望 0–4
 */
public record Person(
    String id,
    String name,
    Stats5 stats,
    int ambition,
    Map<TroopType, Aptitude> aptitudes,
    Specialty specialty,
    Skill skill,
    int affinity,
    int giri,
    int yabo
) {

    public Person {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(stats, "stats");
        Objects.requireNonNull(specialty, "specialty");
        if (skill == null) {
            skill = Skill.fallback(stats);
        }
        if (ambition < 1 || ambition > 100) {
            throw new IllegalArgumentException("志向必须在 1–100 之间: " + ambition);
        }
        if (affinity < 1 || affinity > 149) {
            throw new IllegalArgumentException("相性必须在 1–149 之间: " + affinity);
        }
        if (giri < 0 || giri > 4 || yabo < 0 || yabo > 4) {
            throw new IllegalArgumentException("义理与野望必须在 0–4 之间");
        }
        EnumMap<TroopType, Aptitude> copy = new EnumMap<>(TroopType.class);
        if (aptitudes != null) {
            copy.putAll(aptitudes);
        }
        aptitudes = Collections.unmodifiableMap(copy);
    }

    /** 兼容旧写法：技能按五维自动落入。 */
    public Person(String id, String name, Stats5 stats, int ambition, Map<TroopType, Aptitude> aptitudes,
        Specialty specialty) {
        this(id, name, stats, ambition, aptitudes, specialty, null, 75, 2, 2);
    }

    public Person(String id, String name, Stats5 stats, int ambition, Map<TroopType, Aptitude> aptitudes,
        Specialty specialty, Skill skill) {
        this(id, name, stats, ambition, aptitudes, specialty, skill, 75, 2, 2);
    }

    /** 全兵种适性默认为 A。 */
    public static Person of(String id, String name, Stats5 stats, Specialty specialty) {
        return new Person(id, name, stats, 50, Map.of(), specialty, Skill.fallback(stats), 75, 2, 2);
    }

    /** 未登记的兵种按 A 计；攻城兵不套适性，同样返回 A（零修正）。 */
    public Aptitude aptitude(TroopType type) {
        return aptitudes.getOrDefault(type, Aptitude.A);
    }

    public Person withAptitude(TroopType type, Aptitude grade) {
        EnumMap<TroopType, Aptitude> next = new EnumMap<>(TroopType.class);
        next.putAll(aptitudes);
        next.put(type, grade);
        return new Person(id, name, stats, ambition, next, specialty, skill, affinity, giri, yabo);
    }

    public Person withSkill(Skill next) {
        return new Person(id, name, stats, ambition, aptitudes, specialty, next, affinity, giri, yabo);
    }

    public Person withBonds(int nextAffinity, int nextGiri, int nextYabo) {
        return new Person(id, name, stats, ambition, aptitudes, specialty, skill, nextAffinity, nextGiri, nextYabo);
    }
}
