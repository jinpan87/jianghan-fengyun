package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.campaign.Campaign;

/** 旬末判定大战与惨败（设计书第 46 节）。 */
public final class WarJudge {

    private WarJudge() {
    }

    public static void judge(Campaign campaign) {
        if (!campaign.majorBattleThisDecade()) {
            return;
        }
        for (Faction f : campaign.factions()) {
            int start = Math.max(1, campaign.decadeStartMen(f.id()));
            int lost = campaign.decadeLoss(f.id());
            int now = Surrender.totalMen(campaign, f.id());
            if (campaign.citiesOf(f.id()).isEmpty()) {
                continue;
            }
            if (lost < start * 0.30) {
                continue;
            }
            String victor = strongestFoe(campaign, f.id());
            int foeMen = victor == null ? Integer.MAX_VALUE : Math.max(1, Surrender.totalMen(campaign, victor));
            if (now <= start * 0.55 || now * 2 <= foeMen) {
                campaign.markCrush(f.id(), victor, 3);
                campaign.log(f.name() + "本旬大战失利，兵力大减。");
            }
        }
    }

    private static String strongestFoe(Campaign campaign, String factionId) {
        String best = null;
        int men = -1;
        for (Faction f : campaign.factions()) {
            if (f.id().equals(factionId) || campaign.citiesOf(f.id()).isEmpty()) {
                continue;
            }
            int n = Surrender.totalMen(campaign, f.id());
            if (n > men) {
                men = n;
                best = f.id();
            }
        }
        return best;
    }
}
