#!/bin/sh
# 一条命令重建 APK（不需要 Android Studio / Gradle）
# 依赖：aapt(android-sdk-build-tools 29.0.3) + ecj + r8.jar + apksigner + zipalign + keytool
set -e
BT=${BT:-/usr/lib/android-sdk/build-tools/29.0.3}
AJAR=${AJAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
R8=${R8:-../r8.jar}

rm -rf gen classes base.ap_ app-unsigned.apk app-aligned.apk NinebotSpeedometer.apk
mkdir -p gen classes

echo "[1/5] aapt 处理资源"
$BT/aapt package -f -m -J gen -M AndroidManifest.xml -S res -A assets -I $AJAR -F base.ap_

# aapt 生成的 R 直接复制一份给开源库包名（库的 classes.jar 不含 R，运行时需要它解析 styleable/资源 id）
mkdir -p gen/com/example/liquidglass
sed 's/^package com\.ninebot\.speedometer;/package com.example.liquidglass;/' \
    gen/com/ninebot/speedometer/R.java > gen/com/example/liquidglass/R.java

echo "[2/5] ecj 编译 Java"
CP="$AJAR:libs/liquidglass.jar:libs/kotlin-stdlib-2.0.21.jar:libs/annotations-13.0.jar:libs/amap-location.jar"
javac -source 8 -target 8 -nowarn -Xlint:none -bootclasspath $AJAR -cp "$CP" \
    -d classes $(find gen src -name "*.java")

echo "[3/5] d8 转 dex"
java -cp $R8 com.android.tools.r8.D8 --lib $AJAR --min-api 21 --output . \
    $(find classes -name "*.class") \
    libs/liquidglass.jar libs/kotlin-stdlib-2.0.21.jar libs/annotations-13.0.jar libs/amap-location.jar


echo "[4/5] 打包 + 对齐"
cp base.ap_ app-unsigned.apk
$BT/aapt add app-unsigned.apk classes.dex
$BT/aapt add app-unsigned.apk lib/arm64-v8a/libnativegauss.so
$BT/aapt add app-unsigned.apk lib/armeabi-v7a/libnativegauss.so
$BT/zipalign -f 4 app-unsigned.apk app-aligned.apk

if [ -f ninebot.jks ]; then
  echo "[5/5] 签名"
  $BT/apksigner sign --ks ninebot.jks --ks-pass pass:${KS_PASS:-123456} \
      --key-pass pass:${KEY_PASS:-123456} --out NinebotSpeedometer.apk app-aligned.apk
  $BT/apksigner verify NinebotSpeedometer.apk && echo "OK -> $(pwd)/NinebotSpeedometer.apk"
else
  echo "[5/5] 未找到 ninebot.jks，跳过签名 -> $(pwd)/app-aligned.apk"
fi
