package com.jianghan.fengyun.sim.world;

import java.util.List;

/**
 * 《三国志10》据点、八关，以及城市说明里标为港的地点。
 * 经纬度取今地，落格时再贴到最近的陆地。合肥、河内已是城，不在这里重复。
 */
final class LandmarkAtlas {

    private LandmarkAtlas() {
    }

    record Spec(String id, String name, Landmark.Kind kind, boolean port, double lon, double lat) {
    }

    private static Spec site(String id, String name, double lon, double lat) {
        return new Spec(id, name, Landmark.Kind.SITE, false, lon, lat);
    }

    private static Spec sitePort(String id, String name, double lon, double lat) {
        return new Spec(id, name, Landmark.Kind.SITE, true, lon, lat);
    }

    private static Spec pass(String id, String name, double lon, double lat) {
        return new Spec(id, name, Landmark.Kind.PASS, false, lon, lat);
    }

    private static Spec port(String id, String name, double lon, double lat) {
        return new Spec(id, name, Landmark.Kind.PORT, true, lon, lat);
    }

    static final List<Spec> ALL = List.of(
        site("lelang", "乐浪", 125.75, 39.03),
        site("bailang", "白狼山", 119.70, 41.10),
        site("hengshan", "恒山", 113.73, 39.67),
        site("yijing", "易京", 116.10, 39.10),
        site("julu", "巨鹿", 115.03, 37.22),
        site("jieqiao", "界桥", 115.55, 37.05),
        sitePort("linzi", "临淄", 118.31, 36.83),
        site("jiuyuan", "九原", 109.84, 40.66),
        site("huaiyin", "淮阴", 119.02, 33.59),
        site("langya", "琅邪", 119.46, 35.60),
        sitePort("guangling", "广陵", 119.44, 32.39),
        site("pengcheng", "彭城", 117.18, 34.26),
        sitePort("baima", "白马", 114.82, 35.60),
        site("taishan", "泰山", 117.10, 36.25),
        site("dingtao", "定陶", 115.57, 35.07),
        site("songshan", "嵩山", 113.05, 34.49),
        site("chen", "陈", 114.88, 33.73),
        site("qiao", "谯", 115.78, 33.88),
        site("hedong", "河东", 110.99, 35.02),
        site("guandu", "官渡", 114.02, 34.72),
        site("wuzhang", "五丈原", 107.62, 34.28),
        site("huashan", "华山", 110.09, 34.48),
        site("chencang", "陈仓", 107.24, 34.36),
        site("nanan", "南安", 104.68, 34.86),
        site("jieting", "街亭", 105.93, 34.95),
        site("jiuquan", "酒泉", 98.51, 39.74),
        site("didao", "狄道", 103.86, 35.38),
        site("qishan", "祁山", 105.02, 34.18),
        site("hanjia", "汉嘉", 103.04, 30.01),
        site("jiangyang", "江阳", 105.44, 28.87),
        site("linjiang", "临江", 108.04, 30.30),
        site("zhuti", "朱提", 103.72, 27.34),
        site("yuexi", "越巂", 102.18, 27.90),
        site("lushui", "泸水", 101.50, 26.55),
        site("xinggu", "兴古", 104.34, 23.98),
        site("ailao", "哀牢", 99.45, 24.50),
        site("xielong", "邪龙", 100.23, 25.61),
        site("bowang", "博望坡", 112.72, 32.92),
        site("fancheng", "樊城", 112.15, 32.10),
        site("changban", "长坂", 111.79, 30.72),
        site("fangling", "房陵", 110.81, 32.04),
        site("yiyang", "义阳", 113.30, 32.13),
        site("xicheng", "西城", 109.03, 32.69),
        site("huarong", "华容", 112.55, 29.83),
        site("yiling", "夷陵", 111.29, 30.69),
        site("hengshan_s", "衡山", 112.73, 27.30),
        site("linhe", "临贺", 111.55, 24.41),
        site("gongan", "公安", 112.23, 30.06),
        site("qujiang", "曲江", 113.60, 24.68),
        sitePort("xunyang", "寻阳", 115.99, 29.71),
        site("shiting", "石亭", 116.52, 30.78),
        site("ruxu", "濡须口", 117.86, 31.42),
        site("jingkou", "京口", 119.44, 32.20),
        site("fuchun", "富春", 119.95, 30.05),
        site("chibi", "赤壁", 113.90, 29.72),
        site("xisaishan", "西塞山", 115.12, 30.20),
        site("nanchang", "南昌", 115.86, 28.68),
        site("linhai", "临海", 121.14, 28.86),
        site("cangwu", "苍梧", 111.28, 23.48),
        site("hepu", "合浦", 109.20, 21.66),
        pass("huguan", "壶关", 113.38, 36.10),
        pass("hulao", "虎牢关", 113.18, 34.82),
        pass("hangu", "函谷关", 110.85, 34.62),
        pass("tongguan", "潼关", 110.25, 34.61),
        pass("wuguan", "武关", 110.68, 33.62),
        pass("yangping", "阳平关", 106.67, 33.22),
        pass("jiange", "剑阁", 105.52, 32.29),
        pass("mianzhu", "绵竹关", 104.20, 31.34),
        port("daifang", "带方", 125.40, 38.74),
        port("anping", "安平", 115.52, 38.23),
        port("leling", "乐陵", 117.23, 37.73),
        port("ande", "安德", 116.78, 37.44),
        port("gaotang", "高唐", 116.23, 36.86),
        port("donglai", "东莱", 120.75, 37.38),
        port("dongwu", "东武", 119.40, 35.99),
        port("donga", "东阿", 116.25, 36.34),
        port("wujiang", "乌江", 118.48, 31.86),
        port("fuling", "阜陵", 117.57, 32.05),
        port("qua", "曲阿", 119.58, 31.99),
        port("zhangan", "章安", 121.38, 28.68),
        port("jiujiang", "九江", 116.95, 31.73),
        port("poyang", "鄱阳", 116.68, 29.00),
        port("lukou", "陆口", 113.82, 29.93),
        port("huyang", "湖阳", 112.78, 32.58),
        port("longzhong", "隆中", 112.02, 31.98),
        port("hanjin", "汉津", 112.58, 30.92),
        port("wulin", "乌林", 113.62, 29.88),
        port("jiangjin", "江津", 112.28, 30.22),
        port("xiakou", "夏口", 114.28, 30.57),
        port("anyang", "安阳", 114.35, 36.10),
        port("wuxian", "巫县", 109.88, 31.07)
    );
}
