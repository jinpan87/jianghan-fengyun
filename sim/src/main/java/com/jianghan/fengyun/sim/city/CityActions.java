package com.jianghan.fengyun.sim.city;

import com.jianghan.fengyun.sim.campaign.Campaign;
import java.util.Optional;

/**
 * 城池行动的可行性检查与即时效果（目前只有建国；出征走出征界面）。
 * 内政由设施监管武将每旬自动办事，见 {@link com.jianghan.fengyun.sim.economy.FacilityWork}。
 */
public final class CityActions {

    /** 一次行动要花的金与粮。 */
    public record Cost(int gold, int food) {
        public String describe() {
            if (gold > 0 && food > 0) {
                return "金 " + gold + " 粮 " + food;
            }
            return gold > 0 ? "金 " + gold : food > 0 ? "粮 " + food : "";
        }
    }

    /** 建国的最低城池数与花费。 */
    public static final int FOUND_CITIES = 3;
    public static final int FOUND_GOLD = 2_000;

    private CityActions() {
    }

    public static Cost cost(CityAction action) {
        return action == CityAction.FOUND ? new Cost(FOUND_GOLD, 0) : new Cost(0, 0);
    }

    /**
     * 不能执行的原因；可以执行则为空。
     *
     * @param playerOnly 为 true 时只允许操作玩家势力的城池
     */
    public static Optional<String> blocker(Campaign campaign, City city, CityAction action, boolean playerOnly) {
        if (Campaign.blank(city.factionId())) {
            return Optional.of("空白城");
        }
        if (playerOnly && !campaign.playerOwns(city.factionId())) {
            return Optional.of("非我方城池");
        }
        if (!action.implemented()) {
            return Optional.of("未开放");
        }
        Cost cost = cost(action);
        if (city.gold() < cost.gold()) {
            return Optional.of("金不足");
        }
        return switch (action) {
            case FOUND -> {
                if (campaign.isFounded(city.factionId())) {
                    yield Optional.of("已建国");
                }
                yield campaign.citiesOf(city.factionId()).size() < FOUND_CITIES
                    ? Optional.of("需占有 " + FOUND_CITIES + " 城") : Optional.empty();
            }
            case MARCH -> city.pool().totalReady() <= 0 ? Optional.of("城中无兵") : Optional.empty();
            default -> Optional.empty();
        };
    }

    /** 执行即时行动（目前只有建国）并返回结果说明。 */
    public static String perform(Campaign campaign, City city, CityAction action, boolean playerOnly) {
        Optional<String> blocked = blocker(campaign, city, action, playerOnly);
        if (blocked.isPresent()) {
            throw new IllegalStateException(action.label() + "：" + blocked.get());
        }
        if (action != CityAction.FOUND) {
            throw new IllegalStateException(action.label() + "：请用对应界面操作");
        }
        Cost cost = cost(action);
        city.setGold(city.gold() - cost.gold());
        campaign.found(city.factionId());
        campaign.log(campaign.faction(city.factionId()).name() + "建国。");
        return city.name() + " " + action.label() + "：国号「" + campaign.faction(city.factionId()).name()
            + "」，军旗改书国名（花费 " + cost.describe() + "）";
    }
}
