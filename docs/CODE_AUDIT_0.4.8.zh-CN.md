# 代码深检记录（v0.4.8）

范围：`app/src/main/java`（Kotlin / Compose）、`app/src/main/cpp/core`（SfM / 稠密 / 网格 / 3DGS）、
`viewer-web`（three.js + gaussian-splats-3d）、`tools`（i18n 与构建辅助脚本）。

方法：逐文件通读关键路径 + 全局模式扫描（`!!`、`runBlocking`、`GlobalScope`、`catch (Exception)`、
`TODO/FIXME`、`Log.*`、硬编码文本）+ manifest / APK 产物核对。

## 一、本轮修掉的问题

| # | 位置 | 问题 | 处理 |
|---|------|------|------|
| 1 | `app/src/main/cpp/core/meshing.cpp` `occludedInCamera` | 纹理遮挡剔除最初只看 3×3 深度缓冲的最小值，单个稠密点噪声 / 前景细边就会把整格判成遮挡，纹理出现小孔 | 改为 3×3 内至少 2 格都满足 `depth < z * 0.86` 才判遮挡 |
| 2 | `app/src/main/java/app/mosaicearth/capture/viewer/SplatConverter.kt` `num()` | 只处理 `float` / `double`，遇到 `uchar`/`int` 等 PLY 属性类型会抛异常并被 `convert()` 吞掉，整次转换失败 | 补齐 char/uchar/short/ushort/int/uint 的读取与越界保护；新增 `SplatConverterTest`（3 条） |
| 3 | `app/src/main/java/app/mosaicearth/capture/i18n/Language.kt` `ProvideLanguage` | 阿拉伯语等 RTL 语言没有切布局方向（`LocalLayoutDirection` 在根组合就已固定），界面仍按 LTR 排列 | 按当前 `Configuration.layoutDirection` 提供 `LayoutDirection.Rtl/Ltr` |
| 4 | `app/src/main/java/app/mosaicearth/capture/ui/MosaicTheme.kt` 顶栏（v0.4.5） | 360 dp 屏上品牌名被裁成 `MosaicEar`，账号胶囊挤压标题 | `BoxWithConstraints` 响应式：窄屏省略号 + 去 CAPTURE 徽标 + 账号缩成 34 dp 图标 |
| 5 | `MainActivity.kt` 模型页导入按钮（v0.4.5） | 固定 44 dp 高度，两行文字第二行被裁 | 改为 `heightIn(min=48.dp)` + 标题/副标题 Column |
| 6 | `app/build.gradle.kts` OpenCV（v0.4.5） | `libopencv_java4.so` 的 LOAD p_align 为 0x1000，Android 15+ 16 KB 页设备加载失败 | 升级 OpenCV 4.12.0（p_align=0x4000） |
| 7 | `geomatics.cpp`/`sfm.cpp`（v0.4.7） | 只有 14 个 float 的 PLY（无 SH 高阶项），WebGL 端 SH 着色退化为常数 | 增加 `.splat` 32 字节导出（与 PLY 同源同帧），Brush 结果由 `SplatConverter` 转换 |

## 二、扫描结果（无问题 / 可接受）

- `!!`：3 处，均有前置分支保证非空（`RtkConfigDialog.kt:678` 在 `mountpointsError != null` 分支内；
  `RtkManager.kt:703/706` 的 `getString(default)` 默认值非空）。
- `runBlocking`：1 处，`BleRtkTransport.kt:393`（1.2 s 超时等 GATT 写回调）。调用来自 BLE 回调线程而非主线程，
  不会 ANR；但单块写入最长阻塞 1.2 s，见遗留项。
- `GlobalScope`：0 处；协程作用域集中在 `BleRtkTransport`（`SupervisorJob + Dispatchers.IO`）与 Service 内。
- `TODO/FIXME`：0 处；`print` / `Log.d`：0 处；仅 `ModelViewer.kt:214` 有 WebView `Log.e`（诊断日志，保留）。
- `catch (Exception)`：4 处，均作为 UI/网络边界兜底并把 `Report` 错误回传（`NtripClient.kt:334`、
  `RtkConfigDialog.kt:658`、`RtkManager.kt:226`、`Language.kt:104`）。
- Manifest：`allowBackup=false`、`usesCleartextTraffic=false`、`exported` 仅 `MainActivity` 与
  WorkManager 的 `SystemJobService`（带 `BIND_JOB_SERVICE` 权限）；`BrushTrainingService` 在 `:brush`
  独立进程（`Process.killProcess` 只杀该进程）。
- ZIP 输入校验（`LocalRuns.validateArchive`）：拒绝绝对路径 / `..` / 反斜杠，条目 ≤1024，解压总量 ≤768 MiB，
  必须含 COLMAP 或 `transforms*.json` 且图片 2–250 张。
- 语言：`Language.resolve()` 覆盖 zh-Hant / zh-TW / zh-HK / zh-MO 及 16 种新语言，未知语言回退英文；
  `locales_config.xml` 注册 18 个 locale；资源键与占位符由 `tools/check_i18n.py` 校验。
- 资源：`values-zh-rTW` 等 16 个新语言目录由 `tools/gen_translations.py` 生成（首轮机器翻译，
  发布前建议母语审校，见 `docs/i18n/`）。

## 三、仍未解决 / 已知限制

| 优先级 | 项 | 说明 |
|--------|----|------|
| P1 | 动态 / 反光场景 | 没有动态物体掩膜，人走动的照片会在网格 / 3DGS 里留下鬼影 |
| P1 | 纹理遮挡剔除为启发式 | 1/8 分辨率深度缓冲 + 14% 余量，不是逐 texel z-buffer；极近前景边缘仍可能漏剔 |
| P1 | Brush 训练中断不可恢复 | 进程被杀后只能重跑；没有中间 checkpoint 加载 |
| P1 | 低端 GPU 的 3DGS 回退 | WebView 无 WebGL2 / 上下文丢失时回退到点云着色器，无法显示真正的椭球泼溅 |
| P2 | 物体网格体素自适应 | `voxel` 尺寸由场景包围盒均匀推导，细长物体或大场景的分辨率分配不均 |
| P2 | 长文本语言 | 德语、波兰语等长文案在 360 dp 屏的按钮里可能被省略号截断（已加 `maxLines=1`） |
| P2 | `BleRtkTransport.writeBleBytes` | 每 20–244 字节块同步等 1.2 s，连续写入慢；可改为回调驱动流水线 |
| P2 | Release 签名 | 当前 release 构建使用 Android Debug 证书，正式发布需自有 keystore |
| P3 | 机器翻译审校 | 16 种新语言为首轮机器翻译，建议各语言母语者校对一遍术语（`docs/i18n/GLOSSARY.zh-CN.md` 可作术语基准） |
| P3 | 复数形式 | ru / pl / ar 等语言的 `plurals` 只写了 `other`，Android 会回退到 `other`，能显示但语法不地道（如「1 файлов」） |

## 四、验证

- `./gradlew --no-daemon testDebugUnitTest`：全部单测通过（含新增的 `SplatConverterTest` 3 条）。
- `python3 tools/check_i18n.py`：18 个语言目录键集合 / 占位符 / 引用全部一致。
- `./gradlew --no-daemon lintDebug`：0 error（warning 记录在 `app/build/reports/lint-results-debug.txt`）。
