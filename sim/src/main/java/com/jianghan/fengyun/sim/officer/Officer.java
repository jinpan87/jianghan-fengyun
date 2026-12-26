package com.jianghan.fengyun.sim.officer;

import java.util.Objects;

/**
 * 局内武将（可变状态）。活动岗位只能归属一座城或一支军，二者互斥；俘虏没有活动岗位（设计书第 9 节）。
 */
public final class Officer {

    private final String id;
    private final Person person;
    private String factionId;
    private String cityId;
    private String armyId;
    private OfficerRole role;
    private String capturedBy;
    private int loyalty = 80;
    private boolean injured;
    private String prisonCityId;
    private int rewardedDecade = -1;
    private int recruitedDecade = -1;
    private boolean executed;
    private boolean wandering;

    public Officer(String id, Person person, String factionId, String cityId, OfficerRole role) {
        this.id = Objects.requireNonNull(id, "id");
        this.person = Objects.requireNonNull(person, "person");
        this.factionId = Objects.requireNonNull(factionId, "factionId");
        placeInCity(cityId, role);
    }

    public String id() {
        return id;
    }

    public Person person() {
        return person;
    }

    public String name() {
        return person.name();
    }

    public Stats5 stats() {
        return person.stats();
    }

    public String factionId() {
        return factionId;
    }

    /** 所在城；在军队或被俘时为 null。 */
    public String cityId() {
        return cityId;
    }

    /** 所属军队；在城或被俘时为 null。 */
    public String armyId() {
        return armyId;
    }

    public OfficerRole role() {
        return role;
    }

    /** 俘获方势力 id；未被俘为 null。 */
    public String capturedBy() {
        return capturedBy;
    }

    public boolean isCaptured() {
        return capturedBy != null;
    }

    public boolean executed() {
        return executed;
    }

    /** 离开战场：不在城、不在军、也不是俘虏。 */
    public boolean wandering() {
        return wandering;
    }

    public int loyalty() {
        return loyalty;
    }

    public void setLoyalty(int loyalty) {
        this.loyalty = Math.max(0, Math.min(100, loyalty));
    }

    public boolean injured() {
        return injured;
    }

    public void setInjured(boolean injured) {
        this.injured = injured;
    }

    /** 关押这座城；未被俘为 null。 */
    public String prisonCityId() {
        return prisonCityId;
    }

    public int rewardedDecade() {
        return rewardedDecade;
    }

    public void setRewardedDecade(int rewardedDecade) {
        this.rewardedDecade = rewardedDecade;
    }

    public int recruitedDecade() {
        return recruitedDecade;
    }

    public void setRecruitedDecade(int recruitedDecade) {
        this.recruitedDecade = recruitedDecade;
    }

    public void setFactionId(String factionId) {
        this.factionId = Objects.requireNonNull(factionId, "factionId");
    }

    /** 放进城中；城内只能是太守、政务或待命。 */
    public void placeInCity(String newCityId, OfficerRole newRole) {
        Objects.requireNonNull(newCityId, "cityId");
        if (newRole.isArmyRole()) {
            throw new IllegalArgumentException("军中岗位不能放在城里: " + newRole.label());
        }
        this.cityId = newCityId;
        this.armyId = null;
        this.role = newRole;
        this.capturedBy = null;
        this.prisonCityId = null;
        this.wandering = false;
    }

    /** 编入军队；岗位必须是军中岗位。 */
    public void placeInArmy(String newArmyId, OfficerRole newRole) {
        Objects.requireNonNull(newArmyId, "armyId");
        if (!newRole.isArmyRole()) {
            throw new IllegalArgumentException("非军中岗位不能编入军队: " + newRole.label());
        }
        this.armyId = newArmyId;
        this.cityId = null;
        this.role = newRole;
        this.capturedBy = null;
        this.prisonCityId = null;
        this.wandering = false;
    }

    /** 被俘：失去活动岗位。 */
    public void capture(String byFactionId) {
        capture(byFactionId, null);
    }

    /** 被俘并关进指定城。 */
    public void capture(String byFactionId, String prisonCityId) {
        this.capturedBy = Objects.requireNonNull(byFactionId, "byFactionId");
        this.cityId = null;
        this.armyId = null;
        this.role = OfficerRole.IDLE;
        this.prisonCityId = prisonCityId;
        this.wandering = false;
    }

    /** 释放后无处可去，离开战场。 */
    public void wander() {
        this.cityId = null;
        this.armyId = null;
        this.role = OfficerRole.IDLE;
        this.capturedBy = null;
        this.prisonCityId = null;
        this.wandering = true;
    }

    /** 斩杀：退出本局。 */
    public void execute() {
        this.executed = true;
        this.cityId = null;
        this.armyId = null;
        this.role = OfficerRole.IDLE;
        this.capturedBy = null;
        this.prisonCityId = null;
        this.wandering = false;
    }

    /** 读档时恢复岗位、忠诚与俘虏状态。 */
    public void restoreState(
        String factionId,
        String cityId,
        String armyId,
        OfficerRole role,
        String capturedBy,
        String prisonCityId,
        int loyalty,
        boolean injured,
        int rewardedDecade,
        int recruitedDecade
    ) {
        restoreState(factionId, cityId, armyId, role, capturedBy, prisonCityId, loyalty, injured,
            rewardedDecade, recruitedDecade, false, false);
    }

    public void restoreState(
        String factionId,
        String cityId,
        String armyId,
        OfficerRole role,
        String capturedBy,
        String prisonCityId,
        int loyalty,
        boolean injured,
        int rewardedDecade,
        int recruitedDecade,
        boolean executed,
        boolean wandering
    ) {
        this.factionId = Objects.requireNonNull(factionId, "factionId");
        this.cityId = cityId;
        this.armyId = armyId;
        this.role = Objects.requireNonNull(role, "role");
        this.capturedBy = capturedBy;
        this.prisonCityId = prisonCityId;
        setLoyalty(loyalty);
        this.injured = injured;
        this.rewardedDecade = rewardedDecade;
        this.recruitedDecade = recruitedDecade;
        this.executed = executed;
        this.wandering = wandering;
    }
}
