package com.jianghan.fengyun.sim.world;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 世界地图：矩形视觉布局的六边格，外加格边（河流等）。
 * 存储用 [行 r][列 col]，轴坐标 q = col - floor(r/2)，这样屏幕上是整齐的矩形。
 */
public final class WorldMap {

    private final int width;
    private final int height;
    private final Terrain[][] cells;
    private final Map<EdgeKey, MapEdge> edges = new LinkedHashMap<>();
    private final byte[] roads;
    private final List<Landmark> landmarks = new ArrayList<>();
    private boolean[] sea;

    private record EdgeKey(Hex a, Hex b) {
    }

    public WorldMap(int width, int height, Terrain fill) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("地图尺寸必须为正");
        }
        this.width = width;
        this.height = height;
        this.cells = new Terrain[height][width];
        for (Terrain[] row : cells) {
            java.util.Arrays.fill(row, fill);
        }
        this.roads = new byte[width * height];
    }

    /** 按当前地形重标海面。地图生成、关隘改地形之后都要再标一次。 */
    public void refreshWaters() {
        sea = Waters.markSea(this);
    }

    /** 海面：与地图边缘水域连通的水域格。 */
    public boolean seaAt(Hex h) {
        if (sea == null) {
            refreshWaters();
        }
        return contains(h) && sea[indexOf(h)];
    }

    /** 湖面：内陆水域。 */
    public boolean lakeAt(Hex h) {
        return contains(h) && terrainAt(h) == Terrain.WATER && !seaAt(h);
    }

    /** 可以行船的水面：河道或湖面。 */
    public boolean sailable(Hex h) {
        if (!contains(h)) {
            return false;
        }
        Terrain t = terrainAt(h);
        return t == Terrain.RIVER || lakeAt(h);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public static int colOf(Hex h) {
        return h.q() + Math.floorDiv(h.r(), 2);
    }

    public static Hex hexAt(int col, int row) {
        return new Hex(col - Math.floorDiv(row, 2), row);
    }

    public boolean contains(Hex h) {
        int col = colOf(h);
        return h.r() >= 0 && h.r() < height && col >= 0 && col < width;
    }

    /** 范围外按山峰处理（不可通行），与原型一致。 */
    public Terrain terrainAt(Hex h) {
        return contains(h) ? cells[h.r()][colOf(h)] : Terrain.PEAK;
    }

    public void set(Hex h, Terrain t) {
        if (!contains(h)) {
            throw new IllegalArgumentException("格不在地图内: " + h);
        }
        cells[h.r()][colOf(h)] = t;
    }

    /** 添加一条格边；同一条边重复添加时保留等级高的。 */
    public void addEdge(Hex a, Hex b, EdgeKind kind) {
        MapEdge edge = new MapEdge(a, b, kind);
        EdgeKey key = new EdgeKey(edge.a(), edge.b());
        MapEdge old = edges.get(key);
        if (old == null || old.kind().rank() < kind.rank()) {
            edges.put(key, edge);
        }
    }

    public Optional<MapEdge> edgeBetween(Hex a, Hex b) {
        MapEdge e = new MapEdge(a, b, EdgeKind.RIVER);
        return Optional.ofNullable(edges.get(new EdgeKey(e.a(), e.b())));
    }

    /** 全部格边的只读视图，不复制，渲染每帧可放心调用。 */
    public Collection<MapEdge> edges() {
        return Collections.unmodifiableCollection(edges.values());
    }

    public int edgeCount() {
        return edges.size();
    }

    public int indexOf(Hex h) {
        return h.r() * width + colOf(h);
    }

    public RoadGrade roadAt(Hex h) {
        if (!contains(h)) {
            return RoadGrade.NONE;
        }
        return RoadGrade.values()[roads[indexOf(h)]];
    }

    /** 写入道路。山路压过大路和小路；同为平地路时保留更快的一级。 */
    public void upgradeRoad(Hex h, RoadGrade grade) {
        if (!contains(h) || grade == RoadGrade.NONE) {
            return;
        }
        RoadGrade cur = roadAt(h);
        if (grade == RoadGrade.MOUNTAIN || cur == RoadGrade.MOUNTAIN) {
            roads[indexOf(h)] = (byte) RoadGrade.MOUNTAIN.ordinal();
        } else if (cur == RoadGrade.NONE || grade.fasterThan(cur)) {
            roads[indexOf(h)] = (byte) grade.ordinal();
        }
    }

    /** 直接改道路等级，封关时用来拆掉关旁河面上的桥。 */
    public void setRoad(Hex h, RoadGrade grade) {
        if (!contains(h) || grade == null) {
            return;
        }
        roads[indexOf(h)] = (byte) grade.ordinal();
    }

    public int roadCount() {
        int n = 0;
        for (byte b : roads) {
            if (b != 0) {
                n++;
            }
        }
        return n;
    }

    public void addLandmark(Landmark landmark) {
        landmarks.add(landmark);
    }

    public List<Landmark> landmarks() {
        return Collections.unmodifiableList(landmarks);
    }

    public Landmark landmarkAt(Hex h) {
        for (Landmark landmark : landmarks) {
            if (landmark.hex().equals(h)) {
                return landmark;
            }
        }
        return null;
    }

    public Landmark landmarkNamed(String name) {
        for (Landmark landmark : landmarks) {
            if (landmark.name().equals(name)) {
                return landmark;
            }
        }
        return null;
    }
}
