package com.jianghan.fengyun.sim.world;

/**
 * 地图上的据点、关隘或港口。据点空位可以直接建成城塞，名字仍用据点地名。
 */
public final class Landmark {

    public enum Kind {
        SITE("据点"),
        PASS("关隘"),
        PORT("港口");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final String id;
    private final String name;
    private final Kind kind;
    private final boolean port;
    private Hex hex;
    private int stage;
    private String owner;

    public Landmark(String id, String name, Kind kind, boolean port, Hex hex) {
        this.id = id;
        this.name = name;
        this.kind = kind;
        this.port = port;
        this.hex = hex;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Kind kind() {
        return kind;
    }

    /** 据点若同时是港，地图上标明是港。 */
    public boolean port() {
        return port || kind == Kind.PORT;
    }

    public Hex hex() {
        return hex;
    }

    void setHex(Hex hex) {
        this.hex = hex;
    }

    /** 0 空位，1 已建成城塞。关隘和单纯港口为 0。 */
    public int stage() {
        return stage;
    }

    public boolean built() {
        return stage > 0;
    }

    public String owner() {
        return owner;
    }

    public boolean buildable() {
        return kind == Kind.SITE;
    }

    public String stageLabel() {
        return built() ? "城塞" : kind == Kind.SITE ? "空地" : kind.label();
    }

    /** 建成城塞，并记下归属。名字仍是据点地名。 */
    public void advance(String factionId) {
        if (!buildable() || built()) {
            throw new IllegalStateException(name + " 不能再建设");
        }
        stage = 1;
        owner = factionId;
    }

    /** 工事被拆毁后退回空位。 */
    public void clear() {
        stage = 0;
        owner = null;
    }

    /** 读档时恢复建设阶段与归属。 */
    public void restore(int stage, String owner) {
        this.stage = Math.max(0, stage);
        this.owner = owner;
    }
}
