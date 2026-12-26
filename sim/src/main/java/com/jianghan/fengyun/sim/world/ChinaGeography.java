package com.jianghan.fengyun.sim.world;

import com.jianghan.fengyun.sim.city.CityTier;
import java.util.List;

/**
 * 全国地图里需要手工给定的少量地理信息：城市经纬度与滨湖/三角洲湿地区。
 * 海岸线、山脉、湖泊、河流都来自真实数据（见 {@link TerrainData}、{@link RiverData}），不在这里描点。
 * 坐标一律为 {经度, 纬度}。
 */
public final class ChinaGeography {

    private ChinaGeography() {
    }

    /** 地名：经纬度。 */
    public record Place(String id, String name, double lon, double lat, String bankRiver, boolean southBank, boolean riverside) {

        Place(String id, String name, double lon, double lat) {
            this(id, name, lon, lat, null, false, false);
        }

        /** 傍大河而建的城：城址必须紧邻河道格，且在指定河岸。 */
        static Place onRiver(String id, String name, double lon, double lat, String river, boolean southBank) {
            return new Place(id, name, lon, lat, river, southBank, true);
        }
    }

    private static double[][] poly(double... v) {
        double[][] out = new double[v.length / 2][2];
        for (int i = 0; i < out.length; i++) {
            out[i][0] = v[2 * i];
            out[i][1] = v[2 * i + 1];
        }
        return out;
    }

    /** 三角洲与滨湖低地：易成湿地（长江口、珠江口、淮北洼地）。 */
    static final List<double[][]> MARSH_ZONES = List.of(
        poly(120.3, 32.9, 121.9, 32.5, 121.9, 30.8, 120.5, 30.8),
        poly(112.0, 23.2, 114.0, 23.2, 114.0, 22.0, 112.0, 22.0),
        poly(116.0, 34.0, 120.0, 34.0, 120.0, 32.8, 116.0, 32.8));

    /** 沙漠与沙地：毛乌素、库布其、腾格里、乌兰布和与巴丹吉林一带。 */
    static final List<double[][]> SAND_ZONES = List.of(
        poly(107.4, 39.4, 110.6, 39.4, 110.8, 37.5, 108.0, 37.3, 107.2, 38.0),
        poly(107.2, 40.9, 111.0, 40.9, 111.0, 40.1, 107.2, 40.2),
        poly(103.2, 39.0, 106.8, 39.0, 106.8, 37.4, 103.5, 37.4),
        poly(105.5, 41.2, 107.2, 41.2, 107.2, 39.2, 105.5, 39.2),
        poly(97.0, 41.5, 104.6, 41.5, 104.6, 38.8, 97.0, 38.8));

    // ------------------------------------------------------------------ 城市

    // 城址取汉末郡县治所的今地经纬度（据《中国历史地图集》通行考证），不为游戏节奏挪位置；
    // 山川、河流、湖泊都是真实地形，城与山川的相对位置因此与史实一致。
    static final Place XUCHANG = new Place("xuchang", "许昌", 113.83, 34.03);     // 颍川许县
    static final Place XIANGYANG = Place.onRiver("xiangyang", "襄阳", 112.13, 32.03, "汉水", true); // 汉水南岸，对岸樊城
    static final Place HEFEI = new Place("hefei", "合肥", 117.42, 31.92);         // 《三国志10》合肥在庐江东北
    static final Place CHAISANG = Place.onRiver("chaisang", "柴桑", 115.98, 29.70, "长江", true);   // 长江南岸，彭蠡泽口
    static final Place JIANYE = Place.onRiver("jianye", "建业", 118.78, 32.06, "长江", true);       // 秣陵，长江南岸
    static final Place LUJIANG = Place.onRiver("lujiang", "庐江", 116.92, 31.28, "长江", false);     // 《三国志10》在长江北岸，合肥西南、石亭与寻阳之间
    static final Place JIANGLING = Place.onRiver("jiangling", "江陵", 112.20, 30.35, "长江", false); // 长江北岸，荆州治所
    static final Place CHENGDU = new Place("chengdu", "成都", 104.07, 30.67);     // 岷江平原
    static final Place YONGAN = Place.onRiver("yongan", "永安", 109.49, 31.04, "长江", false);       // 白帝城，瞿塘峡口

    /** 一座城的落位：城址、州、开局势力、等级。 */
    public record Seat(Place place, String province, String factionId, CityTier tier) {
    }

    private static Seat seat(Place place, String province, String factionId, CityTier tier) {
        return new Seat(place, province, factionId, tier);
    }

    private static final String YUANSHAO = "yuanshao";
    private static final String GONGSUNZAN = "gongsunzan";
    private static final String YUANSHU = "yuanshu";
    private static final String LIJUE = "lijue";
    private static final String LVBU = "lvbu";
    private static final String MATENG = "mateng";
    private static final String CAO = "cao";
    private static final String ZHANGYANG = "zhangyang";
    private static final String LIUBIAO = "liubiao";
    private static final String LIUYAO = "liuyao";
    private static final String LIU = "liu";
    private static final String KONGRONG = "kongrong";
    private static final String GONGSUNDU = "gongsundu";
    private static final String LIUZHANG = "liuzhang";
    private static final String TAOQIAN = "taoqian";
    private static final String YANBAIHU = "yanbaihu";
    private static final String WANGLANG = "wanglang";
    private static final String ZHANGLU = "zhanglu";
    private static final String SUNCE = "sunce";
    private static final String BLANK = "";

    /**
     * 《三国志10》五十都市，另保留合肥。经纬度取汉末治所今地。
     * 开局归属见设计书第 30 节。空串表示空白城。
     */
    public static final List<Seat> SEATS = List.of(
        seat(new Place("xiangping", "襄平", 123.17, 41.27), "幽州", GONGSUNDU, CityTier.PREFECTURE),
        seat(new Place("beiping", "北平", 118.70, 39.63), "幽州", GONGSUNZAN, CityTier.PREFECTURE),
        seat(new Place("ji", "蓟", 116.40, 39.90), "幽州", GONGSUNZAN, CityTier.PROVINCE),
        seat(new Place("nanpi", "南皮", 116.71, 38.04), "冀州", YUANSHAO, CityTier.PREFECTURE),
        seat(new Place("ye", "邺", 114.62, 36.33), "冀州", YUANSHAO, CityTier.PROVINCE),
        seat(new Place("pingyuan", "平原", 116.43, 37.16), "青州", YUANSHAO, CityTier.PREFECTURE),
        seat(new Place("beihai", "北海", 118.74, 36.88), "青州", KONGRONG, CityTier.PREFECTURE),
        seat(new Place("jinyang", "晋阳", 112.55, 37.87), "并州", ZHANGYANG, CityTier.PROVINCE),
        seat(new Place("shangdang", "上党", 113.12, 36.20), "并州", ZHANGYANG, CityTier.PREFECTURE),
        seat(new Place("xiapi", "下邳", 117.96, 34.31), "徐州", TAOQIAN, CityTier.PREFECTURE),
        seat(new Place("xiaopei", "小沛", 116.94, 34.73), "徐州", LIU, CityTier.PREFECTURE),
        seat(new Place("puyang", "濮阳", 115.03, 35.76), "兖州", LVBU, CityTier.PREFECTURE),
        seat(new Place("chenliu", "陈留", 114.52, 34.80), "兖州", CAO, CityTier.PREFECTURE),
        seat(XUCHANG, "豫州", BLANK, CityTier.PROVINCE),
        seat(new Place("runan", "汝南", 114.62, 32.96), "豫州", YUANSHU, CityTier.PREFECTURE),
        seat(new Place("henei", "河内", 113.38, 35.09), "司隶", ZHANGYANG, CityTier.PREFECTURE),
        seat(new Place("luoyang", "洛阳", 112.45, 34.62), "司隶", BLANK, CityTier.PROVINCE),
        seat(new Place("shouchun", "寿春", 116.78, 32.57), "扬州", YUANSHU, CityTier.PREFECTURE),
        seat(LUJIANG, "扬州", SUNCE, CityTier.PREFECTURE),
        seat(HEFEI, "扬州", YUANSHU, CityTier.PREFECTURE),
        seat(new Place("changan", "长安", 108.94, 34.26), "雍州", LIJUE, CityTier.PROVINCE),
        seat(new Place("tianshui", "天水", 105.72, 34.58), "雍州", MATENG, CityTier.PREFECTURE),
        seat(new Place("anding", "安定", 106.68, 35.54), "雍州", LIJUE, CityTier.PREFECTURE),
        seat(new Place("wuwei", "武威", 102.64, 37.93), "凉州", MATENG, CityTier.PREFECTURE),
        seat(new Place("xiping", "西平", 101.78, 36.62), "凉州", BLANK, CityTier.PREFECTURE),
        seat(new Place("wudu", "武都", 104.92, 33.40), "益州", BLANK, CityTier.PREFECTURE),
        seat(new Place("hanzhong", "汉中", 107.02, 33.07), "益州", ZHANGLU, CityTier.PREFECTURE),
        seat(new Place("zitong", "梓潼", 105.16, 31.64), "益州", LIUZHANG, CityTier.PREFECTURE),
        seat(CHENGDU, "益州", LIUZHANG, CityTier.PROVINCE),
        seat(new Place("jiangzhou", "江州", 106.55, 29.56), "益州", LIUZHANG, CityTier.PREFECTURE),
        seat(YONGAN, "益州", BLANK, CityTier.PREFECTURE),
        seat(new Place("jianning", "建宁", 103.80, 25.50), "益州", BLANK, CityTier.PREFECTURE),
        seat(new Place("yunnan", "云南", 100.55, 25.48), "益州", BLANK, CityTier.PREFECTURE),
        seat(new Place("yongchang", "永昌", 99.17, 25.12), "益州", BLANK, CityTier.PREFECTURE),
        seat(new Place("wan", "宛", 112.53, 33.00), "荆州", BLANK, CityTier.PREFECTURE),
        seat(new Place("xinye", "新野", 112.36, 32.52), "荆州", BLANK, CityTier.PREFECTURE),
        seat(XIANGYANG, "荆州", LIUBIAO, CityTier.PROVINCE),
        seat(new Place("jiangxia", "江夏", 114.58, 30.74), "荆州", LIUBIAO, CityTier.PREFECTURE), // 《三国志10》在长江北岸，夏口以北
        seat(new Place("shangyong", "上庸", 110.23, 32.23), "荆州", BLANK, CityTier.PREFECTURE),
        seat(JIANGLING, "荆州", LIUBIAO, CityTier.PREFECTURE),
        seat(new Place("changsha", "长沙", 112.98, 28.20), "荆州", BLANK, CityTier.PROVINCE),
        seat(new Place("lingling", "零陵", 111.61, 26.42), "荆州", BLANK, CityTier.PREFECTURE),
        seat(new Place("wuling", "武陵", 111.69, 29.05), "荆州", BLANK, CityTier.PREFECTURE),
        seat(new Place("guiyang", "桂阳", 113.01, 25.78), "荆州", BLANK, CityTier.PREFECTURE),
        seat(JIANYE, "扬州", LIUYAO, CityTier.PROVINCE),
        seat(new Place("wu", "吴", 120.62, 31.30), "扬州", YANBAIHU, CityTier.PREFECTURE),
        seat(new Place("kuaiji", "会稽", 120.58, 30.00), "扬州", WANGLANG, CityTier.PREFECTURE),
        seat(CHAISANG, "扬州", BLANK, CityTier.PREFECTURE),
        seat(new Place("jianan", "建安", 118.32, 27.05), "扬州", BLANK, CityTier.PREFECTURE),
        seat(new Place("nanhai", "南海", 113.26, 23.13), "交州", BLANK, CityTier.PREFECTURE),
        seat(new Place("jiaozhi", "交趾", 105.85, 21.03), "交州", BLANK, CityTier.PREFECTURE)
    );
}
