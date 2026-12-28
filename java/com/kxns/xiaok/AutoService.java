package com.kxns.xiaok;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 小K答题 无障碍服务：读屏 → 本地题库匹配 → 悬浮窗显示答案 → 按答案文字点选项
 * 空想网络安全（kxns）：Wyl-k
 */
public class AutoService extends AccessibilityService {

    private static final String TAG = "KXNS";

    /** 选项形如 "A. xxx" "A、xxx" "A．xxx" "A) xxx" "(A) xxx" */
    private static final Pattern OPT = Pattern.compile(
            "^(?:[（(]?\\s*([A-Da-d])\\s*[）)]?\\s*[．.、:：)）]?)\\s*(.{1,120})$");

    private WindowManager wm;
    private TextView ovText;
    private LinearLayout ovRoot;
    private boolean ovAdded = false;
    private TextView ball;
    private WindowManager.LayoutParams ballLp, panelLp;
    private TextView btnAuto, btnMin;
    private boolean panelCollapsed = false;

    private long lastEventAt = 0;
    private String lastKey = "";
    private long lastKeyAt = 0;
    private static boolean sAuto = true;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        Bank.load(this);
        sAuto = getSharedPreferences("kxns_prefs", 0).getBoolean("auto", true);
        Log.i(TAG, "AutoService connected; bank=" + Bank.ITEMS.size());
        DiagLog.w(this, "service connected bank=" + Bank.ITEMS.size() + " auto=" + sAuto);
        ticker.post(tickRunnable);
        try {
            android.content.IntentFilter f = new android.content.IntentFilter("com.kxns.xiaok.RELOAD");
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(reloader, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(reloader, f);
        } catch (Throwable ignore) {}
        try {
            android.content.IntentFilter f2 = new android.content.IntentFilter("com.kxns.xiaok.OCR_TEST");
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(ocrTester, f2, Context.RECEIVER_EXPORTED);
            else registerReceiver(ocrTester, f2);
        } catch (Throwable ignore) {}
        try {
            android.content.IntentFilter f3 = new android.content.IntentFilter("com.kxns.xiaok.AUTOSWITCH");
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(autoSwitcher, f3, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(autoSwitcher, f3);
        } catch (Throwable ignore) {}
        try {
            android.content.IntentFilter f4 = new android.content.IntentFilter("com.kxns.xiaok.SHOW");
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(shower, f4, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(shower, f4);
        } catch (Throwable ignore) {}
        ensureOverlay();
        setOverlay("小K答题已就绪 · 题库 " + Bank.ITEMS.size() + " 题");
        if (!sAuto && ovRoot != null) ovRoot.setVisibility(android.view.View.GONE);
    }

    /** 录屏搜题结果 → 悬浮窗显示 */
    private final android.content.BroadcastReceiver shower = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, android.content.Intent i) {
            String t = i.getStringExtra("text");
            if (t != null) {
                setOverlay(t);
                DiagLog.w(AutoService.this, "show: " + t.replace('\n', ' ').substring(0, Math.min(60, t.length())));
            }
        }
    };

    /** 自动答题开关（HomeActivity 广播控制） */
    private final android.content.BroadcastReceiver autoSwitcher = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, android.content.Intent i) {
            sAuto = i.getBooleanExtra("on", true);
            if (btnAuto != null) btnAuto.setText(sAuto ? "■ 停止" : "▶ 开始");
            if (sAuto) {
                ensureOverlay();
                setOverlay("已开启自动答题 · 题库 " + Bank.ITEMS.size() + " 题");
                expandPanel();
            } else {
                collapsePanel();
            }
            applyAutoStyle();
            DiagLog.w(AutoService.this, "auto=" + sAuto);
        }
    };

    /** 题库导入后由 MainActivity 广播触发重载 */
    private final android.content.BroadcastReceiver reloader = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, android.content.Intent i) {
            Bank.reload(AutoService.this);
            setOverlay("题库已更新 · " + Bank.ITEMS.size() + " 题");
        }
    };

    /** 调试：adb broadcast -a com.kxns.xiaok.OCR_TEST 触发截屏 OCR */
    private final android.content.BroadcastReceiver ocrTester = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, android.content.Intent i) { doScreenshotOcr(); }
    };

    private void doScreenshotOcr() {
        if (android.os.Build.VERSION.SDK_INT < 30) { setOverlay("OCR 需 Android 11+"); return; }
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, getMainExecutor(),
                    new android.accessibilityservice.AccessibilityService.TakeScreenshotCallback() {
                        @Override public void onSuccess(android.accessibilityservice.AccessibilityService.ScreenshotResult r) {
                            try {
                                android.graphics.Bitmap hb = android.graphics.Bitmap.wrapHardwareBuffer(
                                        r.getHardwareBuffer(), r.getColorSpace());
                                if (hb == null) { setOverlay("截图失败"); return; }
                                android.graphics.Bitmap sw = hb.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                                r.getHardwareBuffer().close();
                                new Thread(() -> {
                                    long t0 = System.currentTimeMillis();
                                    if (!OcrGlue.init(AutoService.this)) { setOverlay("OCR 初始化失败"); return; }
                                    String txt = OcrGlue.recognize(sw);
                                    Log.i(TAG, "OCR (" + (System.currentTimeMillis() - t0) + "ms): " + txt);
                                    setOverlay(txt == null ? "OCR 无结果"
                                            : ("OCR " + (System.currentTimeMillis() - t0) + "ms: "
                                            + (txt.length() > 50 ? txt.substring(0, 50) : txt)));
                                }).start();
                            } catch (Throwable t) { Log.w(TAG, "ocr onSuccess err: " + t); }
                        }
                        @Override public void onFailure(int error) {
                            setOverlay("截图失败 err=" + error);
                            Log.w(TAG, "takeScreenshot failure=" + error);
                        }
                    });
        } catch (Throwable t) { Log.w(TAG, "takeScreenshot err: " + t); }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        check(true);
        ticker.postDelayed(delayedCheck, 120);
    }

    private final Runnable delayedCheck = new Runnable() {
        @Override public void run() { try { check(true); } catch (Throwable ignore) {} }
    };

    private final android.os.Handler ticker = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tickRunnable = new Runnable() {
        @Override public void run() {
            try { check(false); } catch (Throwable ignore) {}
            ticker.postDelayed(this, 600);
        }
    };

    @Override
    public void onDestroy() {
        try { ticker.removeCallbacks(tickRunnable); } catch (Throwable ignore) {}
        super.onDestroy();
    }

    /** 主动轮询 + 事件双通道：读屏 → 匹配 → 显示/点击 */
    private void check(boolean force) {
        if (!sAuto) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastEventAt < 400) return;
        lastEventAt = now;

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try { clearCache(); } catch (Throwable ignore) {}
        }
        AccessibilityNodeInfo root = null;
        try {
            java.util.List<AccessibilityWindowInfo> wins = getWindows();
            if (wins != null) {
                for (AccessibilityWindowInfo w : wins) {
                    if (w == null || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    AccessibilityNodeInfo r = w.getRoot();
                    if (r != null) { root = r; break; }
                }
            }
        } catch (Throwable ignore) {}
        if (root == null) root = getRootInActiveWindow();
        if (root == null) return;
        String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
        if (pkg.equals("com.android.systemui")) return;

        List<AccessibilityNodeInfo> texts = new ArrayList<>();
        collect(root, texts, 0);

        // 收集所有文本
        List<String> lines = new ArrayList<>();
        for (AccessibilityNodeInfo n : texts) {
            CharSequence t = n.getText();
            if (t != null) {
                String s = t.toString().trim();
                if (!s.isEmpty() && s.length() <= 200) lines.add(s);
            }
        }

        // 找题干（含问号的最长句）与选项
        String stem = null;
        List<String> optTexts = new ArrayList<>();
        List<AccessibilityNodeInfo> optNodes = new ArrayList<>();
        List<String> optLetters = new ArrayList<>();
        List<String> judgeTexts = new ArrayList<>();
        List<AccessibilityNodeInfo> judgeNodes = new ArrayList<>();

        for (int i = 0; i < texts.size(); i++) {
            CharSequence t = texts.get(i).getText();
            if (t == null) continue;
            String s = t.toString().trim();
            if (s.isEmpty()) continue;

            Matcher m = OPT.matcher(s);
            if (m.matches()) {
                String letter = m.group(1).toUpperCase();
                String body = m.group(2).trim();
                // 避免把 "A" 这种单字母当选项：body 至少 1 个字符
                if (!body.isEmpty()) {
                    optTexts.add(body);
                    optLetters.add(letter);
                    optNodes.add(texts.get(i));
                    continue;
                }
            }
            if (s.equals("正确") || s.equals("错误") || s.equals("对") || s.equals("错")
                    || s.equals("是") || s.equals("否")) {
                judgeTexts.add(s);
                judgeNodes.add(texts.get(i));
                continue;
            }
            if (s.contains("?") || s.contains("？")) {
                if (stem == null || s.length() > stem.length()) stem = s;
            }
        }
        if (stem == null) {
            // 兜底：没有问号时，取没有被当成选项的最长文本当题干
            for (int i = 0; i < texts.size(); i++) {
                CharSequence t = texts.get(i).getText();
                if (t == null) continue;
                String s = t.toString().trim();
                if (s.length() >= 8 && !OPT.matcher(s).matches()
                        && (stem == null || s.length() > stem.length())) stem = s;
            }
        }
        if (optTexts.size() < 2 && judgeTexts.size() >= 2) {
            for (int i = 0; i < judgeTexts.size(); i++) {
                optTexts.add(judgeTexts.get(i));
                optNodes.add(judgeNodes.get(i));
                optLetters.add(String.valueOf((char) ('A' + i)));
            }
        }
        if (stem == null || optTexts.size() < 2) { tryOcrFallback(); return; }
        stem = stripSource(stem);

        String key = Bank.norm(stem);
        if (key.equals(lastKey)) return;
        Log.i(TAG, "chk pkg=" + pkg + " stem=" + stem + " opts=" + optTexts.size());
        DiagLog.w(this, "chk pkg=" + pkg + " texts=" + texts.size() + " stem=" + stem + " opts=" + optTexts.size());

        Bank.Item it = Bank.search(stem, optTexts);
        if (it == null) {
            setOverlay("题目未命中题库\n" + cut(stem, 40));
            lastKey = key; lastKeyAt = now;
            Log.i(TAG, "no hit: " + stem);
            DiagLog.w(this, "no-hit best=" + String.format("%.2f", Bank.lastBest) + " " + cut(stem, 30));
            BankIO.recordUnknown(this, stem, optTexts);
            return;
        }

        // 用「答案文本」去对上屏幕上的选项（不是按字母）；多选答案用 "|" 分隔
        java.util.List<Integer> picks = new java.util.ArrayList<>();
        String[] parts = it.a.split("[|｜]");
        if (parts.length > 1) {
            for (String part : parts) {
                String pn = Bank.norm(part);
                if (pn.isEmpty()) continue;
                int bi = -1;
                double bs = 0;
                for (int i = 0; i < optTexts.size(); i++) {
                    String on = Bank.norm(optTexts.get(i));
                    double s = on.equals(pn) ? 1.0 : Bank.dice(on, pn);
                    if (s > bs) { bs = s; bi = i; }
                }
                if (bi >= 0 && bs >= 0.70 && !picks.contains(bi)) picks.add(bi);
            }
            // 兜底：有的界面把多选答案写成一个整体（如「太阳能|风能」就是一个选项）
            if (picks.isEmpty()) {
                String whole = Bank.norm(it.a);
                for (int i = 0; i < optTexts.size(); i++) {
                    String on = Bank.norm(optTexts.get(i));
                    double s = on.equals(whole) ? 1.0 : Bank.dice(on, whole);
                    if (s >= 0.70) { picks.add(i); break; }
                }
            }
        } else {
            String ansNorm = Bank.norm(it.a);
            int idx = -1;
            double bestS = 0;
            for (int i = 0; i < optTexts.size(); i++) {
                String on = Bank.norm(optTexts.get(i));
                double s = on.equals(ansNorm) ? 1.0 : Bank.dice(on, ansNorm);
                if (s > bestS) { bestS = s; idx = i; }
            }
            if (idx >= 0 && bestS >= 0.70) picks.add(idx);
        }
        if (picks.isEmpty()) {
            setOverlay("题库命中 · 但选项里没找到「" + it.a + "」\n" + cut(stem, 40));
            lastKey = key; lastKeyAt = now;
            Log.i(TAG, "answer text not in options: " + it.a);
            return;
        }

        StringBuilder ansLine = new StringBuilder("答案：");
        for (int k = 0; k < picks.size(); k++) {
            int pi = picks.get(k);
            if (k > 0) ansLine.append("   ");
            ansLine.append(optLetters.get(pi)).append(". ").append(optTexts.get(pi));
        }
        setOverlay(ansLine.toString() + (it.e.isEmpty() ? "" : ("\n" + it.e)));
        lastKey = key; lastKeyAt = now;
        Log.i(TAG, "HIT stem=" + stem + " -> " + ansLine);
        DiagLog.w(this, "HIT " + ansLine);

        // 按答案文字选中的节点点选（多选逐一点）
        for (int pi : picks) clickNode(optNodes.get(pi));
        scheduleAdvance();
    }

    private static String cut(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    /** 预处理：':'→'：'，遇「来源：/出题：/推荐：」截断 */
    static String stripSource(String s) {
        if (s == null) return null;
        String t = s.replace(':', '：');
        for (String p : new String[]{"来源：", "出题：", "推荐："}) {
            int i = t.indexOf(p);
            if (i > 0) t = t.substring(0, i);
        }
        return t.trim();
    }

    private void collect(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 40) return;
        out.add(n);
        int c = n.getChildCount();
        for (int i = 0; i < c; i++) {
            AccessibilityNodeInfo ch = n.getChild(i);
            if (ch != null) collect(ch, out, depth + 1);
        }
    }

    /** 答完等 2 秒：题目没自动翻 → 找「下一题」按钮 / 滚动 / 上滑 */
    private void scheduleAdvance() {
        try {
            ticker.removeCallbacks(advanceRunnable);
            ticker.postDelayed(advanceRunnable, 2000);
        } catch (Throwable ignore) {}
    }

    private final Runnable advanceRunnable = new Runnable() {
        @Override public void run() {
            try {
                if (!sAuto) return;
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root == null) return;
                List<AccessibilityNodeInfo> all = new ArrayList<>();
                collect(root, all, 0);
                // 已经自动翻页了？→ 屏上找不到 lastKey 那道题 = 已翻页，啥都不做
                boolean same = false;
                for (AccessibilityNodeInfo n : all) {
                    CharSequence cs = n.getText();
                    if (cs != null && Bank.norm(cs.toString()).equals(lastKey)) { same = true; break; }
                }
                if (!same) return;
                // 1) 「下一题 / 下一页」按钮
                for (AccessibilityNodeInfo n : all) {
                    CharSequence cs = n.getText();
                    if (cs == null) continue;
                    String s = cs.toString().trim();
                    if (s.isEmpty() || s.length() > 12) continue;
                    if (s.contains("下一题") || s.contains("下一页") || s.contains("下一頁")
                            || s.contains("下一道") || s.contains("继续") || s.equalsIgnoreCase("next")) {
                        clickNode(n);
                        DiagLog.w(AutoService.this, "advance click: " + s);
                        lastKey = "";
                        return;
                    }
                }
                // 2) 可滚动容器 → 向下滚一屏
                for (AccessibilityNodeInfo n : all) {
                    if (n.isScrollable()) {
                        boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                        DiagLog.w(AutoService.this, "advance scroll ok=" + ok);
                        if (ok) { lastKey = ""; return; }
                    }
                }
                // 3) 手势上滑兜底
                android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                int x = dm.widthPixels / 2;
                Path p = new Path();
                p.moveTo(x, (int) (dm.heightPixels * 0.78));
                p.lineTo(x, (int) (dm.heightPixels * 0.22));
                GestureDescription gd = new GestureDescription.Builder()
                        .addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build();
                boolean ok = dispatchGesture(gd, null, null);
                DiagLog.w(AutoService.this, "advance swipe=" + ok);
                lastKey = "";
            } catch (Throwable t) {
                DiagLog.w(AutoService.this, "advance err " + t);
            }
        }
    };

    private void clickNode(AccessibilityNodeInfo node) {
        if (node == null) return;
        AccessibilityNodeInfo t = node;
        for (int i = 0; i < 4 && t != null && !t.isClickable(); i++) t = t.getParent();
        if (t != null && t.isClickable()) {
            boolean ok = t.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            Log.i(TAG, "click node ok=" + ok);
            if (ok) return;
        }
        // 兜底：手势点中心
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        if (r.width() > 0 && r.height() > 0) {
            Path p = new Path();
            p.moveTo(r.centerX(), r.centerY());
            GestureDescription gd = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build();
            dispatchGesture(gd, null, null);
            Log.i(TAG, "click by gesture @" + r.centerX() + "," + r.centerY());
        }
    }

    // ------------------------------------------------------------ 悬浮窗
    private void ensureOverlay() {
        if (ovAdded) return;
        try {
            wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            int pad = dp(12);
            ovRoot = new LinearLayout(this);
            ovRoot.setOrientation(LinearLayout.VERTICAL);
            ovRoot.setPadding(pad, pad, pad, pad);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(14));
            bg.setColor(0xEB101216);
            bg.setStroke(dp(1), 0x662F6BFF);
            ovRoot.setBackground(bg);

            // ---- 顶栏：标题(可拖) + 开始/停止 + 收起成小球 ----
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView hTitle = new TextView(this);
            hTitle.setText("小K答题 · 拖动");
            hTitle.setTextColor(0xFF6C9BFF);
            hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            hTitle.setPadding(0, 0, dp(8), dp(4));
            head.addView(hTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            btnAuto = new TextView(this);
            btnAuto.setText(sAuto ? "■ 停止" : "▶ 开始");
            btnAuto.setTextColor(0xFFFFFFFF);
            btnAuto.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            btnAuto.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable abg = new GradientDrawable();
            abg.setCornerRadius(dp(8));
            abg.setColor(0xFF2F6BFF);
            btnAuto.setBackground(abg);
            head.addView(btnAuto);

            btnMin = new TextView(this);
            btnMin.setText("  —  ");
            btnMin.setTextColor(0xFFC9CED6);
            btnMin.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            head.addView(btnMin);
            ovRoot.addView(head);

            btnAuto.setOnClickListener(v -> {
                sAuto = !sAuto;
                try { getSharedPreferences("kxns_prefs", 0).edit().putBoolean("auto", sAuto).apply(); } catch (Throwable ignore) {}
                btnAuto.setText(sAuto ? "■ 停止" : "▶ 开始");
                setOverlay(sAuto ? "已开启自动答题" : "已停止自动答题（点 ▶ 开始）");
                applyAutoStyle();
                DiagLog.w(this, "auto=" + sAuto);
            });
            btnMin.setOnClickListener(v -> collapsePanel());

            // 标题上可按住拖动窗口
            hTitle.setOnTouchListener(new View.OnTouchListener() {
                float sx, sy;
                int ox, oy;
                boolean mv;
                @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            sx = e.getRawX(); sy = e.getRawY();
                            ox = panelLp.x; oy = panelLp.y; mv = false; return true;
                        case android.view.MotionEvent.ACTION_MOVE:
                            int a = (int) (e.getRawX() - sx), b = (int) (e.getRawY() - sy);
                            if (Math.abs(a) > dp(4) || Math.abs(b) > dp(4)) mv = true;
                            if (mv) {
                                panelLp.x = Math.max(0, ox + a);
                                panelLp.y = Math.max(0, oy + b);
                                wm.updateViewLayout(ovRoot, panelLp);
                            }
                            return true;
                        case android.view.MotionEvent.ACTION_UP:
                            return true;
                    }
                    return false;
                }
            });

            ovText = new TextView(this);
            ovText.setTextColor(Color.WHITE);
            ovText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            ovRoot.addView(ovText);

            TextView brand = new TextView(this);
            brand.setText("小K答题 · 空想网络安全（kxns）：Wyl-k");
            brand.setTextColor(0xFF6C9BFF);
            brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
            brand.setPadding(0, dp(4), 0, 0);
            ovRoot.addView(brand);

            TextView close = new TextView(this);
            close.setText("关闭服务：设置 → 无障碍 → 小K答题");
            close.setTextColor(0x66FFFFFF);
            close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
            close.setPadding(0, dp(4), 0, 0);
            ovRoot.addView(close);

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = dp(8);
            lp.y = dp(160);
            panelLp = lp;
            wm.addView(ovRoot, lp);
            ovAdded = true;

            // ---- 悬浮球：可拖动，点击收起/展开答案面板 ----
            ball = new TextView(this);
            ball.setText("K");
            ball.setTextColor(0xFFFFFFFF);
            ball.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            ball.setGravity(Gravity.CENTER);
            GradientDrawable bbg = new GradientDrawable();
            bbg.setShape(GradientDrawable.OVAL);
            bbg.setColor(0xCC2F6BFF);
            bbg.setStroke(dp(2), 0x99FFFFFF);
            ball.setBackground(bbg);
            WindowManager.LayoutParams blp = new WindowManager.LayoutParams(
                    dp(46), dp(46),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            blp.gravity = Gravity.TOP | Gravity.START;
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            blp.x = dm.widthPixels - dp(54);
            blp.y = dm.heightPixels / 2;
            ballLp = blp;
            ball.setOnTouchListener(new View.OnTouchListener() {
                float downX, downY;
                int startX, startY;
                boolean moved;
                @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                    switch (e.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            downX = e.getRawX(); downY = e.getRawY();
                            startX = ballLp.x; startY = ballLp.y;
                            moved = false;
                            return true;
                        case android.view.MotionEvent.ACTION_MOVE:
                            int dx = (int) (e.getRawX() - downX);
                            int dy = (int) (e.getRawY() - downY);
                            if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                            if (moved) {
                                ballLp.x = Math.max(0, startX + dx);
                                ballLp.y = Math.max(0, startY + dy);
                                wm.updateViewLayout(ball, ballLp);
                                movePanel();
                            }
                            return true;
                        case android.view.MotionEvent.ACTION_UP:
                            if (!moved) togglePanel();
                            return true;
                    }
                    return false;
                }
            });
            wm.addView(ball, blp);
            movePanel();
            collapsePanel();   // 默认只显示小球，点它才展开面板
            applyAutoStyle();
        } catch (Throwable t) {
            Log.w(TAG, "overlay add failed: " + t);
        }
    }

    /** 面板跟着球走（夹在屏幕内） */
    private void movePanel() {
        try {
            if (panelLp == null || ovRoot == null || ballLp == null) return;
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int w = dm.widthPixels - dp(16);
            int x = Math.min(Math.max(0, ballLp.x - dp(8)), Math.max(0, w - dp(220)));
            int y = ballLp.y + dp(52);
            if (y > dm.heightPixels - dp(160)) y = Math.max(0, ballLp.y - dp(160));
            panelLp.x = x;
            panelLp.y = y;
            wm.updateViewLayout(ovRoot, panelLp);
        } catch (Throwable ignore) {}
    }

    /** 展开面板：只显示悬浮窗，小球消失 */
    private void expandPanel() {
        panelCollapsed = false;
        try {
            if (ovRoot != null) ovRoot.setVisibility(View.VISIBLE);
            if (ball != null) ball.setVisibility(View.GONE);
        } catch (Throwable ignore) {}
        DiagLog.w(this, "panel=open");
    }

    /** 收起：面板消失，重新变回小球 */
    private void collapsePanel() {
        panelCollapsed = true;
        try {
            if (ovRoot != null) ovRoot.setVisibility(View.GONE);
            if (ball != null) ball.setVisibility(View.VISIBLE);
        } catch (Throwable ignore) {}
        DiagLog.w(this, "panel=ball");
    }

    private void togglePanel() {
        if (panelCollapsed) expandPanel(); else collapsePanel();
    }

    /** 自动答题开/关 → 悬浮球和按钮换样式（开=蓝色渐变，关=素色） */
    private void applyAutoStyle() {
        try {
            if (ball != null) {
                GradientDrawable b;
                if (sAuto) {
                    b = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                            new int[]{0xFF2F6BFF, 0xFF6C9BFF, 0xFF9B7BFF});
                    b.setStroke(dp(2), 0xCCFFFFFF);
                } else {
                    b = new GradientDrawable();
                    b.setColor(0xCC2A2E37);
                    b.setStroke(dp(2), 0x66FFFFFF);
                }
                b.setShape(GradientDrawable.OVAL);
                ball.setBackground(b);
                ball.setText(sAuto ? "K" : "K");
                ball.setTextColor(sAuto ? 0xFFFFFFFF : 0xFF8A919C);
            }
            if (btnAuto != null) {
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(8));
                if (sAuto) {
                    g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                    g.setColors(new int[]{0xFF2F6BFF, 0xFF6C9BFF});
                } else {
                    g.setColor(0x00000000);
                    g.setStroke(dp(1), 0xFF6C9BFF);
                }
                btnAuto.setBackground(g);
                btnAuto.setTextColor(sAuto ? 0xFFFFFFFF : 0xFF6C9BFF);
            }
            if (ovRoot != null && ovRoot.getBackground() instanceof GradientDrawable) {
                GradientDrawable bg = (GradientDrawable) ovRoot.getBackground();
                bg.setStroke(dp(1), sAuto ? 0xAA2F6BFF : 0x552A2E37);
            }
        } catch (Throwable ignore) {}
    }

    private void setOverlay(String s) {
        try {
            ensureOverlay();
            if (ovText != null) ovText.setText(s);
        } catch (Throwable ignored) {}
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ------------------------------------------------------------ OCR 兜底（无无障碍节点时）
    private volatile boolean ocrRunning = false;
    private long lastOcrAt = 0;

    private void tryOcrFallback() {
        if (ocrRunning) return;
        if (System.currentTimeMillis() - lastOcrAt < 2500) return;
        if (android.os.Build.VERSION.SDK_INT < 30) return;
        lastOcrAt = System.currentTimeMillis();
        ocrRunning = true;
        try {
            takeScreenshot(android.view.Display.DEFAULT_DISPLAY, getMainExecutor(),
                new android.accessibilityservice.AccessibilityService.TakeScreenshotCallback() {
                    @Override public void onSuccess(android.accessibilityservice.AccessibilityService.ScreenshotResult r) {
                        android.graphics.Bitmap sw = null;
                        try {
                            android.graphics.Bitmap hb = android.graphics.Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                            sw = hb.copy(android.graphics.Bitmap.Config.ARGB_8888, false);
                            r.getHardwareBuffer().close();
                        } catch (Throwable t) { Log.w(TAG, "ocr shot err: " + t); }
                        if (sw == null) { ocrRunning = false; return; }
                        final android.graphics.Bitmap fsw = sw;
                        new Thread(() -> {
                            try {
                                if (!OcrGlue.init(AutoService.this)) return;
                                java.util.List<OcrGlue.Item> items = OcrGlue.recognizeItems(fsw);
                                handleOcrItems(items);
                            } catch (Throwable t) { Log.w(TAG, "ocr fallback err: " + t); }
                            finally { ocrRunning = false; }
                        }).start();
                    }
                    @Override public void onFailure(int error) {
                        ocrRunning = false;
                        Log.w(TAG, "ocr shot failure=" + error);
                    }
                });
        } catch (Throwable t) {
            ocrRunning = false;
            Log.w(TAG, "ocr shot exc: " + t);
        }
    }

    private void handleOcrItems(java.util.List<OcrGlue.Item> items) {
        String stem = null;
        java.util.List<String> optTexts = new java.util.ArrayList<>();
        java.util.List<float[]> optCenters = new java.util.ArrayList<>();
        for (OcrGlue.Item it : items) {
            if (it.text == null) continue;
            String s = it.text.trim();
            if (s.isEmpty()) continue;
            Matcher m = OPT.matcher(s);
            if (m.matches()) {
                String body = m.group(2).trim();
                if (!body.isEmpty()) {
                    optTexts.add(body);
                    optCenters.add(new float[]{it.cx, it.cy});
                    continue;
                }
            }
            if (s.contains("?") || s.contains("？")) {
                if (stem == null || s.length() > stem.length()) stem = s;
            }
        }
        if (stem == null || optTexts.size() < 2) return;
        final String key = Bank.norm(stem);
        if (key.equals(lastKey)) return;
        Bank.Item hit = Bank.search(stem);
        if (hit == null) {
            lastKey = key;
            final String fstem = stem;
            ticker.post(() -> setOverlay("OCR 未命中题库\n" + cut(fstem, 40)));
            return;
        }
        String ansNorm = Bank.norm(hit.a);
        int idx = -1;
        double bestS = 0;
        for (int i = 0; i < optTexts.size(); i++) {
            String on = Bank.norm(optTexts.get(i));
            double s = on.equals(ansNorm) ? 1.0 : Bank.dice(on, ansNorm);
            if (s > bestS) { bestS = s; idx = i; }
        }
        if (idx < 0 || bestS < 0.70) {
            lastKey = key;
            ticker.post(() -> setOverlay("OCR 命中 · 选项对不上「" + hit.a + "」"));
            return;
        }
        lastKey = key;
        final int fi = idx;
        final String ft = optTexts.get(fi);
        Log.i(TAG, "OCR HIT stem=" + stem + " -> " + ft);
        ticker.post(() -> setOverlay("答案：" + ft + (hit.e.isEmpty() ? "" : "\n" + hit.e)));
        float[] c = optCenters.get(fi);
        if (c[0] >= 0 && c[1] >= 0) {
            Path p = new Path();
            p.moveTo(c[0], c[1]);
            GestureDescription gd = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build();
            ticker.post(() -> dispatchGesture(gd, null, null));
        }
    }

    @Override
    public void onInterrupt() {}
}
