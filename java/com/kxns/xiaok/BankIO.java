package com.kxns.xiaok;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** 题库导入/导出：JSON 数组 / CSV(逗号或制表符) —— 全部本地，不走网络 */
public final class BankIO {

    private BankIO() {}

    private static final java.util.Set<String> UNKNOWN_SEEN = new java.util.HashSet<>();

    /** 自学习：未命中的题干 + 选项写进 unknown.jsonl（题库管理里可查看/补答案） */
    public static synchronized void recordUnknown(android.content.Context ctx, String stem, java.util.List<String> opts) {
        try {
            String key = Bank.norm(stem);
            if (key.isEmpty() || !UNKNOWN_SEEN.add(key)) return;
            java.io.File dir;
            java.io.File[] ds = ctx.getExternalMediaDirs();
            dir = (ds != null && ds.length > 0 && ds[0] != null) ? ds[0] : ctx.getExternalFilesDir(null);
            if (dir == null) return;
            if (!dir.exists()) dir.mkdirs();
            java.io.File f = new java.io.File(dir, "unknown.jsonl");
            StringBuilder sb = new StringBuilder();
            sb.append("{\"q\":\"").append(esc(stem)).append("\",\"opts\":[");
            for (int i = 0; i < opts.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append("\"").append(esc(opts.get(i))).append("\"");
            }
            sb.append("]}\n");
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f, true);
            fo.write(sb.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Throwable ignore) {}
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    public static String srcName = "导入";

    private static String shortName(String name) {
        if (name == null) return "导入";
        String s = name;
        int i = s.lastIndexOf('/');
        if (i >= 0) s = s.substring(i + 1);
        if (s.length() > 40) s = s.substring(0, 40);
        return s.isEmpty() ? "导入" : s;
    }

    /** 从流里导入，返回解析到的条数（0=失败）
     *  支持：JSON / CSV / TSV / TXT / XLSX / XLS / DOCX / DOC */
    public static int importStream(InputStream in, String name) throws Exception {
        srcName = shortName(name);
        String lower = (name == null ? "" : name).toLowerCase();
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) return addRows(ExcelImport.importExcel(in, lower));
        if (lower.endsWith(".docx")) {
            byte[] bs = readAll(in);
            int c = addRows(OfficeIO.parseDocx(new java.io.ByteArrayInputStream(bs)));
            if (c == 0) c = addRows(TextBankIO.parseText(OfficeIO.docxLines(new java.io.ByteArrayInputStream(bs))));
            return c;
        }
        if (lower.endsWith(".doc")) return addRows(TextBankIO.parseText(OfficeIO.docText(in)));
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        String text = new String(bo.toByteArray(), "UTF-8");
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        int c = 0;
        if (lower.endsWith(".txt")) {
            c = addRows(TextBankIO.parseText(java.util.Arrays.asList(text.split("\\r?\\n"))));
            if (c == 0) c = importCsv(text);
        } else if (lower.endsWith(".csv") || lower.endsWith(".tsv")) {
            c = importCsv(text);
        } else {
            c = importJson(text);
            if (c == 0) c = importCsv(text);
        }
        return c;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        return bo.toByteArray();
    }

    private static int addRows(java.util.List<String[]> rows) {
        int c = 0;
        if (rows == null) return 0;
        for (String[] r : rows) {
            if (r == null || r.length < 2) continue;
            String q = r[0] == null ? "" : r[0].trim();
            String a = r[1] == null ? "" : r[1].trim();
            String e = r.length > 2 && r[2] != null ? r[2] : "";
            if (q.isEmpty() || a.isEmpty()) continue;
            Bank.addItem(q, a, e, srcName);
            c++;
        }
        return c;
    }

    private static int importJson(String text) {
        try {
            JSONArray arr = new JSONArray(text);
            int c = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String q = o.optString("q", o.optString("question", "")).trim();
                String a = o.optString("a", o.optString("answer", "")).trim();
                String e = o.optString("e", o.optString("explain", ""));
                if (q.isEmpty() || a.isEmpty()) continue;
                Bank.addItem(q, a, e, srcName);
                c++;
            }
            return c;
        } catch (Throwable t) {
            return importJsonLines(text);
        }
    }

    /**  的 JSON-lines（QuestionModel gson 行）：{"q":..,"ans":"A","a":["1","2"]} */
    private static int importJsonLines(String text) {
        int c = 0;
        for (String line : text.split("\\r?\\n")) {
            line = line.trim();
            if (!line.startsWith("{")) continue;
            try {
                JSONObject o = new JSONObject(line);
                String q = o.optString("q", "").trim();
                String ans = o.optString("ans", "").trim();
                if (q.isEmpty() || ans.isEmpty()) continue;
                JSONArray arr = o.optJSONArray("a");
                java.util.List<String> opts = new java.util.ArrayList<>();
                if (arr != null) for (int i = 0; i < arr.length(); i++) opts.add(arr.optString(i, ""));
                if (opts.isEmpty()) {
                    if ("TY对正确√✔".contains(ans)) { ans = "A"; opts.add("正确"); opts.add("错误"); }
                    else if ("FN错错误×".contains(ans)) { ans = "B"; opts.add("正确"); opts.add("错误"); }
                }
                if (opts.isEmpty()) continue;
                StringBuilder sb = new StringBuilder();
                boolean ok = true;
                for (int i = 0; i < ans.length(); i++) {
                    char ch = ans.charAt(i);
                    int idx = ch - 'A';
                    if (ch < 'A' || ch > 'Z' || idx >= opts.size()) { ok = false; break; }
                    if (sb.length() > 0) sb.append('|');
                    sb.append(opts.get(idx));
                }
                if (!ok || sb.length() == 0) continue;
                Bank.addItem(q, sb.toString(), "", srcName);
                c++;
            } catch (Throwable ignore) {}
        }
        return c;
    }

    private static int importCsv(String text) {
        int c = 0;
        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String[] f = line.contains("\t") ? line.split("\t") : line.split(",");
            if (f.length < 2) continue;
            String q = f[0].trim();
            String a = f[1].trim();
            String e = f.length >= 3 ? f[2].trim() : "";
            if (q.equalsIgnoreCase("q") || q.equalsIgnoreCase("question") || q.equals("题目")) continue;
            if (q.isEmpty() || a.isEmpty()) continue;
            Bank.addItem(q, a, e, srcName);
            c++;
        }
        return c;
    }

    /** 导出成 JSON 字符串 */
    public static String exportJson() {
        JSONArray arr = new JSONArray();
        for (Bank.Item it : Bank.ITEMS) {
            try {
                JSONObject o = new JSONObject();
                o.put("q", it.q);
                o.put("a", it.a);
                o.put("e", it.e);
                arr.put(o);
            } catch (Throwable ignored) {}
        }
        return arr.toString();
    }
}
