package com.jianghan.fengyun.sim.army;

import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * 野外部队的粮道：从驻格走到本方城池或已建成营垒的通路（设计书 34）。
 * 敌对部队所占格及其相邻格会切断通路，部队自己的格子和补给终点除外。
 */
public final class SupplyLine {

    private SupplyLine() {
    }

    /** 粮道是否畅通。 */
    public static boolean open(Campaign campaign, Army army) {
        Hex start = army.hex();
        if (supplyPoint(campaign, army.factionId(), start)) {
            return true;
        }
        Set<Hex> seen = new HashSet<>();
        Queue<Hex> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            Hex cur = queue.poll();
            for (Hex next : HexMath.neighbors(cur)) {
                if (!campaign.map().contains(next) || !seen.add(next)) {
                    continue;
                }
                if (supplyPoint(campaign, army.factionId(), next)) {
                    return true;
                }
                if (blocked(campaign, army, next)) {
                    continue;
                }
                queue.add(next);
            }
        }
        return false;
    }

    /** 本方城池或已建成营垒。 */
    public static boolean supplyPoint(Campaign campaign, String factionId, Hex hex) {
        City city = campaign.cityAt(hex).orElse(null);
        if (city != null && factionId.equals(city.factionId())) {
            return true;
        }
        return campaign.hasCamp(factionId, hex);
    }

    private static boolean blocked(Campaign campaign, Army army, Hex hex) {
        if (!Armies.passable(campaign, hex) || campaign.cityAt(hex).isPresent()) {
            return true;
        }
        Army occupant = campaign.armyAt(hex).orElse(null);
        if (occupant != null && campaign.hostile(army.factionId(), occupant.factionId())) {
            return true;
        }
        for (Army other : campaign.armies()) {
            if (campaign.hostile(army.factionId(), other.factionId())
                && HexMath.distance(other.hex(), hex) == 1) {
                return true;
            }
        }
        return false;
    }
}
