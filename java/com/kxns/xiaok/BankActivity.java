package com.kxns.xiaok;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 题库页：搜索栏 + 来源列表（启停/删）+ 导入/导出/未命中题 */
public class BankActivity extends Activity {

    private LinearLayout listBox;
    private EditText search;
    private TextView tvTotal;
    private String query = "";
    private static final int REQ_IMPORT = 3001;
    private static final int REQ_EXPORT = 3002;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Bank.load(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF121C33, 0xFF0A0B0E});
        sv.setBackground(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, dp(40), p, p);

        TextView title = new TextView(this);
        title.setText("题库");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);

        tvTotal = new TextView(this);
        tvTotal.setTextColor(0xFF8A919C);
        tvTotal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvTotal.setPadding(0, dp(4), 0, dp(8));
        root.addView(tvTotal);

        // 搜索栏
        search = new EditText(this);
        search.setHint("搜题库：中文 或 拼音首字母（如 tk）");
        search.setHintTextColor(0xFF8A919C);
        search.setTextColor(0xFFFFFFFF);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setCornerRadius(dp(12));
        sbg.setColor(0xFF14161B);
        sbg.setStroke(dp(1), 0xFF2A2E37);
        search.setBackground(sbg);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {
                query = e.toString().trim().toLowerCase();
                render();
            }
        });
        root.addView(search, lp(0, 0, 0, dp(10)));

        // 列表
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        // 操作
        Button bImp = primary("导入题库（xlsx / xls / docx / doc / txt / json / csv）");
        bImp.setOnClickListener(v -> pickImport());
        root.addView(bImp, lp(0, dp(12), 0, dp(8)));

        Button bExp = button("导出题库为 JSON");
        bExp.setOnClickListener(v -> pickExport());
        root.addView(bExp, lp(0, 0, 0, dp(8)));

        Button bRe = button("重新加载题库");
        bRe.setOnClickListener(v -> {
            Bank.load(this);
            render();
            Toast.makeText(this, Bank.sourceInfo, Toast.LENGTH_SHORT).show();
        });
        root.addView(bRe, lp(0, 0, 0, dp(8)));

        Button bUnk = button("未命中题（unknown.jsonl）");
        bUnk.setOnClickListener(v -> showUnknown());
        root.addView(bUnk);

        sv.addView(root);
        setContentView(sv);
    }

    // ---------------- 列表渲染 ----------------
    private static String pinyinOf(String s) {
        try {
            Class<?> c = Class.forName("com.github.promeg.pinyinhelper.Pinyin");
            java.lang.reflect.Method m = c.getMethod("toPinyin", String.class, String.class);
            Object r = m.invoke(null, s, " ");
            return r == null ? "" : r.toString().toLowerCase();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String initialsOf(String py) {
        StringBuilder sb = new StringBuilder();
        for (String seg : py.split(" ")) if (!seg.isEmpty()) sb.append(seg.charAt(0));
        return sb.toString();
    }

    private void render() {
        if (listBox == null) return;
        listBox.removeAllViews();
        java.util.LinkedHashMap<String, Integer> m = Bank.sourceCounts();
        int shown = 0;
        for (final String src : m.keySet()) {
            String py = pinyinOf(src);
            boolean hit = query.isEmpty() || src.toLowerCase().contains(query)
                    || py.contains(query) || initialsOf(py).contains(query);
            if (!hit) continue;
            shown++;
            listBox.addView(rowOf(src, m.get(src)));
        }
        if (shown == 0) {
            TextView tv = new TextView(this);
            tv.setText(query.isEmpty() ? "题库为空，点下面「导入题库」" : "没有匹配的题库");
            tv.setTextColor(0xFF8A919C);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tv.setPadding(dp(4), dp(12), 0, dp(12));
            listBox.addView(tv);
        }
        tvTotal.setText("共 " + Bank.ITEMS.size() + " 题 · " + m.size() + " 个来源"
                + (Bank.DISABLED.isEmpty() ? "" : "（停用 " + Bank.DISABLED.size() + " 个）"));
    }

    private View rowOf(final String src, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(6), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(0xFF14161B);
        bg.setStroke(dp(1), 0xFF2A2E37);
        row.setBackground(bg);

        final boolean on = !Bank.DISABLED.contains(src);
        TextView name = new TextView(this);
        name.setText(src + "\n" + count + " 题" + (on ? "" : " · 已停用"));
        name.setTextColor(on ? 0xFFFFFFFF : 0xFF8A919C);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView bT = new TextView(this);
        bT.setText(on ? "停用" : "启用");
        bT.setTextColor(0xFF6C9BFF);
        bT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        bT.setPadding(dp(10), dp(6), dp(10), dp(6));
        bT.setOnClickListener(v -> {
            Bank.setSourceEnabled(src, !on);
            sendBroadcast(new Intent("com.kxns.xiaok.RELOAD").setPackage(getPackageName()));
            render();
        });
        row.addView(bT);

        TextView bD = new TextView(this);
        bD.setText("删");
        bD.setTextColor(0xFFFF4D4F);
        bD.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        bD.setPadding(dp(10), dp(6), dp(6), dp(6));
        bD.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("删除题库")
                .setMessage("删除「" + src + "」的全部 " + count + " 题？")
                .setPositiveButton("删除", (d, w) -> {
                    Bank.deleteSource(src);
                    sendBroadcast(new Intent("com.kxns.xiaok.RELOAD").setPackage(getPackageName()));
                    render();
                })
                .setNegativeButton("取消", null).show());
        row.addView(bD);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, 0, 0, dp(8));
        wrap.addView(row);
        return wrap;
    }

    // ---------------- 未命中题 ----------------
    private void showUnknown() {
        try {
            java.io.File[] ds = getExternalMediaDirs();
            java.io.File dir = (ds != null && ds.length > 0 && ds[0] != null) ? ds[0] : getExternalFilesDir(null);
            java.io.File f = new java.io.File(dir, "unknown.jsonl");
            if (!f.exists() || f.length() == 0) {
                Toast.makeText(this, "还没有未命中题", Toast.LENGTH_SHORT).show();
                return;
            }
            StringBuilder sb = new StringBuilder();
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String l;
            int n = 0;
            while ((l = br.readLine()) != null && n < 200) {
                sb.append(l).append('\n');
                n++;
            }
            br.close();
            new AlertDialog.Builder(this).setTitle("未命中题（" + n + " 条）")
                    .setMessage(sb.toString()).setPositiveButton("关闭", null).show();
        } catch (Throwable t) {
            Toast.makeText(this, "读取失败: " + t, Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------- 导入 / 导出 ----------------
    private void pickImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_IMPORT);
    }

    private void pickExport() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "小K题库.json");
        startActivityForResult(i, REQ_EXPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (requestCode == REQ_IMPORT) {
                ImportStats.reset();
                String nm = uri.toString().toLowerCase();
                if (nm.endsWith(".xlsx") || nm.endsWith(".xls")) {
                    try {
                        ExcelImport.Analysis an = ExcelImport.analyze(getContentResolver().openInputStream(uri), nm);
                        importExcel(an);
                    } catch (Throwable t) {
                        Toast.makeText(this, "解析失败: " + t, Toast.LENGTH_LONG).show();
                    }
                    return;
                }
                int n = BankIO.importStream(getContentResolver().openInputStream(uri), uri.toString());
                render();
                sendBroadcast(new Intent("com.kxns.xiaok.RELOAD").setPackage(getPackageName()));
                new AlertDialog.Builder(this).setTitle("导入结果")
                        .setMessage("导入 " + n + " 题（题库共 " + Bank.ITEMS.size() + " 题）"
                                + (ImportStats.info.isEmpty() ? "" : "\n" + ImportStats.info)
                                + ImportStats.summary())
                        .setPositiveButton("好", null).show();
            } else if (requestCode == REQ_EXPORT) {
                java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                os.write(BankIO.exportJson().getBytes("UTF-8"));
                os.flush();
                os.close();
                Toast.makeText(this, "已导出 " + Bank.ITEMS.size() + " 题", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(this, "失败: " + t, Toast.LENGTH_LONG).show();
        }
    }

    private EditText numField(String hint, int v) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(v));
        return e;
    }

    /** 自动识别列映射 → 直接导入；结果框里留「改列映射」给需要手动调的情况 */
    private void importExcel(final ExcelImport.Analysis an) {
        java.util.List<String[]> rows = ExcelImport.build(an);
        int n = 0;
        for (String[] r : rows) {
            Bank.addItem(r[0], r[1], r.length > 2 ? r[2] : "", BankIO.srcName);
            n++;
        }
        render();
        sendBroadcast(new Intent("com.kxns.xiaok.RELOAD").setPackage(getPackageName()));
        String how = an.m.headerRow >= 0 ? ("表头：第" + (an.m.headerRow + 1) + "行") : "无表头：列特征推断";
        new AlertDialog.Builder(this)
                .setTitle("已自动导入")
                .setMessage("识别方式：" + how
                        + "\n列映射：题干列 " + (an.m.stem + 1) + " / 答案列 " + (an.m.ans + 1)
                        + " / 选项列 " + (an.m.optStart + 1) + "-" + (an.m.optEnd + 1)
                        + "\n\n导入 " + n + " 题（题库共 " + Bank.ITEMS.size() + " 题）"
                        + (ImportStats.info.isEmpty() ? "" : "\n" + ImportStats.info)
                        + ImportStats.summary())
                .setPositiveButton("好", null)
                .setNeutralButton("改列映射", (d, w) -> showMappingDialog(an))
                .show();
    }

    private void showMappingDialog(final ExcelImport.Analysis an) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        ll.setPadding(p, p, p, 0);
        EditText eStem = numField("题干列（从1数）", an.m.stem + 1);
        EditText eAns = numField("答案列", an.m.ans + 1);
        EditText eS = numField("选项起列", an.m.optStart + 1);
        EditText eE = numField("选项止列", an.m.optEnd + 1);
        ll.addView(eStem); ll.addView(eAns); ll.addView(eS); ll.addView(eE);
        new AlertDialog.Builder(this)
                .setTitle(an.m.headerRow >= 0 ? ("认表头：第" + (an.m.headerRow + 1) + "行（可改列）") : "无表头：列特征推断（可改列）")
                .setView(ll)
                .setPositiveButton("按此导入", (d, w) -> {
                    try {
                        an.m.stem = Integer.parseInt(eStem.getText().toString().trim()) - 1;
                        an.m.ans = Integer.parseInt(eAns.getText().toString().trim()) - 1;
                        an.m.optStart = Integer.parseInt(eS.getText().toString().trim()) - 1;
                        an.m.optEnd = Integer.parseInt(eE.getText().toString().trim()) - 1;
                    } catch (Throwable t) {
                        return;
                    }
                    java.util.List<String[]> rows = ExcelImport.build(an);
                    int n = 0;
                    for (String[] r : rows) {
                        Bank.addItem(r[0], r[1], r.length > 2 ? r[2] : "", BankIO.srcName);
                        n++;
                    }
                    render();
                    sendBroadcast(new Intent("com.kxns.xiaok.RELOAD").setPackage(getPackageName()));
                    new AlertDialog.Builder(this).setTitle("导入结果")
                            .setMessage("导入 " + n + " 题\n" + ImportStats.info + ImportStats.summary())
                            .setPositiveButton("好", null).show();
                })
                .setNegativeButton("取消", null).show();
    }

    // ---------------- 样式 ----------------
    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFF6C9BFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0x00000000);
        g.setStroke(dp(1), 0xFF3A4150);
        b.setBackground(g);
        return b;
    }

    private Button primary(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0xFF2F6BFF);
        b.setBackground(g);
        return b;
    }

    private LinearLayout.LayoutParams lp(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(l, t, r, b);
        return p;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
