package com.jianghan.fengyun.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 环境设置（设计书 15.3）：存在用户目录的 {@code .jianghan-fengyun/settings.properties}。
 * 读不到或值非法时用默认值；设置只影响显示、音频与操作手感，不参与结算。
 */
public final class Settings {

    /** 部队情报显示档位。 */
    public enum ArmyInfo {
        FULL("详细"), BRIEF("简略"), HIDDEN("隐藏");

        private final String label;

        ArmyInfo(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public ArmyInfo next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public boolean fullscreen = true;
    public boolean musicOn = true;
    public int musicVolume = 60;
    public ArmyInfo armyInfo = ArmyInfo.FULL;
    public boolean showGrid;
    public boolean showHexTypes;
    public boolean edgeScroll = true;
    public int battleSpeed = 1;

    private final Path file;

    public Settings() {
        this(defaultFile());
    }

    Settings(Path file) {
        this.file = file;
    }

    private static Path defaultFile() {
        return Path.of(System.getProperty("user.home", "."), ".jianghan-fengyun", "settings.properties");
    }

    /** 读取设置；文件不存在或有坏值时保留默认。 */
    public static Settings load() {
        return load(defaultFile());
    }

    static Settings load(Path file) {
        Settings s = new Settings(file);
        if (!Files.isRegularFile(file)) {
            return s;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        } catch (IOException | RuntimeException e) {
            return s;
        }
        s.fullscreen = bool(p, "fullscreen", s.fullscreen);
        s.musicOn = bool(p, "musicOn", s.musicOn);
        s.musicVolume = clamp(integer(p, "musicVolume", s.musicVolume), 0, 100) / 10 * 10;
        s.showGrid = bool(p, "showGrid", s.showGrid);
        s.showHexTypes = bool(p, "showHexTypes", s.showHexTypes);
        s.edgeScroll = bool(p, "edgeScroll", s.edgeScroll);
        int speed = integer(p, "battleSpeed", s.battleSpeed);
        s.battleSpeed = speed == 2 || speed == 4 ? speed : 1;
        try {
            s.armyInfo = ArmyInfo.valueOf(p.getProperty("armyInfo", s.armyInfo.name()));
        } catch (IllegalArgumentException e) {
            // 保留默认
        }
        return s;
    }

    /** 写入设置；写不进去时静默忽略（设置不是关键数据）。 */
    public void save() {
        Properties p = new Properties();
        p.setProperty("fullscreen", String.valueOf(fullscreen));
        p.setProperty("musicOn", String.valueOf(musicOn));
        p.setProperty("musicVolume", String.valueOf(musicVolume));
        p.setProperty("armyInfo", armyInfo.name());
        p.setProperty("showGrid", String.valueOf(showGrid));
        p.setProperty("showHexTypes", String.valueOf(showHexTypes));
        p.setProperty("edgeScroll", String.valueOf(edgeScroll));
        p.setProperty("battleSpeed", String.valueOf(battleSpeed));
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                p.store(out, "江汉风云 环境设置");
            }
        } catch (IOException | RuntimeException e) {
            // 忽略
        }
    }

    private static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : "true".equalsIgnoreCase(v.trim()) || (!"false".equalsIgnoreCase(v.trim()) && def);
    }

    private static int integer(Properties p, String key, int def) {
        try {
            return Integer.parseInt(p.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
