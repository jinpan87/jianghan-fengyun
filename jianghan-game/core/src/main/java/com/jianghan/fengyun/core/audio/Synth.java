package com.jianghan.fengyun.core.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 程序合成的两首背景音乐（设计书 13）。纯 Java、不依赖 libGDX，方便在后台线程里一个采样一个采样地取。
 *
 * <p>内政曲：D 宫五声（D E F# A B），约 68 BPM，古筝式拨弦琶音 + 竹笛旋律 + 低音长鸣，带一点回声；
 * 战斗曲：D 羽五声（D F G A C），约 120 BPM，战鼓、镲、弦乐持续低音与短促的主旋律。
 * 两首都以八分音符为最小格，循环播放。
 */
public final class Synth {

    public static final int RATE = 44_100;
    private static final double TWO_PI = Math.PI * 2.0;
    /** D4 的 MIDI 音号。 */
    private static final int D4 = 62;

    private Synth() {
    }

    /** 一条音轨：每次调用 next() 给出下一个采样（约 −1..1）。 */
    public interface Track {
        float next();

        /** 回到开头。 */
        void reset();
    }

    private static double hz(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
    }

    // ------------------------------------------------------------------ 声部

    private abstract static class Voice {
        abstract float next();

        abstract boolean done();
    }

    /** 拨弦：几个泛音各自衰减，音头很短。 */
    private static final class Pluck extends Voice {
        private final double f;
        private final float amp;
        private final float decay;
        private double t;
        private double ph;

        Pluck(double f, float amp, float decay) {
            this.f = f;
            this.amp = amp;
            this.decay = decay;
        }

        @Override
        float next() {
            double dt = 1.0 / RATE;
            ph += TWO_PI * f * dt;
            float env = (float) Math.min(1.0, t / 0.004) * (float) Math.exp(-t / decay);
            float h2 = (float) Math.exp(-t * 3.0);
            float h3 = (float) Math.exp(-t * 6.0);
            float s = (float) (Math.sin(ph) + 0.45 * h2 * Math.sin(2 * ph) + 0.22 * h3 * Math.sin(3 * ph));
            t += dt;
            return s * env * amp;
        }

        @Override
        boolean done() {
            return t > decay * 6.0;
        }
    }

    /** 竹笛：带颤音的正弦加一点气声。 */
    private static final class Flute extends Voice {
        private final double f;
        private final float amp;
        private final double len;
        private final Random rnd;
        private double t;
        private double ph;
        private float breath;

        Flute(double f, double lenSec, float amp, Random rnd) {
            this.f = f;
            this.len = lenSec;
            this.amp = amp;
            this.rnd = rnd;
        }

        @Override
        float next() {
            double dt = 1.0 / RATE;
            double vib = 1.0 + 0.006 * Math.min(1.0, t / 0.4) * Math.sin(TWO_PI * 5.2 * t);
            ph += TWO_PI * f * vib * dt;
            float a = (float) Math.min(1.0, t / 0.09);
            float r = (float) Math.min(1.0, Math.max(0.0, (len + 0.25 - t) / 0.25));
            breath += 0.08f * ((rnd.nextFloat() * 2f - 1f) - breath);
            float s = (float) (Math.sin(ph) + 0.18 * Math.sin(2 * ph) + 0.06 * Math.sin(3 * ph)) + breath * 0.35f;
            t += dt;
            return s * a * r * amp;
        }

        @Override
        boolean done() {
            return t > len + 0.25;
        }
    }

    /** 低音长鸣：两个正弦，幅度缓缓起伏。 */
    private static final class Drone extends Voice {
        private final double f;
        private final float amp;
        private final double len;
        private double t;

        Drone(double f, double lenSec, float amp) {
            this.f = f;
            this.len = lenSec;
            this.amp = amp;
        }

        @Override
        float next() {
            double dt = 1.0 / RATE;
            float a = (float) Math.min(1.0, t / 1.2);
            float r = (float) Math.min(1.0, Math.max(0.0, (len + 1.2 - t) / 1.2));
            float s = (float) (Math.sin(TWO_PI * f * t) + 0.5 * Math.sin(TWO_PI * f * 1.5 * t + 0.4));
            float lfo = 0.8f + 0.2f * (float) Math.sin(TWO_PI * 0.13 * t);
            t += dt;
            return s * a * r * lfo * amp;
        }

        @Override
        boolean done() {
            return t > len + 1.2;
        }
    }

    /** 战鼓：正弦音高快速下滑，加一点噪声音头。 */
    private static final class Drum extends Voice {
        private final double f0;
        private final double f1;
        private final float amp;
        private final float decay;
        private final Random rnd;
        private double t;
        private double ph;

        Drum(double f0, double f1, float decay, float amp, Random rnd) {
            this.f0 = f0;
            this.f1 = f1;
            this.decay = decay;
            this.amp = amp;
            this.rnd = rnd;
        }

        @Override
        float next() {
            double dt = 1.0 / RATE;
            double f = f1 + (f0 - f1) * Math.exp(-t * 28.0);
            ph += TWO_PI * f * dt;
            float env = (float) Math.exp(-t / decay);
            float click = (rnd.nextFloat() * 2f - 1f) * (float) Math.exp(-t * 90.0) * 0.5f;
            t += dt;
            return ((float) Math.sin(ph) + click) * env * amp;
        }

        @Override
        boolean done() {
            return t > decay * 7.0;
        }
    }

    /** 镲：高通噪声。 */
    private static final class Cymbal extends Voice {
        private final float amp;
        private final float decay;
        private final Random rnd;
        private double t;
        private float prev;
        private float prev2;

        Cymbal(float decay, float amp, Random rnd) {
            this.decay = decay;
            this.amp = amp;
            this.rnd = rnd;
        }

        @Override
        float next() {
            float n = rnd.nextFloat() * 2f - 1f;
            float hp = n - prev;
            float hp2 = hp - prev2;
            prev2 = hp;
            prev = n;
            float env = (float) Math.exp(-t / decay);
            t += 1.0 / RATE;
            return hp2 * 0.5f * env * amp;
        }

        @Override
        boolean done() {
            return t > decay * 7.0;
        }
    }

    /** 弦乐/号角：两路略失谐的锯齿波，一阶低通，起落都较慢。 */
    private static final class Saw extends Voice {
        private final double f;
        private final float amp;
        private final double len;
        private final float cut;
        private final double attack;
        private double t;
        private double p1;
        private double p2;
        private float lp;

        Saw(double f, double lenSec, float amp, float cut, double attack) {
            this.f = f;
            this.len = lenSec;
            this.amp = amp;
            this.cut = cut;
            this.attack = attack;
        }

        @Override
        float next() {
            double dt = 1.0 / RATE;
            p1 += f * dt;
            p2 += f * 1.006 * dt;
            p1 -= Math.floor(p1);
            p2 -= Math.floor(p2);
            float s = (float) ((p1 * 2 - 1) + (p2 * 2 - 1)) * 0.5f;
            lp += cut * (s - lp);
            float a = (float) Math.min(1.0, t / attack);
            float r = (float) Math.min(1.0, Math.max(0.0, (len + 0.12 - t) / 0.12));
            t += dt;
            return lp * a * r * amp;
        }

        @Override
        boolean done() {
            return t > len + 0.12;
        }
    }

    // ------------------------------------------------------------------ 序列器

    private static final class Sequencer implements Track {
        private final int steps;
        private final double samplesPerStep;
        private final List<Runnable>[] events;
        private final List<Voice> voices = new ArrayList<>();
        private final float[] echo;
        private final float echoFeedback;
        private final float echoMix;
        private final float gain;
        private int echoPos;
        private double pos;
        private double nextStep;
        private int step;

        @SuppressWarnings("unchecked")
        Sequencer(int steps, double bpm, int echoMs, float echoFeedback, float echoMix, float gain) {
            this.steps = steps;
            this.samplesPerStep = RATE * 60.0 / bpm / 2.0;   // 一格 = 半拍（八分音符）
            this.events = new List[steps];
            for (int i = 0; i < steps; i++) {
                events[i] = new ArrayList<>();
            }
            this.echo = new float[Math.max(1, RATE * echoMs / 1000)];
            this.echoFeedback = echoFeedback;
            this.echoMix = echoMix;
            this.gain = gain;
        }

        void at(int stepIndex, Runnable r) {
            events[stepIndex % steps].add(r);
        }

        void add(Voice v) {
            voices.add(v);
        }

        @Override
        public float next() {
            if (pos >= nextStep) {
                for (Runnable r : events[step]) {
                    r.run();
                }
                step = (step + 1) % steps;
                nextStep += samplesPerStep;
            }
            pos += 1.0;
            float sum = 0f;
            for (int i = voices.size() - 1; i >= 0; i--) {
                Voice v = voices.get(i);
                sum += v.next();
                if (v.done()) {
                    voices.set(i, voices.get(voices.size() - 1));
                    voices.remove(voices.size() - 1);
                }
            }
            float wet = echo[echoPos];
            echo[echoPos] = sum + wet * echoFeedback;
            echoPos = (echoPos + 1) % echo.length;
            float out = (sum + wet * echoMix) * gain;
            return out / (1f + Math.abs(out) * 0.7f);
        }

        @Override
        public void reset() {
            voices.clear();
            java.util.Arrays.fill(echo, 0f);
            pos = 0;
            nextStep = 0;
            step = 0;
        }
    }

    // ------------------------------------------------------------------ 内政曲

    /** 内政曲，8 小节 32 拍，68 BPM，约 28 秒一圈。 */
    public static Track domestic() {
        Random rnd = new Random(208);
        Sequencer q = new Sequencer(64, 68.0, 340, 0.38f, 0.32f, 0.9f);

        // 琶音：每小节 8 个八分音符，根音依次 D、B、A、D（均落在 D 宫五声内），后一半换成更高的八度
        int[] roots = {0, -3, -5, 0, -5, -3, -5, 0};
        int[] arp = {0, 7, 12, 7, 0, 7, 12, 7};
        for (int bar = 0; bar < 8; bar++) {
            for (int i = 0; i < 8; i++) {
                int semis = roots[bar] + arp[i] - 12 + (bar >= 4 && i % 2 == 1 ? 12 : 0);
                // 每 8 次里有 1 次抽掉，留出气口
                if (bar % 2 == 1 && i == 5) {
                    continue;
                }
                double f = hz(D4 + semis);
                float amp = i == 0 ? 0.20f : 0.14f;
                q.at(bar * 8 + i, () -> q.add(new Pluck(f, amp, 0.9f)));
            }
            double drone = hz(D4 + roots[bar] - 24);
            q.at(bar * 8, () -> q.add(new Drone(drone, 4 * 60.0 / 68.0, 0.12f)));
        }

        // 竹笛旋律：(距 D4 的半音数, 格数)，格 = 八分音符，两句各 32 格，不留休止
        int[][] flute = {
            {7, 3}, {9, 1}, {12, 4}, {9, 2}, {7, 2}, {4, 4}, {7, 3}, {4, 1}, {2, 4}, {0, 8},
            {4, 2}, {7, 2}, {9, 3}, {12, 1}, {14, 4}, {12, 2}, {9, 2}, {7, 3}, {9, 1}, {7, 2}, {4, 2}, {2, 2}, {0, 6},
        };
        int pos = 0;
        for (int[] n : flute) {
            double f = hz(D4 + n[0]);   // A4 上下
            double lenSec = n[1] * 0.5 * 60.0 / 68.0 * 0.96;
            float amp = 0.18f;
            q.at(pos, () -> q.add(new Flute(f, lenSec, amp, rnd)));
            pos += n[1];
            if (pos >= 64) {
                break;
            }
        }
        return q;
    }

    // ------------------------------------------------------------------ 战斗曲

    /** 战斗曲，8 小节 32 拍，120 BPM，约 16 秒一圈。 */
    public static Track battle() {
        Random rnd = new Random(1949);
        Sequencer q = new Sequencer(64, 120.0, 140, 0.30f, 0.20f, 0.95f);

        for (int bar = 0; bar < 8; bar++) {
            int base = bar * 8;
            // 鼓：一、三拍重击，二、四拍半重，每两小节最后一拍加密
            q.at(base, () -> q.add(new Drum(150, 48, 0.28f, 0.75f, rnd)));
            q.at(base + 2, () -> q.add(new Drum(130, 52, 0.20f, 0.45f, rnd)));
            q.at(base + 4, () -> q.add(new Drum(150, 48, 0.28f, 0.70f, rnd)));
            q.at(base + 6, () -> q.add(new Drum(130, 52, 0.20f, 0.45f, rnd)));
            q.at(base + 7, () -> q.add(new Drum(110, 58, 0.16f, 0.35f, rnd)));
            if (bar % 2 == 1) {
                q.at(base + 3, () -> q.add(new Drum(120, 55, 0.15f, 0.30f, rnd)));
                q.at(base + 5, () -> q.add(new Drum(120, 55, 0.15f, 0.30f, rnd)));
            }
            // 镲：每个八分音符一点；每四小节开头一记长镲
            for (int i = 0; i < 8; i++) {
                float a = i % 2 == 0 ? 0.05f : 0.08f;
                q.at(base + i, () -> q.add(new Cymbal(0.05f, a, rnd)));
            }
            if (bar % 4 == 0) {
                q.at(base, () -> q.add(new Cymbal(0.55f, 0.16f, rnd)));
            }
        }

        // 低音：D 羽五声（D F G A C），八分音符脉冲
        int[] roots = {0, 0, 3, 5, 0, 0, 7 - 12, 5};
        for (int bar = 0; bar < 8; bar++) {
            for (int i = 0; i < 8; i++) {
                double f = hz(D4 + roots[bar] - 24);
                boolean accent = i % 4 == 0;
                q.at(bar * 8 + i, () -> q.add(new Saw(f, 0.2, accent ? 0.30f : 0.20f, 0.05f, 0.012)));
            }
        }

        // 弦乐长音垫：每小节一个和音（根音加纯五度）
        for (int bar = 0; bar < 8; bar++) {
            double f1 = hz(D4 + roots[bar] - 12);
            double f2 = hz(D4 + roots[bar] - 5);
            q.at(bar * 8, () -> {
                q.add(new Saw(f1, 4.0 * 0.5, 0.11f, 0.12f, 0.12));
                q.add(new Saw(f2, 4.0 * 0.5, 0.08f, 0.12f, 0.12));
            });
        }

        // 主旋律（号角）：(半音数, 格数)，格 = 八分音符；0 表示 D4，3 = F4，5 = G4，7 = A4，10 = C5
        int[][] lead = {
            {7, 2}, {7, 1}, {10, 1}, {12, 4}, {10, 2}, {7, 2}, {5, 4}, {3, 2}, {5, 2},
            {7, 2}, {7, 1}, {10, 1}, {12, 2}, {15, 2}, {12, 2}, {10, 2}, {7, 4},
            {10, 2}, {12, 2}, {15, 2}, {17, 2}, {15, 4}, {12, 2}, {10, 2},
            {7, 2}, {10, 2}, {7, 2}, {5, 2}, {3, 4}, {0, 4},
        };
        int pos = 0;
        for (int[] n : lead) {
            double f = hz(D4 + n[0]);
            double lenSec = n[1] * 0.5 * 60.0 / 120.0 * 0.92;
            q.at(pos, () -> q.add(new Saw(f, lenSec, 0.16f, 0.18f, 0.02)));
            pos += n[1];
            if (pos >= 64) {
                break;
            }
        }
        return q;
    }
}
