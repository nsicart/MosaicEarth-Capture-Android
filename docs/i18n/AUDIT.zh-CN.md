# 修改前的本地化审计

2027-01-02 UTC。从 GitHub 完整克隆 nsicart/MosaicEarth-Capture-Android，HEAD 124460423fb269285c71f5323855e849b43632fe，v0.4.2，无 Git 子模块。清单 audit.tsv 保留原版文件和行号。Kotlin 路径以 app/src/main/java/app/mosaicearth/capture 为根，@1 起表示插值。清单为全量候选，含机器字符串。生成包不重复计数。

|检查区域|发现及处理范围|
|---|---|
|35 个生产 Kotlin 文件、7 个单测文件|生产代码有 1,920 处字符串字面量（含嵌套表达式），界面主体为加泰罗尼亚语并混有英语。测试夹具保持协议内容。|
|AndroidManifest、4 个 res XML|无 strings.xml，无语言选择器，无多语言资源。应用名写死，主题、图标、分享路径和提取规则没有 UI 文案。前台服务用途声明是平台说明。|
|MainActivity、MosaicTheme、Projects|导航、项目类型、增删、位置、账户、导入、导出、同步、提示条、空态、无障碍标签、数量。|
|CameraCapture、ReviewCaptures、CaptureStorage|权限、连拍、重叠率、RTK、视频、对焦、镜头、帧提取、质量筛选、ODM、存储错误。OverlapAnalyzer 算法无文案。|
|LocalTrainingPanel、LocalRuns、BrushTrainingService、PhotogrammetryModels/Service|CPU/RAM/存储、Vulkan 可用性、点云、网格模型、标定、训练参数、进度、通知及结果名。活跃状态依赖旧字符串，不能直接翻译判断值。Brush 单独运行在 :brush 进程。未发现独立的球谐函数参数界面。|
|9 个 C++、2 个头文件|SfM、MVS、DSM、纹理、COLMAP、GeoTIFF 的回调及失败信息混用两种语言。在 JNI 的展示端翻译。保留计算、日志、JSON、PLY、TIFF、GLB 格式。|
|CloudPanel、CloudWorker、CloudApi、CloudJobs|预设、费用确认、上传、重试、HTTP 错误和前台通知。保留 Room 状态、服务器字段、用户提供的名字、金额及原始协议值。|
|RTK 目录|连接/定位枚举、蓝牙、USB、TCP、模拟位置、NTRIP、挂载点、杆臂配置、权限和异常。保留 NMEA、RTCM、EXIF、XMP、CSV 及坐标系标识。|
|ModelFiles、ModelViewer、index.html、viewer-web/viewer.js|模型验证、WebView 错误、标题、ARIA、按钮、加载、计数和 WebGL 失败。HTML lang=ca，JS 无语言桥接。再生成已提交的 bundle.js。|
|第三方|已按上游校验并检查可选 Brush AAR，含 classes.jar 和 arm64 的 libbrush_aar.so，无 res 文本。Vulkan 由 Brush 调用。OpenCV、Three.js、gaussian-splats-3d、系统选择器及远端服务内部文字不属于应用资源。SfM 是仓库自有源码。|
|帮助|docs/USER_GUIDE.md 是英文外部指南，应用没有内置帮助页。补充简中使用说明和术语表。|

## 计划与风险

英语为完整默认资源，简体中文使用 Android 资源限定符。保留系统语言选择，预留繁体中文。语言切换仅刷新界面和展示资源，保留相机、服务、任务标识和状态文件。通知须考虑跨进程。旧状态和用户数据不得改写。标准构建为 API 27+，Brush 为 API 31+，均仅 arm64-v8a。当前 Linux ARM64 主机的原 SDK 为 34 且含 x86-64 可执行文件，需验证 SDK 35、NDK r27c 和工具适配。发布签名须有正式密钥。真实硬件运行结果与静态、主机及模拟测试分别记录。
