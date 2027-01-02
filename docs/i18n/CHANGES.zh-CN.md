# 修改文件清单（i18n）

基线：`1244604`（v0.4.2）。改动后 `git status` 共 31 个已跟踪文件被修改，另新增 10 项（目录计 1 项）。

## 新增

| 路径 | 说明 |
|---|---|
| `app/src/main/java/app/mosaicearth/capture/i18n/Language.kt` | 应用语言偏好（跟随系统 / English / 简体中文）的存储与 `Configuration` 应用；语言切换入口的状态 |
| `app/src/main/java/app/mosaicearth/capture/i18n/Report.kt` | 把存储层/JNI 的源语言状态串映射到 `R.string` 资源；只改展示，不改写入磁盘的原始值 |
| `app/src/main/res/values/strings.xml` | 英文字符串资源（645 条 string + 3 条 plurals） |
| `app/src/main/res/values-zh-rCN/strings.xml` | 简体中文字符串资源（645 条 string + 3 条 plurals） |
| `app/src/main/res/xml/locales_config.xml` | 声明 `en`、`zh-CN`；`zh-TW` 留作注释待后续启用 |
| `app/src/test/java/app/mosaicearth/capture/LanguageTest.kt` | 语言解析、资源回退与格式参数的单元测试 |
| `app/src/test/java/app/mosaicearth/capture/LanguageRuntimeTest.kt` | Robolectric 运行时测试：切换语言后界面刷新、Activity 重建时保留后台任务 |
| `viewer-web/i18n.js` | Viewer 自带的中英文字典（离线可用）与格式化函数 |
| `tools/test_viewer_i18n.py` | 用 Chromium 驱动离线 Viewer，检查 8 种文件的中英显示与热切换 |
| `tools/smoke_photogrammetry.cpp` | 主机端合成影像冒烟测试：验证本地摄影测量流水线从 SfM 到 GLB/GeoTIFF/PLY 输出不受本地化改动影响 |
| `tools/check_i18n.py` | 资源一致性检查：中英键对齐、占位符一致、`R.string`/`R.plurals` 引用有效 |
| `docs/i18n/` | 本地化审计、术语表、本清单、编译与测试报告 |
| `docs/USER_GUIDE.zh-CN.md` | 中文帮助文档 |

## 修改

### 构建与清单

| 文件 | 改动 |
|---|---|
| `app/build.gradle.kts` | 关闭语言资源拆分（避免按语言切 APK 造成系统语言与资源不一致）；其余构建逻辑不变 |
| `app/src/main/AndroidManifest.xml` | 接入 `locales_config`（Android 13+ 系统语言页）与语言切换入口配置 |

### 界面与流程（Compose / Activity）

| 文件 | 改动 |
|---|---|
| `MainActivity.kt` | 按语言偏好构造 `Configuration`；提供应用内语言切换入口；导航与状态文案改为资源 |
| `capture/CameraCapture.kt` | 连拍界面、重叠率提示、快门与权限提示改为资源 |
| `quality/ReviewCaptures.kt` | 检查页评分、筛选与帧提取文案改为资源 |
| `cloud_processing/CloudPanel.kt` | 云端处理面板全部可见文案改为资源 |
| `cloud_processing/CloudApi.kt` / `CloudJobs.kt` / `CloudWorker.kt` | 错误与进度文案改为资源；网络字段、接口路径、状态值不变 |
| `local_training/LocalTrainingPanel.kt` | 本机训练面板改为资源；参数与默认值不变 |
| `local_training/LocalRuns.kt` / `BrushTrainingService.kt` | 训练状态与通知文案改为资源；`status.json` 的键与值不变 |
| `photogrammetry/PhotogrammetryModels.kt` / `PhotogrammetryService.kt` | 重建进度与错误文案改为资源；算法参数、导出格式不变 |
| `projects/Projects.kt` / `CaptureStorage.kt` | 项目页文案、日期与数量格式按语言显示；目录结构与文件名不变 |
| `rtk/RtkConfigDialog.kt` / `RtkManager.kt` / `RtkModels.kt` | RTK 配置界面、状态与错误改为资源；协议字段、串口/BLE 参数不变 |
| `rtk/BleRtkTransport.kt` / `UsbSerialRtkTransport.kt` / `MockLocationRtkTransport.kt` / `NtripClient.kt` | 连接状态与错误改为资源；协议行为不变 |
| `rtk/RtkMetadataWriter.kt` / `OdmDatasetExporter.kt` | 导出提示改为资源；写入文件的 XMP/EXIF 字段不变 |
| `ui/MosaicTheme.kt` | 主题与文字样式接入资源；颜色与排版常量不变 |
| `viewer/ModelFiles.kt` | 模型列表文案、文件大小与坐标格式改为资源 |
| `viewer/ModelViewer.kt` | 向 WebView 的本地 Viewer 传入当前语言（`?lang=`）；语言变化时更新，不重建 WebView，保留 WebGL 状态 |

### Viewer 资源

| 文件 | 改动 |
|---|---|
| `viewer-web/viewer.js` | 引入 `i18n.js`，初始化时读取 `?lang=` 或浏览器语言；按钮、状态、错误提示走 `translate()` |
| `viewer-web/i18n.js`（新） | 中英文字典 |
| `app/src/main/assets/viewer/bundle.js` | 重新打包的 Viewer 产物（与源码一致） |
| `app/src/main/assets/viewer/index.html` | 加载新 bundle 与 `lang` 属性 |

### 文档与工具

| 文件 | 改动 |
|---|---|
| `docs/i18n/AUDIT.zh-CN.md` / `audit.tsv` | 审计结果与逐条字符串来源 |
| `docs/i18n/GLOSSARY.zh-CN.md` | 术语表 |
| `docs/i18n/CHANGES.zh-CN.md` | 本清单 |
| `docs/i18n/TEST_REPORT.zh-CN.md` | 编译与测试报告 |
| `tools/smoke_photogrammetry.cpp` / `tools/test_viewer_i18n.py` / `tools/check_i18n.py` | 见新增 |

## 明确没改的东西

- 相机采集管线、权限请求流程、拍照/连拍时序。
- 本机重建算法与参数（SfM、密集匹配、网格化、正射、GSD、高斯泼溅回退）。
- Brush 训练接口、`status.json` 结构、JNI 事件名称。
- 模型与导出文件格式：`.ply`、`.splat`、`.spz`、`.glb`、`.tif`、COLMAP 数据集、XMP/EXIF 字段。
- RTK/NTRIP/BLE/USB 协议报文与参数。
- 云端 API 路径、请求体字段与错误码。
- 数据存储布局与项目目录结构。
