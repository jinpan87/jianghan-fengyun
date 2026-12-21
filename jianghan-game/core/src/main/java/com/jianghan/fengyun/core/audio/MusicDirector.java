package com.jianghan.fengyun.core.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.AudioDevice;

/**
 * 背景音乐导演：后台线程不断把 {@link Synth} 的采样写进音频设备，
 * 内政阶段放内政曲，战斗执行阶段放战斗曲，切换时约 2 秒淡入淡出。
 * 音频设备打不开（没有声卡、被占用等）时静默，不影响游戏。
 */
public final class MusicDirector implements AutoCloseable {

    /** 曲目。 */
    public enum Mood { DOMESTIC, BATTLE }

    private static final float CROSSFADE_SECONDS = 2f;
    private static final int BLOCK = 1024;

    private volatile Mood mood = Mood.DOMESTIC;
    private volatile float volume = 0.6f;
    private volatile boolean muted;
    private volatile boolean running;
    private Thread thread;
    private AudioDevice device;

    /** 启动播放线程；失败则保持静默。 */
    public void start() {
        try {
            device = Gdx.audio.newAudioDevice(Synth.RATE, true);
        } catch (Throwable e) {
            System.err.println("背景音乐已关闭：音频设备不可用（" + e.getMessage() + "）");
            device = null;
            return;
        }
        running = true;
        thread = new Thread(this::loop, "bgm");
        thread.setDaemon(true);
        thread.start();
    }

    public void setMood(Mood mood) {
        this.mood = mood;
    }

    public Mood mood() {
        return mood;
    }

    public boolean muted() {
        return muted;
    }

    public void toggleMute() {
        muted = !muted;
    }

    /** 音量百分比（0–100，步进 10）。 */
    public int volumePercent() {
        return Math.round(volume * 100f);
    }

    public void setMuted(boolean on) {
        muted = on;
    }

    /** 直接设定音量百分比（0–100）。 */
    public void setVolumePercent(int percent) {
        volume = Math.max(0, Math.min(100, percent)) / 100f;
    }

    public void changeVolume(int deltaPercent) {
        int p = Math.max(0, Math.min(100, volumePercent() + deltaPercent));
        volume = p / 100f;
        if (p > 0) {
            muted = false;
        }
    }

    public boolean available() {
        return device != null;
    }

    private void loop() {
        Synth.Track domestic = Synth.domestic();
        Synth.Track battle = Synth.battle();
        short[] buf = new short[BLOCK];
        float mix = mood == Mood.BATTLE ? 1f : 0f;        // 0 = 全内政曲，1 = 全战斗曲
        float gain = 0f;
        boolean battleFresh = true;
        float mixStep = 1f / (CROSSFADE_SECONDS * Synth.RATE);
        float gainStep = 1f / (0.4f * Synth.RATE);
        try {
            while (running) {
                for (int i = 0; i < BLOCK; i++) {
                    float target = mood == Mood.BATTLE ? 1f : 0f;
                    if (mix < target) {
                        mix = Math.min(target, mix + mixStep);
                    } else if (mix > target) {
                        mix = Math.max(target, mix - mixStep);
                    }
                    float gTarget = muted ? 0f : volume;
                    if (gain < gTarget) {
                        gain = Math.min(gTarget, gain + gainStep);
                    } else if (gain > gTarget) {
                        gain = Math.max(gTarget, gain - gainStep);
                    }
                    float s = 0f;
                    if (mix < 1f) {
                        s += domestic.next() * (float) Math.cos(mix * Math.PI / 2);
                    }
                    if (mix > 0f) {
                        s += battle.next() * (float) Math.sin(mix * Math.PI / 2);
                        battleFresh = false;
                    } else if (!battleFresh) {
                        battle.reset();      // 完全退出战斗曲后，下次从头起鼓
                        battleFresh = true;
                    }
                    buf[i] = (short) Math.max(-32767, Math.min(32767, Math.round(s * gain * 30000f)));
                }
                device.writeSamples(buf, 0, BLOCK);
            }
        } catch (Throwable e) {
            System.err.println("背景音乐线程结束：" + e);
        }
    }

    @Override
    public void close() {
        running = false;
        if (thread != null) {
            try {
                thread.join(800);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (device != null) {
            try {
                device.dispose();
            } catch (Throwable ignored) {
                // 退出时的清理失败不用管
            }
            device = null;
        }
    }
}
