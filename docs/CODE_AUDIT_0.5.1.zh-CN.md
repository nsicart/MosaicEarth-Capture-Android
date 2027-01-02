# 代码深检记录（v0.5.1）

范围：`app/src/main/java`（Kotlin / Compose）、`app/src/main/cpp/core`（SfM / 稠密 / 网格 / 3DGS / JNI）、
`viewer-web`（three.js + gaussian-splats-3d）、`tools`（i18n 与构建辅助脚本）。

方法：在 v0.5.0 全量通读（Kotlin 15,479 行 / C++ 4,584 行）基础上，对本轮涉及的 8 个文件做逐行复核，
并用 grep 交叉核对 C++ 进度字符串与 `Report` 枚举、`viewer-web/i18n.js` 语言表、`brush.aar` 反射面。

## 一、本轮修掉的问题

| # | 位置 | 问题 | 处理 |
|---|------|------|------|
| 1 | `app/src/main/cpp/core/dense.cpp:191-196` | 参考帧抽样 `(k * maxRefs) / n != ((k - 1) * maxRefs) / n` 在 `k == 0` 时 `(-maxRefs)/n` 向零截断为 0，与 `k=0` 项相等，**第 0 个注册帧永远被跳过**（N=100, M=48 实测只选 47 帧，且从第 3 帧才开始） | 条件加 `k == 0 \|\|`，参考帧数量回到 `maxRefs` |
| 2 | `app/src/main/cpp/core/sfm.cpp:824-831, 887` | `useVulkanBrush=true` 但 `writeUndistortedColmapDataset` 返回 false（注册 < 2 或写盘失败）时，`dense=false` 且 `exportGaussianSplatFallback=false`，`workingPoints` 为空 → Java 侧直接 `GS_FAILED`，无任何兜底 | 新增 `gaussianFallback = exportGaussianSplatFallback \|\| (exportUndistortedColmap && !hasColmapDataset)`，同时参与 `needDense` 与第 8 步写出条件：COLMAP 数据集失败时自动改走稠密点云 surfel 兜底 |
| 3 | `app/src/main/java/app/mosaicearth/capture/viewer/SplatConverter.kt` | `exp(scale_0..2)` 直接写 float，Brush 导出的 log-scale 偏大时溢出成 `Infinity`；`opacity` 非有限值时 `sigmoid` 产出 NaN，32 字节 record 被污染 | 新增 `scale()`（`exp` 后判 `isFinite`，`coerceIn(0f, 1e6f)`，非有限→0）与 `finite()`；x/y/z 走 `finite()`；opacity 非有限时 alpha 取 0。新增单测 `clampsNonFiniteScaleAndOpacity` |
| 4 | `app/src/main/java/app/mosaicearth/capture/viewer/ModelViewer.kt:336-338` | `applyLanguage` 只把 `zh-CN` 之外全部降级为 `en`，`viewer-web/i18n.js` 已支持的 16 种语言（ja/ko/es/fr/de/pt-BR/ru/ar/hi/id/vi/tr/it/th/pl/zh-TW）在 WebView 里全部显示英文 | 改为传完整 locale tag（去引号/反斜杠），由 `viewerLanguage()` 统一归一（zh-Hant/zh-TW/zh-HK/zh-MO→zh-TW，pt-PT→pt-BR，未知→en） |
| 5 | `app/src/main/java/app/mosaicearth/capture/depth/DepthProbe.kt:117-230` | `capture()` 的 `opened` / `configured` / `firstImage` 三次 `await(timeoutMs)` 各 8 s，最坏累计 24 s，且每次都从当前时刻重新计时 | 改为单一 `deadline = now + timeoutMs` + `remaining()`，三次等待共享同一预算 |
| 6 | `app/src/main/java/app/mosaicearth/capture/local_training/BrushTrainingService.kt:238-244` | `onEvalResult` 在 JNI 回调线程里直接 `runs.saveEval(...)`，写盘异常（磁盘满、目录被删）会抛进 JNI → 可能直接崩 native 训练线程 | 包一层 `runCatching` |
| 7 | `app/src/main/java/app/mosaicearth/capture/local_training/BrushTrainingService.kt:146-194` | `saving.compareAndSet(false, true)` 守卫一旦置 true 永不回置：`saveResult` 失败后（例如 `ModelFiles.verify` 抛错），后续取消/超时路径再调 `saveResult` 直接返回 false，最新快照丢失 | 拆出 `saveSnapshot()`；`saveResult` 用 `runCatching{...}.getOrDefault(false)`，失败时 `saving.set(false)` 允许重试 |
| 8 | `app/src/main/java/app/mosaicearth/capture/local_training/BrushTrainingService.kt:196-252` | `setShDegree` / `setMaxSceneBatchCacheSize` / `setExportEvery` / `setExportPath` / `setExportName` 不在 `runCatching` 内，AAR 版本缺任一方法就抛 `NoSuchMethodException`，整次训练失败 | 两组分别包 `runCatching` 并 `Log.w` 降级（shDegree / batch cache 用默认值；导出设置缺失退化为单次最终导出） |
| 9 | `app/src/main/java/app/mosaicearth/capture/photogrammetry/PhotogrammetryService.kt:509-518` | `zipDirectory` 无大小上限，COLMAP 数据集（最多 48 张 × 高分辨率 JPEG + 点云）可能写出超过 `LocalRuns` 256 MiB 预算的 zip，到 `prepareGeneratedDataset` 才被 `validateArchive` 拒绝，白跑整轮 | 流式分块复制并累计字节，超过 256 MiB 抛 `Report.ZIP_SIZE` |

## 二、复核后确认无问题 / 可接受

- `Report` 枚举与 C++ 进度字符串：`grep` 出 22 条 C++ 进度串，全部能在 `Report.kt` 的 `NATIVE_*` wire 找到对应（含
  `Dense matching` / `Generating DSM elevation model` / `Projecting true orthophoto` / `GeoTIFF products complete` /
  `Preparing calibrated COLMAP dataset` / `Triangulating 2.5D terrain mesh` / `Baking multi-view UV texture atlas` /
  `Extracting 3D surface mesh` / `Baking 360° camera texture atlas` / `Completat`）；未发现漏映射的进度串。
- `SplatConverter` 的 PLY 头解析：`readHeader` 上限 1 MiB、要求 `binary_little_endian 1.0`、14 个高斯属性齐全；
  失败删半成品文件并返回 null（调用方已判空）。
- `LocalRuns.validateArchive`：路径穿越 / 反斜杠 / 条目数 1024 / 解压总量 768 MiB / 图片 2–250 张，均已校验。
- `DepthProbe` 的 `readDepth`：`rowStride` 读取 16 bit LE，越界由 listener `try/catch` 兜住。
- `BrushSchedule.exportEvery`：`total % 3..6 == 0` 且商 ≥ 100 时取第一个可整除因子，否则返回 `total`（单次最终导出），
  与 `latestSnapshot()` 的 `brush-(\d+)\.ply` 正则 + `lastModified` 兜底一致。
- `LocalRuns.update/saveEval`：`AtomicFile.startWrite/finishWrite/failWrite` 成对出现，异常路径正确回滚。
- `PhotogrammetryService` 取消语义：`cancelled` 标志在 `NativePhotogrammetry.ProgressListener` 里返回 false 终止 C++ 侧；
  `finally` 删 `workDir`、清 active、`stopForeground`、`stopSelf` 顺序正确。
- Manifest / 权限 / `usesCleartextTraffic=false` / `allowBackup=false`：与 v0.4.8 审计结论一致，未回退。

## 三、仍未解决 / 已知限制（v0.5.1 之后）

| 优先级 | 项 | 说明 |
|--------|----|------|
| P1 | 动态 / 反光场景 | 仍没有动态物体掩膜，人走动的照片会在网格 / 3DGS 里留下鬼影（高光掩膜只处理过曝像素） |
| P1 | 纹理遮挡剔除为启发式 | 1/8 分辨率深度缓冲（48–160 格）+ 3×3 邻域 + 14% 余量，不是逐 texel z-buffer；点云稀疏处判定会失效 |
| P1 | Brush 训练中断不可恢复 | 有中途 checkpoint（`brush-<iter>.ply`）可保存为模型，但不能从 checkpoint 续训（Brush 无 resume 接口） |
| P1 | 低端 GPU 的 3DGS 回退 | WebView 无 WebGL2 / 上下文丢失时回退到点云着色器，无法显示真正的椭球泼溅 |
| P2 | 深度探针只做统计 | `DepthProbe.capture` 拿到 DEPTH16 帧后只算 validRatio/min/max/median，未落盘、未参与 SfM 初始化或尺度估计 |
| P2 | 稠密体素不随后续深度自适应 | `voxel = 1.5 * medianZ / fx` 只在第一张深度图确定，近景 + 远景混拍时分辨率分配不均 |
| P2 | `prepareCameraInputs` 默认宽高 | DB 里缺 `width`/`height` 时回退 1920×1080，横竖混拍会按错误宽高比算焦距 |
| P2 | `.splat` 不保留 SH 高阶项 | `.splat` 格式本身只存 DC，PLY 保留完整；WebGL 端 SH 着色在 `.splat` 上是常数色 |
| P2 | `SplatConverter` 纯 Java 逐行转换 | 350k 行 × ~152 B 逐行 `readFully`，中端机约数秒；可改 `FileChannel` + 批量缓冲或下沉到 C++ |
| P2 | `BleRtkTransport.writeBleBytes` | 每 20–244 字节块同步等 1.2 s，连续写入慢；可改为回调驱动流水线 |
| P2 | Release 签名 | 当前 release 构建使用 Android Debug 证书，正式发布需自有 keystore |
| P3 | 机器翻译审校 | 16 种新语言为首轮机器翻译，建议母语者校对术语（`docs/i18n/GLOSSARY.zh-CN.md`） |
| P3 | 复数形式 | ru / pl / ar 的 `plurals` 只写了 `other`，Android 会回退到 `other`，能显示但不地道 |

## 四、验证

- `python3 tools/check_i18n.py`：18 个语言目录、680 strings + 3 plurals、references 682、errors 0、warnings 0。
- `./gradlew --no-daemon testDebugUnitTest`：46 个单测全部通过（`SplatConverterTest` 新增 1 条，共 4 条）。
- `./gradlew --no-daemon assembleDebug assembleRelease -PcaptureBrushAar=brush.aar`：BUILD SUCCESSFUL，
  release APK `app.mosaicearth.capture` versionCode 15 / versionName 0.5.1 / minSdk 31 / targetSdk 35，
  `apksigner verify` 通过（Android Debug 证书 `bb728ca2…f195`），`libmosaicearth_photogrammetry.so` 364,608 B。
