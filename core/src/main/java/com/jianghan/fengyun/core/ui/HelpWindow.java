package com.jianghan.fengyun.core.ui;

/** 操作说明（设计书 15.4 的点击约定与快捷键）。 */
public final class HelpWindow extends ModalWindow {

    private static final String[][] SECTIONS = {
        {"地图", "拖动 / WASD / 方向键平移　·　滚轮缩放　·　全屏时鼠标贴边自动滚动　·　小地图点击或拖动跳转"},
        {"左键", "己方城池：内政、出征、外交与计略。君主与义兄弟不必褒奖　·　己方军旗：部队指令"},
        {"", "选中部队后点空格或拖动军旗规划路线，再点终点下达；点敌军或敌城立刻选攻击任务"},
        {"右键", "未选中时：城池、军旗看信息，空地看地形　·　有草稿时先取消草稿　·　已选中部队或出征选目标时：取消"},
        {"回合", "Enter：结束战略（战事演出中：跳过）　·　空格：暂停　·　1 / 2 / 3：×1 / ×2 / ×4　·　F：镜头跟随"},
        {"俘获", "攻下城池后若俘获武将，须选择抓、放或招降；君主较难抓住，抓住后还可斩杀。招降君主成功则其城池尽归我方"},
        {"显示", "F11 或 Alt+Enter：全屏 / 窗口　·　G：格子　·　T：地形标注　·　Ctrl：暂时隐藏部队标识"},
        {"音乐", "M：静音（同时关掉音乐和战斗音效）　·　[ ]：音量减 / 加　·　以上都可在「机能」→「环境设置」里调"},
        {"其他", "Esc：关闭窗口或菜单、取消选中　·　菜单打开时右键先关菜单　·　鼠标停在城池或军旗上会出现简易情报"},
    };

    @Override
    protected float width() {
        return 920f;
    }

    @Override
    protected float height() {
        return 460f;
    }

    @Override
    protected String title() {
        return "帮助 · 操作说明";
    }

    @Override
    protected void content(UiFonts fonts, float left, float top, float w) {
        float y = top;
        for (String[] s : SECTIONS) {
            if (!s[0].isEmpty()) {
                canvas.text(fonts.body(), "◆ " + s[0], left, y, Canvas.ACCENT);
            }
            canvas.text(fonts.body(), s[1], left + 70f, y, Canvas.TEXT);
            y -= 38f;
        }
    }
}
