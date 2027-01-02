// The Android host supplies an explicit language, also when following the system.
// Keep these strings local so the viewer remains usable without network access.
export const messages = {
    en: {
        title: "3D & geospatial viewer",
        reset: "Center view",
        loading: "Loading 3D or geospatial file…",
        unsupported: "Cannot display this file. You can export it or upload it to MosaicEarth.",
        contextLost: "The viewer ran out of graphics memory.",
        grid: "Grid",
        wireframe: "Wireframe",
        loadingMesh: "Loading textured 3D mesh (.glb)…",
        readMesh: "Could not read GLB (HTTP {0}).",
        emptyMesh: "The GLB file is empty.",
        mesh: "3D mesh",
        triangles: "Triangles: {0} · Vertices: {1}",
        loadingPoints: "Loading point cloud (.ply)…",
        readPoints: "Could not read PLY point cloud (HTTP {0}).",
        emptyPoints: "The PLY point cloud is empty.",
        smaller: "Points −",
        larger: "Points +",
        cloud: "PLY point cloud",
        points: "Points: {0}",
        loadingRaster: "Loading GeoTIFF raster…",
        missingRaster: "Raster file not found.",
        compression: "Unsupported TIFF compression.",
        zoomIn: "Zoom +",
        zoomOut: "Zoom −",
        dsm: "GeoTIFF DSM",
        ortho: "GeoTIFF orthophoto",
        dimensions: "{0} × {1} px",
        readSplat: "Could not read the Gaussian splat file.",
        header: "Invalid Gaussian PLY header.",
        emptyPly: "Empty Gaussian PLY.",
        fallback: "No alternative renderer for this format.",
        gaussian: "3D Gaussian splatting",
        splats: "Splats: {0}",
        format: "Unsupported model format.",
        loadingSplat: "Loading 3D Gaussian splat model…",
        emptyModel: "The model is empty.",
        bounds: "Invalid model bounds.",
        flip: "Flip axis",
    },
    "zh-CN": {
        title: "三维与地理空间查看器",
        reset: "视图居中",
        loading: "正在加载三维或地理空间文件…",
        unsupported: "无法显示此文件。可以导出文件或将其上传至 MosaicEarth。",
        contextLost: "图形内存不足，查看器已停止渲染。",
        grid: "网格线",
        wireframe: "线框",
        loadingMesh: "正在加载带纹理的三维网格模型（.glb）…",
        readMesh: "无法读取 GLB（HTTP {0}）。",
        emptyMesh: "GLB 文件为空。",
        mesh: "三维网格模型",
        triangles: "{0} 个三角面 · {1} 个顶点",
        loadingPoints: "正在加载点云（.ply）…",
        readPoints: "无法读取 PLY 点云（HTTP {0}）。",
        emptyPoints: "PLY 点云为空。",
        smaller: "缩小点",
        larger: "放大点",
        cloud: "PLY 点云",
        points: "{0} 个点",
        loadingRaster: "正在加载 GeoTIFF 栅格图层…",
        missingRaster: "找不到栅格文件。",
        compression: "不支持此 TIFF 压缩方式。",
        zoomIn: "放大",
        zoomOut: "缩小",
        dsm: "GeoTIFF 数字表面模型",
        ortho: "GeoTIFF 正射影像",
        dimensions: "{0} × {1} 像素",
        readSplat: "无法读取高斯泼溅文件。",
        header: "高斯泼溅 PLY 文件头无效。",
        emptyPly: "高斯泼溅 PLY 文件为空。",
        fallback: "没有可用于此格式的备用渲染器。",
        gaussian: "三维高斯泼溅",
        splats: "{0} 个高斯基元",
        format: "不支持此模型格式。",
        loadingSplat: "正在加载三维高斯泼溅模型…",
        emptyModel: "模型为空。",
        bounds: "模型边界无效。",
        flip: "翻转轴向",
    },
};

export function viewerLanguage(tag) {
    return /^zh(?:-Hans(?:-|$)|-(?:CN|SG)$|$)/i.test(tag) ? "zh-CN" : "en";
}

export function translate(locale, key, ...args) {
    const template = messages[locale]?.[key] ?? messages.en[key];
    const numbers = new Intl.NumberFormat(locale, { notation: "compact", maximumFractionDigits: 2 });
    return template.replace(/\{(\d+)\}/g, (_, index) => {
        const value = args[index];
        return typeof value === "number" ? numbers.format(value) : value;
    });
}
