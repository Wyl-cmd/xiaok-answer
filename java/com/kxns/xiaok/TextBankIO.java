package com.kxns.xiaok;

import java.util.ArrayList;
import java.util.List;

/** 照搬  QuestionUtils 的纯文本题库解析（逐条移植）。
 *  行格式：以数字开头 = 题干（可带 (A) 括号答案）；以 A-D 开头 = 选项；"答案：X" 行 = 答案 */
public final class TextBankIO {

    private TextBankIO() {}

    private static final String ANSWERLABEL = "ABCDEFGHIJK";
    private static final String LABELS = "ABCDEFGHIJK对错√×✔X正确错误YN";
    private static final String SKIPSTR = " 、.．，,\t";

    static final class Q {
        String q = "";
        String ans = "";
        List<String> a = new ArrayList<>();
    }

    // ---------------------------------------------------------------- 工具（原样抄）
    static boolean isEmpty(String s) { return s == null || s.length() == 0; }

    static String format(String str) {
        if (isEmpty(str)) return str;
        return str.replace("Ａ", "A").replace("Ｂ", "B").replace("Ｃ", "C").replace("Ｄ", "D")
                .replace("．", ".").replace("(", "（").replace(")", "）");
    }

    static String formatAnswer(String str) {
        if (isEmpty(str)) return str;
        return str.replace("Ａ", "A").replace("Ｂ", "B").replace("Ｃ", "C").replace("Ｄ", "D")
                .replace(" ", "").replace(".", "").replace("、", "").replace("，", "").replace(",", "");
    }

    static boolean isAnswer(String str) {
        if (isEmpty(str) || isEmpty(str.trim())) return false;
        for (int i = 0; i < str.length(); i++) if (!LABELS.contains("" + str.charAt(i))) return false;
        return true;
    }

    static boolean isNumeric(String str) {
        for (int i = 0; i < str.length(); i++) if (!Character.isDigit(str.charAt(i))) return false;
        return true;
    }

    static String toDBC(String str) {
        char[] ca = str.toCharArray();
        for (int i = 0; i < ca.length; i++) {
            if (ca[i] == 12288) ca[i] = ' ';
            else if (ca[i] > 65280 && ca[i] < 65375) ca[i] = (char) (ca[i] - 65248);
        }
        return new String(ca);
    }

    static String clean(String str) {
        if (isEmpty(str)) return str;
        return toDBC(str).replace("\u3000", "").replace("\f", "").replace("●", "");
    }

    static String removeQid(String str) {
        if (isEmpty(str) || isEmpty(str.trim())) return str;
        str = str.trim();
        boolean z = false;
        for (int i = 0; i < str.length(); i++) {
            boolean zc = SKIPSTR.contains("" + str.charAt(i));
            boolean zd = Character.isDigit(str.charAt(i));
            if (zc) z = true;
            if (z) { if (!zc) return str.substring(i); }
            else if (!zd) return str.substring(i);
        }
        return str;
    }

    static String join(String sep, String[] arr, int skip) {
        if (arr == null || arr.length <= 0) return "";
        String s = arr[0];
        for (int i = 1; i < arr.length && i != skip; i++) s = s + sep + arr[i];
        return s;
    }

    static String preProcess(String str) {
        if (isEmpty(str) || isEmpty(str.trim())) return str;
        String s = str.trim().replace("\t", "").replace("\n", "")
                .replace("(", "（").replace(")", "）").replace("\uffef", "");
        if (!s.startsWith("（")) return s;
        String[] sp = s.split("）", 2);
        String answer = formatAnswer(sp[0].replace("（", "").trim());
        if (isAnswer(answer) && sp.length > 1) return String.format("%s（%s）", sp[1].trim(), answer);
        return s;
    }

    static Q parseQuestion(String str) {
        if (isEmpty(str)) return null;
        String s = format(str.trim());
        if (s.contains("（") && s.contains("）")) {
            String[] parts = s.split("（");
            for (int i = 0; i < parts.length; i++) {
                parts[i] = parts[i].trim();
                String p = parts[i];
                if (p.contains("）")) {
                    String[] sp = p.split("）", 2);
                    String answer = formatAnswer(sp[0]);
                    if (isAnswer(answer)) {
                        Q q = new Q();
                        parts[i] = "）" + (sp.length > 1 ? sp[1].trim() : "");
                        if (i == parts.length - 1 && sp.length == 2 && isEmpty(sp[1].trim())) {
                            q.q = join("（", parts, parts.length - 1);
                        } else {
                            q.q = join("（", parts, -1);
                        }
                        q.ans = answer;
                        return q;
                    }
                }
            }
        }
        Q q2 = new Q();
        String t = str.trim();
        int len = t.length();
        for (int i = 0; i < t.length(); i++) {
            int k = (len - 1) - i;
            String answer2 = formatAnswer(t.substring(k));
            if (!isAnswer(answer2)) break;
            q2.ans = answer2;
            q2.q = t.substring(0, k);
        }
        if (isEmpty(q2.q)) return null;
        return q2;
    }

    static List<String> parseAnswers(String str) {
        int idx = ANSWERLABEL.indexOf(str.substring(0, 1));
        List<String> out = new ArrayList<>();
        String s = format(str);
        int i = 0;
        while (i >= 0) {
            s = s.substring(i + 1).trim();
            if (idx > 11) { out.add(s); break; }
            int k = 0;
            while (k < s.length()) {
                int k3 = k + 1;
                if (!SKIPSTR.contains(s.substring(k, k3))) { s = s.substring(k); break; }
                k = k3;
            }
            int i4 = idx + 1;
            try {
                int p = s.indexOf(ANSWERLABEL.substring(i4, idx + 2));
                if (p < 0) {
                    if (!isEmpty(s)) { out.add(s); break; }
                    break;
                }
                String before = s.substring(0, p).trim();
                if (!isEmpty(before)) out.add(before);
                i = p;
                idx = i4;
            } catch (StringIndexOutOfBoundsException e) { break; }
        }
        return out;
    }

    static Q formatQuestion(Q q) {
        if (q == null || isEmpty(q.q) || isEmpty(q.ans) || !isAnswer(q.ans)) return null;
        if (q.ans.contains("×") || q.ans.contains("X") || q.ans.contains("N")
                || q.ans.contains("错误") || q.ans.contains("错")) {
            q.a = new ArrayList<>();
            q.a.add("正确"); q.a.add("错误");
            q.ans = "B";
        } else if (q.ans.contains("√") || q.ans.contains("✔") || q.ans.contains("Y")
                || q.ans.contains("正确") || q.ans.contains("对")) {
            q.a = new ArrayList<>();
            q.a.add("正确"); q.a.add("错误");
            q.ans = "A";
        }
        String last = "" + q.ans.charAt(q.ans.length() - 1);
        if (!ANSWERLABEL.contains(last) || ANSWERLABEL.indexOf(last) < q.a.size()) return q;
        return null;
    }

    /** 把 QuestionUtils.parse(...) 的结果（问+字母答案+选项）转成我们的 [题干, 文字答案|...] */
    static String answerText(Q q) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < q.ans.length(); i++) {
            char c = q.ans.charAt(i);
            int idx = ANSWERLABEL.indexOf(c);
            if (idx < 0 || idx >= q.a.size()) continue;
            if (sb.length() > 0) sb.append('|');
            sb.append(q.a.get(idx));
        }
        return sb.toString();
    }

    /** 主入口：按  的 parse() 状态机扫一遍文本行 */
    public static List<String[]> parseText(List<String> rawLines) {
        List<String[]> out = new ArrayList<>();
        if (rawLines == null || rawLines.isEmpty()) return out;
        List<String> lines = new ArrayList<>();
        for (String s : rawLines) lines.add(clean(s == null ? "" : s));

        Q cur = null;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (isEmpty(line) || isEmpty(line.trim())) continue;
            String s = preProcess(line);
            if (isEmpty(s) || isEmpty(s.trim())) continue;

            if (Character.isDigit(s.charAt(0))) {
                if (cur != null) {
                    Q f = formatQuestion(cur);
                    if (f != null) addRow(out, f);
                }
                String noQid = removeQid(s);
                Q q2 = parseQuestion(noQid);
                if (q2 == null || isEmpty(q2.q)) {
                    q2 = new Q();
                    q2.q = noQid;
                    q2.ans = "";
                }
                cur = q2;
            } else if (ANSWERLABEL.contains("" + s.charAt(0))) {
                List<String> answers = parseAnswers(s);
                if (cur != null) cur.a.addAll(answers);
            } else if (s.startsWith("答案") || s.startsWith("正确答案") || s.startsWith("参考答案")) {
                if (cur == null) continue;
                int pos = s.indexOf("答案");
                if (pos >= 0) s = s.substring(pos + 2);
                StringBuilder sb = new StringBuilder();
                for (int k = 0; k < s.length(); k++) {
                    String up = (s.charAt(k) + "").toUpperCase();
                    if (LABELS.contains(up)) sb.append(up);
                }
                String ans = sb.toString();
                if (isAnswer(ans)) {
                    cur.ans = ans;
                    Q f = formatQuestion(cur);
                    if (f != null) addRow(out, f);
                    cur = null;
                }
            }
        }
        if (cur != null) {
            Q f = formatQuestion(cur);
            if (f != null) addRow(out, f);
        }
        return out;
    }

    private static void addRow(List<String[]> out, Q q) {
        String a = answerText(q);
        if (a.isEmpty()) return;
        out.add(new String[]{q.q.trim(), a, ""});
    }
}
