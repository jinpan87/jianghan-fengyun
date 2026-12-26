package com.jianghan.fengyun.sim.officer;

import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;

/** 忠诚升降（设计书 16.10）。 */
public final class Loyalty {

    private Loyalty() {
    }

    public static void sync(Campaign campaign) {
        for (Officer officer : campaign.officers()) {
            hold(campaign, officer);
        }
    }

    public static void set(Campaign campaign, Officer officer, int value) {
        officer.setLoyalty(value);
        hold(campaign, officer);
    }

    public static boolean fixed(Campaign campaign, Officer officer) {
        if (officer.executed() || officer.wandering()) {
            return false;
        }
        String rulerId = campaign.rulerId(officer.factionId());
        if (rulerId == null) {
            return false;
        }
        if (officer.id().equals(rulerId)) {
            return true;
        }
        Officer ruler = campaign.officer(rulerId);
        return Bonds.sworn(officer.person().id(), ruler.person().id());
    }

    public static boolean skipReward(Campaign campaign, Officer officer) {
        return fixed(campaign, officer);
    }

    public static boolean seasonSafe(Campaign campaign, Officer officer) {
        if (fixed(campaign, officer)) {
            return true;
        }
        String rulerId = campaign.rulerId(officer.factionId());
        if (rulerId == null) {
            return true;
        }
        Officer ruler = campaign.officer(rulerId);
        return Bonds.kin(officer.person().id(), ruler.person().id());
    }

    public static void seasonTurn(Campaign campaign) {
        for (Officer officer : campaign.officers()) {
            if (officer.executed() || officer.wandering() || seasonSafe(campaign, officer)) {
                hold(campaign, officer);
                continue;
            }
            String rulerId = campaign.rulerId(officer.factionId());
            if (rulerId == null) {
                continue;
            }
            Officer ruler = campaign.officer(rulerId);
            boolean far = Bonds.distance(officer.person().affinity(), ruler.person().affinity()) > 25;
            boolean restless = officer.person().giri() <= 1 && officer.person().yabo() >= 3;
            if (!far && !restless) {
                continue;
            }
            int drop = weightedDrop(campaign, officer) + extraDrop(ruler, officer);
            officer.setLoyalty(officer.loyalty() - drop);
        }
        sync(campaign);
    }

    private static void hold(Campaign campaign, Officer officer) {
        if (fixed(campaign, officer)) {
            officer.setLoyalty(100);
        }
    }

    private static int extraDrop(Officer ruler, Officer officer) {
        if (ruler.person().giri() == 0 && ruler.person().yabo() == 4) {
            return 4 - officer.person().giri();
        }
        return 0;
    }

    private static int weightedDrop(Campaign campaign, Officer officer) {
        double roll = Dice.roll(campaign, "loyaltyDrop|" + officer.id() + "|" + campaign.season());
        if (roll < 1.0 / 9) {
            return 0;
        }
        if (roll < 3.0 / 9) {
            return 1;
        }
        if (roll < 6.0 / 9) {
            return 2;
        }
        if (roll < 8.0 / 9) {
            return 3;
        }
        return 4;
    }
}
