package com.kxns.xiaok;

import android.content.Context;

/** 诊断日志：写到 /sdcard/Android/media/com.kxns.xiaok/kxns.log（免 root 可读） */
public final class DiagLog {

    private DiagLog() {}

    private static java.io.File dir(Context ctx) {
        try {
            java.io.File[] ds = ctx.getExternalMediaDirs();
            if (ds != null && ds.length > 0 && ds[0] != null) return ds[0];
        } catch (Throwable ignore) {}
        return ctx.getExternalFilesDir(null);
    }

    public static java.io.File file(Context ctx) {
        java.io.File d = dir(ctx);
        if (d == null) return null;
        if (!d.exists()) d.mkdirs();
        return new java.io.File(d, "kxns.log");
    }

    public static void w(Context ctx, String s) {
        try {
            java.io.File f = file(ctx);
            if (f == null) return;
            if (f.length() > 512 * 1024) f.delete();
            java.io.FileWriter fw = new java.io.FileWriter(f, true);
            fw.write(new java.text.SimpleDateFormat("MM-dd HH:mm:ss").format(new java.util.Date()) + " " + s + "\n");
            fw.close();
        } catch (Throwable ignore) {}
    }

    public static String tail(Context ctx, int lines) {
        try {
            java.io.File f = file(ctx);
            if (f == null || !f.exists()) return "(还没有日志)";
            java.util.ArrayList<String> all = new java.util.ArrayList<>();
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(f));
            String l;
            while ((l = br.readLine()) != null) all.add(l);
            br.close();
            StringBuilder sb = new StringBuilder();
            int from = Math.max(0, all.size() - lines);
            for (int i = from; i < all.size(); i++) sb.append(all.get(i)).append('\n');
            return sb.toString();
        } catch (Throwable t) {
            return "读日志失败: " + t;
        }
    }
}
