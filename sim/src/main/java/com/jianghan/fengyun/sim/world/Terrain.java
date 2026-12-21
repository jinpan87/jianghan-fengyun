package com.jianghan.fengyun.sim.world;

/**
 * 地形。颜色与原型一致（RGB 十六进制）；height 是 2.5D 表现用的视觉高度（像素），
 * 只用于渲染，不参与寻路与战斗。
 */
public enum Terrain {
    PLAIN("平原", 0x6f8f5d, 0),
    /** 草原与高原草甸：北方与高原上不种庄稼的干草地，行军顺畅。 */
    GRASS("草原", 0xa3ad5e, 0),
    /** 沙地：沙漠、沙丘与干旱的沙质荒地，行军慢、缺水。 */
    SAND("沙地", 0xdcc78c, 0),
    FOREST("森林", 0x3f6a48, 3),
    HILL("丘陵", 0x8b7a4e, 7),
    PASS("山道", 0x7a6a55, 9),
    WETLAND("湿地", 0x5f7d62, 0),
    CITY("城池", 0xc4a46a, 2),
    GATE("关隘", 0x9a7a52, 6),
    CAMP("野营", 0x7d6a48, 1),
    FORT("碉堡", 0x6a5a44, 4),
    PEAK("山峰", 0x4a453c, 16),
    WATER("水域", 0x3e7f8c, 0),
    /** 可通航的大河河道：首尾贯通，水军可沿河行船，陆军涉水受阻（规则待军事系统接入）。 */
    RIVER("河道", 0x4a86b0, 0);

    private final String label;
    private final int rgb;
    private final int height;

    Terrain(String label, int rgb, int height) {
        this.label = label;
        this.rgb = rgb;
        this.height = height;
    }

    public String label() {
        return label;
    }

    /** 地图上标在格子正中的单字记号。 */
    public String mark() {
        return switch (this) {
            case PLAIN -> "平";
            case GRASS -> "草";
            case SAND -> "沙";
            case FOREST -> "林";
            case HILL -> "丘";
            case PASS -> "岭";
            case WETLAND -> "湿";
            case CITY -> "城";
            case GATE -> "关";
            case CAMP -> "营";
            case FORT -> "堡";
            case PEAK -> "峰";
            case WATER -> "水";
            case RIVER -> "河";
        };
    }

    /** 0xRRGGBB */
    public int rgb() {
        return rgb;
    }

    public int height() {
        return height;
    }
}
