package com.jianghan.fengyun.sim.world;

import com.jianghan.fengyun.sim.city.City;
import java.util.List;

/**
 * 剧本开局的地图装配：真实山川、据点关隘与道路。
 * 铺路、封关和地标落位留在本包内部，剧本只通过这里调用。
 */
public final class WorldBuild {

    private WorldBuild() {
    }

    public static WorldMap china() {
        return ChinaMapFactory.create();
    }

    public static void decorate(WorldMap map, List<City> cities) {
        LandmarkPlacer.place(map);
        PassWorks.seal(map);
        RoadNetwork.build(map, cities);
        PassWorks.keepGatesUnbridged(map);
        PassWorks.relinkGates(map);
    }
}
