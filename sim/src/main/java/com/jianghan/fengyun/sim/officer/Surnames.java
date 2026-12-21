package com.jianghan.fengyun.sim.officer;

import java.util.List;

/** 姓氏提取：复姓按名单识别，其余取第一个字。 */
public final class Surnames {

    private static final List<String> COMPOUND = List.of(
        "诸葛", "司马", "夏侯", "公孙", "太史", "皇甫", "欧阳", "令狐", "慕容", "上官", "司徒", "端木", "东方", "尉迟");

    private Surnames() {
    }

    public static String of(String fullName) {
        for (String s : COMPOUND) {
            if (fullName.startsWith(s)) {
                return s;
            }
        }
        return fullName.substring(0, 1);
    }
}