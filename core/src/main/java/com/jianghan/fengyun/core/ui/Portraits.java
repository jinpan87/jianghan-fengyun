package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.math.Matrix4;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.jianghan.fengyun.sim.officer.Person;
import com.jianghan.fengyun.sim.officer.Stats5;

/**
 * 武将头像：用 ShapeRenderer 现场画的原创半身像，造型参考 1994 年版《三国演义》电视剧的人物扮相——
 * 关羽的红脸长髯与绿袍、张飞的黑脸环眼、诸葛亮的纶巾羽扇、赵云马超的银盔白袍、夏侯惇的独眼等。
 * 它不是剧照也不取自任何版权图片；没有专门造型的武将按统率、武力、智力和 id 哈希生成冠、盔、巾和胡须的组合。
 *
 * <p>调用前 shapes 必须处于 Filled 模式。坐标是 UI 坐标（y 向上），(x, y) 为头像左下角。
 */
public final class Portraits {

    /** 胡须。 */
    private enum Beard { NONE, MUSTACHE, SHORT, GOATEE, LONG, BUSHY }

    /** 头饰。 */
    private enum Head { GUAN, HELM, SCARF, BAND, CAP }

    private record Look(
        Color skin, Beard beard, Color beardColor, Head head, Color headColor, Color robe,
        float faceWidth, float browThick, boolean narrowEyes, boolean fan, boolean eyePatch, boolean plume,
        boolean armor
    ) {
    }

    private static final Color INK = new Color(0.08f, 0.06f, 0.05f, 1f);
    private static final Color BLACK_HAIR = new Color(0.10f, 0.08f, 0.07f, 1f);
    private static final Color GREY_HAIR = new Color(0.78f, 0.78f, 0.76f, 1f);
    private static final Color METAL = new Color(0.62f, 0.64f, 0.66f, 1f);
    private static final Color SILVER = new Color(0.86f, 0.88f, 0.90f, 1f);
    private static final Color DARK_METAL = new Color(0.30f, 0.31f, 0.33f, 1f);
    private static final Color RED = new Color(0.72f, 0.15f, 0.12f, 1f);

    private static final Color SKIN_FAIR = new Color(0.90f, 0.76f, 0.62f, 1f);
    private static final Color SKIN_MID = new Color(0.82f, 0.62f, 0.46f, 1f);
    private static final Color SKIN_TAN = new Color(0.70f, 0.50f, 0.36f, 1f);

    private final Color c = new Color();
    private final Color c2 = new Color();

    // ---------------------------------------------------------------- 纹理缓存

    /** 缓存纹理的边长（像素）；界面里头像最大约 96，留余量让缩放更清晰。 */
    private static final int CACHE_SIZE = 192;
    private static final Map<String, FrameBuffer> CACHE = new HashMap<>();
    private static final Map<String, TextureRegion> REGIONS = new HashMap<>();
    private static final Map<String, Texture> FILES = new HashMap<>();
    private static final Set<String> FILE_MISS = new HashSet<>();
    private static Portraits painter;

    /**
     * 取得某武将在某势力色下的头像纹理。有 {@code portraits/{人物id}.png} 时用贴图；
     * 没有文件时现场画进 FrameBuffer。调用时 shapes 必须不在 begin 状态；
     * 画完会恢复 shapes 的投影矩阵、混合方式与视口。
     */
    public static TextureRegion cached(ShapeRenderer shapes, Person person, int factionRgb) {
        TextureRegion file = fileRegion(person.id());
        if (file != null) {
            return file;
        }
        String key = person.id() + "|" + factionRgb;
        TextureRegion region = REGIONS.get(key);
        if (region != null) {
            return region;
        }
        if (painter == null) {
            painter = new Portraits();
        }
        FrameBuffer fb = new FrameBuffer(Pixmap.Format.RGBA8888, CACHE_SIZE, CACHE_SIZE, false);
        Matrix4 saved = new Matrix4(shapes.getProjectionMatrix());
        Matrix4 saveTransform = new Matrix4(shapes.getTransformMatrix());
        fb.begin();
        Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.getTransformMatrix().idt();
        shapes.setProjectionMatrix(new Matrix4().setToOrtho2D(0, 0, CACHE_SIZE, CACHE_SIZE));
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        painter.draw(shapes, person, factionRgb, 0f, 0f, CACHE_SIZE);
        shapes.end();
        fb.end();
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(saved);
        shapes.setTransformMatrix(saveTransform);
        fb.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        region = new TextureRegion(fb.getColorBufferTexture());
        region.flip(false, true);
        CACHE.put(key, fb);
        REGIONS.put(key, region);
        return region;
    }

    private static TextureRegion fileRegion(String id) {
        Texture tex = FILES.get(id);
        if (tex != null) {
            return REGIONS.get("file|" + id);
        }
        if (FILE_MISS.contains(id) || Gdx.files == null) {
            return null;
        }
        FileHandle fh = Gdx.files.internal("portraits/" + id + ".png");
        if (!fh.exists()) {
            FILE_MISS.add(id);
            return null;
        }
        tex = new Texture(fh);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        TextureRegion region = new TextureRegion(tex);
        FILES.put(id, tex);
        REGIONS.put("file|" + id, region);
        return region;
    }

    /** 释放所有缓存的头像纹理。 */
    public static void disposeAll() {
        for (FrameBuffer fb : CACHE.values()) {
            fb.dispose();
        }
        for (Texture tex : FILES.values()) {
            tex.dispose();
        }
        CACHE.clear();
        FILES.clear();
        FILE_MISS.clear();
        REGIONS.clear();
    }

    /** 在 size×size 的方框里画 person 的头像，faction 色作背景与袍色基调。 */
    public void draw(ShapeRenderer s, Person person, int factionRgb, float x, float y, float size) {
        Look look = lookOf(person, factionRgb);
        float u = size / 100f;

        // 背景：势力暗色底 + 中间一团亮色
        Color fc = new Color((factionRgb << 8) | 0xFF);
        s.setColor(c.set(fc).mul(0.32f, 0.32f, 0.32f, 1f));
        s.rect(x, y, size, size);
        s.setColor(c.set(fc).lerp(Color.WHITE, 0.15f).mul(0.62f, 0.62f, 0.62f, 1f));
        s.circle(x + 50 * u, y + 52 * u, 40 * u, 28);

        // 肩与袍
        s.setColor(look.robe);
        quad(s, x, y, u, 4, 0, 96, 0, 82, 26, 18, 26);
        s.setColor(c.set(look.robe).mul(0.72f, 0.72f, 0.72f, 1f));
        quad(s, x, y, u, 4, 0, 14, 0, 24, 24, 18, 26);
        quad(s, x, y, u, 96, 0, 86, 0, 76, 24, 82, 26);
        if (look.armor) {
            s.setColor(look.head == Head.HELM && look.headColor.r > 0.8f ? SILVER : METAL);
            s.ellipse(x + 2 * u, y + 12 * u, 26 * u, 16 * u, 18);
            s.ellipse(x + 72 * u, y + 12 * u, 26 * u, 16 * u, 18);
            s.setColor(DARK_METAL);
            s.rect(x + 35 * u, y + 0, 30 * u, 6 * u);
        } else {
            // 交领：浅色内衬压出一个 V 形
            s.setColor(c.set(look.robe).lerp(Color.WHITE, 0.72f));
            s.triangle(x + 36 * u, y + 27 * u, x + 64 * u, y + 27 * u, x + 50 * u, y + 8 * u);
            s.setColor(c.set(look.robe).mul(0.8f, 0.8f, 0.8f, 1f));
            s.triangle(x + 40 * u, y + 27 * u, x + 60 * u, y + 27 * u, x + 50 * u, y + 13 * u);
        }

        // 脖子
        s.setColor(c.set(look.skin).mul(0.82f, 0.82f, 0.82f, 1f));
        s.rect(x + 43 * u, y + 22 * u, 14 * u, 18 * u);

        // 脸：耳、脸盘
        float rx = 20f * look.faceWidth;
        s.setColor(c.set(look.skin).mul(0.92f, 0.92f, 0.92f, 1f));
        s.ellipse(x + (50 - rx - 3) * u, y + 48 * u, 7 * u, 12 * u, 12);
        s.ellipse(x + (50 + rx - 4) * u, y + 48 * u, 7 * u, 12 * u, 12);
        s.setColor(look.skin);
        s.ellipse(x + (50 - rx) * u, y + 32 * u, rx * 2 * u, 52 * u, 36);

        drawBeardBack(s, look, x, y, u, rx);
        drawFace(s, look, x, y, u, rx);
        drawBeardFront(s, look, x, y, u, rx);
        drawHead(s, look, x, y, u, rx);

        if (look.fan) {
            // 羽扇：几片白羽
            s.setColor(Color.WHITE);
            for (int i = 0; i < 5; i++) {
                float a = (-30f + i * 15f) * 0.0174533f;
                float cx = x + (82 + 10 * (float) Math.sin(a)) * u;
                float cy = y + (16 + 18 * (float) Math.cos(a)) * u;
                s.ellipse(cx - 4 * u, cy - 9 * u, 8 * u, 18 * u, 10);
            }
            s.setColor(INK);
            s.rect(x + 80 * u, y + 0, 3 * u, 12 * u);
        }
    }

    private void drawFace(ShapeRenderer s, Look look, float x, float y, float u, float rx) {
        float eyeY = 55f;
        float eyeDx = 9f * look.faceWidth;
        // 鼻梁阴影
        s.setColor(c.set(look.skin).mul(0.86f, 0.80f, 0.78f, 1f));
        s.triangle(x + 48 * u, y + (eyeY - 2) * u, x + 52 * u, y + (eyeY - 2) * u, x + 50 * u, y + 41 * u);
        // 面颊：淡淡的血色与颧骨暗部，脸才不扁
        c.set(look.skin).lerp(RED, look.skin.r < 0.6f ? 0.08f : 0.22f);
        c.a = 0.5f;
        s.setColor(c);
        s.ellipse(x + (50 - rx * 0.78f) * u, y + 41 * u, 11 * u, 7 * u, 14);
        s.ellipse(x + (50 + rx * 0.78f - 11) * u, y + 41 * u, 11 * u, 7 * u, 14);
        c.set(look.skin).mul(0.78f, 0.74f, 0.72f, 1f);
        c.a = 0.55f;
        s.setColor(c);
        s.rect(x + (50 - rx) * u + 1.5f * u, y + 46 * u, 2.2f * u, 12 * u);
        s.rect(x + (50 + rx) * u - 3.7f * u, y + 46 * u, 2.2f * u, 12 * u);
        // 鼻翼
        s.setColor(c.set(look.skin).mul(0.66f, 0.55f, 0.52f, 1f));
        s.ellipse(x + 45.5f * u, y + 41.5f * u, 4 * u, 2.6f * u, 8);
        s.ellipse(x + 50.5f * u, y + 41.5f * u, 4 * u, 2.6f * u, 8);
        // 眼睛
        for (int side = -1; side <= 1; side += 2) {
            float ex = 50 + side * eyeDx;
            if (look.eyePatch && side == -1) {
                s.setColor(INK);
                s.ellipse(x + (ex - 5.5f) * u, y + (eyeY - 4) * u, 11 * u, 8.5f * u, 12);
                s.triangle(x + (ex - 8) * u, y + (eyeY + 4) * u, x + 50 * u, y + 88 * u,
                    x + (ex + 8) * u, y + (eyeY + 4) * u);
                continue;
            }
            if (look.narrowEyes) {
                // 丹凤眼：细长上扬
                s.setColor(INK);
                s.triangle(x + (ex - 5.5f * side) * u, y + (eyeY - 1) * u,
                    x + (ex + 5.5f * side) * u, y + (eyeY + 1.6f) * u,
                    x + (ex + 5.5f * side) * u, y + (eyeY - 0.4f) * u);
                s.ellipse(x + (ex - 2.5f) * u, y + (eyeY - 1.8f) * u, 5 * u, 3.4f * u, 10);
            } else {
                s.setColor(Color.WHITE);
                s.ellipse(x + (ex - 4) * u, y + (eyeY - 2.5f) * u, 8 * u, 5.5f * u, 12);
                s.setColor(INK);
                s.circle(x + ex * u, y + (eyeY + 0.2f) * u, 2.2f * u, 10);
                s.setColor(Color.WHITE);
                s.circle(x + (ex + 0.8f) * u, y + (eyeY + 1.1f) * u, 0.7f * u, 6);
            }
        }
        // 眉：粗细随人物
        s.setColor(look.beard == Beard.NONE && look.skin.r > 0.85f ? c2.set(BLACK_HAIR).lerp(look.skin, 0.2f) : look.beardColor);
        float bt = 2.2f * look.browThick;
        for (int side = -1; side <= 1; side += 2) {
            float ex = 50 + side * eyeDx;
            float inner = ex - side * 5.5f;
            float outer = ex + side * 7f;
            float lift = look.narrowEyes ? 4f : 1.8f;
            s.triangle(x + inner * u, y + (eyeY + 6.5f) * u, x + outer * u, y + (eyeY + 6.5f + lift) * u,
                x + outer * u, y + (eyeY + 6.5f + lift - bt) * u);
            s.triangle(x + inner * u, y + (eyeY + 6.5f) * u, x + inner * u, y + (eyeY + 6.5f + bt) * u,
                x + outer * u, y + (eyeY + 6.5f + lift) * u);
        }
        // 抬头纹：年长者（须白或络腮）额上三道
        if (look.beardColor == GREY_HAIR) {
            s.setColor(c.set(look.skin).mul(0.7f, 0.62f, 0.58f, 1f));
            for (int i = 0; i < 3; i++) {
                s.rect(x + 40 * u, y + (68 + i * 3.4f) * u, 20 * u, 0.9f * u);
            }
        }
        // 嘴
        if (look.beard != Beard.LONG && look.beard != Beard.BUSHY) {
            s.setColor(c.set(look.skin).mul(0.55f, 0.38f, 0.36f, 1f));
            s.rect(x + 45 * u, y + 38 * u, 10 * u, 1.8f * u);
        }
    }

    private void drawBeardBack(ShapeRenderer s, Look look, float x, float y, float u, float rx) {
        if (look.beard == Beard.LONG) {
            // 长髯垂到胸前，盖在袍子上，先画
            s.setColor(look.beardColor);
            s.triangle(x + (50 - rx * 0.95f) * u, y + 52 * u, x + (50 + rx * 0.95f) * u, y + 52 * u,
                x + 50 * u, y + 0 * u);
            s.setColor(c.set(look.beardColor).lerp(Color.WHITE, 0.10f));
            s.triangle(x + 44 * u, y + 44 * u, x + 56 * u, y + 44 * u, x + 50 * u, y + 3 * u);
        }
    }

    private void drawBeardFront(ShapeRenderer s, Look look, float x, float y, float u, float rx) {
        s.setColor(look.beardColor);
        switch (look.beard) {
            case MUSTACHE -> {
                s.triangle(x + 50 * u, y + 44.5f * u, x + 34 * u, y + 41 * u, x + 41 * u, y + 46.5f * u);
                s.triangle(x + 50 * u, y + 44.5f * u, x + 66 * u, y + 41 * u, x + 59 * u, y + 46.5f * u);
            }
            case SHORT -> {
                s.triangle(x + (50 - rx * 0.82f) * u, y + 50 * u, x + (50 + rx * 0.82f) * u, y + 50 * u,
                    x + 50 * u, y + 29 * u);
                s.setColor(look.skin);
                s.ellipse(x + 43 * u, y + 36 * u, 14 * u, 8 * u, 12);
            }
            case GOATEE -> {
                s.triangle(x + 42 * u, y + 40 * u, x + 58 * u, y + 40 * u, x + 50 * u, y + 25 * u);
                s.triangle(x + 50 * u, y + 44.5f * u, x + 36 * u, y + 42 * u, x + 42 * u, y + 46 * u);
                s.triangle(x + 50 * u, y + 44.5f * u, x + 64 * u, y + 42 * u, x + 58 * u, y + 46 * u);
            }
            case LONG -> {
                s.triangle(x + 50 * u, y + 45 * u, x + 33 * u, y + 41 * u, x + 41 * u, y + 47.5f * u);
                s.triangle(x + 50 * u, y + 45 * u, x + 67 * u, y + 41 * u, x + 59 * u, y + 47.5f * u);
            }
            case BUSHY -> {
                // 络腮胡：沿下颌一圈
                s.ellipse(x + (50 - rx * 0.98f) * u, y + 30 * u, rx * 1.96f * u, 24 * u, 28);
                s.setColor(c.set(look.skin).mul(0.7f, 0.55f, 0.5f, 1f));
                s.ellipse(x + 44 * u, y + 38 * u, 12 * u, 5 * u, 10);
                s.setColor(look.beardColor);
                s.triangle(x + 50 * u, y + 45 * u, x + 30 * u, y + 41 * u, x + 41 * u, y + 47.5f * u);
                s.triangle(x + 50 * u, y + 45 * u, x + 70 * u, y + 41 * u, x + 59 * u, y + 47.5f * u);
            }
            default -> {
            }
        }
    }

    private void drawHead(ShapeRenderer s, Look look, float x, float y, float u, float rx) {
        switch (look.head) {
            case GUAN -> {
                // 冠：黑纱冠，前低后高，有簪与垂带
                s.setColor(look.headColor);
                s.ellipse(x + (50 - rx * 0.95f) * u, y + 70 * u, rx * 1.9f * u, 16 * u, 24);
                s.rect(x + 38 * u, y + 78 * u, 24 * u, 12 * u);
                s.setColor(c.set(look.headColor).lerp(Color.WHITE, 0.18f));
                s.rect(x + 41 * u, y + 82 * u, 18 * u, 8 * u);
                s.setColor(new Color(0.85f, 0.7f, 0.25f, 1f));
                s.rect(x + 28 * u, y + 76.5f * u, 44 * u, 2.2f * u);
                s.setColor(look.headColor);
                s.rect(x + (50 - rx - 2) * u, y + 50 * u, 3.5f * u, 20 * u);
                s.rect(x + (50 + rx - 1.5f) * u, y + 50 * u, 3.5f * u, 20 * u);
            }
            case HELM -> {
                s.setColor(look.headColor);
                s.ellipse(x + (50 - rx * 1.06f) * u, y + 66 * u, rx * 2.12f * u, 28 * u, 30);
                s.setColor(c.set(look.headColor).mul(0.7f, 0.7f, 0.7f, 1f));
                s.rect(x + (50 - rx * 1.06f) * u, y + 69 * u, rx * 2.12f * u, 4.5f * u);
                s.setColor(c.set(look.headColor).lerp(Color.WHITE, 0.4f));
                s.ellipse(x + 38 * u, y + 82 * u, 14 * u, 6 * u, 12);
                if (look.plume) {
                    s.setColor(RED);
                    s.triangle(x + 46 * u, y + 90 * u, x + 54 * u, y + 90 * u, x + 50 * u, y + 108 * u);
                    s.rect(x + 48 * u, y + 88 * u, 4 * u, 6 * u);
                }
                // 护耳
                s.setColor(c.set(look.headColor).mul(0.8f, 0.8f, 0.8f, 1f));
                s.rect(x + (50 - rx - 3) * u, y + 48 * u, 5 * u, 22 * u);
                s.rect(x + (50 + rx - 2) * u, y + 48 * u, 5 * u, 22 * u);
            }
            case SCARF -> {
                // 纶巾：软巾，顶部鼓起，脑后两条飘带
                s.setColor(look.headColor);
                s.ellipse(x + (50 - rx * 0.98f) * u, y + 68 * u, rx * 1.96f * u, 22 * u, 28);
                s.rect(x + (50 - rx * 0.98f) * u, y + 70 * u, rx * 1.96f * u, 6 * u);
                s.setColor(c.set(look.headColor).mul(0.8f, 0.8f, 0.85f, 1f));
                s.ellipse(x + 38 * u, y + 79 * u, 24 * u, 12 * u, 16);
                s.triangle(x + (50 + rx - 1) * u, y + 74 * u, x + (50 + rx + 8) * u, y + 52 * u,
                    x + (50 + rx - 3) * u, y + 56 * u);
                s.triangle(x + (50 - rx + 1) * u, y + 74 * u, x + (50 - rx - 8) * u, y + 52 * u,
                    x + (50 - rx + 3) * u, y + 56 * u);
            }
            case BAND -> {
                // 头巾：黑发束顶 + 额前布带
                s.setColor(BLACK_HAIR);
                s.ellipse(x + (50 - rx * 1.02f) * u, y + 64 * u, rx * 2.04f * u, 28 * u, 30);
                s.setColor(look.headColor);
                s.rect(x + (50 - rx * 1.0f) * u, y + 69 * u, rx * 2.0f * u, 6 * u);
                s.triangle(x + (50 + rx) * u, y + 72 * u, x + (50 + rx + 9) * u, y + 66 * u,
                    x + (50 + rx + 3) * u, y + 58 * u);
                s.setColor(BLACK_HAIR);
                s.ellipse(x + 42 * u, y + 85 * u, 16 * u, 12 * u, 14);
            }
            case CAP -> {
                s.setColor(BLACK_HAIR);
                s.ellipse(x + (50 - rx * 1.02f) * u, y + 64 * u, rx * 2.04f * u, 28 * u, 30);
                s.setColor(look.headColor);
                s.rect(x + 34 * u, y + 82 * u, 32 * u, 5 * u);
                s.rect(x + 38 * u, y + 86 * u, 24 * u, 6 * u);
            }
        }
    }

    private static void quad(ShapeRenderer s, float x, float y, float u,
        float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4) {
        s.triangle(x + x1 * u, y + y1 * u, x + x2 * u, y + y2 * u, x + x3 * u, y + y3 * u);
        s.triangle(x + x1 * u, y + y1 * u, x + x3 * u, y + y3 * u, x + x4 * u, y + y4 * u);
    }

    // ------------------------------------------------------------------ 造型表

    private static Color rgb(int hex) {
        return new Color((hex << 8) | 0xFF);
    }

    private static Look lookOf(Person p, int factionRgb) {
        Color fc = rgb(factionRgb);
        Color robe = new Color(fc).mul(0.80f, 0.80f, 0.80f, 1f);
        return switch (p.id()) {
            case "p_guanyu" -> new Look(rgb(0xC4533F), Beard.LONG, BLACK_HAIR, Head.BAND, rgb(0x2E7D4F),
                rgb(0x2E7D4F), 1.02f, 1.5f, true, false, false, false, false);
            case "p_zhangfei" -> new Look(rgb(0x4A372E), Beard.BUSHY, BLACK_HAIR, Head.BAND, rgb(0x20201F),
                rgb(0x35384A), 1.12f, 2.1f, false, false, false, false, false);
            case "p_zhugeliang" -> new Look(SKIN_FAIR, Beard.GOATEE, BLACK_HAIR, Head.SCARF, rgb(0xE8ECEF),
                rgb(0x9FB2BE), 0.88f, 0.8f, false, true, false, false, false);
            case "p_zhaoyun" -> new Look(SKIN_FAIR, Beard.NONE, BLACK_HAIR, Head.HELM, SILVER,
                rgb(0xEDEEEF), 0.94f, 1.0f, false, false, false, true, true);
            case "p_machao" -> new Look(SKIN_FAIR, Beard.NONE, BLACK_HAIR, Head.HELM, SILVER,
                rgb(0xE6E6E0), 0.96f, 1.1f, false, false, false, true, true);
            case "p_xiahoudun" -> new Look(SKIN_MID, Beard.SHORT, BLACK_HAIR, Head.HELM, DARK_METAL,
                new Color(fc).mul(0.7f, 0.7f, 0.7f, 1f), 1.05f, 1.7f, false, false, true, false, true);
            case "p_xuchu" -> new Look(SKIN_TAN, Beard.BUSHY, BLACK_HAIR, Head.CAP, rgb(0x3A3A3A),
                rgb(0x55402F), 1.14f, 1.9f, false, false, false, false, false);
            case "p_zhangliao" -> new Look(SKIN_MID, Beard.SHORT, BLACK_HAIR, Head.HELM, METAL,
                new Color(fc).mul(0.75f, 0.75f, 0.75f, 1f), 1.0f, 1.3f, false, false, false, true, true);
            case "p_xunyu" -> new Look(SKIN_FAIR, Beard.GOATEE, BLACK_HAIR, Head.GUAN, rgb(0x1E2338),
                rgb(0x4B6BA8), 0.9f, 0.8f, true, false, false, false, false);
            case "p_zhouyu" -> new Look(SKIN_FAIR, Beard.MUSTACHE, BLACK_HAIR, Head.GUAN, rgb(0x3A1D1D),
                rgb(0xB5482F), 0.92f, 0.9f, false, false, false, false, false);
            case "p_lusu" -> new Look(SKIN_MID, Beard.SHORT, BLACK_HAIR, Head.GUAN, rgb(0x22302A),
                rgb(0x7A4B2E), 1.08f, 1.0f, false, false, false, false, false);
            case "p_huanggai" -> new Look(SKIN_TAN, Beard.LONG, GREY_HAIR, Head.HELM, DARK_METAL,
                new Color(fc).mul(0.65f, 0.65f, 0.65f, 1f), 1.04f, 1.5f, false, false, false, false, true);
            case "p_ganning" -> new Look(SKIN_TAN, Beard.MUSTACHE, BLACK_HAIR, Head.BAND, rgb(0xC0392B),
                rgb(0x2D4F63), 1.0f, 1.5f, false, false, false, false, false);
            case "p_taishici" -> new Look(SKIN_MID, Beard.MUSTACHE, BLACK_HAIR, Head.HELM, METAL,
                new Color(fc).mul(0.7f, 0.7f, 0.7f, 1f), 0.98f, 1.3f, false, false, false, true, true);
            case "p_lvmeng" -> new Look(SKIN_MID, Beard.MUSTACHE, BLACK_HAIR, Head.HELM, DARK_METAL,
                robe, 0.98f, 1.2f, false, false, false, false, true);
            case "p_luxun" -> new Look(SKIN_FAIR, Beard.NONE, BLACK_HAIR, Head.SCARF, rgb(0x3E5C76),
                rgb(0x5B7C99), 0.9f, 0.8f, false, false, false, false, false);
            case "p_mizhu" -> new Look(SKIN_FAIR, Beard.SHORT, BLACK_HAIR, Head.GUAN, rgb(0x6E3B1F),
                rgb(0xA9772F), 1.1f, 0.9f, false, false, false, false, false);
            case "p_caoren" -> new Look(SKIN_MID, Beard.MUSTACHE, BLACK_HAIR, Head.HELM, METAL,
                new Color(fc).mul(0.7f, 0.7f, 0.7f, 1f), 1.02f, 1.4f, false, false, false, true, true);
            case "p_yujin" -> new Look(SKIN_MID, Beard.SHORT, BLACK_HAIR, Head.HELM, DARK_METAL,
                new Color(fc).mul(0.7f, 0.7f, 0.7f, 1f), 1.0f, 1.3f, false, false, false, false, true);
            case "p_manchong" -> new Look(SKIN_FAIR, Beard.GOATEE, BLACK_HAIR, Head.GUAN, rgb(0x24283B),
                robe, 0.92f, 0.9f, false, false, false, false, false);
            default -> generic(p, fc, robe);
        };
    }

    /** 无专门造型的武将：按能力与 id 哈希在冠、盔、巾和胡须里取一个组合。 */
    private static Look generic(Person p, Color fc, Color robe) {
        Stats5 st = p.stats();
        int h = Math.abs(p.id().hashCode());
        Color skin = switch (h % 3) {
            case 0 -> SKIN_FAIR;
            case 1 -> SKIN_MID;
            default -> SKIN_TAN;
        };
        boolean warrior = st.war() + st.lead() >= st.intel() + st.pol();
        Head head = warrior ? ((h / 3) % 3 == 0 ? Head.CAP : Head.HELM) : ((h / 3) % 2 == 0 ? Head.GUAN : Head.SCARF);
        Color headColor = switch (head) {
            case HELM -> (h / 9) % 2 == 0 ? METAL : DARK_METAL;
            case SCARF -> rgb(0xDCE3E8);
            case GUAN -> rgb(0x252A3A);
            default -> rgb(0x3A3A3A);
        };
        Beard beard = switch ((h / 5) % 6) {
            case 0 -> Beard.NONE;
            case 1 -> Beard.MUSTACHE;
            case 2 -> Beard.SHORT;
            case 3 -> Beard.GOATEE;
            case 4 -> Beard.LONG;
            default -> warrior ? Beard.BUSHY : Beard.SHORT;
        };
        float width = 0.92f + (h % 7) * 0.03f;
        boolean armor = head == Head.HELM;
        Color r = armor ? new Color(fc).mul(0.7f, 0.7f, 0.7f, 1f) : robe;
        return new Look(skin, beard, BLACK_HAIR, head, headColor, r, width, 1.0f + (warrior ? 0.4f : 0f),
            false, false, false, head == Head.HELM && (h % 4 == 0), armor);
    }
}
