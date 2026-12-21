package com.jianghan.fengyun.sim.world;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.GZIPInputStream;

/**
 * 真实地形栅格：东经 97–126°、北纬 18–43° 的高程（米，海为负）与海陆掩码。
 * 数据由 {@code tools/bake_china_terrain.py} 烘焙（来源 SRTM/GMTED 与 Natural Earth），
 * 打包在 {@code map/china_terrain.bin.gz}。行 0 是最北一行。
 * 只读；渲染与六边格地形判定都从这里取样，保证看到的山河与格子地形一致。
 */
public final class TerrainData {

    public static final byte LAND = 0;
    public static final byte SEA = 1;
    public static final byte LAKE = 2;

    private static final String RESOURCE = "/map/china_terrain.bin.gz";
    private static volatile TerrainData cached;

    private final int width;
    private final int height;
    private final double lon0;
    private final double lat0;
    private final double lon1;
    private final double lat1;
    private final short[] elevation;
    private final byte[] mask;

    TerrainData(int width, int height, double lon0, double lat0, double lon1, double lat1,
                short[] elevation, byte[] mask) {
        this.width = width;
        this.height = height;
        this.lon0 = lon0;
        this.lat0 = lat0;
        this.lon1 = lon1;
        this.lat1 = lat1;
        this.elevation = elevation;
        this.mask = mask;
    }

    /** 全国地形（首次调用时读取，之后复用）。 */
    public static TerrainData china() {
        TerrainData t = cached;
        if (t == null) {
            synchronized (TerrainData.class) {
                t = cached;
                if (t == null) {
                    t = load();
                    cached = t;
                }
            }
        }
        return t;
    }

    private static TerrainData load() {
        try (InputStream raw = TerrainData.class.getResourceAsStream(RESOURCE)) {
            if (raw == null) {
                throw new IllegalStateException("缺少地形数据 " + RESOURCE + "，请先运行 tools/bake_china_terrain.py");
            }
            byte[] all = new GZIPInputStream(new BufferedInputStream(raw, 1 << 16)).readAllBytes();
            ByteBuffer buf = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
            if (buf.get() != 'J' || buf.get() != 'H' || buf.get() != 'T' || buf.get() != '1') {
                throw new IllegalStateException("地形数据格式不对");
            }
            int w = buf.getInt();
            int h = buf.getInt();
            double lon0 = buf.getFloat();
            double lat0 = buf.getFloat();
            double lon1 = buf.getFloat();
            double lat1 = buf.getFloat();
            short[] elev = new short[w * h];
            buf.asShortBuffer().get(elev);
            buf.position(buf.position() + elev.length * 2);
            byte[] mask = new byte[w * h];
            buf.get(mask);
            return new TerrainData(w, h, lon0, lat0, lon1, lat1, elev, mask);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public double lonMin() {
        return lon0;
    }

    public double lonMax() {
        return lon1;
    }

    public double latMin() {
        return lat0;
    }

    public double latMax() {
        return lat1;
    }

    /** 栅格列（可为小数；0 为最西）对应的经度。 */
    public double lonAt(double px) {
        return lon0 + (px + 0.5) / width * (lon1 - lon0);
    }

    /** 栅格行（可为小数；0 为最北）对应的纬度。 */
    public double latAt(double py) {
        return lat1 - (py + 0.5) / height * (lat1 - lat0);
    }

    public double pixelX(double lon) {
        return (lon - lon0) / (lon1 - lon0) * width - 0.5;
    }

    public double pixelY(double lat) {
        return (lat1 - lat) / (lat1 - lat0) * height - 0.5;
    }

    public int elevationPx(int x, int y) {
        return elevation[clampY(y) * width + clampX(x)];
    }

    public byte maskPx(int x, int y) {
        return mask[clampY(y) * width + clampX(x)];
    }

    /** 双线性插值的高程（米）。 */
    public double elevationAt(double lon, double lat) {
        double fx = pixelX(lon);
        double fy = pixelY(lat);
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        double tx = fx - x0;
        double ty = fy - y0;
        double a = elevationPx(x0, y0);
        double b = elevationPx(x0 + 1, y0);
        double c = elevationPx(x0, y0 + 1);
        double d = elevationPx(x0 + 1, y0 + 1);
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty;
    }

    /** 最近点的海陆类型：{@link #LAND} / {@link #SEA} / {@link #LAKE}。 */
    public byte maskAt(double lon, double lat) {
        return maskPx((int) Math.round(pixelX(lon)), (int) Math.round(pixelY(lat)));
    }

    private int clampX(int x) {
        return x < 0 ? 0 : Math.min(x, width - 1);
    }

    private int clampY(int y) {
        return y < 0 ? 0 : Math.min(y, height - 1);
    }
}
