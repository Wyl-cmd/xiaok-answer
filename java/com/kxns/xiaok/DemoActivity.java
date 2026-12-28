package com.kxns.xiaok;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 演示答题界面：模拟一个答题 App，供 小K答题 的无障碍服务读屏并自动作答 */
public class DemoActivity extends Activity {

    private final List<Bank.Item> quiz = new ArrayList<>();
    private int idx = 0, correct = 0, answered = 0;
    private TextView tvQ, tvStatus, tvProgress;
    private Button[] opts = new Button[4];
    private int rightIdx = -1;
    private boolean finished = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Bank.load(this);
        buildUi();
        startQuiz();
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF0B0F14);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        root.setPadding(p, dp(36), p, p);

        TextView title = new TextView(this);
        title.setText("演示答题");
        title.setTextColor(0xFFFFD479);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        root.addView(title);

        tvProgress = new TextView(this);
        tvProgress.setTextColor(0xFF9BD3FF);
        tvProgress.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        root.addView(tvProgress);

        tvQ = new TextView(this);
        tvQ.setTextColor(Color.WHITE);
        tvQ.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvQ.setPadding(0, dp(20), 0, dp(16));
        root.addView(tvQ);

        for (int i = 0; i < 4; i++) {
            final int k = i;
            Button bt = new Button(this);
            bt.setAllCaps(false);
            bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            bt.setTextColor(0xFFEAF2FA);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(14));
            g.setColor(0x33FFFFFF);
            g.setStroke(dp(1), 0x44FFD479);
            bt.setBackground(g);
            bt.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(6), 0, dp(6));
            bt.setOnClickListener(v -> onPick(k));
            root.addView(bt, lp);
            opts[i] = bt;
        }

        tvStatus = new TextView(this);
        tvStatus.setTextColor(0xFF9BD3FF);
        tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvStatus.setPadding(0, dp(16), 0, 0);
        root.addView(tvStatus);

        sv.addView(root);
        setContentView(sv);
    }

    private void startQuiz() {
        quiz.clear();
        List<Bank.Item> all = new ArrayList<>(Bank.ITEMS);
        Collections.shuffle(all);
        int n = Math.min(10, all.size());
        for (int i = 0; i < n; i++) quiz.add(all.get(i));
        idx = 0; correct = 0; answered = 0; finished = false;
        showQuestion();
    }

    private void showQuestion() {
        if (idx >= quiz.size()) { finishQuiz(); return; }
        Bank.Item it = quiz.get(idx);
        tvProgress.setText("第 " + (idx + 1) + " / " + quiz.size() + " 题");
        tvQ.setText(it.q);

        // 4 个选项：正确答案 + 3 个随机干扰项
        List<String> wrong = new ArrayList<>();
        List<Bank.Item> pool = new ArrayList<>(Bank.ITEMS);
        Collections.shuffle(pool);
        for (Bank.Item x : pool) {
            if (wrong.size() >= 3) break;
            if (x.a.equalsIgnoreCase(it.a)) continue;
            if (wrong.contains(x.a)) continue;
            wrong.add(x.a);
        }
        List<String> texts = new ArrayList<>();
        texts.add(it.a);
        texts.addAll(wrong);
        Collections.shuffle(texts, new Random(idx * 7919L + 13));
        rightIdx = texts.indexOf(it.a);
        for (int i = 0; i < 4; i++) {
            opts[i].setText(((char) ('A' + i)) + ". " + texts.get(i));
        }
        tvStatus.setText("已答 " + answered + " 题，答对 " + correct + " 题");
    }

    private void onPick(int k) {
        if (finished) return;
        answered++;
        if (k == rightIdx) correct++;
        android.util.Log.i("KXNS", "DEMO pick " + k + " rightIdx=" + rightIdx
                + " correct=" + correct + "/" + answered + " q=" + quiz.get(idx).q);
        tvStatus.setText("已答 " + answered + " 题，答对 " + correct + " 题" + (k == rightIdx ? "  ✔" : "  ✘"));
        idx++;
        new Handler(Looper.getMainLooper()).postDelayed(this::showQuestion, 700);
    }

    private void finishQuiz() {
        finished = true;
        tvQ.setText("演示结束");
        tvProgress.setText("");
        tvStatus.setText("结果：答对 " + correct + " / " + answered);
        for (Button b : opts) b.setVisibility(View.GONE);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
