package com.jianghan.fengyun.sim.city;

/**
 * 在城池上可以下达的行动。内政不再逐条下令，改由设施监管武将每旬自动办事（设计书 4.4）。
 */
public enum CityAction {
    FOUND("建立国号", Category.DOMESTIC, true),
    MARCH("出征", Category.MILITARY, true),
    TRANSFER("调兵", Category.MILITARY, false);

    /** 行动类别。 */
    public enum Category {
        DOMESTIC("内政"),
        MILITARY("军事");

        private final String label;

        Category(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final String label;
    private final Category category;
    private final boolean implemented;

    CityAction(String label, Category category, boolean implemented) {
        this.label = label;
        this.category = category;
        this.implemented = implemented;
    }

    public String label() {
        return label;
    }

    public Category category() {
        return category;
    }

    /** 规则是否已经实现；未实现的行动在菜单里灰显，注明「未开放」。 */
    public boolean implemented() {
        return implemented;
    }
}
