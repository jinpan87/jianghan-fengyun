package com.jianghan.fengyun.core.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.AudioDevice;
import java.util.Random;

/**
 * 战事演出用的合成短音与战场底噪（设计书 44）。不依赖外部音频文件。
 * 静音或跳过演出时立即停播。
 */
public final class BattleSfx implements AutoCloseable {

    private static final int RATE = Synth.RATE;

    private final MusicDirector music;
    private final Random rng = new Random(7);
    private volatile boolean closed;
    private volatile int generation;
    private volatile boolean bed;
    private Thread bedThread;
    private AudioDevice device;

    public BattleSfx(MusicDirector music) {
        this.music = music;
        try {
            device = Gdx.audio.newAudioDevice(RATE, true);
        } catch (Throwable e) {
            device = null;
        }
        bedThread = new Thread(this::bedLoop, "battle-bed");
        bedThread.setDaemon(true);
        bedThread.start();
    }

    public void setBed(boolean on) {
        bed = on && device != null && !muted();
    }

    public void clash() {
        play(mix(noise(0.09f, 0.55f), tone(420, 0.07f, 0.35f)));
    }

    public void siege() {
        play(mix(tone(90, 0.16f, 0.55f), noise(0.12f, 0.28f)));
    }

    public void rout() {
        play(mix(noise(0.22f, 0.4f), tone(180, 0.18f, 0.22f)));
    }

    public void shout() {
        play(mix(tone(210, 0.14f, 0.4f), tone(320, 0.10f, 0.22f)));
    }

    /** 跳过本旬演出时丢掉尚未播完的短音。 */
    public void hush() {
        generation++;
    }

    private boolean muted() {
        return music != null && music.muted();
    }

    private void play(short[] samples) {
        if (device == null || muted() || closed || samples.length == 0) {
            return;
        }
        int gen = generation;
        Thread t = new Thread(() -> {
            try {
                if (gen == generation && !closed && !muted()) {
                    device.writeSamples(samples, 0, samples.length);
                }
            } catch (Throwable ignored) {
                // 设备中途关闭时不再报错
            }
        }, "battle-sfx");
        t.setDaemon(true);
        t.start();
    }

    private void bedLoop() {
        short[] block = new short[1024];
        double phase = 0;
        try {
            while (!closed) {
                if (!bed || device == null || muted()) {
                    Thread.sleep(40);
                    continue;
                }
                for (int i = 0; i < block.length; i++) {
                    phase += 1.0 / RATE;
                    double drum = Math.sin(phase * 2 * Math.PI * 62) * Math.exp(-((phase * 2.4) % 1.0) * 8);
                    double scrape = (rng.nextDouble() * 2 - 1) * 0.04;
                    float s = (float) (drum * 0.07 + scrape);
                    block[i] = (short) Math.max(-32767, Math.min(32767, Math.round(s * 22000)));
                }
                device.writeSamples(block, 0, block.length);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable ignored) {
            // 底噪线程随设备关闭结束
        }
    }

    private short[] tone(double hz, float seconds, float amp) {
        int n = Math.max(1, Math.round(seconds * RATE));
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float env = (1f - i / (float) n) * amp;
            double s = Math.sin(2 * Math.PI * hz * i / RATE) * env;
            out[i] = (short) Math.round(s * 28000);
        }
        return out;
    }

    private short[] noise(float seconds, float amp) {
        int n = Math.max(1, Math.round(seconds * RATE));
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float env = (1f - i / (float) n) * amp;
            out[i] = (short) Math.round((rng.nextDouble() * 2 - 1) * env * 24000);
        }
        return out;
    }

    private static short[] mix(short[] a, short[] b) {
        int n = Math.max(a.length, b.length);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            int s = (i < a.length ? a[i] : 0) + (i < b.length ? b[i] : 0);
            out[i] = (short) Math.max(-32767, Math.min(32767, s));
        }
        return out;
    }

    @Override
    public void close() {
        closed = true;
        bed = false;
        generation++;
        if (bedThread != null) {
            bedThread.interrupt();
        }
        if (device != null) {
            try {
                device.dispose();
            } catch (Throwable ignored) {
                // 退出时忽略
            }
            device = null;
        }
    }
}
