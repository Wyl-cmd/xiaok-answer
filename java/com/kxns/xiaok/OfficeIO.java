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

/** 纯 Java 的 Office 解析：xlsx（zip+XML）与 docx（zip+XML），不依赖第三方库。
 *  xlsx: 每行取前 3 列 → [题干, 答案, 解析]（有表头自动跳过）
 *  docx: 每段落一行；"答案：" 开头的行作为上一行的答案 */
public final class OfficeIO {

    private OfficeIO() {}

    // ---------------------------------------------------------------- XLSX
    public static List<String[]> parseXlsx(InputStream in) throws Exception {
        Map<String, byte[]> z = unzip(in);
        List<String[]> out = new ArrayList<>();
        String shared = new String(getOr(z, "xl/sharedStrings.xml", new byte[0]), "UTF-8");
        List<String> ss = new ArrayList<>();
        Matcher mSi = Pattern.compile("<si>(.*?)</si>", Pattern.DOTALL).matcher(shared);
        while (mSi.find()) {
            String block = mSi.group(1);
            StringBuilder sb = new StringBuilder();
            Matcher mT = Pattern.compile("<t[^>]*>(.*?)</t>", Pattern.DOTALL).matcher(block);
            while (mT.find()) sb.append(unescape(mT.group(1)));
            ss.add(sb.toString());
        }
        String sheet = null;
        for (String k : z.keySet()) {
            if (k.startsWith("xl/worksheets/sheet") && k.endsWith(".xml")) { sheet = new String(z.get(k), "UTF-8"); break; }
        }
        if (sheet == null) return out;
        Matcher mRow = Pattern.compile("<row[^>]*>(.*?)</row>", Pattern.DOTALL).matcher(sheet);
        int rowNo = 0;
        while (mRow.find()) {
            rowNo++;
            String rowXml = mRow.group(1);
            Map<Integer, String> cells = new HashMap<>();
            Matcher mC = Pattern.compile("<c([^>]*)>(.*?)</c>", Pattern.DOTALL).matcher(rowXml);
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
                    } else if (inner.contains("inlineStr")) {
                        Matcher mT = Pattern.compile("<t[^>]*>(.*?)</t>", Pattern.DOTALL).matcher(inner);
                        if (mT.find()) val = mT.group(1);
                    }
                } else {
                    Matcher mT = Pattern.compile("<t[^>]*>(.*?)</t>", Pattern.DOTALL).matcher(inner);
                    if (mT.find()) val = mT.group(1);
                }
                cells.put(col, unescape(val).trim());
            }
            String q = cells.get(0), ansRaw = cells.get(1);
            if (q == null || q.isEmpty()) continue;
            if (q.equalsIgnoreCase("q") || q.equals("题目") || q.equals("题干") || q.equals("问题")) continue;
            if (ansRaw == null || ansRaw.isEmpty()) continue;

            // 按  的 Excel 约定：第 0 列题干，第 1 列答案（字母 / 对错 / √×），第 2 列起是选项
            java.util.List<String> opts = new ArrayList<>();
            int maxCol = 0;
            for (Integer k : cells.keySet()) if (k != null && k > maxCol) maxCol = k;
            for (int c = 2; c <= maxCol; c++) {
                String v = cells.get(c);
                if (v != null && !v.isEmpty()) opts.add(v);
            }
            String ansNorm = ansRaw.toUpperCase().replaceAll("[^A-Z对错正确错误×√✔]", "");
            if (ansNorm.isEmpty()) { ImportStats.skip("第" + (rowNo + 1) + "行 答案空"); continue; }
            // 文字答案 → 跟选项比对转字母（GLM 建议）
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
                StringBuilder ansb = new StringBuilder();
                boolean okAll = true;
                for (int i = 0; i < ansNorm.length(); i++) {
                    char c = ansNorm.charAt(i);
                    if (c < 'A' || c > 'Z') { okAll = false; break; }
                    int idx = c - 'A';
                    if (idx >= opts.size()) { okAll = false; break; }
                    if (ansb.length() > 0) ansb.append('|');
                    ansb.append(opts.get(idx));
                }
                if (okAll && ansb.length() > 0) { answerText = ansb.toString(); fromOpts = true; }
            }
            if (answerText == null && !ansNorm.matches("[A-Z]+")) answerText = ansRaw.trim();
            if (answerText == null || answerText.isEmpty()) {
                ImportStats.skip("第" + (rowNo + 1) + "行 答案对不上选项");
                continue;
            }
            String e2 = "";
            if (!fromOpts) {
                String v = cells.get(2);
                e2 = v == null ? "" : v;
            }
            out.add(new String[]{q, answerText, e2});
        }
        return out;
    }

    private static int colIndex(String letters) {
        int n = 0;
        for (int i = 0; i < letters.length(); i++) n = n * 26 + (letters.charAt(i) - 'A' + 1);
        return n - 1;
    }

    /** .doc（HWPF，POI scratchpad）→ 纯文本行 */
    public static java.util.List<String> docText(InputStream in) throws Exception {
        java.util.List<String> out = new java.util.ArrayList<>();
        Class<?> docCls = Class.forName("org.apache.poi.hwpf.HWPFDocument");
        Object doc = docCls.getConstructor(InputStream.class).newInstance(in);
        Class<?> extCls = Class.forName("org.apache.poi.hwpf.extractor.WordExtractor");
        Object ext = extCls.getConstructor(docCls).newInstance(doc);
        String text = (String) extCls.getMethod("getText").invoke(ext);
        if (text != null) {
            for (String s : text.split("\\r?\\n|\\r")) if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    // ---------------------------------------------------------------- DOCX
    /** docx 段落文本行（给 TextBankIO.parseText 兜底用） */
    public static List<String> docxLines(InputStream in) throws Exception {
        Map<String, byte[]> z = unzip(in);
        String doc = new String(getOr(z, "word/document.xml", new byte[0]), "UTF-8");
        List<String> paras = new ArrayList<>();
        Matcher mP = Pattern.compile("<w:p[ >].*?</w:p>", Pattern.DOTALL).matcher(doc);
        while (mP.find()) {
            String p = mP.group(0);
            StringBuilder sb = new StringBuilder();
            Matcher mT = Pattern.compile("<w:t[^>]*>(.*?)</w:t>", Pattern.DOTALL).matcher(p);
            while (mT.find()) sb.append(unescape(mT.group(1)));
            String s = sb.toString().trim();
            if (!s.isEmpty()) paras.add(s);
        }
        return paras;
    }

    public static List<String[]> parseDocx(InputStream in) throws Exception {
        Map<String, byte[]> z = unzip(in);
        String doc = new String(getOr(z, "word/document.xml", new byte[0]), "UTF-8");
        List<String> paras = new ArrayList<>();
        Matcher mP = Pattern.compile("<w:p[ >].*?</w:p>", Pattern.DOTALL).matcher(doc);
        while (mP.find()) {
            String p = mP.group(0);
            StringBuilder sb = new StringBuilder();
            Matcher mT = Pattern.compile("<w:t[^>]*>(.*?)</w:t>", Pattern.DOTALL).matcher(p);
            while (mT.find()) sb.append(unescape(mT.group(1)));
            String s = sb.toString().trim();
            if (!s.isEmpty()) paras.add(s);
        }
        List<String[]> out = new ArrayList<>();
        String curQ = null;
        for (String s : paras) {
            String low = s.replace(" ", "");
            if (low.startsWith("答案") || low.startsWith("参考答案") || low.startsWith("正确答案")) {
                String a = s.substring(s.indexOf("：") >= 0 ? s.indexOf("：") + 1 : (s.indexOf(":") >= 0 ? s.indexOf(":") + 1 : 0)).trim();
                if (curQ != null && !a.isEmpty()) {
                    out.add(new String[]{curQ, a, ""});
                    curQ = null;
                }
            } else {
                curQ = s;
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- helpers
    private static Map<String, byte[]> unzip(InputStream in) throws Exception {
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

    private static byte[] getOr(Map<String, byte[]> z, String k, byte[] def) {
        byte[] v = z.get(k);
        return v == null ? def : v;
    }

    private static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&amp;", "&");
    }
}
