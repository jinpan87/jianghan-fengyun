package com.jianghan.fengyun.core.war;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 战场特效：飘字、冲击环、火花。位置记在世界坐标里，每帧投影到屏幕，所以镜头移动时特效会贴着地面走。
 */
public final class Effects {

    private abstract static class Fx {
        float x;
        float y;
        float lift;
        float age;
        float delay;
        float life;
        Color color;
    }

    private static final class Text extends Fx {
        String text;
    }

    private static final class Ring extends Fx {
        float maxRadius;
    }

    private static final class Burst extends Fx {
        float radius;
        int rays;
    }

    private final TerrainWorld world;
    private final List<Fx> list = new ArrayList<>();
    private final Vector3 tmp = new Vector3();
    private final GlyphLayout glyphs = new GlyphLayout();
    private final Color scratch = new Color();

    public Effects(TerrainWorld world) {
        this.world = world;
    }

    public void clear() {
        list.clear();
    }

    /** 向上飘起并淡出的文字。lift 为起点离地的像素数。 */
    public void floatText(float x, float y, float lift, String text, Color color, float delay) {
        floatText(x, y, lift, text, color, delay, 1.25f);
    }

    /** 同上，可指定停留秒数，给单挑字幕用。 */
    public void floatText(float x, float y, float lift, String text, Color color, float delay, float life) {
        Text t = new Text();
        t.x = x;
        t.y = y;
        t.lift = lift;
        t.text = text;
        t.color = new Color(color);
        t.life = life;
        t.delay = delay;
        list.add(t);
    }

    /** 扩散的圆环（城池被攻陷、受击闪光等）。 */
    public void ring(float x, float y, float lift, Color color, float life, float maxRadiusPx) {
        Ring r = new Ring();
        r.x = x;
        r.y = y;
        r.lift = lift;
        r.color = new Color(color);
        r.life = life;
        r.maxRadius = maxRadiusPx;
        list.add(r);
    }

    /** 兵刃交击的放射火花。 */
    public void burst(float x, float y, float lift, Color color, float delay) {
        Burst b = new Burst();
        b.x = x;
        b.y = y;
        b.lift = lift;
        b.color = new Color(color);
        b.life = 0.5f;
        b.delay = delay;
        b.radius = 26f;
        b.rays = 9;
        list.add(b);
    }

    public void update(float dt) {
        for (Iterator<Fx> it = list.iterator(); it.hasNext();) {
            Fx f = it.next();
            if (f.delay > 0f) {
                f.delay -= dt;
                continue;
            }
            f.age += dt;
            if (f.age >= f.life) {
                it.remove();
            }
        }
    }

    private boolean project(PerspectiveCamera camera, Fx f, Vector3 out) {
        out.set(f.x, f.y, world.heightAt(f.x, f.y));
        camera.project(out);
        return out.z >= 0f && out.z <= 1f;
    }

    /** 圆环与火花（形状）。shapes 须未处于 begin 状态。 */
    public void drawShapes(ShapeRenderer shapes, PerspectiveCamera camera) {
        shapes.begin(ShapeRenderer.ShapeType.Line);
        com.badlogic.gdx.Gdx.gl.glLineWidth(3f);
        for (Fx f : list) {
            if (f.delay > 0f || !(f instanceof Ring || f instanceof Burst) || !project(camera, f, tmp)) {
                continue;
            }
            float t = f.age / f.life;
            float a = 1f - t;
            if (f instanceof Ring r) {
                shapes.setColor(scratch.set(r.color.r, r.color.g, r.color.b, a));
                shapes.circle(tmp.x, tmp.y + r.lift, 6f + r.maxRadius * (float) Math.sqrt(t), 28);
            } else if (f instanceof Burst b) {
                shapes.setColor(scratch.set(b.color.r, b.color.g, b.color.b, a));
                float inner = b.radius * 0.25f + b.radius * t * 0.6f;
                float outer = b.radius * (0.55f + t * 0.9f);
                for (int i = 0; i < b.rays; i++) {
                    double ang = i * Math.PI * 2 / b.rays + (i % 2) * 0.2;
                    float cx = tmp.x;
                    float cy = tmp.y + b.lift;
                    shapes.line(cx + (float) Math.cos(ang) * inner, cy + (float) Math.sin(ang) * inner,
                        cx + (float) Math.cos(ang) * outer, cy + (float) Math.sin(ang) * outer);
                }
            }
        }
        shapes.end();
    }

    /** 飘字。batch 须未处于 begin 状态。 */
    public void drawText(SpriteBatch batch, BitmapFont font, PerspectiveCamera camera) {
        batch.begin();
        for (Fx f : list) {
            if (f.delay > 0f || !(f instanceof Text) || !project(camera, f, tmp)) {
                continue;
            }
            Text t = (Text) f;
            float p = t.age / t.life;
            float a = p < 0.7f ? 1f : (1f - p) / 0.3f;
            font.setColor(scratch.set(t.color.r, t.color.g, t.color.b, a));
            glyphs.setText(font, t.text);
            font.draw(batch, t.text, tmp.x - glyphs.width / 2f, tmp.y + t.lift + 26f * p);
        }
        batch.end();
    }
}