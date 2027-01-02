# 高斯泼溅（3DGS）深度评估：路径、参数与升级方向

日期：2027-01-02 · 适用基线：v0.4.3（v0.4.2 之上）

范围：`app/src/main` 与 `viewer-web/` 中与三维高斯泼溅有关的全部路径——本地训练、无 Vulkan 回退、模型校验与存储、WebView 查看器；不含云端 COLMAP + OpenSplat 的服务器端实现（App 里只有下单入口）。

---

## 0. 结论

1. 现在走的是**两条本地路线 + 一个云端入口**：
   - **主路线（Vulkan）**：手机自研 SfM（C++17 + OpenCV）→ 无畸变 COLMAP 数据集（`colmap_undistorted/`）→ Brush 原生引擎（`libbrush_aar.so`，Vulkan 计算）训练 → `brush-result.ply` → 校验 → 入库 → WebView 查看器。
   - **回退路线（CPU）**：SfM + 稠密 MVS → 稀疏/稠密点 → C++ 直接写一组“surfel 高斯”（`gaussian_splat.ply`，只有颜色没有视角相关项）。
   - **云端入口**：云面板里的 `COLMAP + OpenSplat`（`cloud_gaussian`），只负责上传与排队，不是本地实现。
2. 本地质量上限**卡在训练配置与数据侧**，不在查看器：默认 1500 次迭代 / 960 px / 10 万高斯 / 球谐 1 阶。
3. 最严重的一处是**致密化排程与迭代预算错配**：Brush 的默认 `refineEvery=200`、`growthStopIter=15000` 是按 30000 次迭代设计的；App 只给 1500 次时，高斯一直分裂到最后一轮，**没有留给优化的阶段**。本次已在 v0.4.3 修正（见第 3 节）。
4. 其余按收益/成本排为 P1（球谐 2 阶、PSNR 质量指标、查看器 GPU 排序、压缩导出）与 P2（特征上限、稳定性、回退质量）。

---

## 1. 路径与数据流

| 阶段 | 代码位置 | 关键行为与参数 |
|---|---|---|
| 设置界面 | `app/src/main/java/app/mosaicearth/capture/local_training/LocalTrainingPanel.kt:69-72`、`:425-445` | `gsIterations=1500`（750/1500/3000）、`gsMaxSplats=100000`（50k/100k/200k）、`gsMaxRes=960`（720/960/1280）、`gsPreferVulkan=true`；至少 3 张照片 |
| 任务准备 | `local_training/LocalRuns.kt`（`prepare` / `prepareGeneratedDataset`） | ZIP ≤256 MiB、解压 ≤768 MiB、≤1024 条目、图片 2–250 张；`verifyBudget`：初始 内存≥1536 MiB / 存储≥512 MiB / 电量≥15% / 热状态<3 |
| 局部 SfM | `photogrammetry/PhotogrammetryService.kt:285-372` | `featureMaxSide=max(1024, maxResolution)`、`maxFeatures=4000`、`matchWindow=12`（航拍 16）；Brush 路线不跑稠密（`dense=false`） |
| 无畸变数据集 | `app/src/main/cpp/core/geomatics.cpp:771`（`writeUndistortedColmapDataset`）、`:848` | 写 COLMAP 文本格式（`cameras.txt` PINHOLE / `images.txt` / `points3D.txt`）、`images/frame_%04zu.jpg`；JPEG 质量 92；`maxImageSide = max(1024, maxResolution)` |
| GPU 训练 | `local_training/BrushTrainingService.kt:138-175`（`startBrush`）、`:79-135`（`train`） | 反射调 `com.splats.brush.BrushEngine`；前台服务 + 通知；2 s 轮询；总超时 45 分钟、心跳 180 s；仅一个进程锁 `filesDir/brush-process.lock` |
| 收尾入库 | 同上 `:105-136`、`:192-210` | `brush-result.ply` → `ModelFiles.verify(ply,"ply")` → 重命名进 storage → Room 插入 → `Process.killProcess` |
| 回退路线 | `geomatics.cpp:899`（`writeGaussianSplatPly`） | 稠密点均匀抽稀至 ≤350 000；kNN(k=5) 估算 σ；中位数截断 [0.30×, 2.2×]；漂浮点阈值 5×；每点 14 个 float（56 B） |
| 校验/限额 | `viewer/ModelFiles.kt:12-15`、`:72-100` | `MAX_BYTES=96 MiB`、`MAX_SPLATS=600000`、`MAX_POINTS=5000000`；高斯 PLY 必须含 `x y z opacity scale_0..2 rot_0..3 f_dc_0..2`、binary little-endian；`.splat` 长度 %32=0；`.spz` gzip 头 magic `NGSP` v2 |
| 查看器 | `viewer-web/viewer.js:753-830` | `@mkkellogg/gaussian-splats-3d 0.4.7`；支持 `ply/splat/spz`；`rotation=[-√.5,0,0,√.5]` 统一模型与查看器的朝向；相机框定用 Q15–Q85 核心区 |

---

## 2. 参数现状对照（App 值 vs Brush 默认）

| Brush 参数 | App 现值 | Brush 默认 | 说明 |
|---|---|---|---|
| `totalTrainIters` | 1500（300–6000） | 30000 | 手机预算，合理但偏低 |
| `refineEvery` | 1500/10→150（50–200）**本次新增** | 200 | 与迭代预算联动 |
| `growthStopIter` | 1500×60%=900 **本次新增** | 15000 | 停止分裂后留 40% 做优化 |
| `maxSplats` | 100000（10k–500k） | 10 000 000 | 上限受 `MAX_SPLATS=600k` 约束 |
| `maxResolution` | 960（480–1600） | 1920 | 训练分辨率 |
| `shDegree` | 1 | 3 | 球谐阶数，影响视角相关颜色 |
| `maxSceneBatchCacheSize` | 256MiB | 6GiB | 桌面默认，手机上刻意压低 |
| `exportEvery` | = 迭代数（只导出一次） | 5000 | 中断就没有成品 |
| `evalSplitEvery` / `evalEvery` | null / 1000 | null / 1000 | 没开评估；`onEvalResult` 也没接管 |
| `seed` | 42 | 42 | — |

---

## 3. 本次已落地（v0.4.3）

**P0：训练调度换算**（`local_training/BrushSchedule.kt`，接入 `BrushTrainingService.kt:154-161`）

- `growthStopIter = totalIterations × 60%`：300/750/1500/3000/6000 分别得到 180/450/900/1800/3600。
- `refineEvery = totalIterations / 10`，钳制到 50–200：300→50、750→75、1500→150、3000/6000→200。
- 反射调用包在 `runCatching` 里；若未来 AAR 缺少 setter，只记一条 `Log.w` 并退回 Brush 默认值。
- 单元测试 `app/src/test/java/app/mosaicearth/capture/BrushScheduleTest.kt`（4 条）。
- 全套单元测试 37/37 通过（原 33 + 新 4）。

---

## 4. 仍可升级的方向

### P1（下一步就做）

**P1-1 球谐 2 阶（视角相关高光）**
- 现状 `shDegree=1`，查看器 `sphericalHarmonicsDegree: 1`（`viewer.js:772`）。
- 提到 2 后每高斯多 15 个 float：SH1 约 92–104 B → SH2 约 152–164 B（+65%）。10 万高斯约 9–10 MB → 15–16 MB，可接受。
- **必须同时改查看器**：库内部按 `min(选项次数, 文件次数)` 处理（`gaussian-splats-3d.module.js:2814` 等），把选项提到 2 才能用上 2 阶数据；否则数据被截断渲染。
- **注意限额联动**：`MAX_SPLATS=600000` × SH2 约 87–94 MiB，已经贴着 `MAX_BYTES=96 MiB` 的天花板；再多个字段就会直接校验失败。届时建议把 `MAX_SPLATS` 降到 500k 或把 `MAX_BYTES` 提到 128 MiB（同时确认查看器/WebView 内存）。
- 建议做开关而不是默认全开：UI 增加「视角相关（SH2）」项，默认关、写入 `config.json`，`localRuns.prepare*` 透传。

**P1-2 客观质量指标（PSNR/SSIM）**
- Brush 有 `setEvalSplitEvery(Integer)`、`setEvalEvery(int)` 和回调 `onEvalResult(int, float, float)`；当前 Proxy 只处理 `onProgress` 与 `onTrainingComplete`（`BrushTrainingService.kt:166-172`）。
- **坑**：InvocationHandler 对未处理方法返回 `null`，在 `float` 返回类型上会触发拆箱 NPE 打死训练线程——开评估前必须先把 `onEvalResult` 分支补上，否则会崩。
- 两个 float 的语义（PSNR/SSIM 还是 loss）未从 AAR 反编译确认，需要一次真机实验标定后再展示。
- 收益：之后每改一个参数都有数字对比，不再靠肉眼。

**P1-3 查看器性能**
- 现状（`viewer.js:766-775`）：`gpuAcceleratedSort:false`、`enableSIMDInSort:false`、`integerBasedSort:false`、`renderMode:Always`、`progressiveLoad:false`。
- 10 万+ 高斯在 CPU 上逐帧排序 + 常驻 60 fps 渲染，是手机发热与掉电的大头。
- 建议：按能力探测开启 `gpuAcceleratedSort`（WebGL2 float 纹理）与 `enableSIMDInSort`（WASM SIMD 校验），能力不足回退到现状；`renderMode` 可试 `OnChange`（需实机确认排序触发与轴翻转换算仍正确）。
- 这一项**必须真机 A/B**，没有设备数据前不建议直接改默认值。

**P1-4 压缩导出（.splat / .spz）**
- 现状只导 `.ply`；查看器已支持 `splat` 与 `spz`（`viewer.js:63`、`ModelFiles.kt:42`）。
- `.splat` 每高斯固定 32 B：10 万高斯 3.2 MB，约为 SH1 PLY 的 1/3，加载更快、96 MiB 限额可容纳更多高斯；代价是丢掉球谐高阶项（视觉上接近 SH0）。
- `.spz` 保留 SH 且 gzip 压缩，但需要实现编码器（v2：位置 24 位定点、缩放 8 位对数、旋转 3×10 位、颜色 8 位、SH 量化）；工作量大但长期收益高。
- 可以先做 `.splat` 作为「轻量导出」，`.spz` 后置。

### P2

**P2-1 数据侧上限**
- `maxFeatures=4000`（每图）偏保守；照片类场景常用 8000–16000，注册率与稀疏初值会更好。提到 6000–8000 需实测耗时。
- 数据集图片 JPEG q92 可以到 95（体积代价小）。
- `MAX_SPLATS=600000` 与训练上限 500000 的关系目前够用，但一旦上 SH2 就要重算（见 P1-1）。

**P2-2 运行时稳定性**
- 总超时固定 45 分钟，与迭代数无关：6000 次迭代 + 1280 px 可能顶到上限。建议 `timeout = max(45 分钟, 迭代数 × 1.5 s)`。
- 中段 `verifyBudget(initial=false)` 要求可用内存≥256 MiB、热状态<3、电量≥10%；长训练到后半段（尤其热天）会被中途终止。建议把中段内存阈值降到 128 MiB 或只记录不中止，热状态≥3 时先降频提示。
- `finish()` 末尾 `Process.killProcess`：这是有意为之（释放 Brush 原生/GPU 状态、避免同进程二次初始化），但用户会看到训练完成瞬间 App 退出重启；更干净的做法是把 Brush 训练放进单独进程（manifest `android:process=":brush"`），主进程只收完成通知。
- 中断后无续训、无中间导出；`exportEvery=iterations` 意味着崩溃就没结果。可把 `exportEvery` 改成 `iterations/2`，至少留一次中间快照（Brush 会用 `exportName` 覆盖还是追加需实测）。

**P2-3 回退路线质量**
- `writeGaussianSplatPly` 生成的是各向同性 surfel：σ = 0.85×近邻平均距离（中位数截断）、固定不透明度 2.4、只有 `f_dc`（SH0）。
- 改进方向：用稠密点法线构协方差（沿切向拉长、法向压扁）→ 各向异性，边缘会锐利很多；不透明度按观测角度/深度自适应。
- 查看器对 SH0 文件是安全的（库取 min 次数），这一点已核实。

**P2-4 云端路线**
- App 只是下单入口（`cloud_processing/CloudPanel.kt` 的 `cloud_gaussian` 引擎过滤器）；本地已训练好的 `.ply` 若要上云二次精修，目前没有“把本地模型当输入继续训练”的通道，属于产品层缺口，不是代码缺陷。

---

## 5. 验证与限制

- 已验证：`./gradlew --offline :app:testDebugUnitTest`，37/37；`BrushSchedule` 4 条覆盖 300–6000 迭代边界；`BrushConfig` 的 `setGrowthStopIter` / `setRefineEvery` 已在 AAR 上通过 `javap` 确认签名存在。
- 未验证（需真机）：真实训练是否按新排程出更清晰的模型、SH2 与查看器联动、GPU 排序/`OnChange` 的兼容性、`exportEvery` 多次导出的文件命名行为——这些都不能在无设备的宿主上测出结论，本文按“待真机 A/B”标注，不当作已生效。
- 云端 COLMAP + OpenSplat 仅看了 App 侧入口，服务器实现不在本仓库。

## 6. 建议执行顺序

1. 真机跑一次 1500 迭代基线 vs v0.4.3（新排程），对比模型清晰度与完成时间。
2. 开 `onEvalResult` 分支 + `evalSplitEvery`，拿到 PSNR 曲线作为后续所有参数的裁判。
3. 做 SH2 开关（含 `MAX_BYTES`/`MAX_SPLATS` 联动 + 查看器传参）。
4. 查看器 GPU 排序/SIMD 的能力探测与真机 A/B。
5. `.splat` 轻量导出，再评估 `.spz`。

---

## 7. v0.4.4 已落地（2027-01-02）

| 项 | 改动 | 位置 |
|---|---|---|
| P1-1 球谐 2 阶 | 训练写 `shDegree=2`（`config.json` 的 `shDegree`，钳制 0–2，默认 2）；查看器 `sphericalHarmonicsDegree: 2` | `local_training/BrushTrainingService.kt`、`local_training/LocalRuns.kt`、`viewer-web/viewer.js` |
| P1-3 查看器性能 | `RenderMode.OnChange`（静止不画帧）；`integerBasedSort: true`；WASM SIMD 先经 `WebAssembly.validate()` 探针再启用；按 2.4 MP 像素预算自适应 DPR（0.6–2×），渲染器 / `SplatMesh` / 相机 aspect 同步；Three 回退渲染器同预算 | `viewer-web/viewer.js` |
| P2-2 超时 | 45 分钟固定上限改为 `max(45 min, iterations × 1.5 s)` | `local_training/BrushTrainingService.kt` |

仍未做（真机 A/B 后再说）：`onEvalResult` + PSNR/SSIM 评估、`gpuAcceleratedSort`、`.splat`/`.spz` 压缩导出、特征数上调、`exportEvery` 中间快照、训练进程拆分。
