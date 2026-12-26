package com.jianghan.fengyun.core;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.jianghan.fengyun.core.map.CityMarkers;
import com.jianghan.fengyun.core.map.HexLabels;
import com.jianghan.fengyun.core.map.HexLayout;
import com.jianghan.fengyun.core.map.LandmarkMarkers;
import com.jianghan.fengyun.core.map.RoadLayer;
import com.jianghan.fengyun.core.map.MapCamera;
import com.jianghan.fengyun.core.map.Minimap;
import com.jianghan.fengyun.core.map.terrain.TerrainRenderer;
import com.jianghan.fengyun.core.map.terrain.TerrainWorld;
import com.jianghan.fengyun.core.audio.BattleSfx;
import com.jianghan.fengyun.core.audio.MusicDirector;
import com.jianghan.fengyun.core.ui.ArmyPanel;
import com.jianghan.fengyun.core.ui.Canvas;
import com.jianghan.fengyun.core.ui.CityMenu;
import com.jianghan.fengyun.core.ui.CityPanel;
import com.jianghan.fengyun.core.ui.CaptiveDialog;
import com.jianghan.fengyun.core.ui.CourtDialog;
import com.jianghan.fengyun.core.ui.DiplomacyDialog;
import com.jianghan.fengyun.core.ui.DomesticDialog;
import com.jianghan.fengyun.core.ui.PopupMenu;
import com.jianghan.fengyun.core.ui.Portraits;
import com.jianghan.fengyun.core.ui.Chrome;
import com.jianghan.fengyun.core.ui.ConfirmWindow;
import com.jianghan.fengyun.core.ui.HelpWindow;
import com.jianghan.fengyun.core.ui.HoverTip;
import com.jianghan.fengyun.core.ui.ModalWindow;
import com.jianghan.fengyun.core.ui.OverviewWindow;
import com.jianghan.fengyun.core.ui.SaveWindow;
import com.jianghan.fengyun.core.ui.SettingsWindow;
import com.jianghan.fengyun.core.ui.SortieDialog;
import com.jianghan.fengyun.core.ui.TitleScreen;
import com.jianghan.fengyun.core.ui.ReformDialog;
import com.jianghan.fengyun.core.ui.SplitDialog;
import com.jianghan.fengyun.core.ui.Toast;
import com.jianghan.fengyun.core.ui.UiFonts;
import com.jianghan.fengyun.core.war.ArmyLayer;
import com.jianghan.fengyun.core.war.Effects;
import com.jianghan.fengyun.core.war.WarDirector;
import com.jianghan.fengyun.sim.ai.AiPlanner;
import com.jianghan.fengyun.sim.army.Armies;
import com.jianghan.fengyun.sim.army.Army;
import com.jianghan.fengyun.sim.army.ArmyStatus;
import com.jianghan.fengyun.sim.army.FormationSlot;
import com.jianghan.fengyun.sim.army.Mission;
import com.jianghan.fengyun.sim.army.Marching;
import com.jianghan.fengyun.sim.army.TroopType;
import com.jianghan.fengyun.sim.battle.CaptiveDisposition;
import com.jianghan.fengyun.sim.battle.WarRunner;
import com.jianghan.fengyun.sim.city.City;
import com.jianghan.fengyun.sim.city.CityAction;
import com.jianghan.fengyun.sim.city.CityActions;
import com.jianghan.fengyun.sim.officer.Officer;
import com.jianghan.fengyun.sim.officer.OfficerRole;
import com.jianghan.fengyun.sim.faction.Faction;
import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.CampaignSave;
import com.jianghan.fengyun.sim.world.Hex;
import com.jianghan.fengyun.sim.world.HexMath;
import com.jianghan.fengyun.sim.campaign.JianghanScenario;
import com.jianghan.fengyun.sim.world.Terrain;
import com.jianghan.fengyun.sim.world.WorldMap;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 全国地图 + 群雄割据剧本，城池按三国志10落位，真实山川的 2.5D 地形，加上军队出征、行军与交战。
 *
 * <p>一旬分两段：战略阶段可以做内政、编兵出征、给野外军队下行军令；点「结束战略」后电脑势力下令，
 * 全体军队开始行军，遇敌城或敌军就交战，行军与交战都有动画，十天过完旬末结算再回到战略阶段。
 * 左键下令（城池命令菜单、部队指令、规划行军路线），右键看情报（城池 / 部队信息、空地地形）；
 * 已选中部队时右键先取消草稿，再取消选中。默认全屏，常驻界面与设置参照设计书第 15 节；Esc 关闭 / 取消。
 */
public final class JianghanGame extends ApplicationAdapter {

    private static final String TITLE = "江汉风云";
    private static final float HEX_SIZE = 5.5f;
    private static final float CLEAR_R = 0.055f;
    private static final float CLEAR_G = 0.075f;
    private static final float CLEAR_B = 0.10f;

    private enum Phase { PLANNING, EXECUTING, OVER }

    private Campaign campaign;
    private WorldMap map;
    private HexLayout layout;
    private TerrainWorld terrain;
    private TerrainRenderer terrainRenderer;
    private MapCamera mapCamera;
    private CityMarkers cityMarkers;
    private HexLabels hexLabels;
    private RoadLayer roadLayer;
    private LandmarkMarkers landmarkMarkers;
    private boolean showHexTypes;
    /** 右键空地弹出的地形信息：格与弹出位置（UI 坐标，y 向上）。 */
    private Hex terrainInfo;
    private float terrainInfoX;
    private float terrainInfoY;
    private Minimap minimap;

    private UiFonts fonts;
    private SpriteBatch batch;
    private ShapeRenderer uiShapes;
    private final Matrix4 uiMatrix = new Matrix4();
    private final Chrome chrome = new Chrome();
    private final Chrome.State chromeState = new Chrome.State();
    private final OverviewWindow overview = new OverviewWindow();
    private final SettingsWindow settingsWindow = new SettingsWindow();
    private final HelpWindow helpWindow = new HelpWindow();
    private final ConfirmWindow confirmWindow = new ConfirmWindow();
    private final CaptiveDialog captiveDialog = new CaptiveDialog();
    private final TitleScreen titleScreen = new TitleScreen();
    private final SaveWindow saveWindow = new SaveWindow();
    private final SaveStore saveStore = new SaveStore();
    private boolean titleOpen;
    private final PopupMenu<Runnable> systemMenu = new PopupMenu<>();
    private final HoverTip hoverTip = new HoverTip();
    private final Settings settings = Settings.load();
    /** 右键打开的部队信息窗口（设计书 15.4）；与「选中」分开。 */
    private String infoArmyId;
    private boolean radarVisible = true;
    private String hoverKey;
    private float hoverSince;
    private final Chrome.Host chromeHost = new Chrome.Host() {
        @Override
        public void endStrategy() {
            JianghanGame.this.endStrategy();
        }

        @Override
        public void togglePause() {
            director.togglePause();
        }

        @Override
        public void setSpeed(float speed) {
            director.setSpeed(speed);
        }

        @Override
        public void toggleFollow() {
            director.toggleFollow();
        }

        @Override
        public void skip() {
            director.skip();
        }

        @Override
        public void openOverview() {
            closeModals();
            overview.open(campaign, OverviewWindow.Mode.FACTIONS, JianghanGame.this::jumpToCity);
        }

        @Override
        public void openIntel() {
            closeModals();
            overview.open(campaign, OverviewWindow.Mode.CITIES, JianghanGame.this::jumpToCity);
        }

        @Override
        public void openSystemMenu(float x, float y) {
            openSystemMenuAt(x, y);
        }

        @Override
        public void openHelp() {
            closeModals();
            helpWindow.open();
        }

        @Override
        public void askExit() {
            confirmWindow.ask("退出游戏", "确定退出江汉风云？未保存的进度会丢失。", () -> Gdx.app.exit());
        }

        @Override
        public void cycleArmyInfo() {
            settings.armyInfo = settings.armyInfo.next();
            applySettings(true);
            toast.show("部队情报：" + settings.armyInfo.label(), true);
        }

        @Override
        public void toggleGrid() {
            settings.showGrid = !settings.showGrid;
            applySettings(true);
            toast.show(settings.showGrid ? "地图格子：显示" : "地图格子：隐藏", true);
        }

        @Override
        public void toggleRadar() {
            radarVisible = !radarVisible;
            minimap.setVisible(radarVisible);
        }

        @Override
        public void jumpCity(City city) {
            jumpToCity(city);
        }

        @Override
        public void jumpOfficer(Officer officer) {
            if (officer.cityId() != null) {
                jumpToCity(campaign.city(officer.cityId()));
            } else if (officer.armyId() != null) {
                Army a = armyOf(officer.armyId());
                if (a != null) {
                    jumpArmy(a);
                }
            }
        }

        @Override
        public void jumpArmy(Army army) {
            JianghanGame.this.jumpArmy(army);
        }
    };
    private final CityPanel cityPanel = new CityPanel();
    private final CityMenu cityMenu = new CityMenu();
    private final Toast toast = new Toast();
    private final MusicDirector music = new MusicDirector();
    private BattleSfx battleSfx;
    private final GlyphLayout glyphsForTooltip = new GlyphLayout();
    private boolean panelVisible;

    private final SortieDialog sortieDialog = new SortieDialog();
    private final DomesticDialog domesticDialog = new DomesticDialog();
    private final CourtDialog courtDialog = new CourtDialog();
    private final DiplomacyDialog diplomacyDialog = new DiplomacyDialog();
    private final SplitDialog splitDialog = new SplitDialog();
    private final ReformDialog reformDialog = new ReformDialog();
    private final PopupMenu<Runnable> armyMenu = new PopupMenu<>();
    private final PopupMenu<Mission> missionMenu = new PopupMenu<>();
    private final ArmyPanel armyPanel = new ArmyPanel();
    private final Canvas overlay = new Canvas();
    private ArmyLayer armyLayer;
    private Effects effects;
    private WarDirector director;
    private Phase phase = Phase.PLANNING;
    private float time;

    private City selectedCity;
    private String selectedArmyId;
    private Hex selected;
    private Hex hovered;
    private final float[] hit = new float[3];

    /** 出征目标选择：编成对话框确认后，等玩家在地图上点目标格。 */
    private boolean targeting;
    private Hex routeFor;
    private List<Hex> routePreview;
    /** 玩家正在规划、尚未下达的行军路线。 */
    private List<Hex> plannedRoute;
    private boolean routeDragging;
    private boolean routeDragMoved;
    private int routeDownX;
    private int routeDownY;
    private String gameOverText;

    private final Color planRoute = new Color(0.95f, 0.85f, 0.45f, 0.95f);
    private final Color hoverRoute = new Color(0.75f, 0.90f, 1f, 0.8f);
    private final Color enemyRoute = new Color(0.95f, 0.45f, 0.40f, 0.9f);

    @Override
    public void create() {
        long t0 = System.nanoTime();
        campaign = JianghanScenario.create(JianghanScenario.LIU);
        map = campaign.map();
        layout = new HexLayout(HEX_SIZE);
        long t1 = System.nanoTime();

        terrain = new TerrainWorld(HEX_SIZE);
        long t2 = System.nanoTime();
        terrainRenderer = new TerrainRenderer(terrain, campaign, layout);
        long t3 = System.nanoTime();
        System.out.printf("加载耗时：剧本 %d ms，地形高度 %d ms，贴图与网格 %d ms%n",
            (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, (t3 - t2) / 1_000_000);

        mapCamera = new MapCamera(terrain, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        mapCamera.showWholeMap();
        mapCamera.setClickListener(this::onClick);
        mapCamera.setRightClickListener(this::onRightClick);
        if (demoDir != null) {
            settings.fullscreen = false;
        }
        minimap = new Minimap(terrain, layout, mapCamera, terrainRenderer.albedo());
        // 小地图在前：点中小地图时只移动视点，不穿透到大地图
        minimap.layout(Gdx.graphics.getWidth());
        Gdx.input.setInputProcessor(new InputMultiplexer(new UiInput(), minimap, mapCamera));
        if (demoDir == null) {
            music.start();
        }

        cityMarkers = new CityMarkers(layout, terrain);
        hexLabels = new HexLabels(layout, terrain);
        roadLayer = new RoadLayer(layout, terrain);
        landmarkMarkers = new LandmarkMarkers(layout, terrain);
        fonts = new UiFonts();
        batch = new SpriteBatch();
        uiShapes = new ShapeRenderer();
        armyLayer = new ArmyLayer(layout, terrain);
        effects = new Effects(terrain);
        director = new WarDirector(campaign, armyLayer, effects, mapCamera, new WarDirector.Listener() {
            @Override
            public void captured(City city, String winnerFactionId) {
                terrainRenderer.refreshOwnership();
                toast.show(campaign.faction(winnerFactionId).name() + "军攻陷" + city.name() + "！",
                    campaign.faction(winnerFactionId).isPlayer());
            }

            @Override
            public void note(String text, boolean good) {
                toast.show(text, good);
            }

            @Override
            public void decadeEnded(String summary) {
                toast.show(summary, true);
            }

            @Override
            public void gameOver(String winnerId, boolean playerWon) {
                phase = Phase.OVER;
                gameOverText = winnerId == null ? "我军已失去全部城池，战局终结。"
                    : playerWon ? "天下归一，江汉尽属" + campaign.faction(winnerId).name() + "！"
                    : campaign.faction(winnerId).name() + "统一江汉，战局终结。";
            }
        });
        battleSfx = new BattleSfx(music);
        director.setSfx(battleSfx);
        sortieDialog.setOnConfirm(d -> {
            targeting = true;
            routeFor = null;
            routePreview = null;
            toast.show("请在地图上点击出征目标（敌军、敌城、空地或己方城），随后选任务，右键 / Esc 取消", true);
        });
        courtDialog.setOnResult(text -> toast.show(text, !text.contains("失败") && !text.contains("不足") && !text.contains("不能")));
        captiveDialog.bind(campaign, this::onCaptiveResult);
        diplomacyDialog.setOnResult(text -> toast.show(text, !text.contains("失败") && !text.contains("不足")));
        splitDialog.setOnSplit(van -> {
            armyLayer.syncAll(campaign, 0f);
            selectedArmyId = van.id();
            toast.show(campaign.officer(van.generalId()).name() + "率 " + van.men() + " 人分兵而出", true);
        });
        reformDialog.setOnReform(() -> {
            armyLayer.syncAll(campaign, 0f);
            toast.show("已布阵，耗金 " + Armies.REFORM_GOLD, true);
        });
        updateUiMatrix(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        applySettings(false);
        updateTitle();
        boolean saveDemo = Boolean.getBoolean("jianghan.demo.save");
        if (demoDir == null || saveDemo) {
            showTitle();
        }
        if (Boolean.getBoolean("jianghan.demo.captive")) {
            prepareCaptiveDemo();
        }
    }

    private void prepareCaptiveDemo() {
        City city = campaign.city("xiapi");
        String old = city.factionId();
        for (Officer o : campaign.officers()) {
            if (city.id().equals(o.cityId())) {
                o.capture(campaign.playerFactionId(), city.id());
            }
        }
        city.setGovernorId(null);
        city.setFactionId(campaign.playerFactionId());
        campaign.officers().stream()
            .filter(o -> "关羽".equals(o.name()))
            .findFirst()
            .orElseThrow()
            .placeInCity(city.id(), OfficerRole.IDLE);
        CaptiveDisposition.afterCapture(campaign, city, old, campaign.playerFactionId());
        terrainRenderer.refreshOwnership();
        toast.show(city.name() + "俘获武将，请处置", true);
    }

    private void onCaptiveResult(String text) {
        terrainRenderer.refreshOwnership();
        armyLayer.syncAll(campaign, 0f);
        toast.show(text, !text.contains("失败"));
    }

    private void showTitle() {
        titleOpen = true;
        closeModals();
        saveWindow.close();
        titleScreen.open(campaign, saveStore.list(), this::startChosenGame, this::loadSave,
            () -> confirmWindow.ask("退出游戏", "确定退出江汉风云？", () -> Gdx.app.exit()),
            saveStore::list);
        updateTitle();
    }

    private void startChosenGame() {
        bindCampaign(JianghanScenario.create(titleScreen.factionId()));
        titleScreen.close();
        titleOpen = false;
        updateTitle();
        toast.show("以" + campaign.faction(campaign.playerFactionId()).name() + "开局", true);
    }

    private void bindCampaign(Campaign next) {
        campaign = next;
        map = campaign.map();
        terrainRenderer.bind(campaign);
        minimap.setTexture(terrainRenderer.albedo());
        director.bind(campaign);
        phase = Phase.PLANNING;
        gameOverText = null;
        selectedCity = null;
        selectedArmyId = null;
        infoArmyId = null;
        selected = null;
        hovered = null;
        targeting = false;
        plannedRoute = null;
        routePreview = null;
        routeFor = null;
        closePanel();
        cityMenu.close();
        armyMenu.close();
        missionMenu.close();
        sortieDialog.close();
        domesticDialog.close();
        courtDialog.close();
        diplomacyDialog.close();
        splitDialog.close();
        reformDialog.close();
        captiveDialog.close();
        captiveDialog.bind(campaign, this::onCaptiveResult);
        armyLayer.syncAll(campaign, 0f);
        mapCamera.showWholeMap();
    }

    private boolean planningOnly(String action) {
        if (phase != Phase.PLANNING) {
            toast.show("战事进行中，等本旬结束再" + action, false);
            return false;
        }
        return true;
    }

    private void openSaveWindow(SaveWindow.Mode mode) {
        if (!planningOnly(mode == SaveWindow.Mode.SAVE ? "保存" : "读取")) {
            return;
        }
        closeModals();
        saveWindow.open(mode, saveStore.list(), this::saveNow, this::loadSave);
    }

    private void saveNow() {
        if (!planningOnly("保存")) {
            return;
        }
        try {
            saveStore.write(campaign);
            saveWindow.close();
            toast.show("进度已保存", true);
        } catch (IOException e) {
            toast.show("保存失败：" + e.getMessage(), false);
        }
    }

    private void loadSave(SaveStore.Entry entry) {
        if (!titleOpen && !planningOnly("读取")) {
            return;
        }
        try {
            bindCampaign(saveStore.read(entry.file()));
            saveWindow.close();
            titleScreen.close();
            titleOpen = false;
            updateTitle();
            toast.show("已读取 " + entry.meta().savedAt(), true);
        } catch (IOException | RuntimeException e) {
            toast.show(e.getMessage() == null ? "读取失败" : e.getMessage(), false);
        }
    }

    private void askReturnTitle() {
        confirmWindow.ask("返回标题", "返回标题后，未保存的进度会丢失。", () -> {
            bindCampaign(JianghanScenario.create(JianghanScenario.LIU));
            showTitle();
        });
    }

    // ------------------------------------------------------------------ 选取与指令

    /** 屏幕点下的城池：先看图标 / 模型，再看点中的格子。据点格在拉近时不被旁边的城模盖住。 */
    private City cityUnder(float[] p) {
        Hex h = Float.isNaN(p[0]) ? null : layout.hexAt(p[0], p[1]);
        if (h != null && map.contains(h)) {
            City onHex = campaign.cityAt(h).orElse(null);
            if (onHex != null) {
                return onHex;
            }
            if (map.landmarkAt(h) != null
                && com.jianghan.fengyun.core.map.terrain.CityModels.iconAlphaFor(mapCamera.distance()) < 0.5f) {
                return null;
            }
        }
        City flag = cityMarkers.cityAt(mapCamera.camera(), mapCamera.distance(), campaign, p[2], p[3]);
        if (flag != null || Float.isNaN(p[0])) {
            return flag;
        }
        return h != null && map.contains(h) ? campaign.cityAt(h).orElse(null) : null;
    }

    private Army selectedArmy() {
        if (selectedArmyId == null) {
            return null;
        }
        for (Army a : campaign.armies()) {
            if (a.id().equals(selectedArmyId)) {
                return a;
            }
        }
        return null;
    }

    private boolean isMine(Army a) {
        return campaign.faction(a.factionId()).isPlayer();
    }

    private void onClick(float[] p) {
        terrainInfo = null;
        if (phase == Phase.OVER && gameOverText != null) {
            return;
        }
        if (targeting) {
            chooseTarget(p);
            return;
        }
        boolean hideArmies = ctrlHeld();
        String armyId = hideArmies ? null : armyLayer.armyAt(mapCamera.camera(), mapCamera.distance(), campaign,
            p[2], Gdx.graphics.getHeight() - p[3]);
        Army selectedMine = selectedArmy();
        if (selectedMine != null && isMine(selectedMine) && (armyId == null || !isMine(armyOf(armyId)))) {
            // 已选中己方部队：点空格规划路线，点敌军、城池或草稿终点再下令
            if (phase != Phase.PLANNING) {
                toast.show("战事进行中，等本旬结束再下令", false);
                return;
            }
            if (selectedMine.status() == ArmyStatus.RETREATING) {
                toast.show("部队正在撤退，无法下令", false);
                return;
            }
            Hex clicked = Float.isNaN(p[0]) ? null : layout.hexAt(p[0], p[1]);
            Army foe = enemyArmyUnder(p, selectedMine.factionId());
            City city = cityUnder(p);
            if (foe != null || city != null) {
                openMissionMenu(p, selectedMine, null);
            } else if (clicked != null && map.contains(clicked)) {
                planClick(selectedMine, clicked, p);
            } else {
                closePanel();
            }
            return;
        }
        if (armyId != null) {
            Army a = armyOf(armyId);
            selectedCity = null;
            infoArmyId = null;
            selected = null;
            cityMenu.close();
            armyMenu.close();
            if (isMine(a)) {
                if (selectedArmyId == null || !selectedArmyId.equals(armyId)) {
                    clearPlannedRoute();
                }
                selectedArmyId = armyId;
                if (phase == Phase.PLANNING && a.status() != ArmyStatus.RETREATING) {
                    openArmyMenu(p, a);
                } else if (phase != Phase.PLANNING) {
                    toast.show("战事进行中，等本旬结束再下令", false);
                } else {
                    toast.show("部队正在撤退，无法下令", false);
                }
            } else {
                selectedArmyId = armyId;
                infoArmyId = armyId;
            }
            updateTitle();
            return;
        }
        City city = cityUnder(p);
        if (city != null) {
            selectedArmyId = null;
            selectedCity = null;
            infoArmyId = null;
            selected = city.hex();
            cityMenu.open(campaign, city, p[2], Gdx.graphics.getHeight() - p[3],
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
            updateTitle();
            return;
        }
        closePanel();
    }

    private void onRightClick(float[] p) {
        if (targeting) {
            cancelTargeting();
            return;
        }
        terrainInfo = null;
        cityMenu.close();
        armyMenu.close();
        missionMenu.close();
        if (plannedRoute != null && plannedRoute.size() > 1) {
            clearPlannedRoute();
            toast.show("已取消规划路线", true);
            return;
        }
        if (selectedArmyId != null) {
            cancelArmySelection();
            return;
        }
        boolean hideArmies = ctrlHeld();
        String atArmy = hideArmies ? null : armyLayer.armyAt(mapCamera.camera(), mapCamera.distance(), campaign,
            p[2], Gdx.graphics.getHeight() - p[3]);
        if (atArmy != null) {
            selectedCity = null;
            infoArmyId = atArmy;
            return;
        }
        City city = cityUnder(p);
        if (city != null) {
            infoArmyId = null;
            select(city);
            return;
        }
        selectedCity = null;
        infoArmyId = null;
        Hex h = Float.isNaN(p[0]) ? null : layout.hexAt(p[0], p[1]);
        terrainInfo = h != null && map.contains(h) ? h : null;
        terrainInfoX = p[2];
        terrainInfoY = Gdx.graphics.getHeight() - p[3];
    }

    private Army armyOf(String id) {
        for (Army a : campaign.armies()) {
            if (a.id().equals(id)) {
                return a;
            }
        }
        return null;
    }

    /** 当前选中的、此刻可以下令的己方部队；否则 null。 */
    private Army commandableArmy() {
        Army a = selectedArmy();
        return a != null && isMine(a) && phase == Phase.PLANNING && a.status() != ArmyStatus.RETREATING
            && !targeting && !sortieDialog.isOpen() && !domesticDialog.isOpen()
            && !courtDialog.isOpen() && !diplomacyDialog.isOpen() && !splitDialog.isOpen()
            && !reformDialog.isOpen() ? a : null;
    }

    private Army infoArmy() {
        if (infoArmyId == null) {
            return null;
        }
        return armyOf(infoArmyId);
    }

    private boolean ctrlHeld() {
        return Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT);
    }

    private boolean altHeld() {
        return Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);
    }

    private ModalWindow topModal() {
        if (captiveDialog.isOpen()) {
            return captiveDialog;
        }
        if (confirmWindow.isOpen()) {
            return confirmWindow;
        }
        if (saveWindow.isOpen()) {
            return saveWindow;
        }
        if (settingsWindow.isOpen()) {
            return settingsWindow;
        }
        if (helpWindow.isOpen()) {
            return helpWindow;
        }
        if (overview.isOpen()) {
            return overview;
        }
        return null;
    }

    private void closeModals() {
        overview.close();
        settingsWindow.close();
        helpWindow.close();
        saveWindow.close();
        systemMenu.close();
    }

    private void openSystemMenuAt(float x, float y) {
        List<PopupMenu.Item<Runnable>> items = new ArrayList<>();
        items.add(PopupMenu.Item.of("保存", "", true, () -> openSaveWindow(SaveWindow.Mode.SAVE)));
        items.add(PopupMenu.Item.of("读取", "", true, () -> openSaveWindow(SaveWindow.Mode.LOAD)));
        items.add(PopupMenu.Item.of("环境设置", "", true, () -> {
            closeModals();
            settingsWindow.open(settings, () -> applySettings(true));
        }));
        items.add(PopupMenu.Item.of("返回标题", "", true, this::askReturnTitle));
        items.add(PopupMenu.Item.of("退出游戏", "", true, chromeHost::askExit));
        systemMenu.open("机能", items, 280f, x, y, Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), Runnable::run);
    }

    private void jumpToCity(City city) {
        mapCamera.centerOn(layout.centerX(city.hex()), layout.centerY(city.hex()));
        infoArmyId = null;
        select(city);
    }

    private void jumpArmy(Army army) {
        mapCamera.centerOn(layout.centerX(army.hex()), layout.centerY(army.hex()));
        selectedCity = null;
        selectedArmyId = army.id();
        infoArmyId = army.id();
        selected = army.hex();
        updateTitle();
    }

    private void toggleFullscreen() {
        settings.fullscreen = !settings.fullscreen;
        applySettings(true);
        toast.show(settings.fullscreen ? "显示：全屏" : "显示：窗口", true);
    }

    /** 把环境设置立刻应用到画面、音频与操作手感；save 为 true 时写入设置文件。 */
    private void applySettings(boolean save) {
        if (terrainRenderer != null) {
            terrainRenderer.setShowGrid(settings.showGrid);
        }
        showHexTypes = settings.showHexTypes;
        if (armyLayer != null) {
            armyLayer.setInfoMode(settings.armyInfo);
        }
        if (mapCamera != null) {
            mapCamera.setEdgeScrollEnabled(settings.edgeScroll);
        }
        music.setMuted(!settings.musicOn);
        music.setVolumePercent(settings.musicVolume);
        if (demoDir == null) {
            boolean now = Gdx.graphics.isFullscreen();
            if (settings.fullscreen && !now) {
                Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
            } else if (!settings.fullscreen && now) {
                Gdx.graphics.setWindowedMode(1280, 720);
            }
        }
        if (save) {
            settings.save();
        }
    }

    private List<Army> adjacentFriends(Army army) {
        return campaign.armies().stream()
            .filter(o -> !o.id().equals(army.id()) && o.factionId().equals(army.factionId())
                && HexMath.distance(o.hex(), army.hex()) <= 1)
            .toList();
    }

    private static int defaultSplitMen(Army army) {
        int men = Math.max(Armies.MIN_SPLIT, army.men() * 3 / 10);
        if (army.men() - men < Armies.MIN_SPLIT) {
            men = army.men() - Armies.MIN_SPLIT;
        }
        return men;
    }

    private String firstVanGeneral(Army army) {
        return Armies.officersOf(campaign, army).stream()
            .map(Officer::id)
            .filter(id -> !id.equals(army.generalId()))
            .findFirst().orElse(null);
    }

    private void chooseMerge(Army army, float[] p) {
        List<Army> friends = adjacentFriends(army);
        if (friends.size() == 1) {
            mergeInto(army, friends.get(0));
            return;
        }
        List<PopupMenu.Item<Runnable>> items = new ArrayList<>();
        for (Army other : friends) {
            var why = Armies.mergeBlocker(campaign, army, other);
            items.add(PopupMenu.Item.of(campaign.bannerText(other) + "字旗 " + other.men() + " 人",
                why.orElse("并入本军"), why.isEmpty(), () -> mergeInto(army, other)));
        }
        armyMenu.open("合兵", items, 360f, p[2], Gdx.graphics.getHeight() - p[3],
            Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), Runnable::run);
    }

    private void mergeInto(Army keep, Army join) {
        var why = Armies.mergeBlocker(campaign, keep, join);
        if (why.isPresent()) {
            toast.show(why.get(), false);
            return;
        }
        Armies.merge(campaign, keep, join);
        armyLayer.syncAll(campaign, 0f);
        selectedArmyId = keep.id();
        toast.show("合兵完成，现有 " + keep.men() + " 人", true);
    }

    private void chooseFollow(Army army, float[] p) {
        List<Army> others = campaign.armies().stream()
            .filter(o -> o.factionId().equals(army.factionId()) && !o.id().equals(army.id())).toList();
        if (others.size() == 1) {
            orderFollow(army, others.get(0));
            return;
        }
        List<PopupMenu.Item<Runnable>> items = new ArrayList<>();
        for (Army van : others) {
            items.add(PopupMenu.Item.of(campaign.bannerText(van) + "字旗 " + van.men() + " 人",
                "跟进这支先头", true, () -> orderFollow(army, van)));
        }
        armyMenu.open("跟进", items, 360f, p[2], Gdx.graphics.getHeight() - p[3],
            Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), Runnable::run);
    }

    private void orderFollow(Army army, Army van) {
        var why = Armies.order(campaign, army, Mission.follow(van.id(), van.hex()));
        if (why.isPresent()) {
            toast.show(why.get(), false);
            return;
        }
        toast.show(campaign.bannerText(army) + "字旗跟进" + campaign.bannerText(van) + "字旗", true);
    }

    /** 左键己方军旗：部队指令菜单。 */
    private void openArmyMenu(float[] p, Army army) {
        List<PopupMenu.Item<Runnable>> items = new ArrayList<>();
        boolean can = phase == Phase.PLANNING && army.status() != ArmyStatus.RETREATING;
        String why = phase != Phase.PLANNING ? "战事进行中，等本旬结束再下令" : "部队正在撤退，无法下令";
        items.add(PopupMenu.Item.of("改变目的地", can ? "左键点格或拖动军旗规划路线" : why, can,
            () -> toast.show("请左键点格或拖动军旗规划路线，再点终点下达（右键或 Esc 取消）", true)));
        items.add(PopupMenu.Item.of("扎营", can ? "取消任务与路线，原地待命" : why, can, () -> armyActions.camp(army)));
        items.add(PopupMenu.Item.of("撤回最近城", can ? "行军回最近的己方城池" : why, can, () -> armyActions.retreat(army)));
        String splitWhy = can ? Armies.splitBlocker(campaign, army, firstVanGeneral(army), defaultSplitMen(army)).orElse("分出先头，另占相邻空格") : why;
        boolean splitOk = can && Armies.officersOf(campaign, army).size() >= 2 && army.men() >= Armies.MIN_SPLIT * 2;
        items.add(PopupMenu.Item.of("分兵", splitOk ? "分出先头，另占相邻空格" : splitWhy, splitOk,
            () -> splitDialog.open(campaign, army)));
        String reformWhy = can ? Armies.reformBlocker(campaign, army).orElse("重排阵型、阵位与带队，耗金 50") : why;
        boolean reformOk = can && Armies.reformBlocker(campaign, army).isEmpty();
        items.add(PopupMenu.Item.of("布阵", reformOk ? "重排阵型、阵位与带队，耗金 50" : reformWhy, reformOk,
            () -> reformDialog.open(campaign, army)));
        List<Army> friends = adjacentFriends(army);
        String mergeWhy = !can ? why : friends.isEmpty() ? "没有同格或相邻的己方部队" : "把相邻友军并入本军";
        items.add(PopupMenu.Item.of("合兵", mergeWhy, can && !friends.isEmpty(), () -> chooseMerge(army, p)));
        List<Army> others = campaign.armies().stream()
            .filter(o -> o.factionId().equals(army.factionId()) && !o.id().equals(army.id())).toList();
        String followWhy = !can ? why : others.isEmpty() ? "没有其他己方野外部队" : "先头脱离接战后本军跟上";
        items.add(PopupMenu.Item.of("跟进", followWhy, can && !others.isEmpty(), () -> chooseFollow(army, p)));
        armyMenu.open(campaign.bannerText(army) + "字旗 · 部队指令", items, 400f, p[2],
            Gdx.graphics.getHeight() - p[3], Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), Runnable::run);
    }

    private void orderMarch(Army army, Hex target) {
        var err = Armies.march(campaign, army, target);
        if (err.isPresent()) {
            toast.show(err.get(), false);
            return;
        }
        City at = campaign.cityAt(target).orElse(null);
        String what = at == null ? "前往目标格"
            : at.factionId().equals(army.factionId()) ? "回" + at.name() : "进攻" + at.name();
        toast.show(campaign.bannerText(army) + "字旗" + what + "（结束战略后出发）", true);
    }

    private void chooseTarget(float[] p) {
        openMissionMenu(p, null, sortieDialog.city());
    }

    /** 目标点下的敌军 id；没有则 null（只认非己方部队）。 */
    private Army enemyArmyUnder(float[] p, String myFaction) {
        String id = armyLayer.armyAt(mapCamera.camera(), mapCamera.distance(), campaign,
            p[2], Gdx.graphics.getHeight() - p[3]);
        if (id == null) {
            return null;
        }
        for (Army a : campaign.armies()) {
            if (a.id().equals(id) && !a.factionId().equals(myFaction)) {
                return a;
            }
        }
        return null;
    }

    /**
     * 在点中的目标上弹出任务菜单：敌军可歼灭、防守、驱逐；敌城可强攻或围而不攻；普通空地可到达、修军营、修渡口；指定空位可到达、修城塞。
     * army 为 null 时是出征选目标，选定后按编成生成出征指令。
     */
    private void openMissionMenu(float[] p, Army army, City from) {
        String f = army != null ? army.factionId() : from.factionId();
        Hex origin = army != null ? army.hex() : from.hex();
        Army foe = enemyArmyUnder(p, f);
        City city = cityUnder(p);
        Hex hex = city != null ? city.hex() : (Float.isNaN(p[0]) ? null : layout.hexAt(p[0], p[1]));
        if (hex == null || !map.contains(hex)) {
            return;
        }
        List<Mission> options = new ArrayList<>();
        String title;
        if (foe != null) {
            title = campaign.bannerText(foe) + "字旗（敌军）";
            for (Mission.ArmyStance st : Mission.ArmyStance.values()) {
                options.add(Mission.attackArmy(foe.id(), foe.hex(), st));
            }
        } else if (city != null && !city.factionId().equals(f)) {
            title = city.name() + "（敌城）";
            for (Mission.CityStance st : Mission.CityStance.values()) {
                options.add(Mission.attackCity(city.hex(), st));
            }
        } else if (city != null) {
            title = "入 " + city.name();
            options.add(Mission.moveTo(city.hex()));
        } else {
            var mark = map.landmarkAt(hex);
            title = mark != null
                ? mark.name() + " · " + mark.kind().label()
                : "格 (" + hex.q() + "," + hex.r() + ") · " + map.terrainAt(hex).label();
            options.add(Mission.moveTo(hex));
            if (mark != null && mark.buildable()) {
                options.add(Mission.buildHold(hex));
            } else {
                options.add(Mission.buildCamp(hex));
                options.add(Mission.buildFerry(hex));
            }
        }
        List<PopupMenu.Item<Mission>> items = new ArrayList<>();
        for (Mission m : options) {
            var why = Armies.missionBlocker(campaign, army, f, origin, m);
            items.add(PopupMenu.Item.of(missionLabel(m), why.orElse(missionNote(m)), why.isEmpty(), m));
        }
        missionMenu.open(title, items, 470f, p[2], Gdx.graphics.getHeight() - p[3],
            Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), m -> applyMission(army, from, m));
    }

    private String missionLabel(Mission m) {
        return switch (m.kind()) {
            case MOVE_TO -> "到达此处";
            case BUILD_CAMP -> "修建军营";
            case BUILD_FERRY -> "修建渡口";
            case BUILD_HOLD -> "修建城塞";
            case ATTACK_ARMY -> m.armyStance().label();
            case ATTACK_CITY -> m.cityStance().label();
            case FOLLOW -> "跟进";
        };
    }

    private String missionNote(Mission m) {
        return switch (m.kind()) {
            case MOVE_TO -> "行军后原地待命";
            case BUILD_CAMP -> "1 日 · 金50 粮100";
            case BUILD_FERRY -> "4 日 · 金400 粮300";
            case BUILD_HOLD -> "5 日 · 金500 粮400";
            case ATTACK_ARMY -> m.armyStance().help();
            case ATTACK_CITY -> m.cityStance().help();
            case FOLLOW -> "先头脱离接战后跟上";
        };
    }

    private void applyMission(Army army, City from, Mission m) {
        if (army != null) {
            var err = Armies.order(campaign, army, m, plannedRoute);
            if (err.isPresent()) {
                toast.show(err.get(), false);
                return;
            }
            clearPlannedRoute();
            toast.show(campaign.bannerText(army) + "字旗：" + m.describe() + "（结束战略后执行）", true);
            return;
        }
        Hex target = m.kind() == Mission.MissionKind.ATTACK_ARMY
            ? campaign.armies().stream().filter(a -> a.id().equals(m.targetArmy())).findFirst().orElseThrow().hex()
            : m.target();
        Armies.Sortie order = sortieDialog.build(target).withMission(m);
        var err = Armies.blocker(campaign, order);
        if (err.isPresent()) {
            toast.show(err.get(), false);
            return;
        }
        try {
            Army created = Armies.sortie(campaign, order);
            created.setDuelEnabled(sortieDialog.duelEnabled());
            targeting = false;
            routePreview = null;
            selectedArmyId = created.id();
            selectedCity = null;
            toast.show(campaign.bannerText(created) + "字旗出征：" + m.describe() + "，结束战略后开拔", true);
        } catch (IllegalStateException e) {
            toast.show(e.getMessage(), false);
        }
    }
    private void cancelTargeting() {
        targeting = false;
        routePreview = null;
        toast.show("已取消出征（兵粮与武将未动）", false);
    }

    private void closePanel() {
        terrainInfo = null;
        cityMenu.close();
        armyMenu.close();
        missionMenu.close();
        selectedCity = null;
        selectedArmyId = null;
        infoArmyId = null;
        selected = null;
        clearPlannedRoute();
        updateTitle();
    }

    /** 取消部队选中：任务与路线保持不变（设计书 36.2）。 */
    private void cancelArmySelection() {
        selectedArmyId = null;
        infoArmyId = null;
        armyMenu.close();
        missionMenu.close();
        clearPlannedRoute();
        updateTitle();
    }

    private void clearPlannedRoute() {
        plannedRoute = null;
        routeDragging = false;
        routeDragMoved = false;
        routeFor = null;
    }

    /** 左键点空格：接到草稿；再点草稿终点才弹出任务菜单。 */
    private void planClick(Army army, Hex clicked, float[] p) {
        if (plannedRoute != null && plannedRoute.size() > 1
            && clicked.equals(plannedRoute.get(plannedRoute.size() - 1))) {
            openMissionMenu(p, army, null);
            return;
        }
        List<Hex> next = com.jianghan.fengyun.sim.army.RoutePlan.extend(campaign, army, plannedRoute, clicked);
        if (next == null || next.size() < 2) {
            toast.show("这条路线走不通", false);
            return;
        }
        plannedRoute = next;
        routeFor = null;
        toast.show("已接到该格，再点终点下达任务", true);
    }

    private boolean beginRouteDrag(int screenX, int screenY) {
        Army army = commandableArmy();
        if (army == null || targeting || ctrlHeld()) {
            return false;
        }
        String id = armyLayer.armyAt(mapCamera.camera(), mapCamera.distance(), campaign, screenX,
            Gdx.graphics.getHeight() - screenY);
        if (id == null || !id.equals(army.id())) {
            return false;
        }
        routeDragging = true;
        routeDragMoved = false;
        routeDownX = screenX;
        routeDownY = screenY;
        plannedRoute = new ArrayList<>(List.of(army.hex()));
        routeFor = null;
        return true;
    }

    private void dragRouteTo(int screenX, int screenY) {
        Army army = commandableArmy();
        if (!routeDragging || army == null) {
            return;
        }
        if (Math.hypot(screenX - routeDownX, screenY - routeDownY) > 8f) {
            routeDragMoved = true;
        }
        float[] ground = new float[3];
        if (!mapCamera.pickGround(screenX, screenY, ground)) {
            return;
        }
        Hex hex = layout.hexAt(ground[0], ground[1]);
        if (hex == null || !map.contains(hex)) {
            return;
        }
        plannedRoute = com.jianghan.fengyun.sim.army.RoutePlan.dragTo(campaign, army, plannedRoute, hex);
    }

    private void endRouteDrag(int screenX, int screenY) {
        Army army = commandableArmy();
        boolean moved = routeDragMoved;
        routeDragging = false;
        if (!moved) {
            clearPlannedRoute();
            boolean onGround = mapCamera.pickGround(screenX, screenY, hit);
            onClick(new float[] {onGround ? hit[0] : Float.NaN, onGround ? hit[1] : Float.NaN, screenX, screenY});
            return;
        }
        if (army == null || plannedRoute == null || plannedRoute.size() < 2) {
            clearPlannedRoute();
            return;
        }
        Hex end = plannedRoute.get(plannedRoute.size() - 1);
        openMissionMenu(new float[] {layout.centerX(end), layout.centerY(end), screenX, screenY}, army, null);
    }

    private void activate(CityMenu.Entry entry) {
        City city = cityMenu.city();
        if (!entry.enabled()) {
            toast.show(entry.label() + "：" + entry.note(), false);
            return;
        }
        float mx = Gdx.input.getX();
        float my = Gdx.graphics.getHeight() - Gdx.input.getY();
        cityMenu.close();
        if (entry.kind() == CityMenu.Kind.INFO) {
            selectedArmyId = null;
            select(city);
            return;
        }
        if (phase != Phase.PLANNING) {
            toast.show("战事进行中，等本旬结束再下令", false);
            return;
        }
        if (entry.kind() == CityMenu.Kind.FACILITY) {
            domesticDialog.open(campaign, city);
            return;
        }
        if (entry.kind() == CityMenu.Kind.REWARD) {
            courtDialog.open(campaign, city, CourtDialog.Mode.REWARD);
            return;
        }
        if (entry.kind() == CityMenu.Kind.TAVERN) {
            courtDialog.open(campaign, city, CourtDialog.Mode.TAVERN);
            return;
        }
        if (entry.kind() == CityMenu.Kind.RECRUIT) {
            courtDialog.open(campaign, city, CourtDialog.Mode.RECRUIT);
            return;
        }
        if (entry.kind() == CityMenu.Kind.DIPLOMACY) {
            diplomacyDialog.open(campaign, city, DiplomacyDialog.Mode.DIPLOMACY);
            return;
        }
        if (entry.kind() == CityMenu.Kind.PLOT) {
            diplomacyDialog.open(campaign, city, DiplomacyDialog.Mode.PLOT);
            return;
        }
        CityAction action = entry.action();
        if (action == null) {
            return;
        }
        if (action == CityAction.MARCH) {
            sortieDialog.open(campaign, city);
            return;
        }
        try {
            toast.show(CityActions.perform(campaign, city, action, true), true);
        } catch (IllegalStateException e) {
            toast.show(e.getMessage(), false);
        }
    }

    private void endStrategy() {
        if (titleOpen || phase != Phase.PLANNING || sortieDialog.isOpen() || domesticDialog.isOpen()
            || courtDialog.isOpen() || diplomacyDialog.isOpen() || splitDialog.isOpen()
            || reformDialog.isOpen() || targeting) {
            return;
        }
        cityMenu.close();
        AiPlanner.plan(campaign);
        armyLayer.syncAll(campaign, 0f);
        director.start(new WarRunner(campaign));
        director.setSpeed(settings.battleSpeed);
        phase = Phase.EXECUTING;
        toast.show("战略结束，各军开拔", true);
    }

    private final ArmyPanel.Actions armyActions = new ArmyPanel.Actions() {
        @Override
        public void camp(Army army) {
            army.setMission(null);
            army.setStatus(ArmyStatus.CAMP);
            army.setPath(List.of(army.hex()));
            army.setMoveLeft(0);
            toast.show(campaign.bannerText(army) + "字旗原地扎营", true);
        }

        @Override
        public void retreat(Army army) {
            City c = Armies.nearestOwnCity(campaign, army.factionId(), army.hex());
            if (c == null) {
                toast.show("没有可回的己方城池", false);
                return;
            }
            orderMarch(army, c.hex());
        }

        @Override
        public void toggleDuel(Army army) {
            army.setDuelEnabled(!army.duelEnabled());
            toast.show(campaign.bannerText(army) + "字旗遇敌单挑" + (army.duelEnabled() ? "开启" : "关闭"), true);
        }

        @Override
        public void close() {
            infoArmyId = null;
        }
    };

    /** 弹框与菜单优先拿到输入：点在它们上面时不穿透到地图（不会拖动或缩放地图）。 */
    private final class UiInput extends InputAdapter {
        private boolean captured;

        private float uiY(int screenY) {
            return Gdx.graphics.getHeight() - screenY;
        }

        @Override
        public boolean touchDown(int x, int y, int pointer, int button) {
            float uy = uiY(y);
            if (titleOpen) {
                if (confirmWindow.isOpen()) {
                    if (button == Input.Buttons.LEFT) {
                        confirmWindow.press(x, uy);
                    }
                } else if (button == Input.Buttons.LEFT) {
                    titleScreen.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (gameOverText != null) {
                if (button == Input.Buttons.LEFT) {
                    overlay.click(x, uy);
                }
                captured = true;
                return true;
            }
            ModalWindow modal = topModal();
            if (modal != null) {
                if (button == Input.Buttons.LEFT) {
                    modal.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (domesticDialog.isOpen()) {
                if (button == Input.Buttons.LEFT) {
                    domesticDialog.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (courtDialog.isOpen()) {
                if (button == Input.Buttons.LEFT) {
                    courtDialog.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (diplomacyDialog.isOpen()) {
                if (button == Input.Buttons.LEFT) {
                    diplomacyDialog.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (splitDialog.isOpen()) {
                if (button == Input.Buttons.LEFT) {
                    splitDialog.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (reformDialog.isOpen()) {
                if (button == Input.Buttons.LEFT) {
                    reformDialog.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (sortieDialog.isOpen()) {
                if (button == Input.Buttons.LEFT) {
                    sortieDialog.press(x, uy);
                }
                captured = true;
                return true;
            }
            if (systemMenu.isOpen() || missionMenu.isOpen() || armyMenu.isOpen()) {
                boolean in = systemMenu.contains(x, uy) || missionMenu.contains(x, uy) || armyMenu.contains(x, uy);
                if (in && button == Input.Buttons.LEFT) {
                    if (!systemMenu.click(x, uy) && !missionMenu.click(x, uy)) {
                        armyMenu.click(x, uy);
                    }
                    captured = true;
                    return true;
                }
                systemMenu.close();
                missionMenu.close();
                armyMenu.close();
                captured = true;
                return true;
            }
            if (chrome.isOver(x, uy)) {
                if (button == Input.Buttons.LEFT) {
                    chrome.click(x, uy);
                }
                captured = true;
                return true;
            }
            Army info = infoArmy();
            if (info != null && armyPanel.contains(x, uy)) {
                if (button == Input.Buttons.LEFT) {
                    armyPanel.click(x, uy);
                }
                captured = true;
                return true;
            }
            if (cityMenu.isOpen()) {
                if (cityMenu.contains(x, uy)) {
                    if (button == Input.Buttons.LEFT) {
                        cityMenu.entryAt(x, uy).ifPresent(JianghanGame.this::activate);
                    }
                    captured = true;
                    return true;
                }
                cityMenu.close();
                if (button == Input.Buttons.LEFT) {
                    captured = true;
                    return true;
                }
                return false;
            }
            if (panelVisible && selectedCity != null && cityPanel.contains(x, uy)) {
                if (button == Input.Buttons.LEFT && cityPanel.closeHit(x, uy)) {
                    closePanel();
                }
                captured = true;
                return true;
            }
            if (button == Input.Buttons.LEFT && beginRouteDrag(x, y)) {
                captured = true;
                return true;
            }
            return false;
        }

        @Override
        public boolean touchUp(int x, int y, int pointer, int button) {
            if (routeDragging && button == Input.Buttons.LEFT) {
                endRouteDrag(x, y);
                captured = false;
                return true;
            }
            boolean was = captured;
            captured = false;
            sortieDialog.release(x, uiY(y));
            splitDialog.release(x, uiY(y));
            reformDialog.release(x, uiY(y));
            domesticDialog.release(x, uiY(y));
            courtDialog.release(x, uiY(y));
            diplomacyDialog.release(x, uiY(y));
            ModalWindow modal = topModal();
            if (modal != null) {
                modal.release(x, uiY(y));
            }
            return was;
        }

        @Override
        public boolean touchDragged(int x, int y, int pointer) {
            if (routeDragging) {
                dragRouteTo(x, y);
                return true;
            }
            if (captured) {
                sortieDialog.drag(x, uiY(y));
                splitDialog.drag(x, uiY(y));
                reformDialog.drag(x, uiY(y));
                domesticDialog.drag(x, uiY(y));
                courtDialog.drag(x, uiY(y));
                diplomacyDialog.drag(x, uiY(y));
                ModalWindow modal = topModal();
                if (modal != null) {
                    modal.drag(x, uiY(y));
                }
            }
            return captured;
        }

        @Override
        public boolean scrolled(float amountX, float amountY) {
            float x = Gdx.input.getX();
            float y = uiY(Gdx.input.getY());
            if (chrome.scroll(x, y, amountY)) {
                return true;
            }
            if (titleOpen) {
                return titleScreen.scroll(amountY);
            }
            if (saveWindow.scroll(amountY)) {
                return true;
            }
            if (overview.scroll(amountY)) {
                return true;
            }
            if (diplomacyDialog.scroll(amountY)) {
                return true;
            }
            return overUi(x, y);
        }

        @Override
        public boolean keyDown(int keycode) {
            if (titleOpen) {
                if (keycode == Input.Keys.ESCAPE) {
                    if (confirmWindow.isOpen()) {
                        confirmWindow.escape();
                    } else {
                        titleScreen.escape();
                    }
                } else if (keycode == Input.Keys.F11
                    || (keycode == Input.Keys.ENTER && altHeld())) {
                    toggleFullscreen();
                }
                return true;
            }
            switch (keycode) {
                case Input.Keys.ESCAPE -> {
                    if (titleOpen) {
                        if (confirmWindow.isOpen()) {
                            confirmWindow.escape();
                        } else {
                            titleScreen.escape();
                        }
                    } else if (captiveDialog.isOpen()) {
                        captiveDialog.escape();
                    } else if (gameOverText != null) {
                        gameOverText = null;
                    } else if (confirmWindow.isOpen()) {
                        confirmWindow.escape();
                    } else if (saveWindow.isOpen()) {
                        saveWindow.escape();
                    } else if (settingsWindow.isOpen()) {
                        settingsWindow.escape();
                    } else if (helpWindow.isOpen()) {
                        helpWindow.escape();
                    } else if (overview.isOpen()) {
                        overview.escape();
                    } else if (systemMenu.isOpen() || missionMenu.isOpen() || armyMenu.isOpen()) {
                        systemMenu.close();
                        missionMenu.close();
                        armyMenu.close();
                    } else if (domesticDialog.isOpen()) {
                        domesticDialog.escape();
                    } else if (courtDialog.isOpen()) {
                        courtDialog.escape();
                    } else if (diplomacyDialog.isOpen()) {
                        diplomacyDialog.escape();
                    } else if (splitDialog.isOpen()) {
                        splitDialog.escape();
                    } else if (reformDialog.isOpen()) {
                        reformDialog.escape();
                    } else if (sortieDialog.isOpen()) {
                        sortieDialog.close();
                    } else if (targeting) {
                        cancelTargeting();
                    } else if (cityMenu.isOpen()) {
                        cityMenu.close();
                    } else if (plannedRoute != null && plannedRoute.size() > 1) {
                        clearPlannedRoute();
                        toast.show("已取消规划路线", true);
                    } else if (selectedArmyId != null) {
                        cancelArmySelection();
                    } else if (infoArmyId != null) {
                        infoArmyId = null;
                    } else if (selectedCity != null || terrainInfo != null) {
                        closePanel();
                    }
                    return true;
                }
                case Input.Keys.ENTER, Input.Keys.NUMPAD_ENTER -> {
                    if (altHeld()) {
                        toggleFullscreen();
                        return true;
                    }
                    if (topModal() != null || domesticDialog.isOpen() || sortieDialog.isOpen()
                        || courtDialog.isOpen() || diplomacyDialog.isOpen() || splitDialog.isOpen()
                        || reformDialog.isOpen()) {
                        return true;
                    }
                    if (phase == Phase.EXECUTING) {
                        director.skip();
                    } else {
                        endStrategy();
                    }
                    return true;
                }
                case Input.Keys.SPACE -> {
                    if (phase == Phase.EXECUTING && topModal() == null) {
                        director.togglePause();
                    }
                    return true;
                }
                case Input.Keys.NUM_1 -> director.setSpeed(1f);
                case Input.Keys.NUM_2 -> director.setSpeed(2f);
                case Input.Keys.NUM_3 -> director.setSpeed(4f);
                case Input.Keys.F -> director.toggleFollow();
                case Input.Keys.F11 -> {
                    toggleFullscreen();
                    return true;
                }
                default -> {
                    return false;
                }
            }
            return true;
        }
    }

    private boolean overUi(float x, float uiY) {
        return cityMenu.contains(x, uiY)
            || sortieDialog.isOpen() || domesticDialog.isOpen()
            || courtDialog.isOpen() || diplomacyDialog.isOpen() || splitDialog.isOpen() || reformDialog.isOpen()
            || missionMenu.contains(x, uiY) || armyMenu.contains(x, uiY) || systemMenu.contains(x, uiY)
            || chrome.isOver(x, uiY)
            || (infoArmy() != null && armyPanel.contains(x, uiY))
            || (panelVisible && selectedCity != null && cityPanel.contains(x, uiY))
            || topModal() != null
            || captiveDialog.isOpen();
    }

    private void select(City city) {
        selectedCity = city;
        selected = city.hex();
        updateTitle();
    }

    // ------------------------------------------------------------------ 帧循环

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        mapCamera.resize(width, height);
        updateUiMatrix(width, height);
    }

    private void updateUiMatrix(int width, int height) {
        uiMatrix.setToOrtho2D(0, 0, width, height);
    }

    private String phaseText() {
        return switch (phase) {
            case PLANNING -> "战略阶段";
            case EXECUTING -> "第 " + Math.max(1, director.day()) + " 日 · " + (director.raining() ? "雨" : "晴")
                + (director.paused() ? " · 已暂停" : " · 战事演出 ×" + (int) director.speed());
            case OVER -> "战局已定";
        };
    }

    // ------------------------------------------------------------------ 开发演示（仅 -Djianghan.demo=目录 时启用）

    private final String demoDir = System.getProperty("jianghan.demo");
    private float demoT;
    private int demoStep;
    private float demoNextShot;
    private int demoShots;
    private String pendingShot;

    private com.jianghan.fengyun.core.ui.OfficerCard demoCard;
    private String demoCardOfficer;
    private Hex demoHex;

    /** 标题、选剧情、历史存档与读档各截一张。 */
    private boolean saveDemoTick() {
        if (!Boolean.getBoolean("jianghan.demo.save")) {
            return false;
        }
        if (pendingShot != null) {
            return true;
        }
        switch (demoStep) {
            case 0 -> {
                if (demoT >= 1.2f) {
                    pendingShot = "s01_title";
                    demoStep = 1;
                    demoT = 0;
                }
            }
            case 1 -> {
                if (demoT >= 0.6f) {
                    titleScreen.openPage(TitleScreen.Page.SCENARIO);
                    pendingShot = "s02_scenario";
                    demoStep = 2;
                    demoT = 0;
                }
            }
            case 2 -> {
                if (demoT >= 0.6f) {
                    titleScreen.selectFaction(JianghanScenario.CAO);
                    pendingShot = "s03_faction";
                    demoStep = 3;
                    demoT = 0;
                }
            }
            case 3 -> {
                if (demoT >= 0.6f) {
                    startChosenGame();
                    campaign.city("chenliu").setGold(4321);
                    pendingShot = "s04_started";
                    demoStep = 4;
                    demoT = 0;
                }
            }
            case 4 -> {
                if (demoT >= 0.8f) {
                    saveNow();
                    openSaveWindow(SaveWindow.Mode.LOAD);
                    pendingShot = "s05_saves";
                    demoStep = 5;
                    demoT = 0;
                }
            }
            case 5 -> {
                if (demoT >= 0.8f) {
                    saveWindow.close();
                    bindCampaign(JianghanScenario.create(JianghanScenario.LIU));
                    showTitle();
                    titleScreen.showHistory(saveStore.list());
                    pendingShot = "s06_history";
                    demoStep = 6;
                    demoT = 0;
                }
            }
            case 6 -> {
                if (demoT >= 0.8f) {
                    List<SaveStore.Entry> list = saveStore.list();
                    if (!list.isEmpty()) {
                        loadSave(list.get(0));
                    }
                    pendingShot = "s07_loaded";
                    demoStep = 7;
                    demoT = 0;
                }
            }
            case 7 -> {
                if (demoT >= 0.8f) {
                    System.out.println("loaded player=" + campaign.playerFactionId()
                        + " gold=" + campaign.city("chenliu").gold()
                        + " year=" + campaign.year() + " month=" + campaign.month());
                    Gdx.app.exit();
                }
            }
            default -> {
            }
        }
        if (demoT >= 20f && pendingShot == null && demoStep < 7) {
            Gdx.app.exit();
        }
        return true;
    }

    /** 界面演示：城池面板、出征页、内政页、武将详情卡、城池菜单与任务菜单各截一张。 */
    private boolean uiDemoTick() {
        if (!Boolean.getBoolean("jianghan.demo.ui")) {
            return false;
        }
        if (pendingShot != null) {
            return true;
        }
        City jl = campaign.city("xiaopei");
        float cx = layout.centerX(jl.hex());
        float cy = layout.centerY(jl.hex());
        switch (demoStep) {
            case 0 -> {
                if (demoT >= 1.5f) {
                    mapCamera.centerOn(cx, cy);
                    mapCamera.setDistance(900f);
                    onRightClick(new float[] {cx, cy, Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f});
                    pendingShot = "u01_city";
                    demoStep = 1;
                    demoT = 0;
                }
            }
            case 1 -> {
                if (demoT >= 1f) {
                    closePanel();
                    sortieDialog.open(campaign, jl);
                    pendingShot = "u02_sortie";
                    demoStep = 10;
                    demoT = 0;
                }
            }
            case 10 -> {
                // 模拟拖拽：把第一名武将拖进第三个职务槽
                sortieDialog.press(190f, 590f);
                demoStep = 11;
            }
            case 11 -> {
                sortieDialog.drag(230f, 570f);
                demoStep = 12;
            }
            case 12 -> {
                sortieDialog.drag(550f, 500f);
                demoStep = 13;
            }
            case 13 -> {
                sortieDialog.release(550f, 500f);
                pendingShot = "u02b_dragged";
                demoStep = 2;
                demoT = 0;
            }
            case 2 -> {
                if (demoT >= 1f) {
                    sortieDialog.close();
                    int k = 0;
                    for (var o : campaign.officersIn(jl.id())) {
                        if (k < com.jianghan.fengyun.sim.city.Facility.values().length) {
                            com.jianghan.fengyun.sim.economy.Supervision.assign(campaign, jl,
                                com.jianghan.fengyun.sim.city.Facility.values()[k++], o);
                        }
                    }
                    domesticDialog.open(campaign, jl);
                    pendingShot = "u03_domestic";
                    demoStep = 3;
                    demoT = 0;
                }
            }
            case 3 -> {
                if (demoT >= 1f) {
                    pendingShot = "u03b_domestic";
                    demoStep = 30;
                    demoT = 0;
                }
            }
            case 30 -> {
                if (demoT >= 1f) {
                    domesticDialog.close();
                    demoCard = new com.jianghan.fengyun.core.ui.OfficerCard();
                    demoCardOfficer = "o_p_guanyu";
                    pendingShot = "u04_card";
                    demoStep = 4;
                    demoT = 0;
                }
            }
            case 4 -> {
                if (demoT >= 1f) {
                    demoCardOfficer = "o_p_zhangfei";
                    pendingShot = "u05_card2";
                    demoStep = 5;
                    demoT = 0;
                }
            }
            case 5 -> {
                if (demoT >= 1f) {
                    demoCard = null;
                    cityMenu.open(campaign, jl, Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f,
                        Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
                    pendingShot = "u06_menu";
                    demoStep = 6;
                    demoT = 0;
                }
            }
            case 6 -> {
                if (demoT >= 1f) {
                    cityMenu.close();
                    courtDialog.open(campaign, jl, CourtDialog.Mode.REWARD);
                    pendingShot = "u06b_reward";
                    demoStep = 61;
                    demoT = 0;
                }
            }
            case 61 -> {
                if (demoT >= 1f) {
                    courtDialog.close();
                    diplomacyDialog.open(campaign, jl, DiplomacyDialog.Mode.DIPLOMACY);
                    pendingShot = "u06c_diplomacy";
                    demoStep = 62;
                    demoT = 0;
                }
            }
            case 62 -> {
                if (demoT >= 1f) {
                    float sw = Gdx.graphics.getWidth();
                    float sh = Gdx.graphics.getHeight();
                    float x0 = (sw - 780f) / 2f;
                    float y0 = (sh - 560f) / 2f;
                    float rowY = y0 + 560f - 78f - 24f - 2f * 30f + 15f;
                    diplomacyDialog.press(x0 + 22f + 40f, rowY);
                    pendingShot = "u06e_diplomacy_pick";
                    demoStep = 621;
                    demoT = 0;
                }
            }
            case 621 -> {
                if (demoT >= 1f) {
                    diplomacyDialog.scroll(8f);
                    pendingShot = "u06d_diplomacy_scroll";
                    demoStep = 63;
                    demoT = 0;
                }
            }
            case 63 -> {
                if (demoT >= 1f) {
                    diplomacyDialog.close();
                    City xy = campaign.city("xiapi");
                    openMissionMenu(new float[] {layout.centerX(xy.hex()), layout.centerY(xy.hex()),
                        Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f}, null, jl);
                    pendingShot = "u07_mission";
                    demoStep = 20;
                    demoT = 0;
                }
            }
            case 20 -> {
                missionMenu.close();
                sortieDialog.open(campaign, jl);
                Hex far = HexMath.neighbors(HexMath.neighbors(jl.hex()).get(0)).get(0);
                Army army = Armies.sortie(campaign, sortieDialog.build(far));
                sortieDialog.close();
                selectedCity = null;
                selectedArmyId = army.id();
                infoArmyId = army.id();
                System.out.println("army mission=" + army.mission() + " path=" + army.path().size());
                pendingShot = "u08_army";
                demoStep = 21;
                demoT = 0;
            }
            case 21 -> {
                infoArmyId = null;
                armyMenu.close();
                missionMenu.close();
                Army planning = selectedArmy();
                mapCamera.centerOn(layout.centerX(planning.hex()), layout.centerY(planning.hex()));
                mapCamera.setDistance(520f);
                demoHex = demoMarchHex(planning, 3);
                float[] at = armyLayer.screenOf(mapCamera.camera(), demoHex);
                onClick(new float[] {layout.centerX(demoHex), layout.centerY(demoHex), at[0],
                    Gdx.graphics.getHeight() - at[1]});
                System.out.println("click plan menu=" + missionMenu.isOpen() + " draft="
                    + (plannedRoute == null ? 0 : plannedRoute.size()) + " dest=" + demoHex);
                pendingShot = "u09_click_plan";
                demoStep = 211;
                demoT = 0;
            }
            case 211 -> {
                float[] at = armyLayer.screenOf(mapCamera.camera(), demoHex);
                onClick(new float[] {layout.centerX(demoHex), layout.centerY(demoHex), at[0],
                    Gdx.graphics.getHeight() - at[1]});
                System.out.println("left-click menu open=" + missionMenu.isOpen());
                pendingShot = "u09_reorder_menu";
                demoStep = 22;
                demoT = 0;
            }
            case 22 -> {
                boolean hit = false;
                for (float xx = 8f; xx < Gdx.graphics.getWidth() && !hit; xx += 16f) {
                    for (float yy = Gdx.graphics.getHeight() - 8f; yy > 0f && !hit; yy -= 4f) {
                        if (missionMenu.itemAt(xx, yy).filter(PopupMenu.Item::enabled).isPresent()) {
                            hit = missionMenu.click(xx, yy);
                        }
                    }
                }
                Army sel = selectedArmy();
                System.out.println("click hit=" + hit + " mission=" + (sel == null ? null : sel.mission())
                    + " path=" + (sel == null ? 0 : sel.path().size())
                    + " dest=" + (sel == null ? null : sel.destination()));
                pendingShot = "u10_after";
                demoStep = 221;
                demoT = 0;
            }
            case 221 -> {
                missionMenu.close();
                armyMenu.close();
                Army sel = selectedArmy();
                float[] at = armyLayer.screenOf(mapCamera.camera(), sel.hex());
                int sx = Math.round(at[0]);
                int sy = Math.round(Gdx.graphics.getHeight() - at[1]);
                boolean began = beginRouteDrag(sx, sy);
                Hex far = demoMarchHex(sel, 3);
                plannedRoute = com.jianghan.fengyun.sim.army.RoutePlan.dragTo(campaign, sel, plannedRoute, far);
                routeDragMoved = true;
                float[] end = armyLayer.screenOf(mapCamera.camera(), far);
                endRouteDrag(Math.round(end[0]), Math.round(Gdx.graphics.getHeight() - end[1]));
                System.out.println("drag began=" + began + " menu=" + missionMenu.isOpen() + " draft="
                    + (plannedRoute == null ? 0 : plannedRoute.size()) + " far=" + far);
                pendingShot = "u09b_drag_plan";
                demoStep = 222;
                demoT = 0;
            }
            case 222 -> {
                missionMenu.close();
                Army sel = selectedArmy();
                Hex far = demoMarchHex(sel, 2);
                plannedRoute = com.jianghan.fengyun.sim.army.RoutePlan.extend(campaign, sel, List.of(), far);
                onRightClick(new float[] {layout.centerX(far), layout.centerY(far), 640f, 360f});
                System.out.println("after draft cancel selected=" + selectedArmyId + " draft="
                    + (plannedRoute == null ? 0 : plannedRoute.size()));
                pendingShot = "u09c_draft_cancel";
                demoStep = 23;
                demoT = 0;
            }
            case 23 -> {
                Army sel = selectedArmy();
                float[] at = armyLayer.screenOf(mapCamera.camera(), sel.hex());
                onClick(new float[] {layout.centerX(sel.hex()), layout.centerY(sel.hex()), at[0] + 8f,
                    Gdx.graphics.getHeight() - at[1] - 10f});
                System.out.println("army menu open=" + armyMenu.isOpen());
                pendingShot = "u11_armymenu";
                demoStep = 231;
                demoT = 0;
            }
            case 231 -> {
                armyMenu.close();
                missionMenu.close();
                onRightClick(new float[] {layout.centerX(jl.hex()), layout.centerY(jl.hex()), 640f, 360f});
                System.out.println("after cancel selected=" + selectedArmyId + " hintArmy=" + commandableArmy());
                pendingShot = "u11b_cancel";
                demoStep = 24;
                demoT = 0;
            }
            case 24 -> {
                if (demoT >= 1f) {
                    armyMenu.close();
                    chromeHost.openOverview();
                    pendingShot = "u12_overview";
                    demoStep = 25;
                    demoT = 0;
                }
            }
            case 25 -> {
                if (demoT >= 1f) {
                    overview.close();
                    chromeHost.openIntel();
                    pendingShot = "u12b_cities";
                    demoStep = 251;
                    demoT = 0;
                }
            }
            case 251 -> {
                if (demoT >= 1f) {
                    overview.close();
                    closePanel();
                    City blank = campaign.city("xuchang");
                    float bx = layout.centerX(blank.hex());
                    float by = layout.centerY(blank.hex());
                    mapCamera.centerOn(bx, by);
                    mapCamera.setDistance(900f);
                    onRightClick(new float[] {bx, by, Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f});
                    pendingShot = "u12c_blank";
                    demoStep = 252;
                    demoT = 0;
                }
            }
            case 252 -> {
                if (demoT >= 1f) {
                    closePanel();
                    settingsWindow.open(settings, () -> applySettings(true));
                    pendingShot = "u13_settings";
                    demoStep = 26;
                    demoT = 0;
                }
            }
            case 26 -> {
                if (demoT >= 1f) {
                    settingsWindow.close();
                    Army sel = selectedArmy();
                    if (sel == null) {
                        sel = campaign.armies().stream().filter(this::isMine).findFirst().orElse(null);
                    }
                    if (sel != null) {
                        selectedCity = null;
                        selectedArmyId = sel.id();
                        infoArmyId = sel.id();
                        mapCamera.centerOn(layout.centerX(sel.hex()), layout.centerY(sel.hex()));
                        mapCamera.setDistance(900f);
                    }
                    pendingShot = "u14_armyinfo";
                    demoStep = 27;
                    demoT = 0;
                }
            }
            case 27 -> {
                if (demoT >= 1f) {
                    closePanel();
                    mapCamera.showWholeMap();
                    demoStep = 28;
                    demoT = 0;
                }
            }
            case 28 -> {
                if (demoT >= 1f) {
                    pendingShot = "u15_china";
                    demoStep = 281;
                    demoT = 0;
                }
            }
            case 281 -> {
                if (demoT >= 1f) {
                    City xy = campaign.city("xiangyang");
                    City jlCity = campaign.city("jiangling");
                    float mx = (layout.centerX(xy.hex()) + layout.centerX(jlCity.hex())) * 0.5f;
                    float my = (layout.centerY(xy.hex()) + layout.centerY(jlCity.hex())) * 0.5f;
                    mapCamera.centerOn(mx, my);
                    mapCamera.setDistance(1600f);
                    pendingShot = "u15b_jingzhou";
                    demoStep = 31;
                    demoT = 0;
                }
            }
            case 31 -> {
                if (demoT >= 1f) {
                    Army field = campaign.armies().stream().filter(this::isMine).findFirst().orElse(null);
                    if (field != null) {
                        splitDialog.open(campaign, field);
                    }
                    pendingShot = "u16_split";
                    demoStep = 32;
                    demoT = 0;
                }
            }
            case 32 -> {
                if (demoT >= 1f) {
                    splitDialog.close();
                    Army field = campaign.armies().stream().filter(this::isMine).findFirst().orElse(null);
                    if (field != null) {
                        reformDialog.open(campaign, field);
                    }
                    pendingShot = "u16b_reform";
                    demoStep = 321;
                    demoT = 0;
                }
            }
            case 321 -> {
                if (demoT >= 1f) {
                    reformDialog.close();
                    Army field = campaign.armies().stream().filter(this::isMine).findFirst().orElse(null);
                    if (field != null && field.men() >= Armies.MIN_SPLIT * 2) {
                        String vanLead = firstVanGeneral(field);
                        int men = defaultSplitMen(field);
                        if (vanLead != null && Armies.splitBlocker(campaign, field, vanLead, men).isEmpty()) {
                            Army van = Armies.split(campaign, field, vanLead, men);
                            armyLayer.syncAll(campaign, 0f);
                            selectedArmyId = van.id();
                            mapCamera.centerOn(layout.centerX(van.hex()), layout.centerY(van.hex()));
                            mapCamera.setDistance(700f);
                        }
                    }
                    pendingShot = "u17_split_done";
                    demoStep = 33;
                    demoT = 0;
                }
            }
            case 33 -> {
                if (demoT >= 1f) {
                    Army field = campaign.armies().stream().filter(this::isMine)
                        .max(java.util.Comparator.comparingInt(Army::men)).orElse(null);
                    if (field != null) {
                        float sx = Gdx.graphics.getWidth() / 2f;
                        float sy = Gdx.graphics.getHeight() / 2f;
                        openArmyMenu(new float[] {layout.centerX(field.hex()), layout.centerY(field.hex()), sx, sy}, field);
                    }
                    pendingShot = "u18_merge_menu";
                    demoStep = 7;
                    demoT = 0;
                }
            }
            case 7 -> {
                if (demoT >= 1f) {
                    closePanel();
                    var hold = map.landmarkNamed("樊城");
                    mapCamera.centerOn(layout.centerX(hold.hex()), layout.centerY(hold.hex()));
                    mapCamera.setDistance(720f);
                    pendingShot = "u19_fancheng";
                    demoStep = 70;
                    demoT = 0;
                }
            }
            case 70 -> {
                if (demoT >= 1f) {
                    var hold = map.landmarkNamed("樊城");
                    float[] at = landmarkScreen(hold.hex());
                    onRightClick(new float[] {layout.centerX(hold.hex()), layout.centerY(hold.hex()), at[0], at[1]});
                    pendingShot = "u20_fancheng_info";
                    demoStep = 71;
                    demoT = 0;
                }
            }
            case 71 -> {
                if (demoT >= 1f) {
                    terrainInfo = null;
                    var hold = map.landmarkNamed("樊城");
                    Army field = campaign.armies().stream().filter(this::isMine).findFirst().orElse(null);
                    if (field != null) {
                        selectedArmyId = field.id();
                        float[] at = landmarkScreen(hold.hex());
                        openMissionMenu(new float[] {layout.centerX(hold.hex()), layout.centerY(hold.hex()), at[0], at[1]},
                            field, null);
                    }
                    pendingShot = "u21_build_hold";
                    demoStep = 72;
                    demoT = 0;
                }
            }
            case 72 -> {
                if (demoT >= 1f) {
                    closePanel();
                    var pass = map.landmarkNamed("虎牢关");
                    mapCamera.setDistance(560f);
                    mapCamera.centerOn(layout.centerX(pass.hex()), layout.centerY(pass.hex()));
                    pendingShot = "u22_hulao";
                    demoStep = 73;
                    demoT = 0;
                }
            }
            case 73 -> {
                if (demoT >= 1f) {
                    closePanel();
                    City home = campaign.city("xiaopei");
                    Hex campHex = HexMath.neighbors(home.hex()).stream()
                        .filter(h -> map.contains(h) && Marching.baseEnterCost(map.terrainAt(h)) != Marching.BLOCKED
                            && campaign.cityAt(h).isEmpty() && map.terrainAt(h) != Terrain.RIVER)
                        .findFirst().orElse(home.hex());
                    var camp = new com.jianghan.fengyun.sim.army.WorkSite(
                        com.jianghan.fengyun.sim.army.WorkSite.Kind.CAMP, campHex, home.factionId());
                    camp.markPaid();
                    camp.addDay();
                    campaign.sites().add(camp);
                    var hold = map.landmarkNamed("樊城");
                    hold.advance(JianghanScenario.LIUBIAO);
                    map.set(hold.hex(), Terrain.FORT);
                    var fort = new com.jianghan.fengyun.sim.army.WorkSite(
                        com.jianghan.fengyun.sim.army.WorkSite.Kind.FORTRESS, hold.hex(), JianghanScenario.LIUBIAO);
                    fort.markPaid();
                    for (int i = 0; i < fort.kind().days(); i++) {
                        fort.addDay();
                    }
                    campaign.sites().add(fort);
                    mapCamera.centerOn(layout.centerX(campHex), layout.centerY(campHex));
                    mapCamera.setDistance(460f);
                    pendingShot = "u23_camp";
                    demoStep = 74;
                    demoT = 0;
                }
            }
            case 74 -> {
                if (demoT >= 1f) {
                    City home = campaign.city("xiaopei");
                    mapCamera.centerOn(layout.centerX(home.hex()), layout.centerY(home.hex()));
                    mapCamera.setDistance(700f);
                    pendingShot = "u24_wall";
                    demoStep = 75;
                    demoT = 0;
                }
            }
            case 75 -> {
                if (demoT >= 1f) {
                    var hold = map.landmarkNamed("樊城");
                    mapCamera.centerOn(layout.centerX(hold.hex()), layout.centerY(hold.hex()));
                    mapCamera.setDistance(480f);
                    pendingShot = "u25_fortress";
                    demoStep = 76;
                    demoT = 0;
                }
            }
            case 76 -> {
                if (demoT >= 1f) {
                    City home = campaign.city("jiangling");
                    Hex ferryHex = HexMath.neighbors(home.hex()).stream()
                        .filter(campaign::isRiverbank)
                        .filter(h -> campaign.sites().stream().noneMatch(s -> s.hex().equals(h)))
                        .findFirst().orElse(null);
                    if (ferryHex != null) {
                        var ferry = new com.jianghan.fengyun.sim.army.WorkSite(
                            com.jianghan.fengyun.sim.army.WorkSite.Kind.FERRY, ferryHex, home.factionId());
                        ferry.markPaid();
                        for (int i = 0; i < ferry.kind().days(); i++) {
                            ferry.addDay();
                        }
                        campaign.sites().add(ferry);
                        mapCamera.centerOn(layout.centerX(ferryHex), layout.centerY(ferryHex));
                        mapCamera.setDistance(460f);
                        float[] at = landmarkScreen(ferryHex);
                        selectedCity = null;
                        infoArmyId = null;
                        terrainInfo = ferryHex;
                        terrainInfoX = at[0];
                        terrainInfoY = Gdx.graphics.getHeight() - at[1];
                    }
                    pendingShot = "u26_ferry";
                    demoStep = 77;
                    demoT = 0;
                }
            }
            default -> {
                if (demoT >= 1f) {
                    Gdx.app.exit();
                }
            }
        }
        return true;
    }

    /** 地标格投影到屏幕，返回点击用的坐标（y 向下）。 */
    private float[] landmarkScreen(Hex hex) {
        com.badlogic.gdx.math.Vector3 v = new com.badlogic.gdx.math.Vector3(
            layout.centerX(hex), layout.centerY(hex), terrain.heightAt(layout.centerX(hex), layout.centerY(hex)));
        mapCamera.camera().project(v);
        return new float[] {v.x, Gdx.graphics.getHeight() - v.y};
    }

    private void demoTick(float delta) {
        demoT += delta;
        if (saveDemoTick()) {
            return;
        }
        if (uiDemoTick()) {
            return;
        }
        if (Boolean.getBoolean("jianghan.demo.captive")) {
            if (pendingShot == null && demoStep == 0 && demoT >= 1.2f) {
                pendingShot = "c01_captive";
                demoStep = 1;
            } else if (pendingShot == null && demoStep == 1 && demoT >= 2.0f) {
                if (campaign.hasPlayerPendingCaptives()) {
                    String officerId = campaign.pendingCaptives().get(0).officerId();
                    onCaptiveResult(CaptiveDisposition.apply(campaign, officerId, CaptiveDisposition.Choice.HOLD));
                    captiveDialog.showIfNeeded(campaign.hasPlayerPendingCaptives());
                }
                pendingShot = "c02_held";
                demoStep = 2;
            } else if (pendingShot == null && demoStep == 2 && demoT >= 3.2f) {
                Gdx.app.exit();
            }
            return;
        }
        switch (demoStep) {
            case 0 -> {
                if (demoT >= 1.5f) {
                    City c = campaign.city(System.getProperty("jianghan.city", "xiaopei"));
                    mapCamera.centerOn(layout.centerX(c.hex()), layout.centerY(c.hex()));
                    mapCamera.setDistance(900f);
                    onRightClick(new float[] {layout.centerX(c.hex()), layout.centerY(c.hex()),
                        Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f});
                    pendingShot = "01_city";
                    demoStep++;
                }
            }
            case 1 -> {
                if (demoT >= 3f) {
                    closePanel();
                    if (Boolean.getBoolean("jianghan.terrain")) {
                        Hex n = HexMath.neighbors(campaign.city("xiaopei").hex()).get(2);
                        onRightClick(new float[] {layout.centerX(n), layout.centerY(n),
                            Gdx.graphics.getWidth() / 2f, Gdx.graphics.getHeight() / 2f});
                        pendingShot = "02_terrain";
                        demoStep = 99;
                        demoT = 0;
                        return;
                    }
                    sortieDialog.open(campaign, campaign.city("xiaopei"));
                    pendingShot = "02_dialog";
                    demoStep++;
                }
            }
            case 2 -> {
                if (demoT >= 4.5f) {
                    Hex target = campaign.city("xiapi").hex();
                    if (Boolean.getBoolean("jianghan.weak")) {
                        City xy = campaign.city("xiapi");
                        xy.setWall(0);
                        for (TroopType t : TroopType.values()) {
                            xy.pool().setReady(t, 0);
                        }
                        for (Faction f : campaign.factions()) {
                            if (f.isPlayer()) {
                                campaign.found(f.id());
                            }
                        }
                    }
                    System.out.println("demo problem=" + sortieDialog.problem());
                    Army army = Armies.sortie(campaign, sortieDialog.build(target));
                    sortieDialog.close();
                    selectedArmyId = army.id();
                    mapCamera.setDistance(1100f);
                    pendingShot = "03_army";
                    demoStep++;
                }
            }
            case 3 -> {
                if (demoT >= 6f) {
                    endStrategy();
                    mapCamera.setDistance(Float.parseFloat(System.getProperty("jianghan.zoom", "650")));
                    director.setSpeed(2f);
                    demoNextShot = demoT + 1f;
                    demoStep++;
                }
            }
            default -> {
                if (phase == Phase.PLANNING && demoShots > 6 && demoShots < 56) {
                    endStrategy();
                }
                if (demoT >= demoNextShot && demoShots < Integer.getInteger("jianghan.shots", 60)) {
                    pendingShot = String.format("w_%02d", demoShots++);
                    demoNextShot = demoT + Float.parseFloat(System.getProperty("jianghan.gap", "1.0"));
                } else if (demoShots >= Integer.getInteger("jianghan.shots", 60) && pendingShot == null) {
                    Gdx.app.exit();
                }
            }
        }
    }

    /** 演示用：从部队出发、距离合适且走得通的空格。 */
    private Hex demoMarchHex(Army army, int dist) {
        for (int d = dist; d <= dist + 2; d++) {
            for (int dq = -d; dq <= d; dq++) {
                for (int dr = -d; dr <= d; dr++) {
                    Hex h = new Hex(army.hex().q() + dq, army.hex().r() + dr);
                    if (HexMath.distance(army.hex(), h) != d || !map.contains(h)) {
                        continue;
                    }
                    if (!com.jianghan.fengyun.sim.army.Armies.passable(campaign, h) || campaign.cityAt(h).isPresent()) {
                        continue;
                    }
                    if (campaign.findRoute(army.hex(), h, List.of(com.jianghan.fengyun.sim.army.TroopType.INFANTRY),
                        campaign.raining(), army.factionId()) != null) {
                        return h;
                    }
                }
            }
        }
        return army.hex();
    }

    private void saveDemoShot() {
        int w = Gdx.graphics.getBackBufferWidth();
        int h = Gdx.graphics.getBackBufferHeight();
        System.out.println("size " + w + "x" + h + " logical " + Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight());
        com.badlogic.gdx.graphics.Pixmap pm = com.badlogic.gdx.utils.ScreenUtils.getFrameBufferPixmap(0, 0, w, h);
        com.badlogic.gdx.graphics.Pixmap flipped = new com.badlogic.gdx.graphics.Pixmap(w, h, pm.getFormat());
        java.nio.ByteBuffer src = pm.getPixels();
        java.nio.ByteBuffer dst = flipped.getPixels();
        int row = w * 4;
        byte[] line = new byte[row];
        for (int y = 0; y < h; y++) {
            src.position((h - 1 - y) * row);
            src.get(line);
            dst.position(y * row);
            dst.put(line);
        }
        src.position(0);
        for (int i = 3; i < w * h * 4; i += 4) {
            dst.put(i, (byte) 0xFF);
        }
        dst.position(0);
        com.badlogic.gdx.graphics.PixmapIO.writePNG(Gdx.files.absolute(demoDir + "/" + pendingShot + ".png"), flipped);
        pm.dispose();
        flipped.dispose();
        System.out.println("shot " + pendingShot + " day=" + director.day() + " phase=" + phase);
        pendingShot = null;
    }

    @Override
    public void render() {
        float delta = Math.min(0.1f, Gdx.graphics.getDeltaTime());
        time += delta;
        if (demoDir != null) {
            demoTick(delta);
        }
        if (!titleOpen) {
            mapCamera.update(delta);
            handleHotkeys();
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.F11)
            || (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) && Gdx.input.isKeyJustPressed(Input.Keys.ENTER))) {
            toggleFullscreen();
        }

        if (titleOpen) {
            effects.update(delta);
        } else if (phase == Phase.EXECUTING) {
            director.update(delta);
            if (!director.running() && phase == Phase.EXECUTING && !campaign.hasPlayerPendingCaptives()) {
                phase = Phase.PLANNING;
            }
        } else {
            effects.update(delta);
        }
        if (!titleOpen) {
            boolean captiveReady = campaign.hasPlayerPendingCaptives()
                && (!director.running() || director.waitingForCaptives());
            captiveDialog.showIfNeeded(captiveReady);
        }
        if (!titleOpen && !director.running()) {
            armyLayer.syncAll(campaign, delta);
        }
        if (!titleOpen) {
            armyLayer.tick(delta);
        }
        if (selectedArmyId != null && selectedArmy() == null) {
            selectedArmyId = null;
        }
        if (infoArmyId != null && infoArmy() == null) {
            infoArmyId = null;
        }

        float w = Gdx.graphics.getWidth();
        float h = Gdx.graphics.getHeight();

        hovered = null;
        int mx = Gdx.input.getX();
        int my = Gdx.input.getY();
        boolean overPanel = overUi(mx, h - my);
        if (!overPanel && !minimap.containsScreen(mx, my) && mx >= 0 && my >= 0 && mx < w && my < h && mapCamera.pickGround(mx, my, hit)) {
            Hex under = layout.hexAt(hit[0], hit[1]);
            hovered = map.contains(under) ? under : null;
        }
        updateRoutePreview();

        Gdx.gl.glClearColor(CLEAR_R, CLEAR_G, CLEAR_B, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        Hex shown = selectedCity != null ? selectedCity.hex() : selected;
        boolean planningGrid = phase == Phase.PLANNING
            && (commandableArmy() != null || (plannedRoute != null && plannedRoute.size() > 1));
        terrainRenderer.setShowGrid(phase != Phase.EXECUTING && (settings.showGrid || planningGrid));
        terrainRenderer.render(mapCamera.camera(), mapCamera.distance(), delta, centerOf(hovered), centerOf(shown));

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        uiShapes.setProjectionMatrix(uiMatrix);
        batch.setProjectionMatrix(uiMatrix);
        if (showHexTypes) {
            hexLabels.draw(batch, fonts.mark(), mapCamera, map);
        }
        roadLayer.draw(uiShapes, mapCamera.camera(), map, mapCamera.distance());
        terrainRenderer.renderStructures(mapCamera.camera(), mapCamera.distance());
        cityMarkers.draw(uiShapes, batch, fonts.label(), mapCamera.camera(), mapCamera.distance(),
            campaign, selectedCity);
        landmarkMarkers.draw(uiShapes, batch, fonts.label(), mapCamera.camera(), mapCamera.distance(), campaign);

        drawRoutes();
        armyLayer.drawSites(uiShapes, batch, fonts, mapCamera.camera(), mapCamera.distance(), campaign);
        armyLayer.draw(uiShapes, batch, fonts, mapCamera.camera(), mapCamera.distance(), campaign,
            selectedArmyId, time);
        effects.drawShapes(uiShapes, mapCamera.camera());
        effects.drawText(batch, fonts.title(), mapCamera.camera());
        drawSiegeInfo();

        minimap.layout(w);
        minimap.draw(uiShapes, batch, campaign, selectedCity);

        panelVisible = false;
        if (selectedCity != null) {
            float[] at = cityMarkers.screenPosition(mapCamera.camera(), selectedCity);
            if (at != null) {
                cityPanel.layout(at[0], at[1], campaign.officersIn(selectedCity.id()).size(), w, h);
                if (radarVisible) {
                    cityPanel.keepClearOf(minimap.left(), minimap.top() + 34f, w, h);
                }
                panelVisible = true;
                cityPanel.draw(uiShapes, batch, fonts, campaign, selectedCity, mx, h - my);
            }
        }
        Army info = infoArmy();
        if (info != null) {
            armyPanel.draw(uiShapes, batch, fonts, campaign, info, w, h,
                phase == Phase.PLANNING, armyActions, mx, h - my,
                radarVisible ? minimap.top() + 34f : 0f,
                radarVisible ? minimap.left() : 0f);
        }
        if (terrainInfo != null && !cityMenu.isOpen()) {
            drawTerrainInfo();
        }
        boolean modal = sortieDialog.isOpen() || domesticDialog.isOpen() || courtDialog.isOpen()
            || diplomacyDialog.isOpen() || splitDialog.isOpen() || reformDialog.isOpen() || gameOverText != null
            || topModal() != null;
        chromeState.phaseText = phaseText();
        chromeState.executing = phase == Phase.EXECUTING;
        chromeState.blocked = modal || phase == Phase.OVER || targeting;
        chromeState.paused = director.paused();
        chromeState.speed = director.speed();
        chromeState.follow = director.follow();
        chromeState.armyInfo = settings.armyInfo;
        chromeState.grid = settings.showGrid;
        chromeState.radarVisible = radarVisible;
        chromeState.radarLeft = minimap.left();
        chromeState.radarTop = minimap.top();
        chromeState.radarWidth = minimap.outerWidth();
        if (!titleOpen) {
        chrome.draw(uiShapes, batch, fonts, campaign, w, h, chromeState, chromeHost, mx, h - my);
        cityMenu.draw(uiShapes, batch, fonts, mx, h - my);
        missionMenu.draw(uiShapes, batch, fonts, mx, h - my);
        armyMenu.draw(uiShapes, batch, fonts, mx, h - my);
        systemMenu.draw(uiShapes, batch, fonts, mx, h - my);
        if (targeting) {
            drawTargetingHint(w, h, "点击出征目标格   ·   右键 / Esc 取消");
        } else if (commandableArmy() != null && !missionMenu.isOpen() && !armyMenu.isOpen()) {
            drawTargetingHint(w, h, "左键点格或拖动军旗规划路线，再点终点下达   ·   右键或 Esc 取消");
        }
        drawHoverTip(mx, my, w, h, overPanel);
        sortieDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        domesticDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        courtDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        diplomacyDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        splitDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        reformDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        captiveDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        if (demoCard != null) {
            demoCard.draw(uiShapes, batch, fonts, campaign, campaign.officer(demoCardOfficer), w / 2f - 200f, h / 2f + 100f, w, h);
        }
        overview.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        helpWindow.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        settingsWindow.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        confirmWindow.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        saveWindow.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        } 
        if (titleOpen) {
            titleScreen.draw(uiShapes, batch, fonts, w, h, mx, h - my);
            confirmWindow.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        }
        toast.draw(uiShapes, batch, fonts, delta, w);
        drawGameOver(w, h, mx, h - my);
        if (!titleOpen) {
            captiveDialog.draw(uiShapes, batch, fonts, w, h, mx, h - my);
        }
        if (pendingShot != null) {
            saveDemoShot();
        }
    }

    private void handleHotkeys() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.F3)) {
            terrainRenderer.setDebugTerrain(!terrainRenderer.debugTerrain());
            updateTitle();
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.T)) {
            settings.showHexTypes = !settings.showHexTypes;
            applySettings(true);
            toast.show(settings.showHexTypes ? "地形标注：开（拉近到能看清格子时显示）" : "地形标注：关", true);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
            settings.musicOn = !settings.musicOn;
            applySettings(true);
            toast.show(music.available() ? (settings.musicOn ? "音乐：开（" + settings.musicVolume + "%）" : "音乐：静音")
                : "没有可用的音频设备", music.available() && settings.musicOn);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT_BRACKET) || Gdx.input.isKeyJustPressed(Input.Keys.RIGHT_BRACKET)) {
            int delta = Gdx.input.isKeyJustPressed(Input.Keys.RIGHT_BRACKET) ? 10 : -10;
            settings.musicVolume = Math.max(0, Math.min(100, settings.musicVolume + delta));
            if (settings.musicVolume > 0) {
                settings.musicOn = true;
            }
            applySettings(true);
            toast.show("音乐音量 " + settings.musicVolume + "%", true);
        }
        music.setMood(phase == Phase.EXECUTING ? MusicDirector.Mood.BATTLE : MusicDirector.Mood.DOMESTIC);
        if (battleSfx != null) {
            battleSfx.setBed(phase == Phase.EXECUTING && settings.musicOn);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.G)) {
            settings.showGrid = !settings.showGrid;
            applySettings(true);
        }
        armyLayer.setSuppressed(ctrlHeld());
        if (terrainRenderer.debugTerrain() && Gdx.graphics.getFrameId() % 30 == 0) {
            Gdx.graphics.setTitle(TITLE + "  |  FPS " + Gdx.graphics.getFramesPerSecond());
        }
    }

    // ------------------------------------------------------------------ 路线、提示与浮层

    /** 悬停格变化时重新算一次预览路线：出征选目标时从出发城算，选中己方军队时从军队所在格算。 */
    private void updateRoutePreview() {
        if (hovered == null) {
            if (!targeting) {
                routePreview = null;
                routeFor = null;
            }
            return;
        }
        Army sel = selectedArmy();
        boolean wanted = targeting || (sel != null && isMine(sel) && phase == Phase.PLANNING);
        if (!wanted) {
            routePreview = null;
            routeFor = null;
            return;
        }
        if (hovered.equals(routeFor)) {
            return;
        }
        routeFor = hovered;
        if (targeting) {
            City c = sortieDialog.city();
            routePreview = campaign.findRoute(c.hex(), hovered, List.of(TroopType.INFANTRY), campaign.raining());
        } else {
            List<TroopType> troops = new ArrayList<>();
            for (FormationSlot s : sel.slots()) {
                if (s.men() > 0) {
                    troops.add(s.troop());
                }
            }
            Hex from = plannedRoute != null && plannedRoute.size() > 1
                ? plannedRoute.get(plannedRoute.size() - 1) : sel.hex();
            if (hovered.equals(from)) {
                routePreview = null;
            } else {
                routePreview = campaign.findRoute(from, hovered, troops, campaign.raining(), sel.factionId());
            }
        }
    }

    private void drawRoutes() {
        Army sel = selectedArmy();
        if (sel != null && sel.hasRoute()) {
            armyLayer.drawRoute(uiShapes, mapCamera.camera(), sel.path(), sel.pathIndex(),
                isMine(sel) ? planRoute : enemyRoute);
        }
        if (plannedRoute != null && plannedRoute.size() > 1) {
            armyLayer.drawRoute(uiShapes, mapCamera.camera(), plannedRoute, 0, planRoute);
        }
        if (routePreview != null && routePreview.size() > 1) {
            armyLayer.drawRoute(uiShapes, mapCamera.camera(), routePreview, 0, hoverRoute);
        }
        if (sel != null && sel.hasRoute() && sel.mission() != null) {
            float[] at = armyLayer.screenOf(mapCamera.camera(), sel.path().get(sel.path().size() - 1));
            if (at != null) {
                int eta = Armies.etaDays(campaign, sel);
                String text = sel.mission().describe() + (eta > 0 ? " · 约 " + eta + " 日" : "");
                overlay.begin(-1, -1);
                float tw = overlay.width(fonts.body(), text) + 16f;
                overlay.rect(at[0] - tw / 2f - 1f, at[1] + 8f, tw + 2f, 26f, Canvas.EDGE);
                overlay.rect(at[0] - tw / 2f, at[1] + 9f, tw, 24f, new Color(0.08f, 0.09f, 0.08f, 0.92f));
                overlay.text(fonts.body(), text, at[0] - tw / 2f + 8f, at[1] + 29f, Canvas.ACCENT);
                overlay.flush(uiShapes, batch);
            }
        }
    }

    private void drawSiegeInfo() {
        WarDirector.SiegeInfo info = director.siege();
        if (info == null) {
            return;
        }
        City city = campaign.city(info.cityId());
        float[] at = cityMarkers.screenPosition(mapCamera.camera(), city);
        if (at == null) {
            return;
        }
        float bw = 210f;
        float bx = at[0] - bw / 2f;
        float by = at[1] + 70f;
        overlay.begin(-1, -1);
        overlay.panel(bx, by, bw, 54f);
        overlay.text(fonts.body(), city.name() + " 攻防", bx + 10f, by + 46f, Canvas.ACCENT);
        overlay.text(fonts.body(), "城墙 " + info.wall() + "/" + info.wallMax(), bx + 10f, by + 26f, Canvas.TEXT);
        overlay.text(fonts.body(), "守军 " + String.format("%,d", info.garrison()), bx + 110f, by + 26f, Canvas.TEXT);
        float frac = info.wallMax() == 0 ? 0f : Math.max(0f, Math.min(1f, info.wall() / (float) info.wallMax()));
        overlay.rect(bx + 10f, by + 6f, bw - 20f, 6f, new Color(0.2f, 0.2f, 0.18f, 1f));
        overlay.rect(bx + 10f, by + 6f, (bw - 20f) * frac, 6f, new Color(0.86f, 0.74f, 0.50f, 1f));
        overlay.flush(uiShapes, batch);
    }

    private void drawTargetingHint(float w, float h, String text) {
        overlay.begin(-1, -1);
        float bw = 560f;
        float bx = (w - bw) / 2f;
        overlay.panel(bx, h - 150f, bw, 44f);
        overlay.text(fonts.title(), text, bx + 28f, h - 118f, Canvas.ACCENT);
        overlay.flush(uiShapes, batch);
    }

    private void drawGameOver(float w, float h, float mx, float my) {
        if (gameOverText == null) {
            return;
        }
        overlay.begin(mx, my);
        overlay.rect(0, 0, w, h, new Color(0f, 0f, 0f, 0.5f));
        float bw = 560f;
        float bh = 190f;
        float bx = (w - bw) / 2f;
        float by = (h - bh) / 2f;
        overlay.panel(bx, by, bw, bh);
        float tw = overlay.width(fonts.title(), gameOverText);
        overlay.text(fonts.title(), gameOverText, bx + (bw - tw) / 2f, by + bh - 56f, Canvas.ACCENT);
        overlay.button(fonts, "继续观战", bx + (bw - 160f) / 2f, by + 30f, 160f, 46f, true, () -> gameOverText = null);
        overlay.flush(uiShapes, batch);
    }

    /** 简易情报：鼠标停在城池或军旗上约 0.35 秒后出现；有窗口或菜单时不显示。 */
    private void drawHoverTip(int mx, int my, float w, float h, boolean overPanel) {
        boolean blocked = overPanel || targeting || sortieDialog.isOpen() || domesticDialog.isOpen()
            || courtDialog.isOpen() || diplomacyDialog.isOpen() || splitDialog.isOpen()
            || reformDialog.isOpen()
            || cityMenu.isOpen() || missionMenu.isOpen() || armyMenu.isOpen() || systemMenu.isOpen()
            || topModal() != null || selectedCity != null || infoArmyId != null || terrainInfo != null
            || ctrlHeld();
        String key = null;
        String title = null;
        int rgb = 0xC8B070;
        List<String> lines = new ArrayList<>();
        if (!blocked && hovered != null) {
            String armyId = armyLayer.armyAt(mapCamera.camera(), mapCamera.distance(), campaign, mx, h - my);
            if (armyId != null) {
                Army a = armyOf(armyId);
                if (a != null) {
                    key = "army:" + armyId;
                    title = campaign.bannerText(a) + "字旗 · " + campaign.officer(a.generalId()).name();
                    rgb = campaign.faction(a.factionId()).colorRgb();
                    int need = com.jianghan.fengyun.sim.army.CombatStats.dailyFoodNeed(a.men(), a.wounded(), true);
                    int days = need == 0 ? 0 : a.food() / need;
                    lines.add(campaign.faction(a.factionId()).name() + "军 · 兵力 " + String.format("%,d", a.men()));
                    lines.add("军粮 " + days + " 日 · " + (a.mission() == null ? "原地待命" : a.mission().describe()));
                    lines.add(com.jianghan.fengyun.sim.army.SupplyLine.open(campaign, a) ? "粮道畅通" : "粮道已断");
                }
            } else {
                City city = campaign.cityAt(hovered).orElse(null);
                if (city == null) {
                    city = cityMarkers.cityAt(mapCamera.camera(), mapCamera.distance(), campaign, mx, my);
                }
                if (city != null) {
                    key = "city:" + city.id();
                    title = city.name() + " · " + campaign.factionName(city.factionId());
                    rgb = campaign.factionColor(city.factionId());
                    lines.add("兵力 " + String.format("%,d", city.pool().total()) + " · 民心 " + city.loyalty());
                    if (campaign.playerOwns(city.factionId())) {
                        lines.add("金 " + String.format("%,d", city.gold()) + " · 粮 " + String.format("%,d", city.food()));
                    }
                }
            }
        }
        if (key == null) {
            hoverKey = null;
            return;
        }
        if (!key.equals(hoverKey)) {
            hoverKey = key;
            hoverSince = time;
            return;
        }
        if (time - hoverSince < 0.35f) {
            return;
        }
        hoverTip.draw(uiShapes, batch, fonts, title, rgb, lines, mx, h - my, w, h);
    }

    private String workLine(Hex hex) {
        var city = campaign.cityAt(hex).orElse(null);
        if (city != null) {
            return "城墙 " + city.wall() + "/" + city.wallMax();
        }
        String ferry = campaign.hasFerry(hex) ? "渡口 · 无耐久 · 不能屯兵" : null;
        for (var site : campaign.sites()) {
            if (!site.hex().equals(hex) || !site.done()) {
                continue;
            }
            if (site.durabilityMax() > 0) {
                return site.kind().label() + " 耐久 " + site.durability() + "/" + site.durabilityMax()
                    + (ferry == null ? "" : " · 渡口");
            }
        }
        return ferry == null ? "无工事" : ferry;
    }

    /** 右键空地弹出的地形信息：地形、归属势力、格坐标和步兵入格行军耗费。 */
    private void drawTerrainInfo() {
        Hex hex = terrainInfo;
        Terrain t = map.terrainAt(hex);
        String owner = campaign.territory().factionAt(WorldMap.colOf(hex), hex.r())
            .map(id -> campaign.faction(id).name() + "境").orElse("无主之地");
        int cost = Marching.enterCost(map, null, hex, List.of(TroopType.INFANTRY), false);
        var mark = map.landmarkAt(hex);
        var road = map.roadAt(hex);
        String place = mark == null ? t.label() : mark.name() + " · " + t.label();
        String roadText = road == com.jianghan.fengyun.sim.world.RoadGrade.NONE ? "无道路" : road.label();
        String workText = workLine(hex);
        String[] lines = {
            place,
            owner + " · 格 (" + hex.q() + "," + hex.r() + ")",
            roadText,
            workText,
            cost == Marching.BLOCKED ? "步兵不可通行" : "步兵入格耗 " + cost + " 点行军力"};
        float bw = 0f;
        for (String line : lines) {
            glyphsForTooltip.setText(fonts.body(), line);
            bw = Math.max(bw, glyphsForTooltip.width);
        }
        bw += 28f;
        float bh = 20f + lines.length * 24f;
        float bx = Math.max(6f, Math.min(terrainInfoX + 14f, Gdx.graphics.getWidth() - bw - 6f));
        float by = Math.max(6f, Math.min(terrainInfoY - bh - 6f, Gdx.graphics.getHeight() - bh - 6f));
        uiShapes.begin(ShapeRenderer.ShapeType.Filled);
        uiShapes.setColor(0.05f, 0.07f, 0.06f, 0.94f);
        uiShapes.rect(bx, by, bw, bh);
        int rgb = t.rgb();
        uiShapes.setColor(((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1f);
        uiShapes.rect(bx, by, 5f, bh);
        uiShapes.end();
        batch.begin();
        for (int i = 0; i < lines.length; i++) {
            if (i == 0) {
                fonts.title().setColor(0.96f, 0.82f, 0.45f, 1f);
                fonts.title().draw(batch, lines[i], bx + 16f, by + bh - 10f);
            } else {
                fonts.body().setColor(0.82f, 0.80f, 0.72f, 1f);
                fonts.body().draw(batch, lines[i], bx + 16f, by + bh - 12f - i * 24f - 6f);
            }
        }
        batch.end();
    }

    private float[] centerOf(Hex hex) {
        if (hex == null) {
            return null;
        }
        return new float[] {layout.centerX(hex), layout.centerY(hex)};
    }

    private void updateTitle() {
        if (selectedCity != null) {
            Gdx.graphics.setTitle(TITLE + "  |  " + selectedCity.name());
        } else if (selected != null) {
            Gdx.graphics.setTitle(TITLE + "  |  格 (" + selected.q() + "," + selected.r() + ")  "
                + map.terrainAt(selected).label());
        } else {
            Gdx.graphics.setTitle(TITLE);
        }
    }

    @Override
    public void dispose() {
        terrainRenderer.close();
        cityMarkers.close();
        music.close();
        if (battleSfx != null) {
            battleSfx.close();
        }
        Portraits.disposeAll();
        com.jianghan.fengyun.core.war.TroopSprites.disposeAll();
        uiShapes.dispose();
        batch.dispose();
        fonts.close();
    }
}
