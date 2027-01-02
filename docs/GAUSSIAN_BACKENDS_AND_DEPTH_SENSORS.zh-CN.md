# 高斯泼溅后端与手机深度/激光雷达适配评估

日期：2027-01-02。对应版本：v0.4.8（含 v0.4.9 文档调整）。本文回答两个问题：

1. 本软件的高斯泼溅，和其他 3DGS 软件是不是「同一套底层」？
2. 本软件能不能配合手机的激光雷达（LiDAR）/ 深度组件，把模型做得更准更好？

## 一、3DGS 的「同一套」与「不是同一套」

### 1. 数学/算法核心是同一套

现在所有叫「3D Gaussian Splatting」的方案，都来自 Kerbl 等 2023 年的论文《3D Gaussian Splatting for Real-Time Radiance Field Rendering》，共享同一套表示与渲染方程：

| 概念 | 内容 |
| --- | --- |
| 基元 | 3D 各向异性高斯：中心 `xyz`、缩放 `scale_0..2`、旋转四元数 `rot_0..3`、不透明度 `opacity`、球谐颜色 `f_dc_*` 与 `f_rest_*` |
| 投影 | 3D 协方差经相机投影成 2D 椭圆（EWA splatting），带抗锯齿的足迹 |
| 排序 | 按相机深度对高斯排序，逐像素按顺序做 alpha 合成 |
| 训练 | 可微光栅化 → 反传梯度 → 优化参数；周期性致密化（clone/split）与剪枝 |

所以任何 3DGS 产物（`.ply`、`.splat`、`.spz`、`.ksplat`）都能互相导入查看器，因为共享这套字段约定。

### 2. 工程实现不是同一套

「同一套底层」只在算法意义上成立。实际每个软件的**训练器、初始化、致密化、排序后端、渲染器、球谐阶数、导出格式**都各自实现：

| 软件/实现 | 训练器 | 渲染器 | 备注 |
| --- | --- | --- | --- |
| 原版 graphdeco-inria | CUDA 光栅化 | 自己的 SIBR viewer | 事实标准 `.ply` 字段 |
| Brush（本 App 使用） | Rust + wgpu（Vulkan compute） | 无 | 跨平台、手机上跑；shDegree 上限受实现约束 |
| gsplat / Nerfstudio splatfacto | PyTorch CUDA | 各自 | 研究常用 |
| Mip-Splatting / 2DGS / SuGaR / GaussianPro | 改论文变体 | 各自 | 表示或正则不同 |
| @mkkellogg/gaussian-splats-3d（本 App 查看器） | 不训练 | three.js WebGL2 | 支持 `.ply/.splat/.spz/.ksplat`，可设置 SH 阶数 |
| SuperSplat / PlayCanvas / UnityGaussianSplatting | 不训练/部分 | 各自 | 编辑器与引擎集成 |

### 3. 本 App 内部其实有**两套**高斯产物

| 路径 | 位置 | 本质 |
| --- | --- | --- |
| Brush Vulkan 训练 | `BrushTrainingService` 反射 `com.splats.brush.BrushEngine`，AAR 内 `libbrush_aar.so` | 真正的 3DGS：SfM 位姿 → COLMAP 数据集 → GPU 迭代训练，致密化/剪枝/球谐优化，导出 `brush-result.ply` |
| Surfel 兜底 | `app/src/main/cpp/core/geomatics.cpp` 的 `writeGaussianSplatSet` | **不是训练出来的 3DGS**：把稠密点云的每个点当中心，按 5 邻域平均距离造各向同性高斯（`scale = log(σ·0.22)`），只写 `f_dc`（无高阶 SH），不透明度固定 2.4，做完后只做直径钳制与漂浮点剔除，没有梯度优化 |

当前查看器把两条路径都当 role=gaussian 打开，效果不冲突；但兜底路径的品质、视角一致性和锐度明显弱于训练路径，只应作为「无 Vulkan 设备时的近似」。v0.4.7 起 `.splat` 二进制导出同时覆盖两条路径。

## 二、手机激光雷达 / 深度组件的适配

### 1. 现实情况

- 安卓手机基本没有苹果 Pro 机型那种 LiDAR。安卓上可用的是两类：
  - **ToF（iToF/dToF）深度相机**：部分旗舰机有（不同厂商开放程度不同），通过 Camera2 的 `DEPTH_OUTPUT` 能力 + `DEPTH16` / `DEPTH_POINT_CLOUD` 输出访问（不是所有机器都开放）。
  - **ARCore Depth API**：用单目运动视差生成稠密深度（依赖 Google Play Services for AR 与支持设备列表），多数支持机型可在无专用传感器时拿到粗糙深度。
- **本 App 目前没有任何深度/激光雷达采集**。`app/src/main/java` 中 `depth` 只出现在「文件夹递归深度」「杆臂纵深」等无关变量名里，没有 Camera2 depth 输出或 ARCore 调用；采集链路是 CameraX 图像/视频 + EXIF/GPS + 可选 RTK。重建输入只有 RGB 图像、相机内参估计（SfM）与可选 GNSS/RTK 元数据。
- App 目前也不解析 LiDAR 常见格式（`.las`/`.laz`/`.e57`/`.pcd`）；可导入查看的只有 `.ply/.glb/.tif/.splat/.spz`。

### 2. 能配合，但要接三段

**可行，且能明显改善的是「尺度、稠密初始化、粗几何」三件事，而不是替代摄影测量。**

| 环节 | 需要做的 | 收益 | 风险 |
| --- | --- | --- | --- |
| 采集端 | 请求 Camera2 `DEPTH_OUTPUT` 能力，或引入 ARCore Depth API，记录与彩色帧同步的深度图 + 时间戳 + 内参；双摄/多摄要标定深度-彩色外参 | 得到带真实尺度的 RGB-D | 多数中端机没有 ToF；ARCore 需要 Play Services 且精度一般；外参标定误差会直接进点云 |
| 管线端 | 深度→点云（用深度内参反投影）作为 SfM 初始点云/尺度先验；或作为稠密匹配的初值；在 Brush 训练里可当初始化点云（若 AAR 支持）或深度监督（当前 AAR 不暴露） | 尺度不再只靠 GNSS/RTK，低纹理场景有先验点 | ToF 量程短（约 0.4–5 m）、分辨率低（常见 240×180）、强光/反光/黑色吸光物体失效 |
| 导入端 | 支持 `.las`/`.laz`/`.e57`/`.pcd` 读取；把外部 LiDAR 扫描（无人机或手持）作为控制/点云合并 | 可直接把 LiDAR 成果和摄影测量成果对齐 | 坐标基准（WGS84→ENU）、点云配准、坐标系与单位都要处理 |

### 3. 现在的替代方案

- **RTK/GNSS（App 已支持）**：厘米级定位 + 杆臂补偿 + NTRIP，是当前最稳的「精度来源」，能直接给模型真实坐标和尺度。
- **地面控制点 / 已知距离**：用影像中可辨认的特征点坐标或长度约束尺度，比 ToF 精度高。
- **无人机 LiDAR 点云**：先导出 `.ply` 在 App 里查看；将来加 LAS 读取后可做控制点。
- 若后续要接 ARCore：可先做一个「深度能力探测」页面（只用 `CameraCharacteristics` 读能力，不引入 ARCore 依赖），有 ToF 才显示深度采集开关，没有就维持纯 RGB 路线。

### 4. 落地顺序建议

1. **能力探测**（低风险）：Camera2 `REQUEST_AVAILABLE_CAPABILITIES` 检查 `DEPTH_OUTPUT`，设置页显示「本机深度传感器：有/无」。
2. **深度作为尺度/初始化先验**：先做「导入深度图/点云」离线路径（不碰实时采集），把深度点云转 ENU 作为 SfM 初始点云；验证比纯 SfM 好多少。
3. **实时 RGB-D 采集**：ARCore Depth API 或 Camera2 depth，同步存深度图到项目目录，重建时用第 2 步的路径。
4. **3DGS 深度初始化**：需要 Brush AAR 增加对外接口；当前 `BrushConfig` 没有点云初始化/深度 loss 的公开 setter，不能凭空启用，只能等 AAR 升级或改用可改的开源训练器。

## 结论

- 3DGS 的数学核心所有软件同一套；工程实现各不相同。本 App 的 Brush 路径是真 3DGS，`gaussian_splat.ply` 兜底只是一次「点云转高斯」的近似，不是训练产物。
- 手机 LiDAR/ToF **可以配合**，但安卓上没有苹果那种统一 LiDAR；现实收益主要是尺度和稠密先验，且受 ToF 量程/精度与设备开放度限制。现阶段 RTK + 摄影测量仍是最可靠的高精度路线；ARCore/ToF 接入可作为后续可选增强。

## v0.4.9 已实现：深度传感器能力探测 + 试拍（`DepthProbe`）

- `app/src/main/java/app/mosaicearth/capture/depth/DepthProbe.kt`
  - `scan(context)`：遍历 `CameraManager.cameraIdList`，检查 `CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES` 是否含 `DEPTH_OUTPUT`（同时标记 `LOGICAL_MULTI_CAMERA`），读取 `SCALER_STREAM_CONFIGURATION_MAP.getOutputSizes(ImageFormat.DEPTH16)` 的尺寸、是否支持 `DEPTH_POINT_CLOUD` 与焦距。
  - `capture(context, cameraId)`：用 Camera2 打开最小 DEPTH16 尺寸的 `ImageReader`，`TEMPLATE_PREVIEW` 请求一帧深度（`TEMPLATE_STILL_CAPTURE` 在部分深度输出设备上不可用，故统一用 `TEMPLATE_PREVIEW`），超时 8 秒；不落盘任何深度数据。
  - `depthStats()`：纯函数统计有效像素比例、最小/最大/中位深度（毫米），0 视为无效。
- `DepthSensorCard.kt`：拍照页顶部卡片，进入即自动探测，显示每个深度相机的 id / 朝向 / 支持尺寸 / 点云能力；「试拍一帧深度」按钮按需申请相机权限并显示采集结果；无深度相机时明确提示「未检测到激光雷达或深度传感器，仍可正常使用 RGB 摄影测量」。
- `DepthProbeTest.kt`：4 个单元测试覆盖统计（含 0 值、奇数中位）与 `DepthScan` 过滤。
- 局限：这一步只证明「能探测、能出帧」，还没有把深度图写入项目或作为 SfM/3DGS 先验；也没有接 ARCore Depth API。下一步仍是文档第 4 节第 2 条（离线深度先验）与第 3 条（实时 RGB-D 采集）。
