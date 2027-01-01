package app.mosaicearth.capture.photogrammetry

import app.mosaicearth.capture.R
import app.mosaicearth.capture.localization.message
import app.mosaicearth.capture.localization.tr

// Texts reported by the C++ pipeline (app/src/main/cpp), which has no access to Android resources.
private val stages = mapOf(
    "Detectant punts clau (RootSIFT)" to R.string.native_stage_features,
    "Emparellant imatges (RANSAC)" to R.string.native_stage_matching,
    "Registrant càmeres (SfM)" to R.string.native_stage_registering,
    "Preparant dataset COLMAP (PINHOLE)" to R.string.native_stage_colmap,
    "Preparing calibrated COLMAP dataset" to R.string.native_stage_colmap_images,
    "Reconstrucció densa MVS (SGM)" to R.string.native_stage_dense,
    "Dense matching" to R.string.native_stage_dense_matching,
    "Exportant núvol de punts (.ply)" to R.string.native_stage_cloud,
    "Generant malla 3D texturitzada (.glb)" to R.string.native_stage_mesh,
    "Triangulating 2.5D terrain mesh" to R.string.native_stage_terrain_mesh,
    "Extracting 3D surface mesh" to R.string.native_stage_surface_mesh,
    "Baking multi-view UV texture atlas" to R.string.native_stage_uv_atlas,
    "Baking 360° camera texture atlas" to R.string.native_stage_camera_atlas,
    "Generant Ortofoto i MDS GeoTIFF (.tif)" to R.string.native_stage_ortho,
    "Generating DSM elevation model" to R.string.native_stage_dsm,
    "Projecting true orthophoto" to R.string.native_stage_true_ortho,
    "GeoTIFF products complete" to R.string.native_stage_geotiff_done,
    "Generant 3D Gaussian Splat (.ply)" to R.string.native_stage_gaussian,
    "Completat" to R.string.native_stage_done,
)

private val errors = mapOf(
    "Calen com a mínim 3 imatges." to R.string.native_error_min_images,
    "Calen com a mínim 3 imatges per reconstruir l'escena." to R.string.native_error_min_images_scene,
    "No s'han pogut llegir suficients imatges vàlides." to R.string.native_error_unreadable,
)

private const val OVERLAP_ERROR = "No s'ha trobat prou paral·laxi o solapament entre les imatges: "

/** Unknown texts pass through, so a new native stage is shown as is until it is added above. */
internal fun nativeStage(text: String): String = stages[text]?.let { message(it) } ?: text

internal fun nativeError(text: String): String = when {
    text.startsWith(OVERLAP_ERROR) -> tr(R.string.native_error_overlap, text.removePrefix(OVERLAP_ERROR))
    else -> errors[text]?.let { tr(it) } ?: text
}
