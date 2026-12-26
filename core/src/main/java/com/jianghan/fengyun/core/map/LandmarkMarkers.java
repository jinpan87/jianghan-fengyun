package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.CityModels;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Landmark;

/** 据点、关隘、港口的记号和名称。拉近时关隘改由城门模型表现，拉远时只留关隘。 */
public final class LandmarkMarkers {

    private final HexLayout layout;
    private final TerrainWorld world;
    private final GlyphLayout glyphs = new GlyphLayout();
    private final Vector3 tmp = new Vector3();

    public LandmarkMarkers(HexLayout layout, TerrainWorld world) {
        this.layout = layout;
        this.world = world;
    }

    public void draw(
        ShapeRenderer shapes, SpriteBatch batch, BitmapFont font,
        PerspectiveCamera camera, float distance, Campaign campaign
    ) {
        boolean far = distance > 1600f;
        float passModel = CityModels.scaleFor(distance);
        float passIcon = 1f - passModel;
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Landmark landmark : campaign.map().landmarks()) {
            if (far && landmark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            if (!project(camera, landmark, tmp)) {
                continue;
            }
            shapes.setColor(color(landmark));
            float sx = tmp.x;
            float sy = tmp.y;
            if (landmark.kind() == Landmark.Kind.PASS) {
                if (passIcon > 0.04f) {
                    drawPassIcon(shapes, sx, sy, passIcon);
                }
            } else if (landmark.kind() == Landmark.Kind.PORT || landmark.port()) {
                shapes.setColor(0.42f, 0.30f, 0.18f, 0.95f);
                shapes.rect(sx - 9f, sy - 1.5f, 18f, 3f);
                shapes.rect(sx - 7f, sy + 1.5f, 2.2f, 6f);
                shapes.rect(sx + 4.8f, sy + 1.5f, 2.2f, 6f);
                shapes.setColor(color(landmark));
                shapes.triangle(sx - 5f, sy + 2f, sx + 6f, sy + 2f, sx + 1f, sy + 8f);
            } else {
                float r = 4f;
                shapes.circle(sx, sy, r, 12);
            }
        }
        shapes.end();

        if (distance > 1900f) {
            return;
        }
        batch.begin();
        for (Landmark landmark : campaign.map().landmarks()) {
            if (far && landmark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            if (distance > 1200f && landmark.kind() == Landmark.Kind.SITE && !landmark.port()) {
                continue;
            }
            if (!project(camera, landmark, tmp)) {
                continue;
            }
            String text = caption(landmark);
            glyphs.setText(font, text);
            float labelY = landmark.kind() == Landmark.Kind.PASS
                ? tmp.y + 44f + 42f * passModel
                : tmp.y + 17f;
            font.setColor(Color.BLACK);
            font.draw(batch, text, tmp.x - glyphs.width / 2f + 1f, labelY - 1f);
            font.setColor(textColor(landmark));
            font.draw(batch, text, tmp.x - glyphs.width / 2f, labelY);
        }
        batch.end();
    }

    /** 远景关隘：横亘石墙、两侧望楼、中间券门和关楼，比城池图标更大、更好认。 */
    private static void drawPassIcon(ShapeRenderer shapes, float sx, float sy, float alpha) {
        shapes.setColor(0.08f, 0.06f, 0.05f, 0.50f * alpha);
        shapes.ellipse(sx - 22f, sy - 6f, 44f, 10f, 16);

        shapes.setColor(0.12f, 0.10f, 0.08f, 0.96f * alpha);
        shapes.rect(sx - 23f, sy - 4f, 46f, 15f);
        shapes.rect(sx - 26f, sy - 1f, 12f, 23f);
        shapes.rect(sx + 14f, sy - 1f, 12f, 23f);
        shapes.rect(sx - 11f, sy + 4f, 22f, 23f);

        shapes.setColor(0.80f, 0.74f, 0.60f, 0.98f * alpha);
        shapes.rect(sx - 21f, sy - 2f, 42f, 11f);
        shapes.rect(sx - 24f, sy + 1f, 8.5f, 19f);
        shapes.rect(sx + 15.5f, sy + 1f, 8.5f, 19f);
        shapes.rect(sx - 9f, sy + 6f, 18f, 18f);

        shapes.setColor(0.28f, 0.29f, 0.34f, 0.98f * alpha);
        shapes.triangle(sx - 26f, sy + 19f, sx - 14f, sy + 19f, sx - 20f, sy + 27f);
        shapes.triangle(sx + 14f, sy + 19f, sx + 26f, sy + 19f, sx + 20f, sy + 27f);
        shapes.setColor(0.62f, 0.22f, 0.16f, 0.98f * alpha);
        shapes.rect(sx - 10f, sy + 22f, 20f, 7f);
        shapes.triangle(sx - 13f, sy + 28f, sx + 13f, sy + 28f, sx, sy + 37f);

        shapes.setColor(0.88f, 0.82f, 0.66f, 0.98f * alpha);
        shapes.rect(sx - 19.5f, sy + 7.5f, 3.4f, 3.4f);
        shapes.rect(sx - 13.5f, sy + 7.5f, 3.4f, 3.4f);
        shapes.rect(sx + 10.1f, sy + 7.5f, 3.4f, 3.4f);
        shapes.rect(sx + 16.1f, sy + 7.5f, 3.4f, 3.4f);

        shapes.setColor(0.08f, 0.06f, 0.05f, 0.98f * alpha);
        shapes.rect(sx - 4.4f, sy - 2f, 8.8f, 12f);
        shapes.circle(sx, sy + 10f, 4.4f, 12);
    }

    private boolean project(PerspectiveCamera camera, Landmark landmark, Vector3 out) {
        float x = layout.centerX(landmark.hex());
        float y = layout.centerY(landmark.hex());
        out.set(x, y, world.heightAt(x, y));
        camera.project(out);
        return out.z >= 0f && out.z <= 1f;
    }

    private static String caption(Landmark landmark) {
        if (landmark.buildable() && landmark.built()) {
            return landmark.name();
        }
        if (landmark.port() && landmark.kind() == Landmark.Kind.SITE) {
            return landmark.name() + "·港";
        }
        if (landmark.kind() == Landmark.Kind.PORT) {
            return landmark.name() + "港";
        }
        return landmark.name();
    }

    private static Color color(Landmark landmark) {
        return switch (landmark.kind()) {
            case PASS -> new Color(0.72f, 0.28f, 0.22f, 0.95f);
            case PORT -> new Color(0.28f, 0.52f, 0.72f, 0.95f);
            case SITE -> landmark.stage() > 0
                ? new Color(0.82f, 0.70f, 0.38f, 0.95f)
                : new Color(0.86f, 0.80f, 0.58f, 0.9f);
        };
    }

    private static Color textColor(Landmark landmark) {
        return landmark.kind() == Landmark.Kind.PASS
            ? new Color(1f, 0.82f, 0.72f, 1f)
            : new Color(0.96f, 0.93f, 0.80f, 1f);
    }
}
