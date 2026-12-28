package com.kxns.xiaok;

/** GLM 规范里的 Tuning 常量集中处（改这里就能调参） */
public final class Tuning {
    // 表头识别
    public static final int HEADER_SCAN_ROWS = 10;
    public static final double HEADER_MIN_WEIGHT = 2.0;
    public static final double HEADER_MIN_COVERAGE = 0.6;
    // 词匹配
    public static final double WEAK_WORD = 0.6;
    public static final double CONTAIN_FACTOR = 0.8;
    public static final int MAX_SUFFIX = 6;
    // 候选裁剪
    public static final int S_TOP = 3;
    public static final int A_TOP = 2;
    public static final double A_MIN = 0.35;
    public static final double N_MIN = 0.5;
    public static final int MAX_OPTIONS = 8;
    // 答案
    public static final int SHORT_ANSWER_LEN = 8;
    // 试算
    public static final int TRIAL_ROWS_1 = 100;
    public static final int TRIAL_ROWS_2 = 300;
    public static final int TRIAL_TOP = 5;
    public static final double TIER1 = 0.65;
    public static final double TIER2 = 0.45;
    public static final double AMBIGUOUS_MARGIN = 0.03;
    public static final double DEFAULT_MIN_VALID = 0.3;
    // 题号序列
    public static final int SEQ_MIN_LEN = 3;
    public static final double SEQ_MIN_COVERAGE = 0.8;
    public static final double SEQ_GOOD_RATIO = 0.9;

    private Tuning() {}
}
