package com.ninebot.speedometer;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 轻量运行日志（环形缓冲）：九号蓝牙、定位方式等，可在设置里导出。 */
public final class AppLog {
    private static final int MAX = 800;
    private static final ArrayDeque<String> LINES = new ArrayDeque<String>();
    private static long sVersion;

    private AppLog() {
    }

    public static synchronized void add(String tag, String message) {
        String t = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        LINES.addLast(t + " [" + tag + "] " + message);
        while (LINES.size() > MAX) {
            LINES.removeFirst();
        }
        sVersion++;
    }

    public static synchronized long version() {
        return sVersion;
    }

    /** 最近 n 行 */
    public static synchronized String tail(int n) {
        List<String> all = new ArrayList<String>(LINES);
        int from = Math.max(0, all.size() - n);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < all.size(); i++) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(all.get(i));
        }
        return sb.toString();
    }

    public static synchronized String dump() {
        StringBuilder sb = new StringBuilder();
        for (String l : LINES) {
            sb.append(l).append('\n');
        }
        return sb.toString();
    }

    public static synchronized void clear() {
        LINES.clear();
        sVersion++;
    }
}
