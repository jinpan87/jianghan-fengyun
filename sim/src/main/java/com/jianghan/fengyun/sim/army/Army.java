package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.city.Engines;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 野外军队（设计书 4A）：占一格，军内五个阵位混编，带主将、军师、裨将与随行武将。
 * 出征时从城内兵种池抽兵生成，入城或全军覆没时注销。
 */
public final class Army {

    private final String id;
    private String factionId;
    private final String payCityId;
    private Hex hex;
    private Hex marchedFrom;
    private Formation formation;
    private final List<FormationSlot> slots = new ArrayList<>();
    private String generalId;
    private String strategistId;
    private final EnumMap<SlotId, String> captains = new EnumMap<>(SlotId.class);
    private boolean duelEnabled = true;
    private boolean embarked;
    private final List<String> lieutenantIds = new ArrayList<>();
    private final List<String> retinueIds = new ArrayList<>();

    private Engines engines = Engines.NONE;
    private int initialMen;
    private int training;
    private int morale;
    private int fatigue;
    private int food;
    private int moveLeft;
    private int hungryDays;
    private ArmyStatus status = ArmyStatus.FIELD;
    private List<Hex> path = List.of();
    private int pathIndex;
    private Mission mission;

    public Army(String id, String factionId, String payCityId, Hex hex, Formation formation, String generalId) {
        this.id = Objects.requireNonNull(id, "id");
        this.factionId = Objects.requireNonNull(factionId, "factionId");
        this.payCityId = Objects.requireNonNull(payCityId, "payCityId");
        this.hex = Objects.requireNonNull(hex, "hex");
        this.formation = Objects.requireNonNull(formation, "formation");
        this.generalId = Objects.requireNonNull(generalId, "generalId");
    }

    public String id() {
        return id;
    }

    public String factionId() {
        return factionId;
    }

    public void setFactionId(String factionId) {
        this.factionId = Objects.requireNonNull(factionId, "factionId");
    }

    /** 出征的出发城，也是粮饷与撤退的归属城。 */
    public String payCityId() {
        return payCityId;
    }

    public Hex hex() {
        return hex;
    }

    public void setHex(Hex hex) {
        this.hex = Objects.requireNonNull(hex, "hex");
    }

    /** 当日最后一步的出发格；未移动则为 null。 */
    public Hex marchedFrom() {
        return marchedFrom;
    }

    public void noteMarch(Hex from) {
        this.marchedFrom = from;
    }

    public void clearMarch() {
        this.marchedFrom = null;
    }

    public Formation formation() {
        return formation;
    }

    public void setFormation(Formation formation) {
        this.formation = formation;
    }

    public List<FormationSlot> slots() {
        return slots;
    }

    public FormationSlot slot(SlotId id) {
        for (FormationSlot s : slots) {
            if (s.slot() == id) {
                return s;
            }
        }
        throw new IllegalStateException("缺少阵位 " + id);
    }

    public String generalId() {
        return generalId;
    }

    public void setGeneralId(String generalId) {
        this.generalId = Objects.requireNonNull(generalId, "generalId");
    }

    public boolean duelEnabled() {
        return duelEnabled;
    }

    public void setDuelEnabled(boolean duelEnabled) {
        this.duelEnabled = duelEnabled;
    }

    /** 部队是否已从渡口上船，正在湖面或河道上行军。 */
    public boolean embarked() {
        return embarked;
    }

    public void setEmbarked(boolean embarked) {
        this.embarked = embarked;
    }

    public Map<SlotId, String> captains() {
        return captains;
    }

    public String captain(SlotId slot) {
        return captains.get(slot);
    }

    public void setCaptain(SlotId slot, String officerId) {
        if (officerId == null) {
            captains.remove(slot);
        } else {
            captains.entrySet().removeIf(e -> officerId.equals(e.getValue()));
            captains.put(slot, officerId);
        }
    }

    public void clearCaptain(String officerId) {
        captains.entrySet().removeIf(e -> officerId.equals(e.getValue()));
    }

    /** 主将被俘后，由军中统率最高的未俘武将接任。无人可接则保持原主将。 */
    public void promoteGeneral(Campaign campaign) {
        Officer best = null;
        for (Officer o : campaign.officers()) {
            if (!id.equals(o.armyId()) || o.isCaptured() || o.injured()) {
                continue;
            }
            if (best == null || o.stats().lead() > best.stats().lead()) {
                best = o;
            }
        }
        if (best != null) {
            generalId = best.id();
            best.placeInArmy(id, com.jianghan.fengyun.sim.officer.OfficerRole.GENERAL);
            if (captain(SlotId.VANGUARD) == null) {
                setCaptain(SlotId.VANGUARD, best.id());
            }
        }
    }

    public String strategistId() {
        return strategistId;
    }

    public void setStrategistId(String strategistId) {
        this.strategistId = strategistId;
    }

    public List<String> lieutenantIds() {
        return lieutenantIds;
    }

    public List<String> retinueIds() {
        return retinueIds;
    }

    public Engines engines() {
        return engines;
    }

    public void setEngines(Engines engines) {
        this.engines = engines;
    }

    /** 出征时的可战兵，撤退线（15%）以此为基数。 */
    public int initialMen() {
        return initialMen;
    }

    public void setInitialMen(int initialMen) {
        this.initialMen = initialMen;
    }

    public int training() {
        return training;
    }

    public void setTraining(int training) {
        this.training = training;
    }

    public int morale() {
        return morale;
    }

    public void setMorale(int morale) {
        this.morale = Math.max(0, Math.min(100, morale));
    }

    public int fatigue() {
        return fatigue;
    }

    public void setFatigue(int fatigue) {
        this.fatigue = Math.max(0, Math.min(100, fatigue));
    }

    public int food() {
        return food;
    }

    public void setFood(int food) {
        this.food = Math.max(0, food);
    }

    public int moveLeft() {
        return moveLeft;
    }

    public void setMoveLeft(int moveLeft) {
        this.moveLeft = moveLeft;
    }

    public int hungryDays() {
        return hungryDays;
    }

    public void setHungryDays(int hungryDays) {
        this.hungryDays = hungryDays;
    }

    public ArmyStatus status() {
        return status;
    }

    public void setStatus(ArmyStatus status) {
        this.status = status;
    }

    /** 当前任务；没有任务（原地待命）为 null。 */
    public Mission mission() {
        return mission;
    }

    public void setMission(Mission mission) {
        this.mission = mission;
    }

    public boolean active() {
        return status != ArmyStatus.DISBANDED;
    }

    /** 行军路线，含起点；下标 pathIndex 为当前所在格。 */
    public List<Hex> path() {
        return path;
    }

    public int pathIndex() {
        return pathIndex;
    }

    public void setPath(List<Hex> path) {
        this.path = List.copyOf(path);
        this.pathIndex = 0;
    }

    /** 读档时恢复路线与当前下标。 */
    public void restorePath(List<Hex> path, int pathIndex) {
        this.path = List.copyOf(path);
        this.pathIndex = Math.max(0, pathIndex);
    }

    public void advancePath() {
        pathIndex++;
    }

    /** 路线终点；没有路线为 null。 */
    public Hex destination() {
        return path.isEmpty() ? null : path.get(path.size() - 1);
    }

    public boolean hasRoute() {
        return pathIndex < path.size() - 1;
    }

    /** 全军可战兵。 */
    public int men() {
        int n = 0;
        for (FormationSlot s : slots) {
            n += s.men();
        }
        return n;
    }

    public int wounded() {
        int n = 0;
        for (FormationSlot s : slots) {
            n += s.wounded();
        }
        return n;
    }
}