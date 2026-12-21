package com.jianghan.fengyun.sim.world;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 真实河流折线（来自 Natural Earth，经 {@code tools/bake_china_terrain.py} 裁剪到全国范围）。
 * rank 1 最大（长江、黄河），数字越大河越小。
 */
public final class RiverData {

    /** 一条河的一段折线，points 为 {经度, 纬度}。 */
    public record River(int rank, String name, double[][] points) {
    }

    private static final String RESOURCE = "/map/china_rivers.txt";
    private static volatile List<River> cached;

    private RiverData() {
    }

    public static List<River> china() {
        List<River> r = cached;
        if (r == null) {
            synchronized (RiverData.class) {
                r = cached;
                if (r == null) {
                    r = List.copyOf(load());
                    cached = r;
                }
            }
        }
        return r;
    }

    private static List<River> load() {
        try (InputStream in = RiverData.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("缺少河流数据 " + RESOURCE + "，请先运行 tools/bake_china_terrain.py");
            }
            List<River> out = new ArrayList<>();
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] cols = line.split("\t");
                if (cols.length < 3) {
                    continue;
                }
                String[] pts = cols[2].split(";");
                double[][] points = new double[pts.length][2];
                for (int i = 0; i < pts.length; i++) {
                    int comma = pts[i].indexOf(',');
                    points[i][0] = Double.parseDouble(pts[i].substring(0, comma));
                    points[i][1] = Double.parseDouble(pts[i].substring(comma + 1));
                }
                out.add(new River(Integer.parseInt(cols[0]), cols[1], points));
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
