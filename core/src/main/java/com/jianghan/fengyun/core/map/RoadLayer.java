package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.world.RoadGrade;
import com.jianghan.fengyun.sim.world.WorldMap;

/** 把道路画在地表投影上：大路粗、小路细、山路土色。 */
public final class RoadLayer {

    private static final Color HIGHWAY = new Color(0.93f, 0.82f, 0.48f, 0.96f);
    private static final Color TRAIL = new Color(0.86f, 0.76f, 0.52f, 0.92f);
    private static final Color MOUNTAIN = new Color(0.78f, 0.58f, 0.34f, 0.94f);

    private final HexLayout layout;
    private final TerrainWorld world;
    private final Vector3 a = new Vector3();
    private final Vector3 b = new Vector3();

    public RoadLayer(HexLayout layout, TerrainWorld world) {
        this.layout = layout;
        this.world = world;
    }

    public void draw(ShapeRenderer shapes, PerspectiveCamera camera, WorldMap map, float distance) {
        float width = distance > 1800f ? 2.2f : distance > 1000f ? 3.2f : 4.2f;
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
                    if (!project(camera, h, a) || !project(camera, n, b)) {
                        continue;
                    }
                    RoadGrade shown = grade == RoadGrade.MOUNTAIN || map.roadAt(n) == RoadGrade.MOUNTAIN
                        ? RoadGrade.MOUNTAIN : grade.enterCost() <= map.roadAt(n).enterCost() ? grade : map.roadAt(n);
                    float w = shown == RoadGrade.HIGHWAY ? width : shown == RoadGrade.TRAIL ? width * 0.7f : width * 0.85f;
                    shapes.setColor(0.18f, 0.13f, 0.08f, 0.75f);
                    shapes.rectLine(a.x, a.y, b.x, b.y, w + 1.6f);
                    shapes.setColor(color(shown));
                    shapes.rectLine(a.x, a.y, b.x, b.y, w);
                }
            }
        }
        shapes.end();
    }

    private boolean project(PerspectiveCamera camera, Hex h, Vector3 out) {
        float x = layout.centerX(h);
        float y = layout.centerY(h);
        out.set(x, y, world.heightAt(x, y) + 0.6f);
        camera.project(out);
        return out.z >= 0f && out.z <= 1f;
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
}
