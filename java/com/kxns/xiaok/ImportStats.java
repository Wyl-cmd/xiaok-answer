package com.kxns.xiaok;

import java.util.ArrayList;
import java.util.List;

/** 导入统计与跳过原因（GLM 建议：别静默丢题） */
public final class ImportStats {
    public static int skipped = 0;
    public static final List<String> reasons = new ArrayList<>();
    public static String info = "";

    private ImportStats() {}

    public static void reset() {
        skipped = 0;
        reasons.clear();
        info = "";
    }

    public static void skip(String why) {
        skipped++;
        if (reasons.size() < 12) reasons.add(why);
    }

    public static String summary() {
        if (skipped == 0) return "";
        StringBuilder sb = new StringBuilder("；跳过 ").append(skipped).append(" 题：");
        for (int i = 0; i < reasons.size(); i++) {
            if (i > 0) sb.append("；");
            sb.append(reasons.get(i));
        }
        if (skipped > reasons.size()) sb.append(" …");
        return sb.toString();
    }
}
