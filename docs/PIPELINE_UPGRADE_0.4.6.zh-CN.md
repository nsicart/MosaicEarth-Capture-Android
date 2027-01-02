# 识别 / 建模 / 纹理 / 高斯泼溅 — v0.4.6 升级与缺口清单

本文记录 v0.4.6 实际落地的代码改动，以及识别（SfM）、稠密、网格纹理、3DGS 仍然存在的
问题和缺失场景。代码位置均在 `app/src/main/cpp/core/` 下。

## 一、本次实现（v0.4.6）

### 1. 无序照片的外观检索配对（features.cpp / sfm.cpp）

- `Image` 新增 `thumb` 字段：8×8 灰度缩略图，减去均值并除以标准差（z-score），64 个 float。
- `candidatePairs()` 在原有时间窗、GPS 邻域、稀疏长程对之外，新增外观检索：
  对每张图按相关系数取最相似的前 4 张（阈值 0.80），并加入候选像对。
- 解决的缺失场景：没有 EXIF GPS 的乱序 / 混拍照片、回到起点的闭环拍摄。
  以前 n > 24 时只靠时间窗和 GPS，乱序图基本配不上。
- 代价：n² × 64 次乘加，1000 张约 6400 万次浮点运算，相对匹配耗时可以忽略。

### 2. 低对比度帧的 CLAHE 预处理（features.cpp）

- 缩放后的灰度图全局标准差 < 35/255 时，先做 CLAHE（clipLimit 2.0，8×8 网格）再 SIFT；
  正常曝光照片（标准差 ≥ 35）走原路径，结果与旧版完全一致。
- 解决的场景：阴天、室内、黄昏、手机暗光拍摄导致的特征点稀疏。

### 3. 纹理清晰度（meshing.cpp）

- `MeshCam` 新增 `sharpness`：Laplacian 方差（最长边缩到 512 的灰度图标定），
  加载完后按中位数归一化并 clamp 到 0.35–3.0。
- `sampleBestCamerasBgr()` 的视点权重乘上 `sharpness`，运动模糊 / 失焦帧在混合中权重下降。
- UV 图集 JPEG 质量 90 → 95，降低块效应。

### 4. 版本

- `versionCode 10` / `versionName "0.4.6"`。

## 二、识别（SfM）剩余问题

- **初始化依赖平移视差**：纯旋转（原地转圈）或视差过小会失败，提示
  `no initial pair with enough parallax`。可做：纯旋转检测 + 引导补拍 / 提示。
- **特征预算**：BALANCED 为 4000/图。低纹理大场景可再升到 6000–8000，
  但内存与耗时线性上升，需配合降采样策略。
- **反光 / 水面 / 动态物体**：没有语义掩膜，这些区域的特征照样参与匹配和稠密重建。
  可做：按 BA 残差 + 多视一致性生成动态掩膜。
- **大场景（>500 图）**：GPS 邻域 top-8、稀疏网格对、外观检索的 O(n²) 会明显变慢。
- **变焦拍摄**：同一相机固定内参，混合焦段会被错误配准；多相机模型支持，
  但采集端还没有“换镜头/变焦”的引导。
- 无 GCP 手动刺点、无外部控制点文件输入。

## 三、稠密 / 网格 / 纹理剩余缺口

- **稠密图数**：默认最多 48 张（BALANCED），voxel 融合 `minViews = 2`，
  没有视锥体可见性检查，前景没遮住背景的地方可能把背景颜色投到前景上。
- **航拍网格是 2.5D 高度场**：不能表达悬垂、洞穴、桥下、立面外挑。
- **物体 3D 网格**：体素数固定 `maxSpan / 88`，小物体细节不够，大物体网格偏粗。
- **纹理遮挡**：现在是 top-2 视点按 `facing²·vig / (0.2·dist+1)` 加权混合，
  没有逐 texel 的 z-buffer 遮挡测试；下一步可先做可见性再混合。
- **图集大小**：默认 2048；物体 6 面 chart 共用一张图集，每面有效分辨率约为
  1/3 × 1/2 图集（约 683×1024）。可做按 chart 面积自适应分辨率的多图集。

## 四、高斯泼溅（3DGS）现状与待办

- **训练**：Brush Vulkan，默认 iterations 1500、maxSplats 100k、maxResolution 960、
  shDegree 2；growthStopIter 为 60% iterations，refineEvery 为 iterations/10（50–200）。
- **缺训练质量指标**：Brush 有 `onEvalResult(int, float, float)` 回调，但当前
  反射 handler 返回 null；开启前必须给 int/float 提供处理器，否则拆箱 NPE。
- **缺中途快照**：exportEvery = iterations，只在最后导出一次，训练中断后没有成品。
- **缺压缩导出**：.splat（32 字节/点）/ .spz，用于 App 内快速加载和上传带宽。
- **缺 CPU 兜底**：无 Vulkan 设备直接失败，只能退回慢速 SfM。
- **回退 3DGS**：`writeGaussianSplatPly()` 把稠密点云转成各向异性 splat
  （σ法线 = 0.22σ切向），上限 350k 点，只作为无 Brush 结果时的保底。

## 五、建议的下一批（按性价比排序）

1. 接 Brush 评估指标（PSNR）+ 训练中途快照，让用户能判断一轮要不要继续。
2. 纹理逐 texel 可见性（z-buffer）后再混合，解决前景投到背景的串色。
3. 物体网格体素自适应（按点云密度决定 voxel 尺寸）。
4. 动态 / 反光掩膜（用 BA 残差与多视一致性生成）。
5. .splat 导出，给 WebView 查看器更快加载。

## 六、v0.4.7 已落地（本批三项）

1. **纹理逐 texel 可见性（遮挡剔除）** —— `meshing.cpp`
   - 每个纹理相机在载入后，把稠密点云投影成一张粗 z-buffer（`buildTextureDepthBuffers`，
     每格取最小深度，宽高 48–160 格）。
   - `sampleBestCamerasBgr` 对每个候选相机先做投影，再用 `occludedInCamera` 查 3×3 邻域：
     若最近表面比当前点近 14% 以上（`best < z * 0.86`），说明该像素被前景挡住，直接跳过
     这台相机。没有点云数据的格子按可见处理，不影响原有权重与融合。
   - 航拍网格与 360° 物体网格共用同一套渲染相机列表，因此两条路径都获得遮挡剔除。
2. **.splat 压缩导出（32 字节/点）**
   - `geomatics.cpp` 新增 `writeSplatBinary` + `writeGaussianSplatSet`：在写
     `gaussian_splat.ply` 的同一批 splat 行上，同时输出 `gaussian_splat.splat`
     （3f 位置、3f 线性尺度 exp(scale)、RGBA 字节、四元数 w/x/y/z 字节 q*128+128）。
   - `PhotogrammetryService` 把该文件登记成第二个模型（`GS_MODEL_SPLAT`，扩展名 splat）。
   - Brush 训练结果由新的 Kotlin 转换器 `viewer/SplatConverter.kt` 把 `brush-result.ply`
     读头、按属性偏移解析 float/double，转成同格式 `brush-result.splat` 并登记为模型；
     转换失败不影响 PLY 主结果。
3. **Brush 训练 PSNR 评估**
   - 反射调用 `setEvalEvery(max(100, iterations/10))` 与 `setEvalSplitEvery(10)`
     （留出约 10% 视角做验证）；监听代理新增 `onEvalResult(int, float, float)` 处理器
     （必须处理，否则拆箱 NPE），每次回调写入运行目录 `eval.json`。
   - `LocalRuns.status()` 读取 eval.json 的 psnr/ssim，`LocalRun` 新增 `psnr`/`ssim`
     字段；训练卡片在阶段文字下显示「验证 PSNR xx.xx dB（留出视角）」。

仍未做（下一批候选）：物体网格体素自适应、动态/反光掩膜、Brush 训练中途快照导出、
无 Vulkan 设备的 CPU 兜底训练。

## 七、v0.5.0 已落地（本批三项）

1. **Brush 训练中途快照**
   - `BrushSchedule.exportEvery(total)`：在 3–6 的整除子里挑一个使 `total / div >= 100` 的间隔
     （否则退回整段一次导出）；`setExportEvery(exportEvery(iterations))` +
     `setExportName("brush-{iter}.ply")`（Brush 原生导出名支持 `{iter}` 占位）。
   - `BrushTrainingService` 把原先只在完成时执行的保存逻辑抽成 `saveResult(projectId, runId, cfg, folder)`：
     优先 `brush-result.ply`，否则取 `latestSnapshot()`（`brush-<iter>.ply` 里 iter 最大者），
     校验 PLY → 转 `.splat` → 入库 → 清理其余快照与 dataset.zip；`saving` 原子标志保证完成/取消/超时
     三条路径只保存一次。完成、异常、取消（`cancel` 分支先 saveResult 再 finish）三处都走它。
   - 正常完成仍是 `brush-result.ply` 一个主结果（外加 .splat）。
2. **物体网格体素自适应**
   - `buildObject3dMeshGlb()` 的 `vox` 从固定 `maxSpan / 88` 改为：按包围盒表面积与点数估算点距
     `sqrt(area / n)`，再 clamp 到 `maxSpan/160 … maxSpan/48`（最低 0.1 mm），避免小物体过粗、
     大场景无界。
3. **高光/过曝掩膜**
   - `features.cpp`：`detectAndCompute` 后丢弃落在近白像素（三通道 min ≥ 250）上的 SIFT 关键点
     （掩膜后至少保留 1/3 且 ≥8 个才生效，避免雪景/逆光全灭）；`dense.cpp` 融合循环跳过同样过曝的
     参考像素。只覆盖「被裁剪的高光」，动态物体/镜面反射的语义级掩膜仍未做。

仍未做：动态物体掩膜（语义/多视一致性）、无 Vulkan 设备的 CPU 兜底训练、纯旋转/小视差失败提示、
特征预算 4000→6000-8000、变焦相机模型、图集自适应多图集。
