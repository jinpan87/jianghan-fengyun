package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.world.Landmark;

/** 据点、关隘、港口的记号和名称。拉远时只留关隘。 */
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
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Landmark landmark : campaign.map().landmarks()) {
            if (far && landmark.kind() != Landmark.Kind.PASS) {
                continue;
            }
            if (!project(camera, landmark, tmp)) {
                continue;
            }
            shapes.setColor(color(landmark));
            float r = landmark.kind() == Landmark.Kind.PASS ? 5.5f : 4f;
            shapes.circle(tmp.x, tmp.y, r, 12);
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
            font.setColor(Color.BLACK);
            font.draw(batch, text, tmp.x - glyphs.width / 2f + 1f, tmp.y + 16f);
            font.setColor(textColor(landmark));
            font.draw(batch, text, tmp.x - glyphs.width / 2f, tmp.y + 17f);
        }
        batch.end();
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
