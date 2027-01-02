# 术语表（zh-CN）

范围：应用界面、通知、错误提示、Web Viewer 与帮助文档。技术缩写（GPU、Vulkan、SfM、3DGS、PLY、SPZ、GLB、GeoTIFF、GSD、RTK、NTRIP、RTCM、NMEA、EXIF、XMP、CSV）保留原样。文件格式、协议字段、数据库状态值、日志原文不翻译。

| English | 简体中文 | 说明 |
|---|---|---|
| Gaussian Splatting / 3DGS | 高斯泼溅 | 界面标题写「三维高斯泼溅」，其余位置写「高斯泼溅」 |
| Gaussian primitives / splats | 高斯基元 | 训练与模型统计中的计数单位 |
| Photogrammetry | 摄影测量 | |
| Structure from Motion / SfM | 运动恢复结构 | 括号内保留 SfM |
| Multi-View Stereo / MVS | 多视图立体匹配 | |
| Point cloud | 点云 | |
| Sparse / dense point cloud | 稀疏 / 稠密点云 | |
| Mesh / textured 3D mesh | 网格模型 / 带纹理的三维网格模型 | |
| Triangle / vertex | 三角面 / 顶点 | |
| Camera calibration | 相机标定 | |
| Training iterations | 训练迭代次数 | |
| Spherical Harmonics | 球谐函数 | 参数名写「球谐函数阶数」 |
| Vulkan Compute | Vulkan 计算 | |
| Export / Import | 导出 / 导入 | |
| Orthophoto | 正射影像 | |
| DSM / Digital Surface Model | 数字表面模型 | 首次出现写「数字表面模型」，之后可用 DSM |
| Ground sampling distance / GSD | 地面采样距离（GSD） | |
| Overlap | 重叠率 | 状态：理想（65–85%）、过小、过快／重叠不足 |
| Lever arm | 杆臂 | RTK 天线到相机的位置偏移 |
| Mountpoint | 挂载点 | NTRIP |
| RTK fixed solution | RTK 固定解 | 状态行保留 RTK FIX，中文提示写「RTK 固定解（厘米级）」 |
| Real-Time Kinematic / RTK | 实时动态差分定位（RTK） | 界面默认直接用 RTK |
| NTRIP | NTRIP | 不翻译 |
| Receiver | 接收机 | GNSS 设备 |
| Base station | 基准站 | |
| Georeference / georeferenced | 地理配准 / 已地理配准 | |
| Reconstruction | 重建 | |
| Processing | 处理 | |
| Local training | 本机训练 | |
| Cloud processing | 云端处理 | |
| Project | 项目 | |
| Capture | 采集 / 拍摄 | 动作语境用「拍摄」，流程与标签用「采集」 |
| Review | 检查 | 质量筛选页 |
| Models | 模型 | 导航标签 |
| Process | 处理 | 导航标签 |
| Frame extraction | 帧提取 | 从视频抽帧 |
| Blur score | 模糊度评分 | |
| Scene preset | 场景预设 | 物体／雕塑、立面／室内、地形／航拍 |
| Burst camera | 连拍相机 | |
| Overlap bar | 重叠率指示条 | |
| Drone microSD / Folder import | 无人机 microSD／文件夹导入 | |
| Chunked upload | 分块上传 | |
| Resumable | 可续传 | |
| Quota / allowance | 配额 / 额度 | |
| Sign in | 登录 | |
| System default | 跟随系统 | 语言选项 |
| App language | 应用语言 | 切换入口的无障碍标签 |
| Center view | 视图居中 | Viewer 按钮 |
| Flip axis | 翻转轴 | Viewer 按钮 |
| Wireframe | 线框 | Viewer 开关 |
| Points − / Points + | 缩小点 / 放大点 | Viewer 按钮 |

## 不翻译的内容

- 协议与格式：NMEA、RTCM、EXIF、XMP、COLMAP、GeoJSON、PLY、SPZ、SPLAT、GLB、TIFF、GeoTIFF、GeoPackage。
- 状态机值：`status.json`、Room 记录、JNI 事件里的原始字符串（如 `Preparat`、`Entrenant`、`Registrant càmeres (SfM)`）。界面通过 `Report` 映射显示中文，不改写存储值。
- 日志与崩溃信息里的原生错误串：保留原文，仅在展示层映射为对应提示。
- 用户内容：项目名、模型名、上传文件名、NTRIP 挂载点名、接收机地址。
- 第三方名称：MosaicEarth、MyEarth、OpenCV、Brush、NodeODX、COLMAP、OpenSplat、Android。
