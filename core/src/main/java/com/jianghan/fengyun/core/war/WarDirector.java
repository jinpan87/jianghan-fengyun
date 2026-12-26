package com.jianghan.fengyun.core.war;

import com.badlogic.gdx.graphics.Color;
import com.jianghan.fengyun.core.audio.BattleSfx;
import com.jianghan.fengyun.core.map.MapCamera;
import com.jianghan.fengyun.sim.battle.Strike;
import com.jianghan.fengyun.sim.battle.WarEvent;
import com.jianghan.fengyun.sim.battle.WarRunner;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.campaign.Campaign;

/**
 * 战事演出：逐条取用 {@link WarRunner} 的事件，给每个事件配一段动画（行军、交锋、攻城、攻陷、入城、覆没），
 * 动画播完才取下一条，所以画面上的旗阵与模拟状态始终同步。事件里带着之前/之后的兵力与城墙数，动画据此插值。
 */
public final class WarDirector {

    /** 演出里需要通知外部的时刻。 */
    public interface Listener {
        void captured(City city, String winnerFactionId);

        void note(String text, boolean good);

        void decadeEnded(String summary);

        void gameOver(String winnerId, boolean playerWon);
    }

    /** 攻城时城头显示的数字。 */
    public record SiegeInfo(String cityId, int wall, int wallMax, int garrison) {
    }

    private interface Anim {
        /** 推进 dt 秒；播完返回 true。 */
        boolean update(float dt);

        /** 立即落到最终状态（跳过演出时用）。 */
        void finish();
    }

    private abstract static class Timed implements Anim {
        private final float dur;
        private float t;

        Timed(float dur) {
            this.dur = dur;
        }

        abstract void step(float t, float p);

        void end() {
        }

        @Override
        public boolean update(float dt) {
            t += dt;
            step(t, Math.min(1f, t / dur));
            if (t >= dur) {
                end();
                return true;
            }
            return false;
        }

        @Override
        public void finish() {
            step(dur, 1f);
            end();
        }
    }

    private static final Color RED = new Color(1f, 0.38f, 0.30f, 1f);
    private static final Color AMBER = new Color(1f, 0.78f, 0.34f, 1f);
    private static final Color SPARK = new Color(1f, 0.92f, 0.62f, 1f);
    private static final Color WALL = new Color(0.86f, 0.74f, 0.55f, 1f);
    private static final Color GOLD = new Color(1f, 0.88f, 0.42f, 1f);

    private Campaign campaign;
    private final ArmyLayer layer;
    private final Effects effects;
    private final MapCamera camera;
    private final Listener listener;
    private BattleSfx sfx;

    private WarRunner runner;
    private Anim current;
    private boolean skipping;
    private boolean paused;
    private boolean holdForCaptives;
    private boolean follow = true;
    private float speed = 1f;
    private int day;
    private boolean raining;
    private SiegeInfo siege;

    public WarDirector(Campaign campaign, ArmyLayer layer, Effects effects, MapCamera camera, Listener listener) {
        this.campaign = campaign;
        this.layer = layer;
        this.effects = effects;
        this.camera = camera;
        this.listener = listener;
    }

    public void setSfx(BattleSfx sfx) {
        this.sfx = sfx;
    }

    /** 读档或开新局后换上新的世界。 */
    public void bind(Campaign campaign) {
        this.campaign = campaign;
        runner = null;
        current = null;
        skipping = false;
        paused = false;
        holdForCaptives = false;
        day = 0;
        siege = null;
    }

    public void start(WarRunner r) {
        runner = r;
        current = null;
        skipping = false;
        paused = false;
        holdForCaptives = false;
        day = 0;
        siege = null;
    }

    public boolean running() {
        return runner != null;
    }

    public int day() {
        return day;
    }

    public boolean raining() {
        return raining;
    }

    public float speed() {
        return speed;
    }

    public void setSpeed(float s) {
        speed = s;
    }

    public boolean paused() {
        return paused;
    }

    public void togglePause() {
        paused = !paused;
    }

    public boolean follow() {
        return follow;
    }

    public void toggleFollow() {
        follow = !follow;
    }

    public SiegeInfo siege() {
        return siege;
    }

    /** 攻陷演出结束后，若还有待处置俘虏则先停住。 */
    public boolean waitingForCaptives() {
        return holdForCaptives && campaign.hasPlayerPendingCaptives();
    }

    /** 跳过本旬剩余的演出，直接落到旬末。 */
    public void skip() {
        if (runner != null) {
            com.jianghan.fengyun.sim.battle.CaptiveDisposition.holdAll(campaign);
            holdForCaptives = false;
            skipping = true;
            paused = false;
            if (sfx != null) {
                sfx.hush();
            }
        }
    }

    private void stop() {
        runner = null;
        current = null;
        siege = null;
        effects.clear();
    }

    public void update(float dt) {
        effects.update(dt);
        if (runner == null || (paused && !skipping)) {
            return;
        }
        if (holdForCaptives && campaign.hasPlayerPendingCaptives()) {
            return;
        }
        holdForCaptives = false;
        if (skipping) {
            while (runner != null) {
                if (current != null) {
                    current.finish();
                    current = null;
                }
                com.jianghan.fengyun.sim.battle.CaptiveDisposition.holdAll(campaign);
                holdForCaptives = false;
                if (!runner.hasNext()) {
                    stop();
                    return;
                }
                begin(runner.next()).finish();
            }
            return;
        }
        float budget = dt * speed;
        for (int guard = 0; guard < 64; guard++) {
            if (current == null) {
                if (!runner.hasNext()) {
                    stop();
                    return;
                }
                current = begin(runner.next());
            }
            if (current.update(budget)) {
                current = null;
                budget = 0f;
            } else {
                return;
            }
        }
    }

    // ------------------------------------------------------------------ 各事件的动画

    private void follow(float x, float y) {
        if (follow && !skipping) {
            camera.glideTo(x, y, 0.06f);
        }
    }

    private boolean isPlayerArmy(String armyId) {
        return campaign.faction(campaign.army(armyId).factionId()).isPlayer();
    }

    private Anim begin(WarEvent e) {
        if (!(e instanceof WarEvent.Siege)) {
            siege = null;
        }
        if (e instanceof WarEvent.DayStart d) {
            day = d.day();
            raining = d.raining();
            return new Timed(0.18f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        if (e instanceof WarEvent.Note n) {
            listener.note(n.text(), false);
            return new Timed(0.35f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        if (e instanceof WarEvent.Move m) {
            return move(m);
        }
        if (e instanceof WarEvent.Duel d) {
            return duel(d);
        }
        if (e instanceof WarEvent.Clash c) {
            return clash(c);
        }
        if (e instanceof WarEvent.Siege s) {
            return siegeAnim(s);
        }
        if (e instanceof WarEvent.Capture c) {
            return capture(c);
        }
        if (e instanceof WarEvent.Enter en) {
            return fadeOut(en.armyId(), 0.4f, null, null);
        }
        if (e instanceof WarEvent.Wiped w) {
            ArmyLayer.Visual v = layer.visual(w.armyId());
            if (v != null) {
                effects.ring(v.x, v.y, 18f, RED, 0.9f, 60f);
                effects.floatText(v.x, v.y, 52f, "全军覆没", RED, 0f);
            }
            if (!skipping && sfx != null) {
                sfx.rout();
            }
            return fadeOut(w.armyId(), 0.8f, null, null);
        }
        if (e instanceof WarEvent.Rout r) {
            ArmyLayer.Visual v = layer.visual(r.armyId());
            if (v != null) {
                effects.ring(v.x, v.y, 18f, RED, 0.9f, 60f);
                effects.floatText(v.x, v.y, 52f, "全军溃散", RED, 0f);
            }
            if (!skipping && sfx != null) {
                sfx.rout();
            }
            return fadeOut(r.armyId(), 0.8f, null, null);
        }
        if (e instanceof WarEvent.Work w) {
            ArmyLayer.Visual v = layer.visual(w.armyId());
            if (v != null) {
                effects.floatText(v.x, v.y, 52f, w.kind().label() + "施工 " + w.daysDone() + "/" + w.daysNeeded(), AMBER, 0f);
            }
            return new Timed(0.4f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        if (e instanceof WarEvent.WorkDone d) {
            ArmyLayer.Visual v = layer.visual(d.armyId());
            if (v != null) {
                effects.ring(v.x, v.y, 14f, AMBER, 0.8f, 44f);
                effects.floatText(v.x, v.y, 52f, d.kind().label() + "建成", AMBER, 0f);
            }
            return new Timed(0.6f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        if (e instanceof WarEvent.Retreat r) {
            ArmyLayer.Visual v = layer.visual(r.armyId());
            if (v != null) {
                effects.floatText(v.x, v.y, 52f, "撤退（" + r.reason() + "）", AMBER, 0f);
            }
            return new Timed(0.55f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        if (e instanceof WarEvent.DecadeEnd d) {
            listener.decadeEnded(d.summary());
            return new Timed(0.4f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        if (e instanceof WarEvent.GameOver g) {
            listener.gameOver(g.winnerId(), g.playerWon());
            return new Timed(0.1f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        throw new IllegalStateException("未处理的事件 " + e);
    }

    private Anim move(WarEvent.Move m) {
        ArmyLayer.Visual v = layer.visual(m.armyId());
        float fx = layer.worldX(m.from());
        float fy = layer.worldY(m.from());
        float tx = layer.worldX(m.to());
        float ty = layer.worldY(m.to());
        boolean mine = isPlayerArmy(m.armyId());
        return new Timed(0.28f) {
            @Override
            void step(float t, float p) {
                if (v == null) {
                    return;
                }
                float q = p * p * (3f - 2f * p);
                v.x = fx + (tx - fx) * q;
                v.y = fy + (ty - fy) * q;
                if (mine) {
                    follow(v.x, v.y);
                }
            }
        };
    }

    private Anim duel(WarEvent.Duel d) {
        ArmyLayer.Visual a = layer.visual(d.armyA());
        ArmyLayer.Visual b = layer.visual(d.armyB());
        float ax = a != null ? a.x : 0f;
        float ay = a != null ? a.y : 0f;
        float bx = b != null ? b.x : ax;
        float by = b != null ? b.y : ay;
        if (skipping) {
            return new Timed(0.01f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        return new Timed(2.4f) {
            private int stage;

            @Override
            void step(float t, float p) {
                if (stage < 1 && t >= 0f) {
                    stage = 1;
                    if (sfx != null) {
                        sfx.shout();
                    }
                    effects.floatText(ax, ay, 70f, d.tauntA(), GOLD, 0f, 1.1f);
                }
                if (stage < 2 && t >= 0.8f) {
                    stage = 2;
                    if (sfx != null) {
                        sfx.clash();
                    }
                    effects.floatText(bx, by, 70f, d.tauntB(), AMBER, 0f, 1.1f);
                }
                if (stage < 3 && t >= 1.6f) {
                    stage = 3;
                    listener.note(d.text(), true);
                    effects.floatText((ax + bx) / 2f, (ay + by) / 2f, 86f, d.text(), GOLD, 0f, 1.2f);
                    if (a != null) {
                        a.flash = 0.6f;
                    }
                    if (b != null) {
                        b.flash = 0.6f;
                    }
                }
                if (a != null || b != null) {
                    follow((ax + bx) / 2f, (ay + by) / 2f);
                }
            }
        };
    }

    private Anim clash(WarEvent.Clash c) {
        ArmyLayer.Visual a = layer.visual(c.attackerId());
        ArmyLayer.Visual b = layer.visual(c.defenderId());
        if (a == null || b == null) {
            return new Timed(0.01f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        float dx = b.x - a.x;
        float dy = b.y - a.y;
        float mx = (a.x + b.x) / 2f;
        float my = (a.y + b.y) / 2f;
        Strike ab = c.attackerHit();
        Strike ba = c.defenderHit();
        return new Timed(1.15f) {
            private boolean hit;

            @Override
            void step(float t, float p) {
                float lunge;
                if (t < 0.3f) {
                    lunge = 0.34f * (t / 0.3f);
                } else if (t < 0.8f) {
                    lunge = 0.34f - 0.04f * (float) Math.sin((t - 0.3f) * 30f) * 0.5f;
                } else {
                    lunge = 0.34f * (1f - Math.min(1f, (t - 0.8f) / 0.35f));
                }
                a.offX = dx * lunge;
                a.offY = dy * lunge;
                b.offX = -dx * lunge;
                b.offY = -dy * lunge;
                if (!hit && t >= 0.3f) {
                    hit = true;
                    if (!skipping && sfx != null) {
                        sfx.clash();
                    }
                    effects.burst(mx, my, 22f, SPARK, 0f);
                    if (ab.applied() > 0) {
                        effects.floatText(b.x, b.y, 56f, "-" + ab.applied(), RED, 0.05f);
                    }
                    if (ba.applied() > 0) {
                        effects.floatText(a.x, a.y, 56f, "-" + ba.applied(), RED, 0.12f);
                    }
                    a.flash = 0.7f;
                    b.flash = 0.7f;
                }
                if (t >= 0.3f) {
                    float q = Math.min(1f, (t - 0.3f) / 0.5f);
                    a.men = Math.round(c.attackerBefore() + (c.attackerAfter() - c.attackerBefore()) * q);
                    b.men = Math.round(c.defenderBefore() + (c.defenderAfter() - c.defenderBefore()) * q);
                }
                a.flash = Math.max(0f, a.flash - 0.02f);
                b.flash = Math.max(0f, b.flash - 0.02f);
                if (isPlayerArmy(c.attackerId()) || isPlayerArmy(c.defenderId())) {
                    follow(mx, my);
                }
            }

            @Override
            void end() {
                a.offX = 0f;
                a.offY = 0f;
                b.offX = 0f;
                b.offY = 0f;
                a.flash = 0f;
                b.flash = 0f;
                a.men = c.attackerAfter();
                b.men = c.defenderAfter();
            }
        };
    }

    private Anim siegeAnim(WarEvent.Siege s) {
        ArmyLayer.Visual a = layer.visual(s.armyId());
        City city = campaign.city(s.cityId());
        float cx = layer.worldX(city.hex());
        float cy = layer.worldY(city.hex());
        siege = new SiegeInfo(city.id(), s.wallBefore(), city.wallMax(), s.garrisonBefore());
        if (a == null) {
            return new Timed(0.01f) {
                @Override
                void step(float t, float p) {
                }
            };
        }
        float dx = cx - a.x;
        float dy = cy - a.y;
        return new Timed(1.2f) {
            private boolean hit;

            @Override
            void step(float t, float p) {
                float lunge;
                if (t < 0.35f) {
                    lunge = 0.30f * (t / 0.35f);
                } else if (t < 0.85f) {
                    lunge = 0.30f;
                } else {
                    lunge = 0.30f * (1f - Math.min(1f, (t - 0.85f) / 0.35f));
                }
                a.offX = dx * lunge;
                a.offY = dy * lunge;
                if (!hit && t >= 0.35f) {
                    hit = true;
                    if (!skipping && sfx != null) {
                        sfx.siege();
                    }
                    effects.burst(cx, cy, 24f, SPARK, 0f);
                    effects.ring(cx, cy, 14f, AMBER, 0.7f, 44f);
                    if (s.hit().wallDamage() > 0) {
                        effects.floatText(cx, cy, 64f, "城墙 -" + s.hit().wallDamage(), WALL, 0.05f);
                    }
                    if (s.hit().applied() > 0) {
                        effects.floatText(cx, cy, 84f, "守军 -" + s.hit().applied(), RED, 0.15f);
                    }
                    if (s.counter().applied() > 0) {
                        effects.floatText(a.x, a.y, 56f, "-" + s.counter().applied(), RED, 0.25f);
                        a.flash = 0.7f;
                    }
                }
                if (t >= 0.35f) {
                    float q = Math.min(1f, (t - 0.35f) / 0.5f);
                    a.men = Math.round(s.armyBefore() + (s.armyAfter() - s.armyBefore()) * q);
                    siege = new SiegeInfo(city.id(),
                        Math.round(s.wallBefore() + (s.wallAfter() - s.wallBefore()) * q), city.wallMax(),
                        Math.round(s.garrisonBefore() + (s.garrisonAfter() - s.garrisonBefore()) * q));
                }
                a.flash = Math.max(0f, a.flash - 0.02f);
                if (isPlayerArmy(s.armyId()) || campaign.playerOwns(city.factionId())) {
                    follow(cx, cy);
                }
            }

            @Override
            void end() {
                a.offX = 0f;
                a.offY = 0f;
                a.flash = 0f;
                a.men = s.armyAfter();
                siege = new SiegeInfo(city.id(), s.wallAfter(), city.wallMax(), s.garrisonAfter());
            }
        };
    }

    private Anim capture(WarEvent.Capture c) {
        City city = campaign.city(c.cityId());
        listener.captured(city, c.newFactionId());
        float cx = layer.worldX(city.hex());
        float cy = layer.worldY(city.hex());
        int rgb = campaign.faction(c.newFactionId()).colorRgb();
        Color col = new Color((rgb << 8) | 0xFF).lerp(Color.WHITE, 0.25f);
        effects.ring(cx, cy, 14f, col, 1.2f, 120f);
        effects.ring(cx, cy, 14f, GOLD, 0.8f, 70f);
        effects.floatText(cx, cy, 70f, "攻陷！", GOLD, 0f);
        Anim fade = fadeOut(c.armyId(), 1.2f, cx, cy);
        return new Anim() {
            @Override
            public boolean update(float dt) {
                boolean done = fade.update(dt);
                if (done && campaign.hasPlayerPendingCaptives()) {
                    holdForCaptives = true;
                }
                return done;
            }

            @Override
            public void finish() {
                fade.finish();
                if (campaign.hasPlayerPendingCaptives()) {
                    holdForCaptives = true;
                }
            }
        };
    }

    private Anim fadeOut(String armyId, float dur, Float followX, Float followY) {
        ArmyLayer.Visual v = layer.visual(armyId);
        return new Timed(dur) {
            @Override
            void step(float t, float p) {
                if (v != null) {
                    v.alpha = 1f - p;
                    v.scale = 1f - 0.35f * p;
                }
                if (followX != null) {
                    follow(followX, followY);
                }
            }

            @Override
            void end() {
                layer.remove(armyId);
            }
        };
    }
}
