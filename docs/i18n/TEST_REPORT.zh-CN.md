# 编译与测试报告（zh-CN 本地化）

日期：2027-01-02（Asia/Shanghai）。基线 `1244604`，工作区有本地化改动。

## 环境

- 主机：Android 手机上的 Ubuntu 24.04（proot 容器，arm64）
- JDK 17，Gradle Wrapper 8.10.2，AGP 8.7.3，Kotlin 2.0.21
- Android SDK：`platforms/android-35`，build-tools 34.0.0 / 35.0.0，NDK 27.2.12479018
- 本机 Brush AAR：`/root/workspace/mosaic-work/brush.aar`（构建时通过 `-PcaptureBrushAar=` 传入，`BRUSH_ENABLED=true`，`minSdk=31`）
- OpenCV 4.6.0（主机端冒烟测试用）

复现命令：

```bash
source /root/workspace/mosaic-work/env   # W, P
cd "$P"
./gradlew --console=plain -PcaptureBrushAar="$W/brush.aar" :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
python3 tools/check_i18n.py
python3 tools/test_viewer_i18n.py "$W/scene/output"
```

## 结果一览

| 项目 | 命令 | 结果 |
|---|---|---|
| 资源一致性 | `python3 tools/check_i18n.py` | 通过：en 645 strings + 3 plurals，zh-CN 645 strings + 3 plurals，647 处 `R.string`/`R.plurals` 引用全部有效，0 error 0 warning |
| JVM 单元测试 | `:app:testDebugUnitTest` | 通过：9 个测试类 33 个用例，0 失败 / 0 错误 / 0 跳过（含 2 个 Robolectric 运行时用例，SDK 32 与 34） |
| Android Lint | `:app:lintDebug` | 0 errors，28 warnings（无本地化相关 error；`abortOnError = true` 下通过） |
| Debug APK | `:app:assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk`，137 MB，minSdk 31，含 Brush |
| Release APK | `:app:assembleRelease` | 成功（6 分 51 秒）：`app/build/outputs/apk/release/app-release.apk`，122 MB |
| 主机端原生冒烟 | `g++ … tools/smoke_photogrammetry.cpp` + `$W/pipeline $W/scene` | 通过：9 张合成影像全部注册，36/36 对验证，稀疏 2732 点 / 稠密 77937 点 / 46612 三角面，正射 1012×1200，GSD 0.0234 m，平均重投影误差 0.066 px；输出 GLB、GeoTIFF（正射+DSM）、COLMAP 数据集、PLY 与高斯泼溅回退均生成 |
| Viewer 离线测试 | `python3 tools/test_viewer_i18n.py <输出目录>` | 16/16 通过：8 个合成文件 ×（英文、简体中文），含加载失败提示与运行时热切换语言 |

## 单元测试明细

| 类 | 用例数 |
|---|---|
| `LanguageTest` | 3 |
| `LanguageRuntimeTest` | 2 |
| `CaptureDimensionsTest` | 1 |
| `CloudApiTest` | 6 |
| `LocalArchiveTest` | 1 |
| `ModelFilesTest` | 5 |
| `OverlapAnalyzerTest` | 2 |
| `QualityTest` | 2 |
| `RtkUnitTest` | 11 |
| 合计 | 33（0 失败） |

`LanguageRuntimeTest` 在 Robolectric 中启动 `MainActivity`，验证：通过菜单切换语言后界面文案立即变更；Activity 重建后仍在运行的后台任务状态保留（测试内注册 Room 多实例失效服务的绑定桩）。

## Viewer 测试覆盖文件

`bad.xyz`（不支持格式）、`textured_mesh.glb`、`point_cloud.ply`、`orthophoto.tif`、`dsm.tif`、`gaussian_splat.ply`、`ring.splat`、`ring.spz`，各测英文与简体中文两种语言。

测试使用的 Chromium 启动参数为 `--use-gl=angle --use-angle=gl --ignore-gpu-blocklist`。本机使用 SwiftShader 时 Chromium 渲染进程崩溃，改用 ANGLE/GL 后通过；这是测试环境的图形后端选择，与产品代码无关。

## 设备验证状态（未完成）

真机安装与实机语言切换**尚未执行**，原因：

- 手机当前锁屏，手机操控（无障碍）未开启；
- `mcp__phone__android_shell` 返回 `disabled`（未开启 Shizuku/ADB）。

已确认手机上没有安装测试包 `app.mosaicearth.capture.brush`（仅存在原版 `app.mosaicearth.capture`）。已与用户约定的范围是：允许安装独立包名测试包并在应用内切换语言，系统设置保持不变。

解锁并开启手机操控后，安装与验证命令：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n app.mosaicearth.capture.brush/app.mosaicearth.capture.MainActivity
```

验证项：菜单切换 跟随系统 / English / 简体中文 立即生效；语言切换不清空运行中的任务；相机权限弹窗与连拍流程正常；查看器按当前语言显示；卸载测试包不影响原版。

## 未覆盖 / 限制

- 繁体中文（`zh-TW`）按要求仅预留：`locales_config.xml` 中注释掉，未提供 `values-zh-rTW` 资源；繁体系统语言回退到英文。
- Release APK 未提供正式签名密钥，按 `build.gradle.kts` 的回退逻辑使用 Android Debug 证书签名（`apksigner verify` 通过，证书 Subject：`CN=Android Debug`）。该包可安装测试，不用于正式发布。
- 未运行真机或模拟器上的 instrumentation / UI 测试；界面在真机上的排版与字体未实机核对。
- Lint 的 28 条 warning 均为既有或非阻断项（未见本地化相关 error）。
- `docs/USER_GUIDE.zh-CN.md` 为 `docs/USER_GUIDE.md` 的中文翻译，应用内没有内置帮助页。
