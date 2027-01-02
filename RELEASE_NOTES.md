# Release Notes

## v0.5.1 — 4 January 2027

- **Dense sampling fix**: the first registered frame is no longer skipped when more frames than `maxDenseImages` are registered (was `(k-1)*maxRefs` truncating toward zero at `k=0`).
- **Brush fallback**: when the COLMAP dataset cannot be written, the pipeline now falls back to the surfel Gaussian splat built from the dense cloud instead of failing the run.
- **.splat robustness**: non-finite scale/opacity/position values are clamped before writing the 32-byte record (large log-scales no longer overflow to Infinity).
- **Viewer language**: the full locale tag is passed to the WebView viewer, so all 18 languages are honoured instead of only `zh-CN`/`en`.
- **Depth probe deadline**: one overall deadline replaces three sequential timeouts.
- **Brush save guard**: a failed snapshot save no longer permanently blocks later attempts; optional config setters degrade gracefully when the engine lacks them.
- **Zip budget**: the COLMAP dataset zip is bounded at 256 MiB while streaming.

## v0.5.0 — 3 January 2027

- **Mid-run Brush checkpoints**: training now exports `brush-<iter>.ply` every ~1/3–1/6 of the budget (`BrushSchedule.exportEvery`), so a cancelled or timed-out run keeps the newest snapshot; `BrushTrainingService` saves it (PLY + `.splat`) through a shared `saveResult()` path used by completion, timeout and cancel. A complete run still produces `brush-result.ply`.
- **Density-adaptive object meshing voxels**: the 360° object mesher now picks the voxel size from the bounding-box surface area and the point count (clamped to 48–160 cells across the longest span) instead of a fixed 88 cells, giving small objects finer cells while large scenes stay bounded.
- **Highlight / overexposure mask**: SIFT keypoints on clipped highlights (sun glare, mirrors, wet surfaces) are dropped unless the mask would keep less than a third of the frame's keypoints, and dense fusion skips clipped reference pixels — fewer drifting matches and less floating colour in reflective scenes.
- **Tests**: `BrushScheduleTest` now covers the checkpoint interval for every iteration budget.

## v0.4.9 — 3 January 2027

- **Depth sensor probe (ToF / LiDAR)**: a new card at the top of the capture tab automatically scans Camera2 characteristics for `DEPTH_OUTPUT` cameras (time-of-flight / LiDAR-class sensors), lists each camera's id, orientation and supported DEPTH16 sizes, and reports when the device has none (RGB photogrammetry still works). The device reports "Vulkan supported" style capability info, and now depth too.
- **One-frame depth test capture**: "Test depth capture" opens the depth camera, requests a DEPTH16 frame (`TEMPLATE_PREVIEW`), and reports frame size, valid-pixel ratio and median depth in millimetres, proving the sensor streams. No depth data is stored; camera permission is requested on demand.
- **18-language strings**: the 16 new strings ship in all 18 locales (`tools/check_i18n.py` 680 strings + 3 plurals per locale, 0 errors) and the DeepProbe unit tests cover the statistics and filtering logic.

## v0.4.8 — 2 January 2027

- **18-language UI**: the language menu now offers English, 简体中文, 繁體中文, 日本語, 한국어, Español, Français, Deutsch, Português (Brasil), Русский, العربية, हिन्दी, Bahasa Indonesia, Tiếng Việt, Türkçe, Italiano, ไทย and Polski. Translating all 664 strings + plurals and the offline Web Viewer messages; `locales_config.xml` registers all 18 locales so Android's per-app language picker lists them, and RTL (Arabic) now switches the Compose layout direction.
- **Chinese README**: new `README.zh-CN.md` in the same layout as the English one (logo, badges, TOC, feature sections, format table, privacy, build details, license) with a language switch link in both files.
- **Texture occlusion vote hardening**: a texel is rejected from a view only when at least two of the 3×3 coarse depth-buffer cells show a clearly nearer surface (≥14% closer), so single noisy dense points no longer punch holes in the baked atlas.
- **`.splat` converter handles integer PLY fields**: `SplatConverter` now reads char/uchar/short/ushort/int/uint properties (new `SplatConverterTest`), instead of failing the whole conversion when a PLY stores colours as integers.
- **Code audit**: `docs/CODE_AUDIT_0.4.8.zh-CN.md` records what was fixed and the remaining known limitations (dynamic-scene masks, per-texel occlusion, checkpoint resume, low-GPU fallback).

## v0.4.7 — 2 January 2027

- **Occlusion-aware texture baking**: every texture camera now gets a coarse z-buffer built from the dense point cloud; a texel whose projected depth lies behind a clearly nearer surface (foreground object) rejects that view instead of blending it in, removing foreground colour bleed on walls and ground behind objects.
- **Compact .splat export**: the surfel 3DGS writer and the Brush trainer now also emit a 32-byte-per-splat `.splat` file next to the PLY, listed as its own model and loadable by the viewer for faster loading and smaller uploads. PLY stays the lossless master.
- **Brush training quality signal**: evaluation is enabled (every 10th view held out, PSNR/SSIM every ~10% of iterations) and the latest PSNR is stored per run and shown in the training card, so a run's convergence is visible while it trains.
- Docs: `docs/PIPELINE_UPGRADE_0.4.6.zh-CN.md` gained a v0.4.7 section with what is done and what remains.

## v0.4.6 — 2 January 2027

- **Appearance-based image retrieval for unordered captures**: every extracted frame now carries an 8x8 contrast-normalised grey thumbnail; for sets larger than 24 frames the pair generator adds the top-4 most similar views per image (correlation >= 0.80), so loop closures and shuffled / mixed-order photo sets without EXIF GPS are matched too, not only time-window and GPS neighbours.
- **Low-contrast frame boost before feature detection**: frames whose global grey standard deviation is below 35/255 (overcast, indoor, dusk) get a 2.0 / 8x8 CLAHE pass before SIFT, giving more stable keypoints in flat light while normally exposed photos take the untouched path.
- **Sharpness-weighted multi-view texture blending**: texture cameras are scored by Laplacian variance (normalised to the median, clamped 0.35-3.0) and that factor multiplies the view weight, so motion-blurred / out-of-focus frames stop ghosting the atlas; UV atlas JPEG quality raised from 90 to 95.
- Docs: new `docs/PIPELINE_UPGRADE_0.4.6.zh-CN.md` lists what was implemented and what remains open in recognition, dense / mesh / texture clarity and Gaussian splatting.

## v0.4.5 — 2 January 2027

- **Top bar no longer clips the brand on phones**: the header now measures its width; on narrow screens (< 480 dp) the `MosaicEarth` wordmark gets the remaining space with ellipsis, the `CAPTURE` tag is dropped, and the MyEarth account pill collapses to a 34 dp icon button so the title is never cut off mid-word.
- **Model tab import button fits its two lines**: the button now uses a minimum height (48 dp) and a title/subtitle column — "Import file" plus the supported formats (.ply, .glb, .tif, .splat, .spz) — instead of a fixed 44 dp box, so the format line is no longer clipped.
- **Empty-state copy is centred**: the "no models yet" description uses centred text for cleaner alignment inside the card.
- Localisation: added `import_model_formats` (EN + zh-CN) and shortened `import_model` to the action label only.
- **16 KB page-size compatibility for the on-device photogrammetry engine**: OpenCV upgraded 4.10.0 → 4.12.0, whose `libopencv_java4.so` is built with 16 KB ELF segment alignment (`p_align=0x4000`), so the native SfM/MVS module can load on Android 15+ 16 KB-page devices. All other native libraries were already 16 KB aligned.

## v0.4.4 — 2 January 2027

- **On-demand Gaussian rendering (Android WebView)**: the viewer now runs in `RenderMode.OnChange` instead of a permanent 60 fps loop — a frame is only drawn when the camera moves, the viewport changes or the splat sort finishes, cutting steady-state GPU/CPU work while idle.
- **Faster sort path with automatic SIMD detection**: integer-based sorting is enabled, and the WASM SIMD sort worker is only selected after `WebAssembly.validate()` accepts a real SIMD module — no runtime crash on WebViews without SIMD support.
- **Adaptive pixel budget for the splat shader**: device pixel ratio is now capped by a 2.4 MP drawing-buffer budget (still ≤ 2× DPR, ≥ 0.6×) and kept in sync across the renderer, `SplatMesh` uniforms and camera aspect, cutting fragment work on high-DPI phones without changing the CSS layout. The point-cloud fallback renderer uses the same budget.
- **2nd-order spherical harmonics (view-dependent colour)**: Brush training now writes `shDegree=2` (configurable through `config.json` `shDegree`, clamped 0–2) and the viewer requests degree 2, so highlight/sheen variation with view angle is preserved end to end. Row size stays well inside the 96 MiB model cap at the default 100k splats (≈15 MB).
- **Iteration-aware training timeout**: the 45-minute hard stop is now `max(45 min, iterations × 1.5 s)` (6000 iterations → 150 min), so long high-resolution runs are no longer killed just before completion.

## v0.4.3 — 2 January 2027

- **Gaussian Splatting densification schedule aligned with phone iteration budgets**: Brush's stock `growthStopIter=15000` / `refineEvery=200` assumed a 30k-iteration desktop run, so a 1500-iteration phone run kept splitting until the last step and never entered its refinement phase. The trainer now scales `growthStopIter` to 60% of the requested iterations and `refineEvery` to one round per ~10% (clamped 50–200), leaving the last 40% to refine geometry and appearance.
- Added `BrushSchedule` (pure Kotlin, unit-tested across 300–6000 iterations) and wired it into `BrushTrainingService` through guarded reflection.

## v0.4.2 — 29 November 2026

- **Universal external GNSS RTK support across 5 transports**: connect virtually any RTK/GNSS receiver over **Bluetooth Classic SPP**, **Bluetooth LE GATT** (Nordic UART, u-blox SPS, Microchip Transparent UART, HM-10), **USB-C OTG Serial** (CDC-ACM, CP210x, FTDI, CH340), **Wi-Fi / LAN TCP**, or **Android Mock Location** (streaming standard NMEA `GGA`+`GST` or Emlid/RTKLIB `LLH`).
- **Built-in NTRIP v1/v2 client**: discover mountpoints live from any NTRIP Sourcetable (sorted by distance), stream periodic VRS `$GPGGA` updates, connect with optional TLS, and inject bidirectional RTCM3 corrections straight into USB-C, BLE, Bluetooth SPP or TCP receivers.
- **3D IMU Lever Arm compensation & offline calibration**: brand-neutral presets plus user-saved custom Lever Arm profiles with editable latency compensation, honest vertical datum tagging (`EPSG:4979` ellipsoidal vs `UNKNOWN_MSL`), and an offline OpenSfM self-calibration script (`tools/calibrate_lever_arm.py`).
- **Photogrammetry Camera2 controls & RTK auto-shutter**: rear physical lens selector, Electronic Image Stabilization disabled for rigid intrinsics, AF Lock toggle, and 3D distance-triggered RTK shooting mode (`RTK_DISTANCE`).
- **End-to-end EXIF + XMP RTK metadata & Cloud `geo.txt` staging**: embeds high-precision DMS EXIF GPS + XMP (`Camera:GPSXYAccuracy/ZAccuracy`, `drone-dji:Rtk*`, `mosaicearth:*`), records `.rtktrack.csv` tracks for video extraction, exports OpenDroneMap `geo.txt` + `session_raw.csv` ZIP archives, and automatically stages `geo.txt` + `EPSG:4979` into MosaicEarth Cloud (`NodeODX`).

## v0.4.1 — 11 November 2026

- **Dedicated full-screen guided burst camera**: non-blocking shutter capture (`CAPTURE_MODE_MINIMIZE_LATENCY`) with real-time `ImageAnalysis` overlap estimation (`OverlapAnalyzer`) showing live frame-to-frame overlap percentage and movement guidance (`Ideal` / `Move a bit` / `Too fast — step back`) without blocking rapid photo sequences.
- **Offline 3D & GeoTIFF viewer reliability**: fixed Gaussian Splat (`.ply`, `.splat`, `.spz`), colored point cloud (`.ply`) and textured mesh (`.glb`) rendering inside Android WebView (`127.0.0.1` loopback asset bridge without WebWorker CORS deadlocks), automatic camera framing and axis orientation toggle.
- **End-to-end Brush Vulkan SH preservation**: calibrated SfM poses exported in COLMAP `PINHOLE` layout into the isolated `:brush` Vulkan service preserve spherical harmonics and sub-millimeter Gaussian scale fidelity when uploaded to MyEarth.

## v0.4.0 — 11 November 2026

- **Unified MosaicEarth dark-emerald interface**: redesigned Jetpack Compose UI aligned with MosaicEarth Web and Desktop.
- **Drone microSD & gallery import**: added multi-photo/video Android Photo Picker import and full folder / drone `DCIM` microSD import via Storage Access Framework (`OPEN_DOCUMENT_TREE`) preserving EXIF GPS coordinates.
- **Free on-device Photogrammetry (`€0`)**: native C++17 + OpenCV NDK incremental SfM (RootSIFT, five-point RANSAC, Schur bundle adjustment, WGS84 ENU georeferencing), rectified semi-global dense matching, Poisson/heightfield `.glb` textured mesh, DSM `.tif` and true GeoTIFF orthophoto `.tif` with configurable quality presets.
- **Free on-device 3D Gaussian Splatting (`€0`)**: automated camera calibration + Brush Vulkan GPU training on phone, with Surfel `.ply` fallback on devices without Vulkan compute.
- **Zero-cost MyEarth upload & optional MosaicEarth Cloud**: chunked SHA-256 verified upload of locally reconstructed assets to MyEarth (`€0` processing fee, uses account storage quota only), alongside optional cloud GPU reconstruction quotes (`NodeODX` and `COLMAP + OpenSplat`).
