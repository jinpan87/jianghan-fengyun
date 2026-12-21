package com.jianghan.fengyun.core.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.collision.Ray;
import com.badlogic.gdx.math.Vector3;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import java.util.function.Consumer;

/**
 * 大地图的 2.5D 相机：固定朝北、固定俯角（随远近略有变化），在地表上抓地拖动、
 * 滚轮以光标处为中心缩放、边缘滚屏与 WASD/方向键移动、点击选格。
 * 视点是地表上的一点，相机总在视点南侧上空看向北方，所以画面永远是「北在上」。
 */
public final class MapCamera extends InputAdapter {

    private static final float FOV_DEGREES = 38f;
    public static final float MIN_DISTANCE = 220f;

    private static final float CLICK_MOVE_LIMIT_PX = 8f;
    private static final float EDGE_PX = 12f;
    private static final float ZOOM_STEP = 1.12f;

    private final TerrainWorld world;
    private final PerspectiveCamera camera;
    private final Vector3 focus = new Vector3();
    private final Vector3 tmp = new Vector3();
    private final float[] hit = new float[3];

    private float distance = 3000f;
    private float maxDistance = 6000f;

    private boolean dragging;
    private int downX;
    private int downY;
    private final float[] grab = new float[3];
    private boolean edgeScrollEnabled = true;
    private Consumer<float[]> clickListener = p -> { };
    private Consumer<float[]> rightClickListener = p -> { };
    private int rightDownX;
    private int rightDownY;

    public MapCamera(TerrainWorld world, int width, int height) {
        this.world = world;
        this.camera = new PerspectiveCamera(FOV_DEGREES, width, height);
        camera.up.set(0f, 0f, 1f);
        focus.set(world.worldWidth() * 0.5f, -world.worldHeight() * 0.5f, 0f);
        apply();
    }

    public PerspectiveCamera camera() {
        return camera;
    }

    public float distance() {
        return distance;
    }

    public void resize(int width, int height) {
        camera.viewportWidth = width;
        camera.viewportHeight = height;
        apply();
    }

    public void setEdgeScrollEnabled(boolean enabled) {
        this.edgeScrollEnabled = enabled;
    }

    /** 点击（未拖动）时回调，参数为 {世界x, 世界y, 屏幕x, 屏幕y}；屏幕坐标 y 向下。 */
    public void setClickListener(Consumer<float[]> listener) {
        this.clickListener = listener;
    }

    /** 右键点击（未拖动）时回调，参数同 {@link #setClickListener}；射线没打到地面时世界坐标为 NaN。 */
    public void setRightClickListener(Consumer<float[]> listener) {
        this.rightClickListener = listener;
    }

    /** 缩到刚好看全整张地图，并把视点放在图中央。 */
    public void showWholeMap() {
        focus.set(world.worldWidth() * 0.5f, -world.worldHeight() * 0.5f, 0f);
        float d = 1500f;
        float w = camera.viewportWidth;
        float h = camera.viewportHeight;
        for (int i = 0; i < 400; i++) {
            distance = d;
            apply();
            if (cornersInside(w, h, 14f)) {
                break;
            }
            d *= 1.02f;
        }
        maxDistance = distance;
    }

    /** 视点向 (x, y) 滑动 alpha（0–1）的距离；战事演出时镜头跟随用。 */
    public void glideTo(float x, float y, float alpha) {
        float a = Math.max(0f, Math.min(1f, alpha));
        focus.x += (x - focus.x) * a;
        focus.y += (y - focus.y) * a;
        apply();
    }

    /** 直接设定镜头距离（演示 / 截图脚本用），限制在允许的缩放范围内。 */
    public void setDistance(float d) {
        distance = Math.max(MIN_DISTANCE, Math.min(maxDistance, d));
        apply();
    }

    public void centerOn(float x, float y) {
        focus.set(x, y, 0f);
        clampFocus();
        apply();
    }

    private boolean cornersInside(float w, float h, float margin) {
        float[][] corners = {
            {0f, 0f}, {world.worldWidth(), 0f},
            {0f, -world.worldHeight()}, {world.worldWidth(), -world.worldHeight()}};
        for (float[] c : corners) {
            tmp.set(c[0], c[1], 0f);
            camera.project(tmp, 0f, 0f, w, h);
            if (tmp.x < margin || tmp.x > w - margin || tmp.y < margin || tmp.y > h - margin) {
                return false;
            }
        }
        return true;
    }

    /** 每帧调用：键盘与边缘滚屏。 */
    public void update(float delta) {
        float speed = distance * 0.9f * delta;
        float dx = 0f;
        float dy = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
            dx -= speed;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
            dx += speed;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) {
            dy += speed;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
            dy -= speed;
        }
        if (edgeScrollEnabled && !dragging) {
            int w = Gdx.graphics.getWidth();
            int h = Gdx.graphics.getHeight();
            int mx = Gdx.input.getX();
            int my = Gdx.input.getY();
            boolean inside = mx >= 0 && my >= 0 && mx < w && my < h;
            if (inside && (Gdx.graphics.isFullscreen() || shiftHeld())) {
                if (mx < EDGE_PX) {
                    dx -= speed;
                } else if (mx > w - EDGE_PX) {
                    dx += speed;
                }
                if (my < EDGE_PX) {
                    dy += speed;
                } else if (my > h - EDGE_PX) {
                    dy -= speed;
                }
            }
        }
        if (dx != 0f || dy != 0f) {
            focus.x += dx;
            focus.y += dy;
            clampFocus();
        }
        apply();
    }

    private boolean shiftHeld() {
        return Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
    }

    /** 屏幕点指向的地表位置，写入 out（世界 x,y,z）；射线没打到地面时返回 false。 */
    public boolean pickGround(int screenX, int screenY, float[] out) {
        Ray ray = camera.getPickRay(screenX, screenY);
        return world.pick(ray, out);
    }

    // ------------------------------------------------------------------ 相机姿态

    private float pitchDegrees() {
        float t = MathUtils.clamp((distance - 300f) / 3000f, 0f, 1f);
        t = t * t * (3f - 2f * t);
        return 44f + 20f * t;
    }

    private void apply() {
        clampFocus();
        float p = pitchDegrees() * MathUtils.degreesToRadians;
        float groundZ = world.heightAt(focus.x, focus.y);
        float cos = MathUtils.cos(p);
        float sin = MathUtils.sin(p);
        camera.position.set(focus.x, focus.y - cos * distance, groundZ + sin * distance);
        camera.direction.set(0f, cos, -sin);
        camera.up.set(0f, 0f, 1f);
        camera.near = Math.max(8f, distance * 0.06f);
        camera.far = distance * 3.2f + 800f;
        camera.update();
    }

    private void clampFocus() {
        // 缩到最远时视点锁在图中央；越拉近，视点可移动的范围越大
        float t = MathUtils.clamp((maxDistance - distance) / (maxDistance * 0.55f), 0f, 1f);
        float halfW = world.worldWidth() * 0.5f;
        float halfH = world.worldHeight() * 0.5f;
        focus.x = MathUtils.clamp(focus.x, halfW - halfW * t, halfW + halfW * t);
        focus.y = MathUtils.clamp(focus.y, -halfH - halfH * t, -halfH + halfH * t);
    }

    /** 当前相机下，屏幕点射线与水平面 z=planeZ 的交点；射线朝天返回 false。 */
    private boolean onPlane(int screenX, int screenY, float planeZ, float[] out) {
        Ray ray = camera.getPickRay(screenX, screenY);
        if (ray.direction.z >= -1e-5f) {
            return false;
        }
        float t = (planeZ - ray.origin.z) / ray.direction.z;
        out[0] = ray.origin.x + ray.direction.x * t;
        out[1] = ray.origin.y + ray.direction.y * t;
        return true;
    }

    // ------------------------------------------------------------------ 输入

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        if (button == Input.Buttons.RIGHT) {
            rightDownX = screenX;
            rightDownY = screenY;
            return true;
        }
        if (button != Input.Buttons.LEFT) {
            return false;
        }
        dragging = pickGround(screenX, screenY, grab);
        downX = screenX;
        downY = screenY;
        return true;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        if (!dragging) {
            return false;
        }
        if (onPlane(screenX, screenY, grab[2], hit)) {
            focus.x += grab[0] - hit[0];
            focus.y += grab[1] - hit[1];
            apply();
        }
        return true;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        if (button == Input.Buttons.RIGHT) {
            float moved = (float) Math.hypot(screenX - rightDownX, screenY - rightDownY);
            if (moved <= CLICK_MOVE_LIMIT_PX) {
                boolean onGround = pickGround(screenX, screenY, hit);
                rightClickListener.accept(new float[] {
                    onGround ? hit[0] : Float.NaN, onGround ? hit[1] : Float.NaN, screenX, screenY});
            }
            return true;
        }
        if (button != Input.Buttons.LEFT) {
            return false;
        }
        dragging = false;
        float moved = (float) Math.hypot(screenX - downX, screenY - downY);
        if (moved <= CLICK_MOVE_LIMIT_PX && pickGround(screenX, screenY, hit)) {
            clickListener.accept(new float[] {hit[0], hit[1], screenX, screenY});
        }
        return true;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        int mx = Gdx.input.getX();
        int my = Gdx.input.getY();
        float[] before = new float[3];
        boolean have = pickGround(mx, my, before);

        float factor = amountY < 0 ? 1f / ZOOM_STEP : ZOOM_STEP;
        distance = MathUtils.clamp(distance * factor, MIN_DISTANCE, maxDistance);
        apply();

        if (have && onPlane(mx, my, before[2], hit)) {
            focus.x += before[0] - hit[0];
            focus.y += before[1] - hit[1];
            apply();
        }
        return true;
    }
}
