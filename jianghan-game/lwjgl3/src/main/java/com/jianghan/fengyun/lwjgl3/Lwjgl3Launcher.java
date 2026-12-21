package com.jianghan.fengyun.lwjgl3;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.jianghan.fengyun.core.JianghanGame;
import com.jianghan.fengyun.core.Settings;

/** Windows 桌面启动入口。 */
public final class Lwjgl3Launcher {

    private Lwjgl3Launcher() {
    }

    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("江汉风云");
        // 默认全屏（设计书 15.1）；上次在环境设置里选了窗口就沿用窗口
        if (System.getProperty("jianghan.demo") == null && Settings.load().fullscreen) {
            config.setFullscreenMode(Lwjgl3ApplicationConfiguration.getDisplayMode());
        } else {
            config.setWindowedMode(1280, 720);
        }
        config.setResizable(true);
        config.useVsync(true);
        config.setForegroundFPS(120);
        config.setBackBufferConfig(8, 8, 8, 8, 24, 0, 4);
        new Lwjgl3Application(new JianghanGame(), config);
    }
}
