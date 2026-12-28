package com.kxns.xiaok;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** .xls（BIFF8）读取：用 POI 3.17 的 HSSFWorkbook（已通过 d8 合并进包），全反射调用。
 *  行约定同 OfficeIO.parseXlsx：第0列题干，第1列答案（字母/对错），第2列起选项 */
public final class XlsIO {

    private XlsIO() {}

    public static List<String[]> parseXls(InputStream in) throws Exception {
        List<String[]> out = new ArrayList<>();
        Class<?> hwCls = Class.forName("org.apache.poi.hssf.usermodel.HSSFWorkbook");
        Object wb = hwCls.getConstructor(InputStream.class).newInstance(in);
        int nSheets = (Integer) hwCls.getMethod("getNumberOfSheets").invoke(wb);
        for (int si = 0; si < nSheets; si++) {
            Object sheet = hwCls.getMethod("getSheetAt", int.class).invoke(wb, si);
            int lastRow = (Integer) sheet.getClass().getMethod("getLastRowNum").invoke(sheet);
            for (int r = 0; r <= lastRow; r++) {
                Object row = sheet.getClass().getMethod("getRow", int.class).invoke(sheet, r);
                if (row == null) continue;
                int lastCell = ((Number) row.getClass().getMethod("getLastCellNum").invoke(row)).intValue();
                Map<Integer, String> cells = new HashMap<>();
                for (int c = 0; c < lastCell; c++) {
                    Object cell = row.getClass().getMethod("getCell", int.class).invoke(row, c);
                    if (cell == null) continue;
                    String v = cellText(cell);
                    if (v != null && !v.isEmpty()) cells.put(c, v.trim());
                }
                rowToItem(cells, out, r);
            }
        }
        try { wb.getClass().getMethod("close").invoke(wb); } catch (Throwable ignore) {}
        return out;
    }

    private static String cellText(Object cell) {
        try {
            int type = (Integer) cell.getClass().getMethod("getCellType").invoke(cell);
            // 0=NUMERIC 1=STRING 2=FORMULA 3=BLANK 4=BOOLEAN 5=ERROR
            if (type == 1) return (String) cell.getClass().getMethod("getStringCellValue").invoke(cell);
            if (type == 0) {
                double d = (Double) cell.getClass().getMethod("getNumericCellValue").invoke(cell);
                if (d == Math.rint(d)) return String.valueOf((long) d);
                return String.valueOf(d);
            }
            if (type == 4) return String.valueOf(cell.getClass().getMethod("getBooleanCellValue").invoke(cell));
            if (type == 2) {
                try {
                    Method m = cell.getClass().getMethod("getStringCellValue");
                    return (String) m.invoke(cell);
                } catch (Throwable ignore) {}
            }
        } catch (Throwable ignore) {}
        return "";
    }

    /** 同 OfficeIO.parseXlsx 的「」行约定 */
    private static void rowToItem(Map<Integer, String> cells, List<String[]> out, int rowNo) {
        String q = cells.get(0), ansRaw = cells.get(1);
        if (q == null || q.isEmpty()) return;
        if (q.equalsIgnoreCase("q") || q.equals("题目") || q.equals("题干") || q.equals("问题")) return;
        if (ansRaw == null || ansRaw.isEmpty()) return;

        List<String> opts = new ArrayList<>();
        int maxCol = 0;
        for (Integer k : cells.keySet()) if (k != null && k > maxCol) maxCol = k;
        for (int c = 2; c <= maxCol; c++) {
            String v = cells.get(c);
            if (v != null && !v.isEmpty()) opts.add(v);
        }
        String ansNorm = ansRaw.toUpperCase().replaceAll("[^A-Z对错正确错误×√✔]", "");
        if (ansNorm.isEmpty()) { ImportStats.skip("第" + (rowNo + 1) + "行 答案空"); return; }
        if (opts.size() > 0 && !ansNorm.matches("[A-Z]+")
                && !"TY对正确√✔".contains(ansNorm) && !"FN错错误×".contains(ansNorm)) {
            String an = Bank.norm(ansRaw);
            for (int i = 0; i < opts.size(); i++) {
                if (Bank.norm(opts.get(i)).equals(an)) { ansNorm = String.valueOf((char) ('A' + i)); break; }
            }
        }
        String answerText = null;
        boolean fromOpts = false;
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
            if (okAll && sb.length() > 0) { answerText = sb.toString(); fromOpts = true; }
        }
        if (answerText == null && !ansNorm.matches("[A-Z]+")) answerText = ansRaw.trim();
        if (answerText == null || answerText.isEmpty()) {
            ImportStats.skip("第" + (rowNo + 1) + "行 答案对不上选项");
            return;
        }
        String e2 = "";
        if (!fromOpts) {
            String v = cells.get(2);
            e2 = v == null ? "" : v;
        }
        out.add(new String[]{q, answerText, e2});
    }
}
