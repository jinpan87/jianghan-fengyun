# 江汉风云

![江汉风云全国大地图：兴平元年，群雄割据](docs/images/china-map.png)

原创三国历史题材单机策略游戏。规则依据 [`docs/江汉风云-设计书-v0.3.md`](docs/江汉风云-设计书-v0.3.md)。旧版设计书在 [`docs/archive/`](docs/archive/)。

全国六边格地图，城池、关隘、道路、部队共用一张 2.5D 大地图。逻辑在 `sim`，画面在 `core`，Windows 桌面启动在 `lwjgl3`。

## 本地运行

需要 JDK 17 与 Maven。在仓库根目录执行：

```bat
run.bat
```

或：

```bash
mvn -B package
java -Xmx3g -jar lwjgl3/target/jianghan-fengyun.jar
```

只跑规则测试：

```bash
mvn -B -pl sim test
```

## 目录

| 路径 | 内容 |
|---|---|
| `sim/` | 纯 Java 游戏逻辑，不依赖 libGDX |
| `sim/.../sim/world` | 六边格、地形、河流、道路、关隘与辖区 |
| `sim/.../sim/campaign` | 一局状态、默认剧本、存档与检定 |
| `sim/.../sim/city` `army` `battle` `economy` `officer` `diplomacy` `faction` `ai` | 其余规则包 |
| `core/` | libGDX 客户端：地图、界面、战斗演出 |
| `core/src/main/resources/` | 客户端资源，例如 `fonts/ui.ttf` |
| `sim/src/main/resources/map/` | 全国地形与河流数据 |
| `lwjgl3/` | Windows 桌面启动与 fat jar |
| `tools/` | 地形烘焙脚本 |
| `docs/` | 现行设计书 |
| `docs/archive/` | 过往设计书 |

模块依赖只能自上而下：`lwjgl3` → `core` → `sim`。`sim` 内部由 `campaign` 装配 `world`，规则包读取对局状态，互不反向依赖画面。
