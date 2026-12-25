package com.ninebot.speedometer;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 天气查询：Open-Meteo（免费、无需 API Key、支持经纬度定位）
 *
 *   GET https://api.open-meteo.com/v1/forecast
 *       ?latitude=..&longitude=..&current=temperature_2m,weather_code&timezone=auto
 *
 * 返回示例：
 *   {"current":{"time":"...","temperature_2m":26.3,"weather_code":1}}
 *
 * weather_code 是 WMO 标准码，交给 WeatherIconView.fromWmoCode() 归类。
 */
public class WeatherClient {

    public interface Callback {
        void onWeather(float tempC, int weatherCode);

        void onError(String reason);
    }

    private static final String API = "https://api.open-meteo.com/v1/forecast";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void fetch(final double lat, final double lon, final Callback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String fail = null;
                float temp = Float.NaN;
                int code = 0;
                try {
                    String url = API
                            + "?latitude=" + String.format(java.util.Locale.US, "%.4f", lat)
                            + "&longitude=" + String.format(java.util.Locale.US, "%.4f", lon)
                            + "&current=temperature_2m,weather_code&timezone=auto";
                    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("User-Agent", "NinebotSpeedometer/2.1 (Android)");
                    int httpCode = conn.getResponseCode();
                    if (httpCode != 200) {
                        fail = "HTTP " + httpCode;
                    } else {
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(conn.getInputStream(), "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            sb.append(line);
                        }
                        reader.close();
                        JSONObject root = new JSONObject(sb.toString());
                        JSONObject current = root.optJSONObject("current");
                        if (current == null) {
                            fail = "无 current 字段";
                        } else {
                            temp = (float) current.optDouble("temperature_2m", Double.NaN);
                            code = current.optInt("weather_code", 0);
                            if (Float.isNaN(temp)) {
                                fail = "无温度字段";
                            }
                        }
                    }
                    conn.disconnect();
                } catch (Throwable t) {
                    fail = t.getClass().getSimpleName();
                }

                final float fTemp = temp;
                final int fCode = code;
                final String fFail = fail;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (fFail == null) {
                            cb.onWeather(fTemp, fCode);
                        } else {
                            cb.onError(fFail);
                        }
                    }
                });
            }
        }, "weather-fetch").start();
    }
}
