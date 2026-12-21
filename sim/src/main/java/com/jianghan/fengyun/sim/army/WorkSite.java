package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.world.Hex;

/** 野外工事（设计书 4B.1、5A、40）：军营、渡口，以及指定空位上的城塞。 */
public final class WorkSite {

    /** 工事种类。 */
    public enum Kind {
        CAMP("军营", 1, 50, 100),
        FERRY("渡口", 4, 400, 300),
        FORTRESS("城塞", 5, 500, 400);

        private final String label;
        private final int days;
        private final int gold;
        private final int food;

        Kind(String label, int days, int gold, int food) {
            this.label = label;
            this.days = days;
            this.gold = gold;
            this.food = food;
        }

        public String label() {
            return label;
        }

        /** 工期（日）。 */
        public int days() {
            return days;
        }

        /** 开工时由发饷城扣的金。 */
        public int gold() {
            return gold;
        }

        /** 开工时由随军粮扣的粮。 */
        public int food() {
            return food;
        }

        /** 建成后的耐久上限。渡口没有耐久。 */
        public int durabilityMax() {
            return switch (this) {
                case CAMP -> 200;
                case FORTRESS -> 400;
                case FERRY -> 0;
            };
        }

        /** 这座工事能不能作为屯兵处。渡口不能。 */
        public boolean garrison() {
            return this == CAMP || this == FORTRESS;
        }
    }

    private final Kind kind;
    private final Hex hex;
    private final String factionId;
    private int daysDone;
    private boolean paid;
    private String targetCityId;
    private int durability;

    public WorkSite(Kind kind, Hex hex, String factionId) {
        this.kind = kind;
        this.hex = hex;
        this.factionId = factionId;
    }

    public String targetCityId() {
        return targetCityId;
    }

    public void setTargetCityId(String targetCityId) {
        this.targetCityId = targetCityId;
    }

    public Kind kind() {
        return kind;
    }

    public Hex hex() {
        return hex;
    }

    public String factionId() {
        return factionId;
    }

    public int daysDone() {
        return daysDone;
    }

    public boolean paid() {
        return paid;
    }

    public void markPaid() {
        paid = true;
    }

    public void addDay() {
        daysDone++;
        if (done() && kind.durabilityMax() > 0 && durability <= 0) {
            durability = kind.durabilityMax();
        }
    }

    public boolean done() {
        return daysDone >= kind.days();
    }

    public int durability() {
        return durability;
    }

    /** 读档时恢复施工进度、付款与耐久。 */
    public void restore(int daysDone, boolean paid, int durability) {
        this.daysDone = Math.max(0, daysDone);
        this.paid = paid;
        this.durability = Math.max(0, durability);
    }

    public int durabilityMax() {
        return kind.durabilityMax();
    }

    /** 扣耐久，返回是否已经拆毁。没有耐久的工事不受影响。 */
    public boolean damage(int amount) {
        if (!done() || kind.durabilityMax() <= 0 || amount <= 0) {
            return false;
        }
        durability = Math.max(0, durability - amount);
        return durability == 0;
    }
}