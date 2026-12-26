package com.jianghan.fengyun.sim.campaign;

import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityTier;
import com.jianghan.fengyun.sim.city.TroopPool;
import com.jianghan.fengyun.sim.economy.Season;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.faction.Personality;
import com.jianghan.fengyun.sim.officer.Aptitude;
import com.jianghan.fengyun.sim.officer.Bonds;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Skills;
import com.jianghan.fengyun.sim.officer.Specialty;
import com.jianghan.fengyun.sim.officer.Stats5;
import com.jianghan.fengyun.sim.world.ChinaGeography;
import com.jianghan.fengyun.sim.world.ChinaGeography.Place;
import com.jianghan.fengyun.sim.world.GeoProjection;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.RiverData;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldBuild;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.util.ArrayList;
import java.util.List;

/**
 * 默认剧本：《三国志11》群雄割据，兴平元年（194）六月（设计书第 30 节）。
 * 十九路诸侯，空白城开局无主。城址为汉末郡县治所的真实位置，山川是真实地形。
 */
public final class JianghanScenario {

    public static final String YUANSHAO = "yuanshao";
    public static final String GONGSUNZAN = "gongsunzan";
    public static final String YUANSHU = "yuanshu";
    public static final String LIJUE = "lijue";
    public static final String LVBU = "lvbu";
    public static final String MATENG = "mateng";
    public static final String CAO = "cao";
    public static final String ZHANGYANG = "zhangyang";
    public static final String LIUBIAO = "liubiao";
    public static final String LIUYAO = "liuyao";
    public static final String LIU = "liu";
    public static final String KONGRONG = "kongrong";
    public static final String GONGSUNDU = "gongsundu";
    public static final String LIUZHANG = "liuzhang";
    public static final String TAOQIAN = "taoqian";
    public static final String YANBAIHU = "yanbaihu";
    public static final String WANGLANG = "wanglang";
    public static final String ZHANGLU = "zhanglu";
    public static final String SUNCE = "sunce";

    private final List<Person> people = new ArrayList<>();
    private final List<Officer> officers = new ArrayList<>();

    private JianghanScenario() {
    }

    public static Campaign create(String playerFactionId) {
        return new JianghanScenario().build(playerFactionId);
    }

    private Campaign build(String player) {
        List<Faction> factions = List.of(
            new Faction(YUANSHAO, "袁绍", 0xC9A227, Personality.NATION, YUANSHAO.equals(player)),
            new Faction(GONGSUNZAN, "公孙瓒", 0x4AA3C8, Personality.REGION, GONGSUNZAN.equals(player)),
            new Faction(YUANSHU, "袁术", 0xB85C38, Personality.NATION, YUANSHU.equals(player)),
            new Faction(LIJUE, "李傕", 0x6B4A3A, Personality.REGION, LIJUE.equals(player)),
            new Faction(LVBU, "吕布", 0x8B1E3F, Personality.REGION, LVBU.equals(player)),
            new Faction(MATENG, "马腾", 0xC47B2B, Personality.REGION, MATENG.equals(player)),
            new Faction(CAO, "曹操", 0x3F78C9, Personality.NATION, CAO.equals(player)),
            new Faction(ZHANGYANG, "张杨", 0x6A7D4F, Personality.COMMANDERY, ZHANGYANG.equals(player)),
            new Faction(LIUBIAO, "刘表", 0x3D8B7A, Personality.REGION, LIUBIAO.equals(player)),
            new Faction(LIUYAO, "刘繇", 0x5B6FA8, Personality.REGION, LIUYAO.equals(player)),
            new Faction(LIU, "刘备", 0x2FA36B, Personality.NATION, LIU.equals(player)),
            new Faction(KONGRONG, "孔融", 0x7A8F6A, Personality.COMMANDERY, KONGRONG.equals(player)),
            new Faction(GONGSUNDU, "公孙度", 0x4F6B8A, Personality.REGION, GONGSUNDU.equals(player)),
            new Faction(LIUZHANG, "刘璋", 0x8A9A4E, Personality.REGION, LIUZHANG.equals(player)),
            new Faction(TAOQIAN, "陶谦", 0xA0845A, Personality.COMMANDERY, TAOQIAN.equals(player)),
            new Faction(YANBAIHU, "严白虎", 0x8A6232, Personality.COMMANDERY, YANBAIHU.equals(player)),
            new Faction(WANGLANG, "王朗", 0x5C7A9A, Personality.COMMANDERY, WANGLANG.equals(player)),
            new Faction(ZHANGLU, "张鲁", 0x6B5B8A, Personality.REGION, ZHANGLU.equals(player)),
            new Faction(SUNCE, "孙策", 0xC0563A, Personality.NATION, SUNCE.equals(player)));

        WorldMap map = WorldBuild.china();
        List<City> cities = new ArrayList<>();
        for (ChinaGeography.Seat seat : ChinaGeography.SEATS) {
            City c = city(map, seat.place(), seat.factionId(), seat.tier());
            c.setProvince(seat.province());
            cities.add(c);
        }
        WorldBuild.decorate(map, cities);

        // 五维与兵种适性取自《三国志11 威力加强版》史实武将的「素质」，即各项能力的全盛期（巅峰）值；
        // 唯一超出素质的是开眼型成长（张飞智力），按 55 岁后 +30% 取巅峰。适性依次为 枪 / 戟(步) / 弩(弓) / 骑。
        // 君主
        named("p_caocao", "曹操", 96, 72, 91, 94, 96, Specialty.NONE, "SSAS");
        named("p_liubei", "刘备", 75, 73, 74, 78, 99, Specialty.NONE, "ABAB");
        named("p_sunce", "孙策", 92, 92, 69, 70, 92, Specialty.NONE, "SABS");
        named("p_yuanshao", "袁绍", 81, 69, 70, 73, 90, Specialty.NONE, "ACAC");
        named("p_gongsunzan", "公孙瓒", 84, 83, 70, 46, 77, Specialty.NONE, "BCAS");
        named("p_yuanshu", "袁术", 44, 65, 61, 16, 39, Specialty.NONE, "BCCC");
        named("p_lijue", "李傕", 69, 72, 24, 1, 17, Specialty.NONE, "BCCA");
        named("p_lvbu", "吕布", 87, 100, 26, 13, 40, Specialty.NONE, "ASSS");
        named("p_mateng", "马腾", 82, 80, 51, 59, 89, Specialty.NONE, "BACS");
        named("p_zhangyang", "张杨", 72, 70, 62, 58, 68, Specialty.NONE, "CCBA");
        named("p_liubiao", "刘表", 48, 31, 71, 81, 83, Specialty.NONE, "CCBC");
        named("p_liuyao", "刘繇", 62, 67, 46, 70, 64, Specialty.NONE, "BCCB");
        named("p_kongrong", "孔融", 30, 5, 72, 75, 65, Specialty.NONE, "CCCC");
        named("p_gongsundu", "公孙度", 67, 71, 63, 51, 35, Specialty.NONE, "BCCA");
        named("p_liuzhang", "刘璋", 16, 5, 9, 38, 65, Specialty.NONE, "CCCC");
        named("p_taoqian", "陶谦", 51, 27, 63, 63, 77, Specialty.NONE, "CBBC");
        named("p_yanbaihu", "严白虎", 67, 70, 23, 21, 41, Specialty.NONE, "BACC");
        named("p_wanglang", "王朗", 47, 35, 79, 81, 51, Specialty.NONE, "CBCC");
        named("p_zhanglu", "张鲁", 51, 26, 73, 78, 89, Specialty.NONE, "BCBC");
        // 在职武将
        named("p_caoren", "曹仁", 89, 86, 56, 46, 76, Specialty.DEFENDER, "ASCA");
        named("p_xiahoudun", "夏侯惇", 89, 90, 58, 70, 81, Specialty.NONE, "ABCS");
        named("p_xunyu", "荀彧", 52, 14, 95, 98, 93, Specialty.SCHEMER, "CBBC");
        named("p_yujin", "于禁", 84, 78, 70, 57, 53, Specialty.NONE, "ABCA");
        named("p_manchong", "满宠", 84, 64, 82, 84, 80, Specialty.NONE, "CSAC");
        named("p_zhangliao", "张辽", 93, 92, 78, 58, 78, Specialty.MARCHER, "SSBS");
        named("p_xuchu", "许褚", 65, 96, 36, 20, 59, Specialty.NONE, "ABCB");
        named("p_cao_0", "李典", 78, 77, 79, 74, 65, Specialty.NONE, "AAAB");
        named("p_cao_1", "乐进", 80, 84, 52, 51, 65, Specialty.NONE, "SBBA");
        named("p_cao_2", "徐晃", 88, 90, 74, 48, 71, Specialty.NONE, "ASBA");
        named("p_cao_3", "典韦", 56, 95, 35, 29, 58, Specialty.NONE, "BACC");
        named("p_cao_4", "曹洪", 79, 81, 44, 35, 54, Specialty.NONE, "SACA");
        named("p_cao_5", "郭嘉", 51, 15, 98, 84, 78, Specialty.SCHEMER, "BBBB");
        named("p_cao_6", "张郃", 90, 89, 69, 57, 71, Specialty.NONE, "ABCS");
        named("p_cao_7", "夏侯渊", 87, 91, 54, 61, 80, Specialty.MARCHER, "BBSS");
        named("p_guanyu", "关羽", 95, 97, 75, 62, 93, Specialty.NONE, "SSBA");
        named("p_zhaoyun", "赵云", 91, 96, 76, 65, 81, Specialty.MARCHER, "SBSS");
        named("p_zhugeliang", "诸葛亮", 92, 38, 100, 95, 92, Specialty.SCHEMER, "BBSC");
        named("p_zhangfei", "张飞", 85, 98, 39, 22, 45, Specialty.NONE, "SSCA");   // 智力为开眼型：素质 30，55 岁起 +30%
        named("p_mizhu", "糜竺", 33, 29, 77, 83, 85, Specialty.MERCHANT, "CCBC");
        named("p_machao", "马超", 88, 97, 44, 26, 82, Specialty.MARCHER, "ABCS");
        named("p_liu_0", "简雍", 20, 32, 74, 71, 74, Specialty.NONE, "CCCC");
        named("p_liu_1", "孙乾", 34, 33, 78, 84, 84, Specialty.NONE, "CCCC");
        named("p_liu_2", "伊籍", 29, 24, 80, 86, 84, Specialty.NONE, "CCCC");
        named("p_liu_3", "魏延", 81, 92, 69, 49, 45, Specialty.NONE, "ASBA");
        named("p_liu_4", "黄忠", 86, 93, 60, 52, 75, Specialty.NONE, "BSSA");
        named("p_liu_5", "庞统", 78, 34, 97, 85, 69, Specialty.SCHEMER, "BBCC");
        named("p_liu_6", "法正", 82, 47, 94, 78, 55, Specialty.SCHEMER, "CCAC");
        named("p_liu_7", "马良", 46, 23, 85, 90, 86, Specialty.NONE, "CCBC");
        named("p_liu_8", "黄权", 75, 59, 82, 79, 78, Specialty.NONE, "BBAC");
        named("p_zhouyu", "周瑜", 97, 71, 96, 86, 93, Specialty.SCHEMER, "AASC");
        named("p_ganning", "甘宁", 86, 94, 76, 18, 58, Specialty.MARCHER, "SAAA");
        named("p_lusu", "鲁肃", 80, 56, 92, 90, 89, Specialty.MERCHANT, "AAAC");
        named("p_taishici", "太史慈", 82, 93, 66, 58, 79, Specialty.NONE, "ASCS");
        named("p_huanggai", "黄盖", 79, 83, 65, 65, 81, Specialty.FARMER, "BASC");
        named("p_lvmeng", "吕蒙", 91, 81, 89, 78, 82, Specialty.NONE, "SABB");
        named("p_luxun", "陆逊", 96, 69, 95, 87, 90, Specialty.SCHEMER, "ASSC");
        named("p_sun_0", "程普", 84, 79, 79, 74, 85, Specialty.NONE, "AAAB");
        named("p_sun_1", "凌统", 77, 89, 55, 40, 71, Specialty.NONE, "BSCA");
        named("p_sun_2", "韩当", 76, 85, 56, 51, 68, Specialty.NONE, "ABBA");
        named("p_sun_3", "蒋钦", 78, 84, 51, 42, 74, Specialty.NONE, "BASB");
        named("p_sun_4", "周泰", 76, 91, 48, 38, 60, Specialty.NONE, "ASCA");
        named("p_sun_5", "张昭", 33, 3, 84, 97, 80, Specialty.NONE, "BCCC");
        named("p_sun_6", "步骘", 72, 51, 84, 86, 70, Specialty.NONE, "CCAC");
        named("p_sun_7", "朱桓", 84, 82, 73, 56, 59, Specialty.NONE, "SAAB");
        named("p_chengong", "陈宫", 70, 42, 89, 78, 64, Specialty.SCHEMER, "CCCC");
        named("p_tianfeng", "田丰", 55, 24, 93, 87, 52, Specialty.SCHEMER, "CCCC");

        station(cities, "chenliu", CAO, "p_caocao", "p_xunyu", "p_cao_5", "p_xiahoudun", "p_cao_7",
            "p_caoren", "p_xuchu", "p_cao_3", "p_yujin", "p_cao_0", "p_cao_1", "p_cao_4", "p_manchong");
        station(cities, "puyang", LVBU, "p_lvbu", "p_zhangliao", "p_chengong");
        station(cities, "xiaopei", LIU, "p_liubei", "p_guanyu", "p_zhangfei", "p_mizhu", "p_liu_0", "p_liu_1");
        station(cities, "lujiang", SUNCE, "p_sunce", "p_zhouyu", "p_sun_0", "p_huanggai", "p_sun_2", "p_sun_4");
        station(cities, "ye", YUANSHAO, "p_yuanshao", "p_cao_6", "p_tianfeng");
        station(cities, "beiping", GONGSUNZAN, "p_gongsunzan", "p_zhaoyun");
        station(cities, "wuwei", MATENG, "p_mateng", "p_machao");
        station(cities, "xiangyang", LIUBIAO, "p_liubiao", "p_liu_4");
        station(cities, "jianye", LIUYAO, "p_liuyao", "p_taishici");
        station(cities, "runan", YUANSHU, "p_yuanshu");
        station(cities, "changan", LIJUE, "p_lijue");
        station(cities, "jinyang", ZHANGYANG, "p_zhangyang");
        station(cities, "beihai", KONGRONG, "p_kongrong");
        station(cities, "xiangping", GONGSUNDU, "p_gongsundu");
        station(cities, "chengdu", LIUZHANG, "p_liuzhang");
        station(cities, "xiapi", TAOQIAN, "p_taoqian");
        station(cities, "wu", YANBAIHU, "p_yanbaihu");
        station(cities, "kuaiji", WANGLANG, "p_wanglang");
        station(cities, "hanzhong", ZHANGLU, "p_zhanglu");

        // 在野名册：只作为人物存在，酒馆招揽成功后才成为武将
        named("p_xushu", "徐庶", 78, 65, 93, 80, 82, Specialty.SCHEMER, "BBBB");
        named("p_jiaxu", "贾诩", 86, 48, 97, 85, 57, Specialty.SCHEMER, "CBBC");
        named("p_simayi", "司马懿", 98, 63, 96, 93, 92, Specialty.SCHEMER, "AABA");
        named("p_masu", "马谡", 74, 45, 88, 70, 60, Specialty.NONE, "CBBB");
        named("p_huangyueying", "黄月英", 60, 28, 94, 86, 78, Specialty.NONE, "CCCC");
        named("p_zhugejin", "诸葛瑾", 72, 40, 86, 88, 90, Specialty.NONE, "CCCC");
        named("p_xunyou", "荀攸", 76, 26, 94, 86, 77, Specialty.SCHEMER, "CCCC");

        return new Campaign("全国地图 · 群雄割据", map, factions, cities, people, officers,
            Season.SUMMER, 1, 194, 6);
    }

    private static City city(WorldMap map, Place place, String factionId, CityTier tier) {
        Hex hex = chooseSite(map, place, tier);
        map.set(hex, Terrain.CITY);
        // 城池周围一圈尽量保持平原，便于出入城与选路；水面和海岸保持原样。
        for (Hex n : HexMath.neighbors(hex)) {
            Terrain t = map.terrainAt(n);
            if (map.contains(n) && t != Terrain.WATER && t != Terrain.CITY && t != Terrain.RIVER) {
                map.set(n, Terrain.PLAIN);
            }
        }
        City c = City.baseline(place.id(), place.name(), hex, factionId, tier);
        c.setPool(new TroopPool()
            .setReady(TroopType.INFANTRY, 4_000)
            .setReady(TroopType.SPEAR, 2_500)
            .setReady(TroopType.CAVALRY, 1_500)
            .setReady(TroopType.ARCHER, 1_500)
            .setReady(TroopType.SIEGE, 500));
        return c;
    }

    /**
     * 选城址：从史实坐标所在格出发，找最近的合格格。合格 = 是陆地（不是水、河道、山峰），
     * 离水面和大河河道有一段距离（州城 4 格、郡城 2～3 格，城墙才不会压在河上），
     * 且位于指定河岸（襄阳在汉水南岸、建业在长江南岸、江陵在长江北岸等）。
     * 永安、江陵、襄阳、柴桑、庐江、建业是靠江建的城：不要求远离水，反而必须紧贴河道格。
     */
    private static Hex chooseSite(WorldMap map, Place place, CityTier tier) {
        double[] target = GeoProjection.toUnitPixel(place.lon(), place.lat());
        Hex base = GeoProjection.hexAt(place.lon(), place.lat());
        if (!map.contains(base)) {
            throw new IllegalStateException(place.name() + " 的经纬度落在地图之外");
        }
        // 城墙半宽州城约 1.6 格、郡城约 1.2 格；长江河面更宽，临江的郡城要再让出一格
        int clear = place.riverside() ? 1 : tier == CityTier.PROVINCE ? 4 : "长江".equals(place.bankRiver()) ? 3 : 2;
        double[][] bank = place.bankRiver() == null ? null : riverPixels(place.bankRiver(), target);
        for (int radius = 4; radius <= 42; radius += 4) {
            Hex best = null;
            double bestCost = Double.MAX_VALUE;
            for (int dq = -radius; dq <= radius; dq++) {
                for (int dr = -radius; dr <= radius; dr++) {
                    Hex h = new Hex(base.q() + dq, base.r() + dr);
                    if (HexMath.distance(base, h) > radius || !map.contains(h)) {
                        continue;
                    }
                    Terrain t = map.terrainAt(h);
                    if (t == Terrain.WATER || t == Terrain.RIVER || t == Terrain.CITY || t == Terrain.PEAK) {
                        continue;
                    }
                    if (!clearOfWater(map, h, clear)) {
                        continue;
                    }
                    if (place.riverside() && !touchesRiver(map, h)) {
                        continue;
                    }
                    double[] p = HexMath.toPixel(h, 1.0);
                    if (bank != null && onSouthSide(bank, p) != place.southBank()) {
                        continue;
                    }
                    double cost = Math.hypot(p[0] - target[0], p[1] - target[1]) + terrainPenalty(t);
                    if (cost < bestCost) {
                        bestCost = cost;
                        best = h;
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        throw new IllegalStateException(place.name() + " 附近找不到合适的城址");
    }

    private static double terrainPenalty(Terrain t) {
        return switch (t) {
            case PLAIN, GRASS, SAND -> 0.0;
            case FOREST -> 0.4;
            case HILL -> 0.8;
            case WETLAND -> 1.5;
            default -> 3.0;
        };
    }

    /** 靠江的城：六个邻格里至少有一格是大河河道。 */
    private static boolean touchesRiver(WorldMap map, Hex h) {
        for (Hex n : HexMath.neighbors(h)) {
            if (map.contains(n) && map.terrainAt(n) == Terrain.RIVER) {
                return true;
            }
        }
        return false;
    }

    /** 以 h 为中心、小于 clear 格的范围内没有水面或河道。 */
    private static boolean clearOfWater(WorldMap map, Hex h, int clear) {
        for (int dq = -clear; dq <= clear; dq++) {
            for (int dr = -clear; dr <= clear; dr++) {
                Hex n = new Hex(h.q() + dq, h.r() + dr);
                if (HexMath.distance(h, n) >= clear || !map.contains(n)) {
                    continue;
                }
                Terrain t = map.terrainAt(n);
                if (t == Terrain.WATER || t == Terrain.RIVER) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 某条河在城址附近的折线（格单位像素坐标），只取离城址 60 个单位以内的点。 */
    private static double[][] riverPixels(String name, double[] near) {
        java.util.List<double[]> pts = new java.util.ArrayList<>();
        for (RiverData.River r : RiverData.china()) {
            if (!name.equals(r.name())) {
                continue;
            }
            for (double[] ll : r.points()) {
                double[] px = GeoProjection.toUnitPixel(ll[0], ll[1]);
                if (Math.hypot(px[0] - near[0], px[1] - near[1]) < 60.0) {
                    pts.add(px);
                }
            }
        }
        if (pts.size() < 2) {
            throw new IllegalStateException("城址附近没有 " + name + " 的数据");
        }
        return pts.toArray(new double[0][]);
    }

    /**
     * p 是否在河线的南侧（像素 y 向下，南 = y 更大）。优先取河线在 p 正上 / 正下方（同一 x）的位置比较，
     * 河道弯曲、紧贴河岸时比「最近点」稳；河线在 p 的 x 处没有经过时才退回最近点。
     */
    private static boolean onSouthSide(double[][] river, double[] p) {
        double bestGap = Double.MAX_VALUE;
        double riverY = Double.NaN;
        for (int i = 0; i + 1 < river.length; i++) {
            double x1 = river[i][0];
            double x2 = river[i + 1][0];
            if (x1 == x2 || p[0] < Math.min(x1, x2) || p[0] > Math.max(x1, x2)) {
                continue;
            }
            double y = river[i][1] + (river[i + 1][1] - river[i][1]) * (p[0] - x1) / (x2 - x1);
            if (Math.abs(y - p[1]) < bestGap) {
                bestGap = Math.abs(y - p[1]);
                riverY = y;
            }
        }
        if (!Double.isNaN(riverY)) {
            return p[1] > riverY;
        }
        double bestD = Double.MAX_VALUE;
        double nearestY = 0;
        for (double[] q : river) {
            double d = Math.hypot(q[0] - p[0], q[1] - p[1]);
            if (d < bestD) {
                bestD = d;
                nearestY = q[1];
            }
        }
        return p[1] > nearestY;
    }

    /** aptitudes 四个字母依次是 枪、步、弓、骑 的适性 S/A/B/C。 */
    private void named(String id, String name, int lead, int war, int intel, int pol, int cha, Specialty specialty,
        String aptitudes) {
        Person p = Person.of(id, name, new Stats5(lead, war, intel, pol, cha), specialty);
        TroopType[] order = {TroopType.SPEAR, TroopType.INFANTRY, TroopType.ARCHER, TroopType.CAVALRY};
        for (int i = 0; i < order.length; i++) {
            p = p.withAptitude(order[i], Aptitude.valueOf(String.valueOf(aptitudes.charAt(i))));
        }
        people.add(Bonds.apply(Skills.assign(p)));
    }

    private void station(List<City> cities, String cityId, String factionId, String... personIds) {
        City city = cities.stream().filter(c -> c.id().equals(cityId)).findFirst().orElseThrow();
        for (int i = 0; i < personIds.length; i++) {
            String personId = personIds[i];
            Person p = people.stream().filter(x -> x.id().equals(personId)).findFirst().orElseThrow();
            OfficerRole role = i == 0 ? OfficerRole.GOVERNOR : OfficerRole.IDLE;
            Officer o = new Officer("o_" + p.id(), p, factionId, cityId, role);
            officers.add(o);
            if (i == 0) {
                city.setGovernorId(o.id());
            }
        }
    }
}
