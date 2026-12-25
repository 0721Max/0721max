package com.ninebot.speedometer;

import android.os.Build;

/**
 * 按手机厂商/机型给出的定位参数（高精度定位用）。
 * 品牌差异只做初值，运行时还会根据实际 GNSS 精度自学习阈值。
 */
public final class DeviceProfile {

    public final String brand;          // 厂商显示名
    public final String model;          // Build.MODEL
    public final String vendorKey;      // xiaomi / huawei / oppo / vivo / samsung / meizu / other
    public final float baseAccuracyM;   // good fix 门槛基准（米）
    public final float speedAccReject;  // 多普勒速度精度超过此值(m/s)就丢弃
    public final float dopplerWeight;   // 速度融合里多普勒的权重（其余给位置差分）

    private DeviceProfile(String brand, String model, String vendorKey,
                          float baseAccuracyM, float speedAccReject, float dopplerWeight) {
        this.brand = brand;
        this.model = model;
        this.vendorKey = vendorKey;
        this.baseAccuracyM = baseAccuracyM;
        this.speedAccReject = speedAccReject;
        this.dopplerWeight = dopplerWeight;
    }

    public static DeviceProfile detect() {
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
        String model = Build.MODEL == null ? "" : Build.MODEL;
        String key = (manufacturer + "/" + Build.BRAND + "/" + model).toLowerCase();

        String vendor = "other";
        float acc = 25f;
        float reject = 2.0f;
        float doppler = 0.70f;

        if (key.contains("xiaomi") || key.contains("redmi") || key.contains("poco")) {
            vendor = "xiaomi";
            acc = 22f;
            doppler = 0.72f;
        } else if (key.contains("huawei") || key.contains("honor")) {
            vendor = "huawei";
            acc = 25f;
            reject = 2.2f;
            doppler = 0.66f;
        } else if (key.contains("oppo") || key.contains("oneplus") || key.contains("realme")) {
            vendor = "oppo";
            acc = 24f;
            doppler = 0.70f;
        } else if (key.contains("vivo") || key.contains("iqoo")) {
            vendor = "vivo";
            acc = 24f;
            doppler = 0.70f;
        } else if (key.contains("samsung")) {
            vendor = "samsung";
            acc = 20f;
            reject = 1.8f;
            doppler = 0.75f;
        } else if (key.contains("meizu")) {
            vendor = "meizu";
            acc = 25f;
            doppler = 0.68f;
        } else if (key.contains("google") || key.contains("pixel")) {
            vendor = "google";
            acc = 18f;
            reject = 1.5f;
            doppler = 0.78f;
        }
        // 老系统 / 老机型 GNSS 普遍差一些：放宽阈值、降低多普勒占比
        if (Build.VERSION.SDK_INT < 28) {
            acc += 5f;
            doppler -= 0.05f;
        }
        if (acc > 35f) {
            acc = 35f;
        }
        if (doppler < 0.55f) {
            doppler = 0.55f;
        }
        return new DeviceProfile(manufacturer, model, vendor, acc, reject, doppler);
    }
}
