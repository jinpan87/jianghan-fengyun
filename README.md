# 江汉风云

原创三国历史题材单机策略游戏原型（2.5D 大地图）。规则依据《底层业务与数值设计书 v0.2》：

- 君主制，旬初规划、逐日同步结算
- 兵种：骑兵 / 步兵 / 枪兵 / 弓兵（骑克步、步克枪、枪克骑）
- 一军一格 + 军内阵位；城内为兵种池，只限总兵力
- 战斗全部在大地图进行，无战术小地图
- 支持出征、行军、攻城、内政与简易电脑势力

## 本地运行

```bash
npm install
npm test
npm run dev
```

浏览器打开终端提示的本地地址。操作：

1. 拖拽平移地图，滚轮缩放
2. 点击己方城池，在底部进行垦殖 / 兴商 / 安民 / 征兵
3. 选择主将与目标格后「编队出征」
4. 「结束规划并推演本旬」后，电脑同步行动并结算十日

## 技术结构

- `src/sim/` 纯逻辑（可单测）：战斗、内政、寻路、旬结、AI、剧本
- `src/ui/` Canvas 大地图与界面
- 存档：浏览器 `localStorage`

## 技术选型（当前）

| 类别 | 选型 |
|---|---|
| 运行形态 | 单机离线；浏览器可玩，Windows 用 Electron 壳 |
| 语言 | TypeScript |
| 界面 | HTML + CSS + Canvas 2D |
| 构建 | Vite 8 |
| 测试 | Vitest |
| 游戏逻辑 | 自研 `src/sim/`（无 Unity / Godot） |
| 地图 | 六边格逻辑 + Canvas 2.5D 绘制 |
| 存档 | 浏览器 / Electron 内 `localStorage` |
| Windows 安装包 | Electron 45（win32-x64）+ NSIS |
| 辅助脚本 | Bash、Python（可选地形工具） |

说明：规则设计里曾比较过 Java/libGDX 与 Godot；当前可玩原型采用 **TypeScript + Vite + Canvas**，便于快速验证手感与公式。若以后要更强的桌面原生渲染，可再迁引擎，逻辑层已相对独立。

## Windows 安装包

在线下载：打开已发布站点的「下载安装包」页（`/download.html`）。安装包以数据分片托管在 `/__cursor/assets/`，页面会自动拼接并校验后保存为 `Jianghan-Setup-x64.exe`。

本地重新打包：

```bash
npm install
./windows/build.sh ./public/__cursor/assets/Jianghan-Setup-x64.exe
```

安装包为当前用户目录安装（无需管理员），会创建开始菜单与桌面快捷方式，可卸载。玩家电脑不必预装 Node / Java。
