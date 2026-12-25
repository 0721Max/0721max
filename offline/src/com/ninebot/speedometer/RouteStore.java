package com.ninebot.speedometer;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 骑行轨迹存储：
 *   - 记录中：CURRENT 累积 GPS 点
 *   - 停止记录：finishSession() 生成一条 Route（里程/时长/时间/点列），存到本地 routes.json
 *   - 路线页：读取 ROUTES 列表展示，点击可看详情
 */
public class RouteStore {

    public static class Route {
        public long startTime;
        public long durationSec;
        public double distanceM;
        public double maxSpeedKmh;
        public double maxAccelG;
        public double minAltM;
        public double maxAltM;
        public boolean hasAltitude;
        public String vehicle = "";
        public List<double[]> points = new ArrayList<>();
    }

    private static final List<Route> ROUTES = new ArrayList<>();
    private static final List<double[]> CURRENT = new ArrayList<>();
    private static boolean loaded;
    private static int sVersion;
    private static File file;

    public static void init(Context ctx) {
        if (loaded) {
            return;
        }
        loaded = true;
        file = new File(ctx.getFilesDir(), "routes.json");
        load();
    }

    public static void clear() {
        CURRENT.clear();
    }

    public static void add(double lat, double lng) {
        CURRENT.add(new double[]{lat, lng});
    }

    public static List<double[]> getPoints() {
        return CURRENT;
    }

    public static double totalMeters() {
        return meters(CURRENT);
    }

    public static List<Route> getRoutes() {
        return ROUTES;
    }

    /** 路线列表版本号：有增删/导入时变化，供界面按需刷新 */
    public static int getVersion() {
        return sVersion;
    }

    public static boolean remove(int index) {
        if (index < 0 || index >= ROUTES.size()) {
            return false;
        }
        ROUTES.remove(index);
        save();
        sVersion++;
        return true;
    }

    /** 开始新的一次记录，清掉上次没保存完的点 */
    public static void startNewSession() {
        CURRENT.clear();
    }

    /** 停止记录：生成一条路线并持久化；没有定位点则不保存 */
    public static Route finishSession(long startTime, long durationSec,
                                      double maxSpeedKmh, double maxAccelG,
                                      double minAltM, double maxAltM, boolean hasAltitude,
                                      String vehicle) {
        if (CURRENT.size() < 1) {
            CURRENT.clear();
            return null;
        }
        Route r = new Route();
        r.startTime = startTime;
        r.durationSec = durationSec;
        r.maxSpeedKmh = maxSpeedKmh;
        r.maxAccelG = maxAccelG;
        r.minAltM = minAltM;
        r.maxAltM = maxAltM;
        r.hasAltitude = hasAltitude;
        r.vehicle = vehicle == null ? "" : vehicle;
        r.points = new ArrayList<>(CURRENT);
        if (r.points.size() == 1) {
            // 原地短时间记录也保存：补一个相同点，保证列表/地图都能正常处理
            double[] p0 = r.points.get(0);
            r.points.add(new double[]{p0[0], p0[1]});
        }
        r.distanceM = meters(r.points);
        ROUTES.add(0, r);
        CURRENT.clear();
        save();
        sVersion++;
        return r;
    }

    public static double meters(List<double[]> pts) {
        double sum = 0;
        for (int i = 1; i < pts.size(); i++) {
            double[] a = pts.get(i - 1);
            double[] b = pts.get(i);
            sum += distance(a[0], a[1], b[0], b[1]);
        }
        return sum;
    }

    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371000.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double s = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(s)));
    }

    // ---------------- 持久化 ----------------


    /** 导出全部路线为 JSON 字符串（与 routes.json 同格式） */
    public static String exportJson() {
        try {
            JSONArray arr = new JSONArray();
            for (Route r : ROUTES) {
                JSONObject o = new JSONObject();
                o.put("t", r.startTime);
                o.put("d", r.durationSec);
                o.put("m", r.distanceM);
                o.put("vmax", r.maxSpeedKmh);
                o.put("gmax", r.maxAccelG);
                o.put("amin", r.minAltM);
                o.put("amax", r.maxAltM);
                o.put("halt", r.hasAltitude ? 1 : 0);
                o.put("veh", r.vehicle == null ? "" : r.vehicle);
                JSONArray pa = new JSONArray();
                for (double[] p : r.points) {
                    JSONArray one = new JSONArray();
                    one.put(p[0]);
                    one.put(p[1]);
                    pa.put(one);
                }
                o.put("p", pa);
                arr.put(o);
            }
            return arr.toString();
        } catch (Throwable t) {
            return "[]";
        }
    }

    /** 从 JSON 导入路线（追加、按 startTime 去重）；返回导入条数 */
    public static int importJson(String json) {
        int added = 0;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Route r = new Route();
                r.startTime = o.optLong("t");
                r.durationSec = o.optLong("d");
                r.distanceM = o.optDouble("m", 0);
                r.maxSpeedKmh = o.optDouble("vmax", 0);
                r.maxAccelG = o.optDouble("gmax", 0);
                r.minAltM = o.optDouble("amin", 0);
                r.maxAltM = o.optDouble("amax", 0);
                r.hasAltitude = o.optInt("halt", 0) == 1;
                r.vehicle = o.optString("veh", "");
                JSONArray pa = o.optJSONArray("p");
                if (pa != null) {
                    for (int j = 0; j < pa.length(); j++) {
                        JSONArray one = pa.getJSONArray(j);
                        r.points.add(new double[]{one.getDouble(0), one.getDouble(1)});
                    }
                }
                if (r.points.size() < 2) {
                    continue;
                }
                boolean dup = false;
                for (Route e : ROUTES) {
                    if (e.startTime == r.startTime && e.points.size() == r.points.size()) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) {
                    ROUTES.add(0, r);
                    added++;
                }
            }
            if (added > 0) {
                save();
                sVersion++;
            }
        } catch (Throwable ignored) {
        }
        return added;
    }

    private static void save() {
        if (file == null) {
            return;
        }
        try {
            JSONArray arr = new JSONArray();
            for (Route r : ROUTES) {
                JSONObject o = new JSONObject();
                o.put("t", r.startTime);
                o.put("d", r.durationSec);
                o.put("m", r.distanceM);
                o.put("vmax", r.maxSpeedKmh);
                o.put("gmax", r.maxAccelG);
                o.put("amin", r.minAltM);
                o.put("amax", r.maxAltM);
                o.put("halt", r.hasAltitude ? 1 : 0);
                o.put("veh", r.vehicle == null ? "" : r.vehicle);
                JSONArray pa = new JSONArray();
                for (double[] p : r.points) {
                    JSONArray one = new JSONArray();
                    one.put(p[0]);
                    one.put(p[1]);
                    pa.put(one);
                }
                o.put("p", pa);
                arr.put(o);
            }
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(arr.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    private static void load() {
        if (file == null || !file.exists()) {
            return;
        }
        try {
            FileInputStream fis = new FileInputStream(file);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            fis.close();
            JSONArray arr = new JSONArray(new String(bos.toByteArray(), "UTF-8"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Route r = new Route();
                r.startTime = o.optLong("t");
                r.durationSec = o.optLong("d");
                r.distanceM = o.optDouble("m", 0);
                r.maxSpeedKmh = o.optDouble("vmax", 0);
                r.maxAccelG = o.optDouble("gmax", 0);
                r.minAltM = o.optDouble("amin", 0);
                r.maxAltM = o.optDouble("amax", 0);
                r.hasAltitude = o.optInt("halt", 0) == 1;
                r.vehicle = o.optString("veh", "");
                JSONArray pa = o.optJSONArray("p");
                if (pa != null) {
                    for (int j = 0; j < pa.length(); j++) {
                        JSONArray one = pa.getJSONArray(j);
                        r.points.add(new double[]{one.getDouble(0), one.getDouble(1)});
                    }
                }
                ROUTES.add(r);
            }
            sVersion++;
        } catch (Throwable ignored) {
        }
    }
}
