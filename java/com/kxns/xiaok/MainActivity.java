package com.kxns.xiaok;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 小K答题 主界面 · 空想网络安全（kxns）：Wyl-k */
public class MainActivity extends Activity {

    private TextView tvAcc, tvBank;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Bank.load(this);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        if (!sAsked && !isAccOn()) {
            sAsked = true;
            new AlertDialog.Builder(this)
                    .setTitle("需要开启无障碍服务")
                    .setMessage("小K答题 通过无障碍服务读取屏幕上的题目并自动点选答案。\n\n"
                            + "开启路径：设置 → 无障碍 → 已下载的应用 → 小K答题 → 打开开关。\n\n"
                            + "若列表里找不到小K答题：设置 → 应用 → 小K答题 → 右上角 ⋮ → 允许受限设置（Android 13+ 侧载需要）")
                    .setPositiveButton("去开启", (d, w) -> openAccSettings())
                    .setNegativeButton("稍后", null)
                    .show();
        }
    }

    private static boolean sAsked = false;

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0A0B0E, 0xFF0A0B0E, 0xFF0A0B0E});
        sv.setBackground(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(22);
        root.setPadding(p, dp(44), p, p);

        // -------- 标题卡（毛玻璃）--------
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setBackground(glass(16, 0xFF14161B, 0xFF2A2E37));

        TextView title = new TextView(this);
        title.setText("小K答题");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        card.addView(title);

        TextView sub = new TextView(this);
        sub.setText("空想网络安全（kxns）：Wyl-k");
        sub.setTextColor(0xFFC9CED6);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, dp(6), 0, 0);
        card.addView(sub);

        TextView desc = new TextView(this);
        desc.setText("本地题库 · 离线运行 · 无障碍读屏 + 悬浮窗答案");
        desc.setTextColor(0xFF8A919C);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        desc.setPadding(0, dp(8), 0, 0);
        card.addView(desc);

        root.addView(card, matchWrap(0, 0, 0, dp(16)));

        // -------- 状态卡 --------
        LinearLayout card2 = new LinearLayout(this);
        card2.setOrientation(LinearLayout.VERTICAL);
        card2.setPadding(dp(18), dp(16), dp(18), dp(16));
        card2.setBackground(glass(16, 0xFF14161B, 0xFF2A2E37));

        tvAcc = new TextView(this);
        tvAcc.setTextColor(0xFFFFFFFF);
        tvAcc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        card2.addView(tvAcc);

        tvBank = new TextView(this);
        tvBank.setTextColor(0xFF6C9BFF);
        tvBank.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvBank.setPadding(0, dp(6), 0, 0);
        card2.addView(tvBank);

        root.addView(card2, matchWrap(0, 0, 0, dp(18)));

        // -------- 权限说明卡 --------
        LinearLayout card3 = new LinearLayout(this);
        card3.setOrientation(LinearLayout.VERTICAL);
        card3.setPadding(dp(18), dp(16), dp(18), dp(16));
        card3.setBackground(glass(16, 0xFF14161B, 0xFF2A2E37));

        TextView pTitle = new TextView(this);
        pTitle.setText("需要的权限");
        pTitle.setTextColor(0xFFFFFFFF);
        pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        card3.addView(pTitle);

        TextView pDesc = new TextView(this);
        pDesc.setText("① 无障碍服务（必须）：读取屏幕上的题干与选项文字，并自动点选答案。\n"
                + "   开启方法：点下面按钮 → 已下载的应用 → 小K答题 → 打开开关。\n"
                + "② 电池优化白名单（可选）：防止系统杀掉后台服务。");
        pDesc.setTextColor(0xFFC9CED6);
        pDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pDesc.setLineSpacing(dp(2), 1.0f);
        pDesc.setPadding(0, dp(8), 0, dp(8));
        card3.addView(pDesc);

        Button bAcc = primaryButton("① 打开无障碍设置");
        bAcc.setOnClickListener(v -> openAccSettings());
        card3.addView(bAcc, matchWrap(0, dp(4), 0, dp(10)));

        Button bBat = button("② 忽略电池优化（可选）");
        bBat.setOnClickListener(v -> requestBatteryWhitelist());
        card3.addView(bBat, matchWrap(0, 0, 0, 0));

        root.addView(card3, matchWrap(0, 0, 0, dp(18)));

        Button bDemo = button("演示答题（测试）");
        bDemo.setOnClickListener(v -> startActivity(new Intent(this, DemoActivity.class)));
        root.addView(bDemo, matchWrap(0, 0, 0, dp(12)));

        Button bRe = button("重新加载题库");
        bRe.setOnClickListener(v -> {
            refresh();
            Toast.makeText(this, Bank.sourceInfo, Toast.LENGTH_SHORT).show();
        });
        root.addView(bRe, matchWrap(0, 0, 0, dp(12)));

        Button bImp = button("导入题库（JSON / CSV）");
        bImp.setOnClickListener(v -> pickImport());
        root.addView(bImp, matchWrap(0, 0, 0, dp(12)));

        Button bMgr = button("题库管理（启用 / 停用 / 删除）");
        bMgr.setOnClickListener(v -> showBankManager());
        root.addView(bMgr, matchWrap(0, 0, 0, dp(12)));

        Button bExp = button("导出题库为 JSON");
        bExp.setOnClickListener(v -> pickExport());
        root.addView(bExp, matchWrap(0, 0, 0, dp(12)));

        Button bClip = button("剪贴板搜题");
        bClip.setOnClickListener(v -> clipSearch());
        root.addView(bClip, matchWrap(0, 0, 0, dp(12)));

        // -------- 说明 --------
        TextView note = new TextView(this);
        note.setText("用法：\n1）先开启无障碍服务；\n2）打开要答题的 App（或上面的演示答题）；\n"
                + "3）识别到题目后，悬浮窗会显示答案，并按照答案文字自动点选对应选项。\n\n"
                + "外部题库（可选）：把 JSON 放到 /sdcard/Download/小K题库.json，格式与内置一致：\n"
                + "[{\"q\":\"题干\",\"a\":\"答案文字\",\"e\":\"解析\"}]");
        note.setTextColor(0xFF8A919C);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        note.setLineSpacing(dp(2), 1.0f);
        note.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(note);

        TextView foot = new TextView(this);
        foot.setText("空想网络安全（kxns）：Wyl-k · 小K答题 v1.0.0");
        foot.setTextColor(0xFF6C9BFF);
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        foot.setGravity(Gravity.CENTER_HORIZONTAL);
        foot.setPadding(0, dp(24), 0, 0);
        root.addView(foot);

        sv.addView(root);
        setContentView(sv);
    }

    private static final int REQ_IMPORT = 2001;
    private static final int REQ_EXPORT = 2002;

    private void openAccSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "在列表里找到「小K答题」并开启", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "打不开设置: " + t, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestBatteryWhitelist() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable t2) {
                Toast.makeText(this, "打不开电池优化设置: " + t2, Toast.LENGTH_SHORT).show();
            }
        }
    }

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
                        showMappingDialog(an);
                    } catch (Throwable t) {
                        Toast.makeText(this, "解析失败: " + t, Toast.LENGTH_LONG).show();
                    }
                    return;
                }
                int n = BankIO.importStream(getContentResolver().openInputStream(uri), uri.toString());
                refresh();
                sendBroadcast(new Intent("com.kxns.xiaok.RELOAD"));
                String msg = "导入完成：" + n + " 题（题库共 " + Bank.ITEMS.size() + " 题）"
                        + (ImportStats.info.isEmpty() ? "" : "\n" + ImportStats.info)
                        + ImportStats.summary();
                new AlertDialog.Builder(this).setTitle("导入结果（预览）").setMessage(msg)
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

    private void clipSearch() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null) {
                Toast.makeText(this, "剪贴板为空", Toast.LENGTH_SHORT).show();
                return;
            }
            CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            String q = cs == null ? "" : cs.toString().trim();
            if (q.isEmpty()) {
                Toast.makeText(this, "剪贴板为空", Toast.LENGTH_SHORT).show();
                return;
            }
            Bank.Item it = Bank.search(q);
            String msg = it == null ? ("未命中题库：\n" + q)
                    : ("答案：" + it.a + (it.e.isEmpty() ? "" : ("\n\n" + it.e)));
            new AlertDialog.Builder(this).setTitle("剪贴板搜题").setMessage(msg)
                    .setPositiveButton("好", null).show();
        } catch (Throwable t) {
            Toast.makeText(this, "剪贴板搜题失败: " + t, Toast.LENGTH_SHORT).show();
        }
    }

    private android.widget.EditText numField(String hint, int v) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(v));
        return e;
    }

    /** 列映射可改的确认框（GLM 规范 4.5） */
    private void showMappingDialog(final ExcelImport.Analysis an) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        ll.setPadding(p, p, p, 0);

        android.widget.EditText eStem = numField("题干列（从1数）", an.m.stem + 1);
        android.widget.EditText eAns = numField("答案列", an.m.ans + 1);
        android.widget.EditText eS = numField("选项起列", an.m.optStart + 1);
        android.widget.EditText eE = numField("选项止列", an.m.optEnd + 1);
        ll.addView(eStem);
        ll.addView(eAns);
        ll.addView(eS);
        ll.addView(eE);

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
                        Bank.addItem(r[0], r[1], r.length > 2 ? r[2] : "");
                        n++;
                    }
                    refresh();
                    sendBroadcast(new Intent("com.kxns.xiaok.RELOAD"));
                    new AlertDialog.Builder(this).setTitle("导入结果（预览）")
                            .setMessage("导入 " + n + " 题\n" + ImportStats.info + ImportStats.summary())
                            .setPositiveButton("好", null).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 题库管理：列出各来源，可启用/停用/删除 */
    private void showBankManager() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];
        java.util.LinkedHashMap<String, Integer> m = Bank.sourceCounts();
        for (final String src : m.keySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView tv = new TextView(this);
            tv.setText(src + "  (" + m.get(src) + " 题)");
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv);
            final boolean en = !Bank.DISABLED.contains(src);
            Button bT = new Button(this);
            bT.setText(en ? "停用" : "启用");
            bT.setOnClickListener(v -> {
                Bank.setSourceEnabled(src, !en);
                sendBroadcast(new Intent("com.kxns.xiaok.RELOAD"));
                if (holder[0] != null) holder[0].dismiss();
                showBankManager();
            });
            row.addView(bT);
            Button bD = new Button(this);
            bD.setText("删");
            bD.setOnClickListener(v -> {
                Bank.deleteSource(src);
                sendBroadcast(new Intent("com.kxns.xiaok.RELOAD"));
                if (holder[0] != null) holder[0].dismiss();
                showBankManager();
            });
            row.addView(bD);
            ll.addView(row);
        }
        AlertDialog d = new AlertDialog.Builder(this).setTitle("题库管理")
                .setView(ll).setPositiveButton("关闭", null).create();
        holder[0] = d;
        d.show();
    }

    private void refresh() {
        boolean on = isAccOn();
        tvAcc.setText("无障碍服务：" + (on ? "已开启 ✓" : "未开启"));
        tvAcc.setTextColor(on ? 0xFF22C55E : 0xFFFF4D4F);
        tvBank.setText("本地题库：" + Bank.ITEMS.size() + " 题（" + Bank.sourceInfo + "）");
    }

    private boolean isAccOn() {
        try {
            String s = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(s)) return false;
            return s.contains("com.kxns.xiaok");
        } catch (Throwable t) {
            return false;
        }
    }

    private GradientDrawable glass(int radiusDp, int color, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(color);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFF6C9BFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0x00000000);
        g.setStroke(dp(1), 0xFF3A4150);
        b.setBackground(g);
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        return b;
    }

    private Button primaryButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(0xFF2F6BFF);
        b.setBackground(g);
        b.setPadding(dp(16), dp(14), dp(16), dp(14));
        return b;
    }

    private LinearLayout.LayoutParams matchWrap(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
