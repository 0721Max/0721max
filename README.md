# 速度表 · NinebotSpeedometer

一个从「摩托邦」App 的骑行码表页面抽离、并大幅重新设计的独立 Android 速度表应用（应用名：速度表）。
纯 Java + 原生 View 实现；定位默认使用 **高德定位 SDK**（可切换回系统定位），无 Google 服务依赖；既可以用 Android Studio/Gradle 构建，也可以用仓库自带脚本离线 aapt + d8 打包。

> 当前版本：1.8（versionCode 140）

![Build APK](https://github.com/0721Max/0721max/actions/workflows/build-apk.yml/badge.svg)

GitHub Actions 会在每次 push 到 `main` 分支时自动构建 APK，产物在 Actions → 最新一次 **Build APK** 的 **Artifacts** 里下载（`NinebotSpeedometer-apk` 压缩包）。也可以在 Actions 页面点 **Run workflow** 手动触发；推送 tag 时会自动附加到 Release。

## 功能

### 码表主界面
- 速度大数字 + 速度环（固定 400ms GPS 刷新）
- 骑行计时、极速、里程、海拔（GPS + 气压融合）、GPS 信号条
- 天气图标与温度（Open-Meteo，无需 Key）、车型显示
- **陀螺仪随动微立体**：陀螺仪 + 重力互补滤波驱动仪表环 / 速度 / 计时做轻微 3D 倾斜与视差（竖屏生效，横屏已关闭；可在设置关闭）
- 主页当前时间 + 田字形 G 值图（可隐藏）
- 超速阈值：达到阈值时屏幕边缘红色呼吸光晕（可在设置调节阈值/关闭）
- 自动暂停：陀螺仪/加速度计判定静止 5 秒自动暂停计时，起步立即恢复
- 速度数字约 30fps 平滑过渡 + 变化弹跳动画

### 车型选择
- 九号 / 小牛 / 极核 三个品牌标签切换，覆盖 **78 款**车型
- 底部卡片式选择框：九号按 E/N/M/F/B/A/C/Q/V 等系列分组，小牛按 N/M/U/R/GOVA，极核按 AE/MO
- 每款车型独立矢量图（运动电摩 / 普通电摩 / 滑板车等造型，按真实配色表取色）

### 骑行记录
- 点「开始」记录 GPS 轨迹；**定位不稳时会拦截**（无定位/精度差/可用卫星 <4/漂移过大），弹窗可选「等待稳定」或「继续使用」；点「停止记录」自动保存为路线（停止后主界面数据清零）
- 路线列表卡片：时间、点数、距离、耗时、最大速度、平均速度、G 值、海拔范围、车型
- 点击路线 → **高德国内栅格瓦片地图**（WebView + Leaflet，WGS84→GCJ-02 纠偏）展示轨迹：发光折线、流动虚线、起终点标签
- 地图底部数据小窗（可折叠）：时长、最大速度、平均速度、加速 G 值、距离、海拔、点数
- 长按路线卡片 → 确认删除
- 路线导入导出：路线页标题栏 **导入 / 导出** 按钮（JSON，导出到 Download/ninebot_routes.json，导入默认定位 Download）

### 开发者模式
- 可拖动的 GPS 悬浮小窗：卫星数（已用/可见）、SNR 均值/峰值、坐标、精度、刷新间隔、实际定位间隔、机型、定位模式、速度、海拔、实时加速 G 值
- 田字形 G 值图：中心小点随实时横向/纵向加速度浮动

### 九号蓝牙（车辆数据）
- 设置 → **九号蓝牙**：扫描周围九号车辆（广播名通常为 14 位 SN），选择后自动完成 Encryption2 配对/认证（首次需在车辆按键上确认配对）
- 认证后每 500ms 读取 DIS 速度寄存器 `0x26`（0.1 km/h），速度显示优先使用车辆速度（极速同步更新）；另读取电量 `0xB5` 与单次里程 `0xB9`
- 配对密钥按车辆序列号保存在本机，下次自动认证；配对/加密流程移植自 [EVWD1337/NinebotDebug](https://github.com/EVWD1337/NinebotDebug)（MIT）
- **九号定位**模式（设置 → 定位方式）：主页速度改用车辆 BLE 速度，并显示三个车辆数据项 **电机温度 / 电量 / 功率**；非九号定位模式时这三项隐藏
  - 电量：DIS `0xB5`（%）；功率：DIS `0xBD`（W，int16）；电机温度：尝试 ESC(0x20)/DIS(0x01) 的 `0x3E`（0.1℃，读不到显示 `--`）

### 其他
- 设置可切换**定位方式**：高德定位（默认）/ 系统定位 / **九号定位**（使用九号车辆 BLE 数据）
- 应用内**检查更新**：读取 GitHub 最新 Release，可下载并安装 APK（设置 → 检查更新）
- 启动页停留 1 秒后进入主界面
- 后台始终运行开关（前台服务常驻）+ 后台权限申请（通知/后台定位/忽略电池优化）
- 设置顶部作者主页（抖音号 1314.520xyz）
- 深色主题（统一深色 UI）

## 定位

- 优先使用 **高德定位 SDK 6.4.5**（高精度模式 + 传感器 + WiFi 扫描辅助，参考摩托邦配置）；初始化失败/报错时自动回退系统定位
- 定位请求：GPS 丢失 >5s 时用网络/基站定位兜底（≤100m，仅位置/轨迹，不参与测速）
- 开始记录前检查稳定性（无定位 / 精度差 / 卫星<4 / 漂移过大），可等待稳定或继续
- 过滤模拟定位；自适应精度门槛（按机型 + 近期 GNSS 精度中位数）
- 多普勒（Location.getSpeed）速度 70% + 位置差分 30%，按机型微调

- **设置 → 定位方式** 可在「高德定位 / 系统定位」间切换
- 系统定位模式：GPS + 网络 + `fused` + passive 多源，AGPS 注入，1s 网络兜底
- 寻星加速：首次定位前 200ms 高频请求、无定位 12 秒自动重试、点击 GPS 图标手动重寻星
- 过滤模拟定位；GPS 丢失 >5s 时允许 ≤100m 网络兜底点参与轨迹（不参与测速）

## 目录结构

```
NinebotSpeedometer/
├── app/src/main/          # Gradle 工程 Android 源码 + 资源
├── build.gradle           # AGP 8.1.4
├── offline/               # 离线 aapt + d8 打包工程
│   ├── src/               # 与 app 相同的 Java 源码
│   ├── res/ assets/       # 资源（含 Leaflet、车型矢量图等）
│   ├── libs/              # liquidglass.jar、kotlin-stdlib、annotations
│   ├── lib/               # libnativegauss.so（arm64-v8a / armeabi-v7a）
│   ├── build.sh           # 一键构建脚本
│   └── AndroidManifest.xml
└── README.md
```

## 构建

### 方式一：离线脚本（无需 Android Studio）
依赖：JDK、Android build-tools（aapt/apksigner/zipalign，建议 29+）、`android.jar`（API 23）、`r8.jar`（含 d8）。

```sh
cd offline
BT=/path/to/build-tools/29.0.3 \
AJAR=/path/to/android.jar \
R8=/path/to/r8.jar \
sh build.sh
```

产物：`offline/NinebotSpeedometer.apk`。签名需要自备 `offline/ninebot.jks`（可自行用 keytool 生成，密码通过 `KS_PASS` / `KEY_PASS` 传入），没有密钥则生成未签名的 `app-aligned.apk`。

### 方式二：Gradle
用 Android Studio 打开根目录（AGP 8.1.4，compileSdk 34，minSdk 24），依赖：
- `com.github.QWEA0:liquidglass:v2.0.11`（JitPack）

## 第三方与版权
- 液态玻璃控件：[QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android)（MIT）
- 地图渲染：[Leaflet](https://leafletjs.com/)（BSD-2-Clause），底图瓦片 © 高德地图
- Kotlin stdlib（Apache-2.0）
- 定位：[高德定位 SDK](https://lbs.amap.com/) 6.4.5（遵循高德开放平台服务条款；Key 绑定包名+签名）
- 原始骑行码表 UI 思路来自「摩托邦」App 页面；本项目为独立重写，仅供学习交流，请勿商用。九号、小牛、极核等商标归各自公司所有。

## 免责声明

- 本应用为个人学习与交流项目，**非官方应用**，与九号公司、小牛电动、极核等品牌及其关联公司没有任何关系；应用内出现的品牌、车型名称、商标及车型图片版权归各自权利人所有。
- 速度、定位、轨迹、里程、海拔、加速度等数据由手机 GPS 与传感器估算，可能存在误差或延迟，**仅供参考**，不能作为行车安全、事故认定或任何专业用途的依据。
- 骑行请遵守交通法规，佩戴安全头盔，注意路况。使用本应用产生的一切后果由使用者自行承担。
- 地图瓦片数据来源于高德地图，版权归高德所有。

## License
MIT（见 LICENSE）。第三方组件遵循各自许可。
