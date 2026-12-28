package com.kxns.xiaok;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 按 GLM 的规范做的 Excel 导入流水线（xlsx/xls）：
 *  RawGrid → 归一化 → 表头识别（词表打分）→ 映射 → RowParser → 题
 *  表头识别不到 → 回退默认映射（0=题干 1=答案 2+=选项）。 */
public final class ExcelImport {

    private ExcelImport() {}

    static final class Mapping {
        int stem = 0, ans = 1, optStart = 2, optEnd = -1;
        int headerRow = -1;
        boolean fromHeader = false;
    }

    public static final class Analysis {
        public List<List<String>> grid;
        public Mapping m;
    }

    /** 第 1 阶段：读网格 + 定映射（不写题库，供预览/可调） */
    public static Analysis analyze(InputStream in, String lowerName) throws Exception {
        Analysis a = new Analysis();
        a.grid = lowerName.endsWith(".xls") ? readXlsGrid(in) : readXlsxGrid(in);
        normalize(a.grid);
        if (a.grid.isEmpty()) return a;
        a.m = detect(a.grid);
        if (!a.m.fromHeader) a.m = profileMapping(a.grid);
        return a;
    }

    /** 第 2 阶段：按给定映射构建题目 */
    public static List<String[]> build(Analysis a) {
        List<String[]> out = new ArrayList<>();
        if (a == null || a.grid == null || a.m == null) return out;
        int start = a.m.headerRow >= 0 ? a.m.headerRow + 1 : 0;
        for (int r = start; r < a.grid.size(); r++) parseRow(a.grid, r, a.m, out);
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        List<String[]> dedup = new ArrayList<>();
        for (String[] r : out) {
            String k = Bank.norm(r[0]);
            if (seen.add(k)) dedup.add(r);
        }
        ImportStats.info = a.m.fromHeader
                ? ("表头：第" + (a.m.headerRow + 1) + "行；题干列" + (a.m.stem + 1) + " 答案列" + (a.m.ans + 1)
                   + " 选项列" + (a.m.optStart + 1) + "-" + (a.m.optEnd + 1))
                : ("无表头：列特征推断（题干列" + (a.m.stem + 1) + " 答案列" + (a.m.ans + 1) + "）");
        return dedup;
    }

    public static List<String[]> importExcel(InputStream in, String lowerName) throws Exception {
        return build(analyze(in, lowerName));
    }

    /** 无表头时的列特征评分 → 候选映射（GLM 规范第 3 节） */
    static Mapping profileMapping(List<List<String>> grid) {
        Mapping def = new Mapping();
        int cols = 0;
        for (List<String> r : grid) cols = Math.max(cols, r.size());
        if (cols < 2 || grid.size() < 2) return def;

        int[] ansLike = new int[cols], qMark = new int[cols], nonEmpty = new int[cols], lenSum = new int[cols];
        for (List<String> row : grid) {
            for (int c = 0; c < cols; c++) {
                String v = c < row.size() ? row.get(c) : "";
                if (v == null || v.isEmpty()) continue;
                nonEmpty[c]++;
                lenSum[c] += v.length();
                if (looksAnswer(v)) ansLike[c]++;
                if (v.contains("?") || v.contains("？")) qMark[c]++;
            }
        }
        int stem = 0, ans = 1;
        double bestQ = -1;
        for (int c = 0; c < cols; c++) {
            double s = qMark[c] * 100.0 + (nonEmpty[c] > 0 ? (double) lenSum[c] / nonEmpty[c] : 0);
            if (s > bestQ) { bestQ = s; stem = c; }
        }
        double bestA = -1;
        for (int c = 0; c < cols; c++) {
            if (c == stem || nonEmpty[c] == 0) continue;
            double s = (double) ansLike[c] / nonEmpty[c];
            if (s > bestA) { bestA = s; ans = c; }
        }
        Mapping m = new Mapping();
        m.stem = stem;
        m.ans = ans;
        List<Integer> optCols = new ArrayList<>();
        for (int c = 0; c < cols; c++) if (c != stem && c != ans) optCols.add(c);
        if (!optCols.isEmpty()) { m.optStart = optCols.get(0); m.optEnd = optCols.get(optCols.size() - 1); }
        // 试算：数一下能解出答案的行数，跟默认映射比
        int vProfile = countValid(grid, m), vDefault = countValid(grid, def);
        return vProfile >= vDefault ? m : def;
    }

    static boolean looksAnswer(String v) {
        String t = v.trim();
        if (t.matches("[A-Ha-h]{1,3}")) return true;
        return "对错正确错误×√✔TYFN".contains(t);
    }

    static int countValid(List<List<String>> grid, Mapping m) {
        int n = 0;
        for (int r = 0; r < grid.size(); r++) {
            List<String> row = grid.get(r);
            String q = cell(row, m.stem), ans = cell(row, m.ans);
            if (q.isEmpty() || ans.isEmpty()) continue;
            String an = ans.toUpperCase().replaceAll("[^A-Z对错正确错误×√✔]", "");
            if (an.isEmpty()) continue;
            n++;
        }
        return n;
    }

    // ---------------------------------------------------------------- 读取网格
    static List<List<String>> readXlsxGrid(InputStream in) throws Exception {
        Map<String, byte[]> z = unzip(in);
        List<String> ss = new ArrayList<>();
        byte[] sst = z.get("xl/sharedStrings.xml");
        if (sst != null) {
            String shared = new String(sst, "UTF-8");
            Matcher mSi = Pattern.compile("<si>(.*?)</si>", Pattern.DOTALL).matcher(shared);
            while (mSi.find()) {
                String block = mSi.group(1);
                StringBuilder sb = new StringBuilder();
                Matcher mT = Pattern.compile("<t[^>]*>(.*?)</t>", Pattern.DOTALL).matcher(block);
                while (mT.find()) sb.append(unescape(mT.group(1)));
                ss.add(sb.toString());
            }
        }
        List<List<String>> grid = new ArrayList<>();
        List<String> sheetKeys = new ArrayList<>();
        for (String k : z.keySet()) {
            if (k.startsWith("xl/worksheets/sheet") && k.endsWith(".xml")) sheetKeys.add(k);
        }
        java.util.Collections.sort(sheetKeys);
        for (String sk : sheetKeys) {
            String sheet = new String(z.get(sk), "UTF-8");
            List<List<String>> sgrid = new ArrayList<>();
            Matcher mRow = Pattern.compile("<row[^>]*>(.*?)</row>", Pattern.DOTALL).matcher(sheet);
            while (mRow.find()) {
                Map<Integer, String> cells = new HashMap<>();
                Matcher mC = Pattern.compile("<c([^>]*)>(.*?)</c>", Pattern.DOTALL).matcher(mRow.group(1));
                while (mC.find()) {
                    String attrs = mC.group(1);
                    Matcher mRef = Pattern.compile("r=\"([A-Z]+)\\d+\"").matcher(attrs);
                    if (!mRef.find()) continue;
                    int col = colIndex(mRef.group(1));
                    String inner = mC.group(2);
                    String val = "";
                    Matcher mV = Pattern.compile("<v>(.*?)</v>", Pattern.DOTALL).matcher(inner);
                    if (mV.find()) {
                        val = mV.group(1);
                        if (attrs.contains("t=\"s\"")) {
                            try { val = ss.get(Integer.parseInt(val.trim())); } catch (Throwable ignore) {}
                        }
                    } else {
                        Matcher mT = Pattern.compile("<t[^>]*>(.*?)</t>", Pattern.DOTALL).matcher(inner);
                        if (mT.find()) val = mT.group(1);
                    }
                    cells.put(col, unescape(val).trim());
                }
                int maxCol = -1;
                for (Integer k : cells.keySet()) if (k != null && k > maxCol) maxCol = k;
                List<String> row = new ArrayList<>();
                for (int c = 0; c <= maxCol; c++) row.add(cells.getOrDefault(c, ""));
                sgrid.add(row);
            }
            // 合并单元格：<mergeCell ref="A1:C1"/> → 用左上角的值填满
            Matcher mM = Pattern.compile("<mergeCell[^>]*ref=\"([A-Z]+)(\\d+):([A-Z]+)(\\d+)\"").matcher(sheet);
            while (mM.find()) {
                int c1 = colIndex(mM.group(1)), r1 = Integer.parseInt(mM.group(2)) - 1;
                int c2 = colIndex(mM.group(3)), r2 = Integer.parseInt(mM.group(4)) - 1;
                fillMerge(sgrid, r1, c1, r2, c2);
            }
            grid.addAll(sgrid);
        }
        return grid;
    }

    static void fillMerge(List<List<String>> g, int r1, int c1, int r2, int c2) {
        if (r1 < 0 || c1 < 0 || r1 >= g.size()) return;
        List<String> first = g.get(r1);
        String v = c1 < first.size() ? first.get(c1) : "";
        for (int r = r1; r <= r2 && r < g.size(); r++) {
            List<String> row = g.get(r);
            while (row.size() <= c2) row.add("");
            for (int c = c1; c <= c2; c++) if (row.get(c).isEmpty()) row.set(c, v);
        }
    }

    static List<List<String>> readXlsGrid(InputStream in) throws Exception {
        List<List<String>> grid = new ArrayList<>();
        Class<?> hwCls = Class.forName("org.apache.poi.hssf.usermodel.HSSFWorkbook");
        Object wb = hwCls.getConstructor(InputStream.class).newInstance(in);
        int nSheets = (Integer) hwCls.getMethod("getNumberOfSheets").invoke(wb);
        for (int si = 0; si < nSheets; si++) {
            Object sheet = hwCls.getMethod("getSheetAt", int.class).invoke(wb, si);
            List<List<String>> sgrid = new ArrayList<>();
            int lastRow = (Integer) sheet.getClass().getMethod("getLastRowNum").invoke(sheet);
            for (int r = 0; r <= lastRow; r++) {
                Object row = sheet.getClass().getMethod("getRow", int.class).invoke(sheet, r);
                List<String> cells = new ArrayList<>();
                if (row != null) {
                    int lastCell = ((Number) row.getClass().getMethod("getLastCellNum").invoke(row)).intValue();
                    for (int c = 0; c < lastCell; c++) {
                        Object cell = row.getClass().getMethod("getCell", int.class).invoke(row, c);
                        cells.add(cell == null ? "" : cellText(cell));
                    }
                }
                sgrid.add(cells);
            }
            try {
                int nMr = (Integer) sheet.getClass().getMethod("getNumMergedRegions").invoke(sheet);
                for (int i = 0; i < nMr; i++) {
                    Object cr = sheet.getClass().getMethod("getMergedRegion", int.class).invoke(sheet, i);
                    int r1 = (Integer) cr.getClass().getMethod("getFirstRow").invoke(cr);
                    int c1 = (Integer) cr.getClass().getMethod("getFirstColumn").invoke(cr);
                    int r2 = (Integer) cr.getClass().getMethod("getLastRow").invoke(cr);
                    int c2 = (Integer) cr.getClass().getMethod("getLastColumn").invoke(cr);
                    fillMerge(sgrid, r1, c1, r2, c2);
                }
            } catch (Throwable ignore) {}
            grid.addAll(sgrid);
        }
        try { wb.getClass().getMethod("close").invoke(wb); } catch (Throwable ignore) {}
        return grid;
    }

    private static String cellText(Object cell) {
        try {
            int type = (Integer) cell.getClass().getMethod("getCellType").invoke(cell);
            if (type == 1) return (String) cell.getClass().getMethod("getStringCellValue").invoke(cell);
            if (type == 0) {
                double d = (Double) cell.getClass().getMethod("getNumericCellValue").invoke(cell);
                return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
            }
            if (type == 4) return String.valueOf(cell.getClass().getMethod("getBooleanCellValue").invoke(cell));
            if (type == 2) {
                try { return (String) cell.getClass().getMethod("getStringCellValue").invoke(cell); } catch (Throwable ignore) {}
            }
        } catch (Throwable ignore) {}
        return "";
    }

    // ---------------------------------------------------------------- 归一化
    static void normalize(List<List<String>> grid) {
        for (List<String> row : grid) {
            for (int i = 0; i < row.size(); i++) row.set(i, halfAlnum(row.get(i)));
        }
        grid.removeIf(r -> {
            for (String s : r) if (s != null && !s.trim().isEmpty()) return false;
            return true;
        });
    }

    /** 只把 全角字母/数字 转半角（不动中文标点） */
    static String halfAlnum(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0xFF10 && c <= 0xFF19) c = (char) (c - 0xFEE0);
            else if (c >= 0xFF21 && c <= 0xFF3A) c = (char) (c - 0xFEE0);
            else if (c >= 0xFF41 && c <= 0xFF5A) c = (char) (c - 0xFEE0);
            sb.append(c);
        }
        return sb.toString().trim();
    }

    static int colIndex(String letters) {
        int n = 0;
        for (int i = 0; i < letters.length(); i++) n = n * 26 + (letters.charAt(i) - 'A' + 1);
        return n - 1;
    }

    static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&amp;", "&");
    }

    static Map<String, byte[]> unzip(InputStream in) throws Exception {
        Map<String, byte[]> z = new HashMap<>();
        ZipInputStream zi = new ZipInputStream(in);
        ZipEntry e;
        byte[] buf = new byte[8192];
        while ((e = zi.getNextEntry()) != null) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            int n;
            while ((n = zi.read(buf)) > 0) bo.write(buf, 0, n);
            z.put(e.getName(), bo.toByteArray());
        }
        zi.close();
        return z;
    }

    // ---------------------------------------------------------------- 表头识别
    static final String[] W_STEM = {"题干", "题目", "问题", "试题", "题目内容", "question", "stem"};
    static final String[] W_ANS = {"答案", "正确答案", "参考答案", "answer", "key"};
    static final String[] W_OPT = {"选项", "选项a", "选项b", "选项c", "选项d", "option"};
    static final String[] W_NUM = {"序号", "编号", "题号", "no", "id"};
    static final String[] W_ANA = {"解析", "分析", "说明", "explain"};

    static int weight(String cell) {
        String s = Bank.norm(cell);
        if (s.isEmpty()) return 0;
        for (String w : W_STEM) if (s.contains(w)) return 3;
        for (String w : W_ANS) if (s.contains(w)) return 3;
        for (String w : W_OPT) if (s.contains(w)) return 2;
        for (String w : W_NUM) if (s.contains(w)) return 1;
        for (String w : W_ANA) if (s.contains(w)) return 1;
        if (s.matches("[a-h]")) return 1;
        return 0;
    }

    static Mapping detect(List<List<String>> grid) {
        Mapping def = new Mapping();
        int scan = Math.min(Tuning.HEADER_SCAN_ROWS, grid.size());
        for (int r = 0; r < scan; r++) {
            List<String> row = grid.get(r);
            int sum = 0, hit = 0, nonEmpty = 0;
            for (String c : row) {
                if (c == null || c.trim().isEmpty()) continue;
                nonEmpty++;
                int w = weight(c);
                if (w > 0) hit++;
                sum += w;
            }
            if (nonEmpty == 0) continue;
            if (sum >= Tuning.HEADER_MIN_WEIGHT && (double) hit / nonEmpty >= Tuning.HEADER_MIN_COVERAGE) {
                Mapping m = new Mapping();
                m.headerRow = r;
                m.fromHeader = true;
                int optFirst = -1, optLast = -1;
                for (int c = 0; c < row.size(); c++) {
                    String s = Bank.norm(row.get(c));
                    if (s.isEmpty()) continue;
                    if (containsAny(s, W_STEM)) m.stem = c;
                    else if (containsAny(s, W_ANS)) m.ans = c;
                    else if (containsAny(s, W_OPT) || s.matches("[a-h]")) {
                        if (optFirst < 0) optFirst = c;
                        optLast = c;
                    }
                }
                if (optFirst >= 0) { m.optStart = optFirst; m.optEnd = optLast; }
                return m;
            }
        }
        return def;
    }

    static boolean containsAny(String s, String[] words) {
        for (String w : words) if (s.contains(w)) return true;
        return false;
    }

    // ---------------------------------------------------------------- 行解析（照抄约定）
    static String cell(List<String> row, int idx) {
        if (row == null || idx < 0 || idx >= row.size()) return "";
        String s = row.get(idx);
        return s == null ? "" : s.trim();
    }

    static void parseRow(List<List<String>> grid, int r, Mapping m, List<String[]> out) {
        List<String> row = grid.get(r);
        String q = cell(row, m.stem), ansRaw = cell(row, m.ans);
        // 题号前缀：1. / 1、 / (1) / 第1题
        q = q.replaceFirst("^\\s*(?:第\\s*\\d+\\s*题|[(（]?\\d+\\s*[)）.．、:：])\\s*", "").trim();
        if (q.isEmpty() || ansRaw.isEmpty()) return;

        List<String> opts = new ArrayList<>();
        int end = m.optEnd >= 0 ? m.optEnd : row.size() - 1;
        for (int c = m.optStart; c <= end && c < row.size(); c++) {
            String v = cell(row, c);
            if (!v.isEmpty()) opts.add(v);
        }
        String ansNorm = ansRaw.toUpperCase().replaceAll("[^A-Z对错正确错误×√✔]", "");
        if (ansNorm.isEmpty()) {
            if (opts.size() > 0) {
                String an = Bank.norm(ansRaw);
                for (int i = 0; i < opts.size(); i++) {
                    if (Bank.norm(opts.get(i)).equals(an)) { ansNorm = String.valueOf((char) ('A' + i)); break; }
                }
            }
            if (ansNorm.isEmpty()) { ImportStats.skip("第" + (r + 1) + "行 答案空"); return; }
        }
        if (opts.size() > 0 && !ansNorm.matches("[A-Z]+")
                && !"TY对正确√✔".contains(ansNorm) && !"FN错错误×".contains(ansNorm)) {
            String an = Bank.norm(ansRaw);
            for (int i = 0; i < opts.size(); i++) {
                if (Bank.norm(opts.get(i)).equals(an)) { ansNorm = String.valueOf((char) ('A' + i)); break; }
            }
        }
        String answerText = null;
        if (opts.isEmpty()) {
            if ("TY对正确√✔".contains(ansNorm)) answerText = "正确";
            else if ("FN错错误×".contains(ansNorm)) answerText = "错误";
        } else {
            if ("TY对正确√✔".contains(ansNorm)) ansNorm = "A";
            else if ("N错错误×".contains(ansNorm)) ansNorm = "B";
            StringBuilder sb = new StringBuilder();
            boolean okAll = true;
            for (int i = 0; i < ansNorm.length(); i++) {
                char c = ansNorm.charAt(i);
                if (c < 'A' || c > 'Z') { okAll = false; break; }
                int idx = c - 'A';
                if (idx >= opts.size()) { okAll = false; break; }
                if (sb.length() > 0) sb.append('|');
                sb.append(opts.get(idx));
            }
            if (okAll && sb.length() > 0) answerText = sb.toString();
        }
        if (answerText == null && !ansNorm.matches("[A-Z]+")) answerText = ansRaw.trim();
        if (answerText == null || answerText.isEmpty()) {
            ImportStats.skip("第" + (r + 1) + "行 答案对不上选项");
            return;
        }
        out.add(new String[]{q, answerText, ""});
    }
}
