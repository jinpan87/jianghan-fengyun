package com.jianghan.fengyun.sim.officer;

import java.util.Map;
import java.util.Set;

/**
 * 人物关系（设计书 16.10）：相性取自《三国志11》，义兄弟按《三国演义》与十一史实关系。
 */
public final class Bonds {

    private static final Set<String> TAOYUAN = Set.of("p_liubei", "p_guanyu", "p_zhangfei");
    private static final Set<String> SUN_ZHOU = Set.of("p_sunce", "p_zhouyu");
    private static final Map<String, String> PARENT = Map.of("p_machao", "p_mateng");

    private static final Map<String, Integer> AFFINITY = Map.ofEntries(
        Map.entry("p_caocao", 25), Map.entry("p_liubei", 75), Map.entry("p_sunce", 125),
        Map.entry("p_yuanshao", 101), Map.entry("p_gongsunzan", 65), Map.entry("p_yuanshu", 140),
        Map.entry("p_lijue", 1), Map.entry("p_lvbu", 145), Map.entry("p_mateng", 70),
        Map.entry("p_zhangyang", 145), Map.entry("p_liubiao", 45), Map.entry("p_liuyao", 11),
        Map.entry("p_kongrong", 43), Map.entry("p_gongsundu", 142), Map.entry("p_liuzhang", 55),
        Map.entry("p_taoqian", 82), Map.entry("p_yanbaihu", 10), Map.entry("p_wanglang", 34),
        Map.entry("p_zhanglu", 15), Map.entry("p_caoren", 25), Map.entry("p_xiahoudun", 25),
        Map.entry("p_xunyu", 22), Map.entry("p_yujin", 22), Map.entry("p_manchong", 29),
        Map.entry("p_zhangliao", 23), Map.entry("p_xuchu", 25), Map.entry("p_cao_0", 22),
        Map.entry("p_cao_1", 23), Map.entry("p_cao_2", 23), Map.entry("p_cao_3", 25),
        Map.entry("p_cao_4", 24), Map.entry("p_cao_5", 25), Map.entry("p_cao_6", 27),
        Map.entry("p_cao_7", 25), Map.entry("p_guanyu", 75), Map.entry("p_zhaoyun", 75),
        Map.entry("p_zhugeliang", 75), Map.entry("p_zhangfei", 75), Map.entry("p_mizhu", 77),
        Map.entry("p_machao", 70), Map.entry("p_liu_0", 73), Map.entry("p_liu_1", 76),
        Map.entry("p_liu_2", 77), Map.entry("p_liu_3", 80), Map.entry("p_liu_4", 72),
        Map.entry("p_liu_5", 73), Map.entry("p_liu_6", 72), Map.entry("p_liu_7", 77),
        Map.entry("p_liu_8", 56), Map.entry("p_zhouyu", 125), Map.entry("p_ganning", 129),
        Map.entry("p_lusu", 124), Map.entry("p_taishici", 124), Map.entry("p_huanggai", 127),
        Map.entry("p_lvmeng", 124), Map.entry("p_luxun", 122), Map.entry("p_sun_0", 126),
        Map.entry("p_sun_1", 127), Map.entry("p_sun_2", 126), Map.entry("p_sun_3", 126),
        Map.entry("p_sun_4", 126), Map.entry("p_sun_5", 120), Map.entry("p_sun_6", 121),
        Map.entry("p_sun_7", 128), Map.entry("p_chengong", 143), Map.entry("p_tianfeng", 96),
        Map.entry("p_xushu", 75), Map.entry("p_jiaxu", 20), Map.entry("p_simayi", 31),
        Map.entry("p_masu", 80), Map.entry("p_huangyueying", 75), Map.entry("p_zhugejin", 121),
        Map.entry("p_xunyou", 22)
    );

    private static final Map<String, int[]> TEMPER = Map.of(
        "p_lvbu", new int[] {1, 4},
        "p_lijue", new int[] {0, 3},
        "p_guanyu", new int[] {4, 2},
        "p_zhangfei", new int[] {3, 3},
        "p_liubei", new int[] {4, 3}
    );

    private Bonds() {
    }

    public static Person apply(Person person) {
        int affinity = AFFINITY.getOrDefault(person.id(), 75);
        int[] temper = TEMPER.getOrDefault(person.id(), new int[] {2, 2});
        return person.withBonds(affinity, temper[0], temper[1]);
    }

    public static boolean sworn(String a, String b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        return TAOYUAN.contains(a) && TAOYUAN.contains(b) || SUN_ZHOU.contains(a) && SUN_ZHOU.contains(b);
    }

    public static boolean kin(String a, String b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        return b.equals(PARENT.get(a)) || a.equals(PARENT.get(b));
    }

    /** 相性环形距离，1 与 149 相邻。 */
    public static int distance(int a, int b) {
        int d = Math.abs(a - b);
        return Math.min(d, 149 - d);
    }

    public static String label(Person person, Person ruler) {
        if (ruler == null) {
            return "";
        }
        if (person.id().equals(ruler.id())) {
            return "君主";
        }
        if (sworn(person.id(), ruler.id())) {
            return "义兄弟";
        }
        if (kin(person.id(), ruler.id())) {
            return "父子";
        }
        return "相性差 " + distance(person.affinity(), ruler.affinity());
    }
}
