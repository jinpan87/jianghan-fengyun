package com.jianghan.fengyun.sim.battle;

import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.CombatStats;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.Skill;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.Dice;
import java.util.ArrayList;
import java.util.List;

/** 两军相邻开战时的单挑（设计书 16.4、44.2）：只出结果，不切换画面。 */
public final class Duel {

    /** 单挑结算。 */
    public record Result(
        String armyA, String armyB,
        String officerA, String officerB,
        String winnerId, String loserId,
        boolean captured, String text,
        String tauntA, String tauntB
    ) {
    }

    private Duel() {
    }

    public static Result resolve(Campaign campaign, Army a, Army b) {
        if (!a.duelEnabled() && !b.duelEnabled()) {
            return null;
        }
        Officer da = duelist(campaign, a);
        Officer db = duelist(campaign, b);
        if (da == null || db == null) {
            return null;
        }
        double insight = da.person().skill() == Skill.INSIGHT ? 0.08 : 0;
        double rate = CombatStats.clamp(0.12, 0.88, 0.50 + 0.008 * (da.stats().war() - db.stats().war()) + insight);
        boolean aWins = Dice.roll(campaign, "duel|" + da.id() + "|" + db.id()) < rate;
        Officer winner = aWins ? da : db;
        Officer loser = aWins ? db : da;
        Army winArmy = aWins ? a : b;
        Army loseArmy = aWins ? b : a;
        winArmy.setMorale(winArmy.morale() + 8);
        loseArmy.setMorale(loseArmy.morale() - 10);
        boolean captured = Dice.roll(campaign, "duelcap|" + loser.id()) < 0.40;
        String fate;
        if (captured) {
            City prison = Armies.nearestOwnCity(campaign, winArmy.factionId(), winArmy.hex());
            loser.capture(winArmy.factionId(), prison == null ? null : prison.id());
            winArmy.clearCaptain(loser.id());
            loseArmy.clearCaptain(loser.id());
            if (loser.id().equals(loseArmy.generalId())) {
                loseArmy.promoteGeneral(campaign);
            }
            fate = "被俘";
        } else {
            loser.setInjured(true);
            fate = "受伤";
        }
        String text = winner.name() + "单挑战胜" + loser.name() + "，" + loser.name() + fate
            + "。胜方士气升，败方士气降。";
        campaign.log(text);
        return new Result(a.id(), b.id(), da.id(), db.id(), winner.id(), loser.id(), captured, text,
            da.name() + "：" + taunt(da, db), db.name() + "：" + taunt(db, da));
    }

    private static String taunt(Officer self, Officer other) {
        String[] lines = {
            "匹夫，可敢与我一战！",
            other.name() + "，今日便见分晓！",
            "无名之辈，还不下马受缚！",
            "吾乃" + self.name() + "，谁敢上前！"
        };
        int i = Math.floorMod(self.id().hashCode() + other.id().hashCode(), lines.length);
        return lines[i];
    }

    public static Officer duelist(Campaign campaign, Army army) {
        String id = army.captain(com.jianghan.fengyun.sim.army.SlotId.VANGUARD);
        if (id == null) {
            id = army.generalId();
        }
        Officer o;
        try {
            o = campaign.officer(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (o.isCaptured() || o.injured() || !army.id().equals(o.armyId())) {
            return null;
        }
        return o;
    }

    /** 军中仍在编制的武将。 */
    public static List<Officer> members(Campaign campaign, Army army) {
        List<Officer> list = new ArrayList<>();
        for (Officer o : campaign.officers()) {
            if (army.id().equals(o.armyId()) && !o.isCaptured()) {
                list.add(o);
            }
        }
        return list;
    }
}
