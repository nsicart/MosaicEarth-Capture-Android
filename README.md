<p align="center">
  <img src="docs/images/mosaicearth.png" width="128" height="128" alt="MosaicEarth 图标" />
</p>

<h1 align="center">MosaicEarth Capture</h1>
<p align="center"><b>把摄影测量与 3D 高斯泼溅装进口袋：现场采集、手机端本地重建、离线 3D 查看</b></p>
<p align="center"><i>开源、免费、可离线：不用账号，在手机上完成 SfM 建模、正射影像、DSM 与高斯泼溅</i></p>

<p align="center">
  <a href="https://github.com/nsicart/MosaicEarth-Capture-Android/releases/latest"><img src="https://img.shields.io/github/v/release/nsicart/MosaicEarth-Capture-Android?label=版本&color=green" alt="最新版本" /></a>
  <img src="https://img.shields.io/badge/Android-12%2B%20(API%2031)-brightgreen.svg?logo=android" alt="Android 12 或更高版本" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/许可证-AGPL--3.0--or--later-blue.svg" alt="许可证 AGPL-3.0-or-later" /></a>
  <img src="https://img.shields.io/badge/架构-arm64--v8-orange.svg" alt="arm64-v8a" />
</p>

<p align="center">
  <a href="https://mosaicearth.app"><b>🌐 官网</b></a> ·
  <a href="https://app.mosaicearth.app/api/connectors/download?target=android-capture"><b>⬇️ 下载 APK</b></a> ·
  <a href="https://app.mosaicearth.app/en/Map"><b>🗺️ 公共地图</b></a> ·
  <a href="RELEASE_NOTES.md"><b>📝 更新日志</b></a> ·
  <a href="docs/USER_GUIDE.zh-CN.md"><b>📖 用户手册</b></a><br>
  <b>简体中文</b> · <a href="README.en.md">English</a>
</p>

## 目录

- [功能](#功能)
- [安装](#安装)
- [首次上手](#首次上手)
- [支持格式](#支持格式)
- [隐私](#隐私)
- [从源码构建](#从源码构建)
- [文档](#文档)
- [参与贡献](#参与贡献)
- [许可证](#许可证)

## 功能

### 📷 引导式现场采集与无人机 SD 卡导入
- 全屏高速连拍相机，屏幕上的 **重叠率指示条** 实时提示步长是理想（65–85%）、过小还是过快。
- 连续视频拍摄（面向 3DGS），可事后按间隔与分辨率提取清晰帧。
- Android 照片选择器导入相册照片／视频；或整批导入无人机 microSD 卡（`DCIM`）文件夹，保留 EXIF GPS 坐标。

### 📡 外置 GNSS RTK 与内置 NTRIP（厘米级）
- 蓝牙经典 SPP、蓝牙 LE GATT（Nordic UART、u-blox SPS、Microchip、HM-10）、USB-C OTG 串口（CDC-ACM、CP210x、FTDI、CH340）、Wi-Fi TCP（NMEA `GGA`+`GST` 与 Emlid/RTKLIB `LLH`）以及 Android 模拟定位。
- 内置 NTRIP v1/v2 客户端（Sourcetable 挂载点选择、周期性 VRS GGA 上行）。
- 三维 IMU 杆臂补偿（可保存配置）、Camera2 后置物理镜头选择／关闭 EIS／AF 锁定、按 RTK 距离自动快门。
- EXIF + XMP RTK 元数据写入、视频 RTK 轨迹同步、ODM `geo.txt` 导出与云端口令自动准备，附带 `tools/calibrate_lever_arm.py`。

### 🧭 场景预设与质量检查
- 新建项目时可选择 *物体／雕塑*、*立面／室内*、*地形／航拍*，管线随之调整参数。
- **检查** 标签页给出模糊度评分，可取消勾选误拍的动态模糊帧。

### 🗺️ 手机端本地摄影测量（€0）
- 原生 C++17 + OpenCV NDK 管线：增量式运动恢复结构（RootSIFT、五点 RANSAC、Schur 光束法平差、WGS84 ENU 地理配准）、半全局密集匹配、彩色点云（`.ply`）、带纹理三维网格（`.glb`）、数字表面模型（`.tif`）与 GeoTIFF 正射影像（`.tif`）。
- 三种质量预设：*快速*、*均衡*、*精细*。

### ✨ 手机端本地 3D 高斯泼溅（€0）
- 自动完成相机位姿标定，以 COLMAP `PINHOLE` 格式导出，送入独立的 **Brush** Vulkan 计算服务（`:brush`）在兼容手机上训练。
- 支持 `.ply` 与紧凑的 `.splat` 双格式导出；Vulkan 不可用时回退到 Surfel `.ply`。
- 训练卡片实时显示迭代进度与留出视角的 PSNR；训练参数（迭代次数、最大高斯基元数、训练分辨率、球谐阶数）可在界面或 `config.json` 中调整。

### 🖼️ 离线 3D 与 GeoTIFF 查看器
- 在手机上离线查看高斯泼溅（`.ply`、`.splat`、`.spz`）、点云（`.ply`）、带纹理三维网格（`.glb`）与 GeoTIFF 栅格（`.tif`）。
- 手势旋转、缩放、平移；提供 **视图居中**、**翻转轴** 与网格／线框显示。

### ☁️ MyEarth 上传与 MosaicEarth Cloud（可选）
- 本地生成的模型、网格与 GeoTIFF 可通过分块校验（SHA-256）与断点续传上传到你的私有 **MyEarth** 工作区，仅占用存储配额，处理零费用。
- 需要更重的算力时，可把原始素材发送到 **MosaicEarth Cloud**：**NodeODX 摄影测量** 或 **COLMAP + OpenSplat 3DGS**，确认前可核对套餐内额度或透明欧元报价。

### 🌍 多语言界面
- 应用界面支持 18 种语言：跟随系统、English、简体中文、繁體中文、日本語、한국어、Español、Français、Deutsch、Português (Brasil)、Русский、العربية、हिन्दी、Bahasa Indonesia、Tiếng Việt、Türkçe、Italiano、ไทย、Polski。
- 顶部栏语言按钮即时切换，无需重启；正在运行的处理任务不受影响。语言选择保存在系统应用语言设置（Android 13+）或应用私有目录（旧版本），`/brush` 进程通知同样跟随切换。
- 内置 WebGL 查看器的文案也随所选语言切换。

## 安装

**需要 ** Android 12 或更高版本（`API 31+`，带 Brush Vulkan 构建；不启用 Brush AAR 的构建支持 `Android 8.1+` / `API 27+`），且为 64 位 `arm64-v8a` 设备；本地高斯泼溅训练需要 Vulkan 1.1 及以上的移动 GPU。无需 Root。

1. 从 [官网下载页](https://app.mosaicearth.app/api/connectors/download?target=android-capture) 或 [GitHub Releases](https://github.com/nsicart/MosaicEarth-Capture-Android/releases) 下载已签名的 `arm64-v8a` APK（Release 页同时发布 SHA-256 校验值）。
2. 打开 APK，按 Android 提示允许安装来自该来源的应用。
3. 首次打开后按提示授予相机、定位、蓝牙（使用 RTK 时）等权限。

**校验下载**（可选）：`sha256sum -c SHA256SUMS.txt --ignore-missing`（发布包附带校验文件）。

**更新**：可以直接覆盖安装新版本（同包名、同签名）；Release 页的 APK 也可配合 [Obtainium](https://github.com/ImranR98/Obtainium) 自动从 GitHub 更新。

## 首次上手

| 想做什么 | 怎么做 |
| :--- | :--- |
| 新建项目 | 首页点 **新建项目**，输入名称并选择场景预设 |
| 拍照采集 | 进入项目 → **采集** → 全屏连拍相机，围绕主体移动并按快门 |
| 录制 3DGS 视频 | 采集页选择连续视频，平稳环绕录制，之后在 **检查** 页提取关键帧 |
| 导入相册或无人机素材 | 采集页选择从相册导入，或选择无人机 `DCIM` 文件夹 |
| 筛掉模糊照片 | **检查** 页查看模糊度评分，取消勾选动态模糊帧 |
| 本地建模 | **处理** → 本机处理 → 摄影测量，选择质量预设与输出格式 |
| 本地高斯泼溅 | **处理** → 本机处理 → 三维高斯泼溅（需要 Vulkan 1.1+） |
| 云端处理 | **处理** → MosaicEarth 云端，登录后选择引擎并核对额度／报价 |
| 查看模型 | **模型** 页点开文件，在 3D 查看器里旋转缩放；支持视图居中与翻转轴 |
| 导出或分享 | 模型卡片上的导出／分享按钮保存本地副本 |
| 上传到 MyEarth | 模型卡片上的 **上传至 MyEarth（€0）**，支持断点续传 |
| 切换界面语言 | 顶栏语言图标（🌐），或系统设置 → 应用 → MosaicEarth Capture → 语言 |

## 支持格式

| 类型 | 格式 |
| :--- | :--- |
| 输入照片／视频 | JPEG、PNG、HEIC、MP4、MOV（含 EXIF GPS） |
| 点云 | `.ply` |
| 高斯泼溅 | `.ply`、`.splat`、`.spz` |
| 三维网格 | `.glb`（带纹理） |
| 地理栅格 | `.tif`（GeoTIFF 正射影像、数字表面模型） |
| 导出／交换 | ODM `geo.txt`、COLMAP 数据集（`cameras.txt`、`images.txt`、`points3D.txt`、去畸变图像） |

## 隐私

- **默认离线**：本地采集、本地重建与本地 3D 查看完全离线运行，不需要登录。
- **云端同步显式且私密**：除非你主动分享或发布，上传内容只保存在你的私有 MyEarth 工作区。
- 应用仅在你主动触发时使用网络：MyEarth 上传、MosaicEarth Cloud 处理、NTRIP 连接与在线地图链接。
- 详情见 [SECURITY.md](SECURITY.md)。

## 从源码构建

需要 JDK 17、Android SDK 35、Android NDK `27.2.12479018` 与 CMake `3.22.1`（完整说明见 [BUILD.md](BUILD.md)）：

```bash
./tools/fetch_brush_experimental.sh third_party/brush/brush-aar-release.aar
./gradlew testDebugUnitTest lintDebug assembleDebug \
  -PcaptureBrushAar=third_party/brush/brush-aar-release.aar
```

不启用 Brush 的构建（无 Vulkan 高斯泼溅训练，`minSdk 27`）：

```bash
./gradlew assembleDebug
```

<details>
<summary><b>代码是如何组织的</b></summary>

| 目录 | 内容 |
| :--- | :--- |
| `app/src/main/java/.../capture` | 相机采集与重叠率分析 |
| `app/src/main/java/.../photogrammetry` | 本地 SfM / 密集匹配管线入口与任务管理 |
| `app/src/main/java/.../local_training` | 本机处理面板、任务队列与 Brush 训练服务 |
| `app/src/main/java/.../cloud_processing` | MosaicEarth Cloud API、任务轮询与上传 |
| `app/src/main/java/.../rtk` | GNSS/RTK 传输、NTRIP 客户端、杆臂标定与元数据写入 |
| `app/src/main/java/.../viewer` | 3D / GeoTIFF 查看器宿主与模型文件校验 |
| `app/src/main/java/.../i18n` | 语言解析、切换上下文与状态文案映射 |
| `app/src/main/java/.../quality` | 模糊度评分与素材检查 |
| `app/src/main/cpp/core` | C++17 核心：SfM、密集匹配、网格与纹理、地理导出、Splat 写出 |
| `app/src/main/cpp/` | NDK 桥接与 CMake 配置 |
| `viewer-web` | WebGL 查看器（three.js / gaussian-splats-3d）与 i18n |
| `tools` | i18n 检查与生成、主机端 SfM 冒烟测试、查看器离线测试 |
| `docs` | 架构、设备兼容性、用户手册与升级记录 |

</details>

## 文档

- [从源码构建](BUILD.md)
- [用户手册（中文）](docs/USER_GUIDE.zh-CN.md) · [User Guide](docs/USER_GUIDE.md)
- [架构](docs/ARCHITECTURE.md)
- [设备兼容性](docs/DEVICE_COMPATIBILITY.md)
- [高斯泼溅评审与升级方向](docs/GAUSSIAN_SPLATTING_REVIEW.zh-CN.md)
- [0.4.6 管线升级说明](docs/PIPELINE_UPGRADE_0.4.6.zh-CN.md)
- [0.5.1 代码深检与已知限制](docs/CODE_AUDIT_0.5.1.zh-CN.md)
- [0.4.8 代码深检与已知限制](docs/CODE_AUDIT_0.4.8.zh-CN.md)
- [高斯泼溅后端与手机深度/激光雷达适配评估](docs/GAUSSIAN_BACKENDS_AND_DEPTH_SENSORS.zh-CN.md)
- [Cloud Connector OpenAPI 契约](contracts/capture-v1.openapi.yaml)
- [更新日志](RELEASE_NOTES.md)
- [参与贡献](CONTRIBUTING.md) · [安全](SECURITY.md) · [第三方许可](THIRD_PARTY_LICENSES.md)

## 参与贡献

- 🐛 **发现问题？** 请提出 [Issue](https://github.com/nsicart/MosaicEarth-Capture-Android/issues)，附上复现步骤、应用版本与设备型号。
- 🔧 **提交代码？** Fork 仓库、创建分支并提交 Pull Request。新增界面文案需同时补齐所有语言（`python3 tools/check_i18n.py` 会检查）。
- 💬 **翻译改进？** 修改 `app/src/main/res/values-<语言>/strings.xml` 或 `viewer-web/i18n.js`，运行检查脚本即可。
- 📖 **文档**：更新 `README.md` 时请同步 `README.zh-CN.md`。

## 许可证

MosaicEarth Capture for Android 是自由开源软件，采用 **GNU Affero 通用公共许可证 v3.0 或更新版本（`AGPL-3.0-or-later`）** 发布；详见 [LICENSE](LICENSE) 与 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)。
