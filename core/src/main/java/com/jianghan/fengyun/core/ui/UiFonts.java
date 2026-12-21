package com.jianghan.fengyun.core.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;

import java.io.File;

/**
 * 中文字体。libGDX 自带字体没有汉字，所以用 FreeType 从 TTF 现场生成，字形按需增量生成。
 * <p>
 * 开发期先找系统自带的中文字体；正式打包前应在 core/src/main/resources/fonts 放一份可商用的开源字体
 * （如思源黑体），并优先使用它。
 */
public final class UiFonts implements AutoCloseable {

    private static final String BUNDLED = "fonts/ui.ttf";

    private static final String[] SYSTEM_CANDIDATES = {
        "C:/Windows/Fonts/msyh.ttc",
        "C:/Windows/Fonts/msyh.ttf",
        "C:/Windows/Fonts/simhei.ttf",
        "C:/Windows/Fonts/simsun.ttc",
        "/System/Library/Fonts/PingFang.ttc",
        "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc"
    };

    private final FreeTypeFontGenerator generator;
    private final BitmapFont title;
    private final BitmapFont body;
    private final BitmapFont label;
    private final BitmapFont mark;

    public UiFonts() {
        FileHandle file = locate();
        generator = new FreeTypeFontGenerator(file);
        title = make(22, false);
        body = make(16, false);
        label = make(15, true);
        mark = make(14, false);
        mark.getData().markupEnabled = false;
    }

    private static FileHandle locate() {
        FileHandle bundled = Gdx.files.internal(BUNDLED);
        if (bundled.exists()) {
            return bundled;
        }
        for (String path : SYSTEM_CANDIDATES) {
            if (new File(path).isFile()) {
                return Gdx.files.absolute(path);
            }
        }
        throw new IllegalStateException(
            "找不到可用的中文字体。请把字体文件放到 core/src/main/resources/fonts/ui.ttf。");
    }

    private BitmapFont make(int size, boolean outline) {
        FreeTypeFontParameter p = new FreeTypeFontParameter();
        p.size = size;
        p.incremental = true;
        p.color = Color.WHITE;
        p.minFilter = Texture.TextureFilter.Linear;
        p.magFilter = Texture.TextureFilter.Linear;
        if (outline) {
            p.borderWidth = 1.5f;
            p.borderColor = new Color(0f, 0f, 0f, 0.85f);
        }
        return generator.generateFont(p);
    }

    /** 标题字号 22。 */
    public BitmapFont title() {
        return title;
    }

    /** 正文字号 16。 */
    public BitmapFont body() {
        return body;
    }

    /** 地图标签：带描边，字号 15。 */
    public BitmapFont label() {
        return label;
    }

    /** 六边格地形记号：字号 14，无描边（描边会盖住小字），靠浅色字与阴影保证可读。 */
    public BitmapFont mark() {
        return mark;
    }

    @Override
    public void close() {
        mark.dispose();
        title.dispose();
        body.dispose();
        label.dispose();
        generator.dispose();
    }
}
