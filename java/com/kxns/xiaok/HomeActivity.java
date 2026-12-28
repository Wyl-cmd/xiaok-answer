package com.kxns.xiaok;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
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

/** 主页（折叠式分组 UI）· 空想网络安全（kxns）：Wyl-k */
public class HomeActivity extends Activity {

    private static boolean sAsked = false;
    private static boolean sAutoHint = false;
    private TextView tvAcc, tvBank;
    private Button bAuto;
    private boolean autoOn = true;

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

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF121C33, 0xFF0A0B0E});
        sv.setBackground(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, dp(40), p, p);

        // 顶部标题
        TextView title = new TextView(this);
        title.setText("小K答题");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("自动答题 · 本地题库 · 免 root · v1.1.1");
        sub.setTextColor(0xFF8A919C);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setPadding(0, dp(4), 0, dp(8));
        root.addView(sub);

        // 状态行
        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.HORIZONTAL);
        status.setPadding(dp(12), dp(10), dp(12), dp(10));
        status.setBackground(glass(0xFF14161B, 0xFF2A2E37));
        tvAcc = new TextView(this);
        tvAcc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvAcc.setTextColor(0xFFFFFFFF);
        status.addView(tvAcc);
        root.addView(status, lp(0, dp(8), 0, dp(4)));

        tvBank = new TextView(this);
        tvBank.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvBank.setTextColor(0xFF6C9BFF);
        tvBank.setPadding(dp(4), 0, 0, dp(8));
        root.addView(tvBank);

        // 自动答题总开关（置顶，随时可关）
        bAuto = primaryButton("自动答题：开");
        bAuto.setOnClickListener(v -> setAuto(!autoOn));
        root.addView(bAuto, lp(0, dp(4), 0, dp(4)));

        // ============ 折叠分组 ============
        // ① 权限
        Sect s1 = section("① 开启权限");
        s1.content.addView(desc("需要无障碍：读题目、自动选答案。\n点下面按钮 → 已下载的应用 → 小K答题 → 打开。\n电池优化可选（防后台被杀）。"));
        Button bAcc = primaryButton("打开无障碍设置");
        bAcc.setOnClickListener(v -> openAccSettings());
        s1.content.addView(bAcc, lp(0, dp(4), 0, dp(8)));
        Button bBat = button("忽略电池优化（可选）");
        bBat.setOnClickListener(v -> requestBatteryWhitelist());
        s1.content.addView(bBat);
        root.addView(s1.wrap, lp(0, dp(10), 0, 0));

        // ② 题库
        Sect s2 = section("② 题库");
        Button bImp = button("导入题库（xlsx / xls / docx / doc / txt / json / csv）");
        bImp.setOnClickListener(v -> pickImport());
        s2.content.addView(bImp, lp(0, 0, 0, dp(8)));
        Button bMgr = button("题库管理（启用 / 停用 / 删除）");
        bMgr.setOnClickListener(v -> showBankManager());
        s2.content.addView(bMgr, lp(0, 0, 0, dp(8)));
        Button bExp = button("导出题库为 JSON");
        bExp.setOnClickListener(v -> pickExport());
        s2.content.addView(bExp, lp(0, 0, 0, dp(8)));
        Button bRe = button("重新加载题库");
        bRe.setOnClickListener(v -> {
            refresh();
            Toast.makeText(this, Bank.sourceInfo, Toast.LENGTH_SHORT).show();
        });
        s2.content.addView(bRe);

        Button bPy = button("题库名搜索（中文 / 拼音首字母）");
        bPy.setOnClickListener(v -> showBankSearch());
        s2.content.addView(bPy, lp(0, dp(8), 0, 0));
        root.addView(s2.wrap, lp(0, dp(10), 0, 0));

        // ③ 答题
        Sect s3 = section("③ 测试与工具");
        Button bDemo = button("演示答题（测试）");
        bDemo.setOnClickListener(v -> startActivity(new Intent(this, DemoActivity.class)));
        s3.content.addView(bDemo, lp(0, 0, 0, dp(8)));
        Button bClip = button("剪贴板搜题");
        bClip.setOnClickListener(v -> clipSearch());
        s3.content.addView(bClip);

        Button bScr = button("录屏搜题（截屏 OCR）");
        bScr.setOnClickListener(v -> startScreenSearch());
        s3.content.addView(bScr, lp(0, dp(8), 0, 0));

        Button bDiag = button("诊断日志（看读屏记录）");
        bDiag.setOnClickListener(v -> showDiag());
        s3.content.addView(bDiag, lp(0, dp(8), 0, 0));
        root.addView(s3.wrap, lp(0, dp(10), 0, 0));

        TextView foot = new TextView(this);
        foot.setText("空想网络安全（kxns）：Wyl-k · 小K答题 v1.1.1");
        foot.setTextColor(0xFF8A919C);
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        foot.setGravity(Gravity.CENTER_HORIZONTAL);
        foot.setPadding(0, dp(20), 0, 0);
        root.addView(foot);

        sv.addView(root);
        setContentView(sv);
    }

    static class Sect { LinearLayout wrap, content; }

    /** 折叠分组：返回 wrap + content（默认收起） */
    private Sect section(String name) {
        final LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        final TextView header = new TextView(this);
        header.setText("▸ " + name);
        header.setTextColor(0xFFFFFFFF);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        header.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.setPadding(dp(12), dp(12), dp(12), dp(12));
        header.setBackground(glass(0xFF14161B, 0xFF2A2E37));
        wrap.addView(header);

        final LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(8), dp(12), dp(12));
        content.setBackground(glass(0xFF14161B, 0xFF2A2E37));
        content.setVisibility(View.GONE);
        wrap.addView(content);

        header.setOnClickListener(v -> {
            boolean open = content.getVisibility() == View.VISIBLE;
            content.setVisibility(open ? View.GONE : View.VISIBLE);
            header.setText((open ? "▸ " : "▾ ") + name);
        });
        Sect sec = new Sect();
        sec.wrap = wrap;
        sec.content = content;
        return sec;
    }

    private TextView desc(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFFC9CED6);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setLineSpacing(dp(2), 1.0f);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    private GradientDrawable glass(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(fill);
        g.setStroke(dp(1), stroke);
        return g;
    }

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

    private Button primaryButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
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

    // ---------------- 权限 ----------------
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
                Toast.makeText(this, "打不开电池优化设置", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private boolean isAccOn() {
        try {
            String s = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return !TextUtils.isEmpty(s) && s.contains("com.kxns.xiaok");
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- 录屏搜题 ----------------
    private static final int REQ_SCREEN = 2003;

    private void startScreenSearch() {
        try {
            android.media.projection.MediaProjectionManager m =
                    (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(m.createScreenCaptureIntent(), REQ_SCREEN);
        } catch (Throwable t) {
            Toast.makeText(this, "录屏不可用: " + t, Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------- 题库名搜索（中文 / 拼音） ----------------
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

    private void showBankSearch() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        ll.setPadding(p, p, p, 0);
        EditText et = new EditText(this);
        et.setHint("中文或拼音首字母，如 tk / 题库");
        TextView tv = new TextView(this);
        tv.setTextColor(0xFFC9CED6);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setPadding(0, dp(8), 0, 0);
        ll.addView(et);
        ll.addView(tv);

        final java.util.LinkedHashMap<String, Integer> map = Bank.sourceCounts();
        et.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable e) {
                String q = e.toString().trim().toLowerCase();
                StringBuilder sb = new StringBuilder();
                for (String src : map.keySet()) {
                    String py = pinyinOf(src);
                    String initials = "";
                    for (String seg : py.split(" ")) if (!seg.isEmpty()) initials += seg.charAt(0);
                    if (q.isEmpty() || src.toLowerCase().contains(q) || py.contains(q) || initials.contains(q)) {
                        sb.append(src).append("  (").append(map.get(src)).append(" 题)\n");
                    }
                }
                tv.setText(sb.length() == 0 ? "无匹配" : sb.toString());
            }
        });
        new AlertDialog.Builder(this).setTitle("题库名搜索").setView(ll)
                .setPositiveButton("关闭", null).show();
    }

    /** 诊断日志弹窗：可一键复制全文（方便发给我看） */
    private void showDiag() {
        final String t = DiagLog.tail(this, 60);
        new AlertDialog.Builder(this)
                .setTitle("诊断日志（最近 60 行）")
                .setMessage(t)
                .setNeutralButton("复制全部", (d, w) -> {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("kxns_log", t));
                        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                    } catch (Throwable e) {
                        Toast.makeText(this, "复制失败: " + e, Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton("关闭", null)
                .show();
    }

    /** 自动答题总开关：写 prefs + 广播给 :acc 进程的 AutoService */
    private void setAuto(boolean on) {
        autoOn = on;
        getSharedPreferences("kxns_prefs", 0).edit().putBoolean("auto", on).apply();
        Intent i = new Intent("com.kxns.xiaok.AUTOSWITCH");
        i.putExtra("on", on);
        i.setPackage(getPackageName());
        sendBroadcast(i);
        updateAutoText();
        Toast.makeText(this, on ? "已开启自动答题" : "已关闭自动答题（悬浮窗隐藏）", Toast.LENGTH_SHORT).show();
    }

    private void updateAutoText() {
        if (bAuto == null) return;
        bAuto.setText(autoOn ? "自动答题：开（点击关闭）" : "自动答题：关（点击开启）");
        bAuto.setTextColor(autoOn ? 0xFFFFFFFF : 0xFF6C9BFF);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        if (autoOn) {
            g.setColor(0xFF2F6BFF);
        } else {
            g.setColor(0x00000000);
            g.setStroke(dp(1), 0xFF3A4150);
        }
        bAuto.setBackground(g);
    }

    private void refresh() {
        autoOn = getSharedPreferences("kxns_prefs", 0).getBoolean("auto", true);
        updateAutoText();
        if (!autoOn && !sAutoHint) {
            sAutoHint = true;
            Toast.makeText(this, "提示：自动答题开关现在是「关」，点顶部大按钮开启", Toast.LENGTH_LONG).show();
        }
        boolean on = isAccOn();
        tvAcc.setText("无障碍服务：" + (on ? "已开启 ✓" : "未开启"));
        tvAcc.setTextColor(on ? 0xFF22C55E : 0xFFFF4D4F);
        tvBank.setText("本地题库：" + Bank.ITEMS.size() + " 题（" + Bank.sourceInfo + "）");
    }

    // ---------------- 题库导入/导出 ----------------
    private static final int REQ_IMPORT = 2001;
    private static final int REQ_EXPORT = 2002;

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
        if (requestCode == REQ_SCREEN) {
            if (resultCode == RESULT_OK && data != null) {
                Intent si = new Intent(this, ScreenService.class);
                si.putExtra("code", resultCode);
                si.putExtra("data", data);
                if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(si); else startService(si);
                Toast.makeText(this, "录屏搜题已启动（通知栏可停）", Toast.LENGTH_SHORT).show();
            }
            return;
        }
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
                new AlertDialog.Builder(this).setTitle("导入结果（预览）")
                        .setMessage("导入完成：" + n + " 题（题库共 " + Bank.ITEMS.size() + " 题）"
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

    private void showMappingDialog(final ExcelImport.Analysis an) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        ll.setPadding(p, p, p, 0);
        EditText eStem = numField("题干列（从1数）", an.m.stem + 1);
        EditText eAns = numField("答案列", an.m.ans + 1);
        EditText eS = numField("选项起列", an.m.optStart + 1);
        EditText eE = numField("选项止列", an.m.optEnd + 1);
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
                        Bank.addItem(r[0], r[1], r.length > 2 ? r[2] : "", BankIO.srcName);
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
}
