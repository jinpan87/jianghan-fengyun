package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.RoadGrade;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;

/** 把道路画成贴着地表的条带：大路宽、小路窄、山路土色。城池模型与城标随后盖在路端之上。 */
public final class RoadLayer {

    private static final Color HIGHWAY = new Color(0.78f, 0.64f, 0.38f, 0.96f);
    private static final Color TRAIL = new Color(0.70f, 0.58f, 0.36f, 0.92f);
    private static final Color MOUNTAIN = new Color(0.58f, 0.44f, 0.28f, 0.94f);
    private static final Color HIGHWAY_EDGE = new Color(0.42f, 0.32f, 0.18f, 0.80f);
    private static final Color TRAIL_EDGE = new Color(0.38f, 0.30f, 0.18f, 0.75f);
    private static final Color MOUNTAIN_EDGE = new Color(0.32f, 0.24f, 0.14f, 0.78f);

    private final HexLayout layout;
    private final TerrainWorld world;
    private final Vector3 a = new Vector3();
    private final Vector3 b = new Vector3();
    private final float[] sample = new float[3];

    public RoadLayer(HexLayout layout, TerrainWorld world) {
        this.layout = layout;
        this.world = world;
    }

    public void draw(ShapeRenderer shapes, PerspectiveCamera camera, WorldMap map, float distance) {
        float base = distance > 1800f ? 2.4f : distance > 1000f ? 3.6f : 5.0f;
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Hex h = WorldMap.hexAt(col, row);
                RoadGrade grade = map.roadAt(h);
                if (grade == RoadGrade.NONE) {
                    continue;
                }
                for (Hex n : HexMath.neighbors(h)) {
                    if (!map.contains(n) || map.roadAt(n) == RoadGrade.NONE) {
                        continue;
                    }
                    if (compare(h, n) >= 0) {
                        continue;
                    }
                    RoadGrade shown = grade == RoadGrade.MOUNTAIN || map.roadAt(n) == RoadGrade.MOUNTAIN
                        ? RoadGrade.MOUNTAIN : grade.enterCost() <= map.roadAt(n).enterCost() ? grade : map.roadAt(n);
                    float w = shown == RoadGrade.HIGHWAY ? base : shown == RoadGrade.TRAIL ? base * 0.62f : base * 0.78f;
                    drawStrip(shapes, camera, map, h, n, w, shown);
                }
            }
        }
        shapes.end();
    }

    private void drawStrip(
        ShapeRenderer shapes, PerspectiveCamera camera, WorldMap map, Hex from, Hex to, float width, RoadGrade grade
    ) {
        float x0 = layout.centerX(from);
        float y0 = layout.centerY(from);
        float x1 = layout.centerX(to);
        float y1 = layout.centerY(to);
        float t0 = inset(map, from);
        float t1 = 1f - inset(map, to);
        if (t1 - t0 < 0.08f) {
            return;
        }
        int steps = 6;
        float px = 0;
        float py = 0;
        boolean have = false;
        for (int i = 0; i <= steps; i++) {
            float t = t0 + (t1 - t0) * i / steps;
            float wx = x0 + (x1 - x0) * t;
            float wy = y0 + (y1 - y0) * t;
            sample[0] = wx;
            sample[1] = wy;
            sample[2] = world.heightAt(wx, wy) + 0.35f;
            a.set(sample[0], sample[1], sample[2]);
            camera.project(a);
            if (a.z < 0f || a.z > 1f) {
                have = false;
                continue;
            }
            if (have) {
                shapes.setColor(edge(grade));
                shapes.rectLine(px, py, a.x, a.y, width + 1.8f);
                shapes.setColor(color(grade));
                shapes.rectLine(px, py, a.x, a.y, width);
            }
            px = a.x;
            py = a.y;
            have = true;
        }
    }

    private static float inset(WorldMap map, Hex hex) {
        Terrain t = map.terrainAt(hex);
        if (t == Terrain.CITY || t == Terrain.GATE) {
            return 0.38f;
        }
        return 0f;
    }

    private static int compare(Hex a, Hex b) {
        int c = Integer.compare(a.r(), b.r());
        return c != 0 ? c : Integer.compare(a.q(), b.q());
    }

    private static Color color(RoadGrade grade) {
        return switch (grade) {
            case HIGHWAY -> HIGHWAY;
            case TRAIL -> TRAIL;
            default -> MOUNTAIN;
        };
    }

    private static Color edge(RoadGrade grade) {
        return switch (grade) {
            case HIGHWAY -> HIGHWAY_EDGE;
            case TRAIL -> TRAIL_EDGE;
            default -> MOUNTAIN_EDGE;
        };
    }
}
