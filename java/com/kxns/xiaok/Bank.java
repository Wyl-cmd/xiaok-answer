package com.kxns.xiaok;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 本地题库：内置 assets/questions.json + 可选外部 JSON。全部离线。
 *  匹配：精确 → TF-IDF 余弦 + LCS 相似度（借鉴  的本地索引思路） */
public final class Bank {

    public static final class Item {
        public final String q;        // 题干原文
        public final String a;        // 答案文本（与选项文字一致）
        public final String e;        // 解析（可空）
        public final String normQ;    // 归一化题干
        public String src = "内置";    // 来源题库名
        Map<String, Double> vec;      // TF-IDF 向量

        Item(String q, String a, String e) {
            this.q = q;
            this.a = a == null ? "" : a;
            this.e = e == null ? "" : e;
            this.normQ = Bank.norm(q);
        }
    }

    public static final List<Item> ITEMS = new ArrayList<>();
    private static boolean sLoaded = false;
    private static boolean sDirty = true;
    private static Map<String, Integer> sDf = new HashMap<>();
    private static int sN = 0;
    public static String sourceInfo = "";
    public static final java.util.Set<String> DISABLED = new java.util.HashSet<>();
    public static double lastBest = 0;
    public static android.content.SharedPreferences sPrefs;

    private Bank() {}

    public static synchronized void load(Context ctx) {
        if (sLoaded) return;
        sLoaded = true;
        try {
            sPrefs = ctx.getSharedPreferences("kxns_bank", 0);
            DISABLED.clear();
            java.util.Set<String> d = sPrefs.getStringSet("disabled", null);
            if (d != null) DISABLED.addAll(d);
        } catch (Throwable ignore) {}
        try {
            readStream(ctx.getAssets().open("questions.json"));
        } catch (Throwable t) {
            Log.w("KXNS", "load assets bank: " + t);
        }
        int n0 = ITEMS.size();
        // 外部题库（可选）：用户自己放的 JSON
        String[] paths = {
                new File(ctx.getExternalFilesDir(null), "bank.json").getAbsolutePath(),
                "/sdcard/Download/小K题库.json",
                "/sdcard/小K题库.json"
        };
        int ext = 0;
        for (String p : paths) {
            try {
                File f = new File(p);
                if (f.exists() && f.canRead()) {
                    int before = ITEMS.size();
                    readStream(new FileInputStream(f));
                    ext += ITEMS.size() - before;
                }
            } catch (Throwable ignored) {}
        }
        rebuildIndex();
        sourceInfo = "内置 " + n0 + " 题" + (ext > 0 ? ("，外部 " + ext + " 题") : "");
        Log.i("KXNS", "bank loaded: " + ITEMS.size() + " items; " + sourceInfo);
    }

    /** 重新加载题库 + 重建索引（导入新题后调用） */
    public static synchronized void reload(Context ctx) {
        ITEMS.clear();
        sLoaded = false;
        sDirty = true;
        load(ctx);
    }

    private static void readStream(InputStream in) {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONArray arr = new JSONArray(new String(bo.toByteArray(), "UTF-8"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String q = o.optString("q", "").trim();
                String a = o.optString("a", "").trim();
                if (q.isEmpty() || a.isEmpty()) continue;
                ITEMS.add(new Item(q, a, o.optString("e", "")));
            }
            sDirty = true;
        } catch (Throwable t) {
            Log.w("KXNS", "readStream err: " + t);
        }
    }

    /** 加入一条（归一化题干去重） */
    public static synchronized void addItem(String q, String a, String e) {
        addItem(q, a, e, "内置");
    }

    public static synchronized void addItem(String q, String a, String e, String src) {
        if (q == null || a == null) return;
        q = q.trim(); a = a.trim();
        if (q.isEmpty() || a.isEmpty()) return;
        String nq = norm(q);
        for (Item it : ITEMS) if (it.normQ.equals(nq)) return;
        Item it = new Item(q, a, e == null ? "" : e);
        if (src != null && !src.isEmpty()) it.src = src;
        ITEMS.add(it);
        sDirty = true;
    }

    // ----- 题库管理（启用/禁用/删除/统计）
    public static synchronized void setSourceEnabled(String src, boolean on) {
        if (on) DISABLED.remove(src); else DISABLED.add(src);
        try {
            if (sPrefs != null) sPrefs.edit().putStringSet("disabled", new java.util.HashSet<>(DISABLED)).apply();
        } catch (Throwable ignore) {}
    }

    public static synchronized void deleteSource(String src) {
        ITEMS.removeIf(it -> src.equals(it.src));
        DISABLED.remove(src);
        sDirty = true;
    }

    public static java.util.LinkedHashMap<String, Integer> sourceCounts() {
        java.util.LinkedHashMap<String, Integer> m = new java.util.LinkedHashMap<>();
        for (Item it : ITEMS) {
            Integer v = m.get(it.src);
            m.put(it.src, v == null ? 1 : v + 1);
        }
        return m;
    }

    /** 重建 TF-IDF 索引 */
    private static synchronized void rebuildIndex() {
        sDf = new HashMap<>();
        sN = ITEMS.size();
        for (Item it : ITEMS) {
            for (String t : terms(it.normQ)) {
                Integer v = sDf.get(t);
                sDf.put(t, v == null ? 1 : v + 1);
            }
        }
        for (Item it : ITEMS) it.vec = tfidf(it.normQ);
        sDirty = false;
        Log.i("KXNS", "index rebuilt: N=" + sN + " df=" + sDf.size());
    }

    /** 归一化：去空白/标点、全角转半角、小写 */
    public static String norm(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0xFF01 && c <= 0xFF5E) c = (char) (c - 0xFEE0);   // 全角 → 半角
            if (c == 0x3000) c = ' ';
            if (c == '“' || c == '”' || c == '‘' || c == '’') continue;
            if (Character.isWhitespace(c)) continue;
            if ("，。？！、；：,.?!;:\"'“”‘’()（）[]【】{}《》<>…—-_/\\|".indexOf(c) >= 0) continue;
            if (c >= 'A' && c <= 'Z') c = (char) (c + 32);
            sb.append(c);
        }
        return sb.toString();
    }

    /** 分词：字符 bigram（中文无空格，用 bigram 当 term） */
    private static List<String> terms(String n) {
        List<String> out = new ArrayList<>();
        if (n == null) return out;
        if (n.length() == 1) { out.add(n); return out; }
        for (int i = 0; i + 1 < n.length(); i++) out.add(n.substring(i, i + 2));
        return out;
    }

    private static Map<String, Double> tfidf(String n) {
        Map<String, Double> vec = new HashMap<>();
        List<String> ts = terms(n);
        if (ts.isEmpty() || sN == 0) return vec;
        Map<String, Integer> tf = new HashMap<>();
        for (String t : ts) {
            Integer v = tf.get(t);
            tf.put(t, v == null ? 1 : v + 1);
        }
        double norm2 = 0;
        for (Map.Entry<String, Integer> e : tf.entrySet()) {
            Integer df = sDf.get(e.getKey());
            double idf = Math.log((sN + 1.0) / ((df == null ? 0 : df) + 1.0)) + 1.0;
            double w = (1.0 + Math.log(e.getValue())) * idf;
            vec.put(e.getKey(), w);
            norm2 += w * w;
        }
        double len = Math.sqrt(norm2);
        if (len > 0) for (Map.Entry<String, Double> e : vec.entrySet()) e.setValue(e.getValue() / len);
        return vec;
    }

    private static double cos(Map<String, Double> a, Map<String, Double> b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) return 0;
        Map<String, Double> small = a.size() <= b.size() ? a : b;
        Map<String, Double> big = small == a ? b : a;
        double s = 0;
        for (Map.Entry<String, Double> e : small.entrySet()) {
            Double v = big.get(e.getKey());
            if (v != null) s += e.getValue() * v;
        }
        return s;
    }

    /** 字符级 LCS 长度 */
    private static int lcs(String a, String b) {
        int n = a.length(), m = b.length();
        if (n == 0 || m == 0) return 0;
        int[] prev = new int[m + 1], cur = new int[m + 1];
        for (int i = 1; i <= n; i++) {
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                cur[j] = ca == b.charAt(j - 1) ? prev[j - 1] + 1 : Math.max(prev[j], cur[j - 1]);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[m];
    }

    /** 综合得分：0.65*TF-IDF 余弦 + 0.35*LCS 比率 */
    public static double score(String normQ, Item it) {
        if (normQ.equals(it.normQ)) return 1.0;
        double c = cos(tfidf(normQ), it.vec);
        int l = lcs(normQ, it.normQ);
        double lr = (double) l / Math.max(1, Math.max(normQ.length(), it.normQ.length()));
        return 0.65 * c + 0.35 * lr;
    }

    /** 在题库里找最匹配的一题 */
    public static Item search(String stem) {
        if (sDirty) rebuildIndex();
        String n = norm(stem);
        if (n.length() < 4) return null;
        for (Item it : ITEMS) if (it.normQ.equals(n) && !DISABLED.contains(it.src)) return it;
        Item best = null;
        double bestS = 0;
        for (Item it : ITEMS) {
            if (DISABLED.contains(it.src)) continue;
            double s = score(n, it);
            if (s > bestS) { bestS = s; best = it; }
        }
        Log.i("KXNS", "search best=" + String.format("%.3f", bestS) + " for " + stem);
        lastBest = bestS;
        if (best != null && bestS >= 0.55) return best;
        return null;
    }

    /** 双条件兜底：题干分不够，但候选的答案文字正好是屏幕上某个选项 → 也算命中 */
    public static Item search(String stem, java.util.List<String> opts) {
        Item it = search(stem);
        if (it != null) return it;
        if (opts == null || opts.size() < 2) return null;
        if (sDirty) rebuildIndex();
        String n = norm(stem);
        if (n.length() < 4) return null;
        Item best = null;
        double bs = 0;
        for (Item c : ITEMS) {
            if (DISABLED.contains(c.src)) continue;
            double s = score(n, c);
            if (s < 0.30) continue;
            String an = norm(c.a);
            if (an.isEmpty()) continue;
            boolean hit = false;
            for (String o : opts) {
                String on = norm(o);
                if (on.isEmpty()) continue;
                if (on.equals(an) || an.contains(on) || on.contains(an)) { hit = true; break; }
            }
            if (hit && s > bs) { bs = s; best = c; }
        }
        if (best != null) Log.i("KXNS", "dual-hit best=" + String.format("%.2f", bs) + " " + best.a);
        return best;
    }

    /** 兼容：旧的 bigram Dice（保留备用） */
    public static double dice(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        if (a.length() < 2 || b.length() < 2) return 0;
        HashMap<String, Integer> m = new HashMap<>();
        for (int i = 0; i < a.length() - 1; i++) {
            String g = a.substring(i, i + 2);
            Integer v = m.get(g);
            m.put(g, v == null ? 1 : v + 1);
        }
        int inter = 0;
        for (int i = 0; i < b.length() - 1; i++) {
            String g = b.substring(i, i + 2);
            Integer v = m.get(g);
            if (v != null && v > 0) { inter++; m.put(g, v - 1); }
        }
        return 2.0 * inter / ((a.length() - 1) + (b.length() - 1));
    }
}
