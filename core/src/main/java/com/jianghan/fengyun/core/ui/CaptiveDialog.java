package com.jianghan.fengyun.core.ui;

import com.jianghan.fengyun.sim.battle.CaptiveDisposition;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.officer.Officer;
import java.util.function.Consumer;

/** 攻城俘获后的处置：抓、放、招降；君主还可斩杀。 */
public final class CaptiveDialog extends ModalWindow {

    private Campaign campaign;
    private Consumer<String> onResult = text -> { };

    public void bind(Campaign campaign, Consumer<String> onResult) {
        this.campaign = campaign;
        this.onResult = onResult;
    }

    public void showIfNeeded(boolean ready) {
        if (ready && campaign != null && campaign.hasPlayerPendingCaptives()) {
            open();
        } else {
            close();
        }
    }

    @Override
    public void escape() {
        // 必须先处置俘虏，不能直接关掉。
    }

    @Override
    protected boolean closable() {
        return false;
    }

    @Override
    protected float width() {
        return 640f;
    }

    @Override
    protected float height() {
        return 320f;
    }

    @Override
    protected String title() {
        Campaign.PendingCaptive pending = current();
        if (pending == null) {
            return "俘获处置";
        }
        Officer officer = campaign.officer(pending.officerId());
        return campaign.isRuler(officer) || officer.id().equals(campaign.rulerId(pending.oldFactionId()))
            ? "俘获君主" : "俘获武将";
    }

    @Override
    protected void content(UiFonts fonts, float left, float top, float w) {
        Campaign.PendingCaptive pending = current();
        if (pending == null) {
            canvas.text(fonts.body(), "没有待处置的俘虏。", left, top, Canvas.TEXT);
            return;
        }
        Officer officer = campaign.officer(pending.officerId());
        City city = campaign.city(pending.cityId());
        boolean ruler = officer.id().equals(campaign.rulerId(pending.oldFactionId()));
        String faction = campaign.factionName(pending.oldFactionId());
        String line = ruler
            ? city.name() + "俘获" + officer.name() + "。" + officer.name() + "是该势力君主。"
            : city.name() + "俘获" + faction + "武将" + officer.name() + "。";
        canvas.text(fonts.body(), line, left, top, Canvas.TEXT);
        double rate = ruler
            ? CaptiveDisposition.rulerRecruitRate(campaign, city, officer)
            : CaptiveDisposition.recruitRate(campaign, city, officer);
        canvas.text(fonts.body(), "忠诚 " + officer.loyalty() + "　招降约 " + Math.round(rate * 100) + "%",
            left, top - 32f, Canvas.DIM);
        if (ruler) {
            canvas.text(fonts.body(), "招降成功则其集团基本归顺；释放则对方势力仍在；斩杀后由继承人或地方接掌。",
                left, top - 60f, Canvas.DIM);
        } else {
            canvas.text(fonts.body(), "抓：继续关押。放：放回原势力。招降：当场劝其归顺。",
                left, top - 60f, Canvas.DIM);
        }
        int leftCount = campaign.pendingCaptives().size();
        canvas.text(fonts.body(), "尚有 " + leftCount + " 人待处置。", left, top - 88f, Canvas.ACCENT);

        float y = top - 150f;
        canvas.button(fonts, "抓", left, y, 110f, 38f, true, () -> choose(officer.id(), CaptiveDisposition.Choice.HOLD));
        canvas.button(fonts, "放", left + 126f, y, 110f, 38f, true,
            () -> choose(officer.id(), CaptiveDisposition.Choice.RELEASE));
        canvas.button(fonts, "招降", left + 252f, y, 110f, 38f, true,
            () -> choose(officer.id(), CaptiveDisposition.Choice.RECRUIT));
        if (ruler) {
            canvas.button(fonts, "斩杀", left + 378f, y, 110f, 38f, true,
                () -> choose(officer.id(), CaptiveDisposition.Choice.EXECUTE));
        }
    }

    private Campaign.PendingCaptive current() {
        if (campaign == null || campaign.pendingCaptives().isEmpty()) {
            return null;
        }
        return campaign.pendingCaptives().get(0);
    }

    private void choose(String officerId, CaptiveDisposition.Choice choice) {
        try {
            onResult.accept(CaptiveDisposition.apply(campaign, officerId, choice));
        } catch (IllegalStateException e) {
            onResult.accept(e.getMessage());
        }
        showIfNeeded(campaign != null && campaign.hasPlayerPendingCaptives());
    }
}
