package app.mosaicearth.capture.i18n

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.mosaicearth.capture.R

/**
 * Presentation adapter for v0.4.2 status.json, Room, JNI events and errors.
 * Keep the original on-disk and inter-process values, including placeholders in
 * generated model names. Never use translated text or numeric R IDs as state.
 */
internal enum class Report(@StringRes val resource: Int, val wire: String) {
    INCOMPLETE(R.string.incomplete, "Operació incompleta."),
    OPERATION_FAILED(R.string.operation_failed, "L’operació no s’ha pogut completar. Comprova el fitxer, l’espai o la connexió."),
    SAVE_CAPTURE_FAILED(R.string.save_capture_failed, "No s’ha pogut desar la captura."),
    PROJECT_DELETED(R.string.project_deleted, "Projecte eliminat."),
    IMPORTING_GALLERY(R.string.importing_gallery, "Important de la galeria (@1/@2)…"),
    FILES_IMPORTED(R.string.files_imported, "@1 fitxers importats al projecte."),
    IMPORTING_FOLDER(R.string.importing_folder, "Important carpeta / SD dron (@1/@2)…"),
    IMPORT_SUMMARY(R.string.import_summary, "Importats @1 fotos i @2 vídeos (@3 amb GPS EXIF)."),
    EXPORT_SUCCESS(R.string.export_success, "Fitxer exportat correctament."),
    ASSET_DELETED(R.string.asset_deleted, "Actiu eliminat."),
    UPLOAD_PROGRESS(R.string.upload_progress, "Pujant gratis a MyEarth (@1%)…"),
    UPLOADED_FREE(R.string.uploaded_free, "Pujat gratuïtament a MyEarth (0,00 €)!"),
    FILE_NO_NAME(R.string.file_no_name, "El fitxer no té nom."),
    PICK_MODEL(R.string.pick_model, "Tria un fitxer .ply, .glb, .tif, .splat o .spz."),
    LOCATION_MISSING(R.string.location_missing, "Ubicació recent no disponible. Pots introduir-la manualment o importar fotos amb GPS EXIF."),
    LOCATION_ACCURACY(R.string.location_accuracy, "Ubicació obtinguda · precisió ±@1 m."),
    LOCATION_OPTIONAL(R.string.location_optional, "Ubicació opcional. Pots introduir-la manualment."),
    CAMERA_FAILED(R.string.camera_failed, "No s’ha pogut iniciar la càmera posterior."),
    VIDEO_FAILED(R.string.video_failed, "No s’ha pogut desar el vídeo."),
    ODM_EXPORTING(R.string.odm_exporting, "Exportant dataset ODM (fotos + geo.txt + CSV)…"),
    ODM_EXPORTED(R.string.odm_exported, "Dataset ODM exportat (@1 fotos + geo.txt + session_raw.csv)."),
    REMOVED_BLUR(R.string.removed_blur, "@1 fotos borroses excloses."),
    NO_BLUR(R.string.no_blur, "Cap foto borrosa seleccionada."),
    REMOVED_DUP(R.string.removed_dup, "@1 preses duplicades excloses."),
    NO_DUP(R.string.no_dup, "Cap presa duplicada activa."),
    REMOVED_RTK(R.string.removed_rtk, "@1 captures sense RTK FIX excloses."),
    ALL_FIXED(R.string.all_fixed, "Totes les actives tenen RTK FIX."),
    EXTRACTING(R.string.extracting, "Extraient fotogrames nítids del vídeo…"),
    EXTRACTED(R.string.extracted, "@1 fotogrames extrets i seleccionats per al processament."),
    CLOUD_HTTP(R.string.cloud_http, "MosaicEarth ha retornat HTTP @1."),
    CLOUD_CONTRACT(R.string.cloud_contract, "El servidor no exposa un contracte MosaicEarth Capture v1 vàlid."),
    CLOUD_MISSING(R.string.cloud_missing, "El fitxer local no existeix o és buit."),
    INVALID_CLOUD_ID(R.string.invalid_cloud_id, "Identificador cloud invàlid."),
    CONFIRMED(R.string.confirmed, "Confirmat"),
    QUOTE_EXPIRED(R.string.quote_expired, "El pressupost ha caducat. Demana’n un de nou."),
    LINKED(R.string.linked, "Resultat vinculat a MyEarth."),
    SESSION_EXPIRED(R.string.session_expired, "Sessió caducada o accés denegat. Torna a iniciar sessió."),
    CLOUD_INVALID(R.string.cloud_invalid, "Resposta cloud o dades locals invàlides."),
    CLOUD_V1(R.string.cloud_v1, "El servidor no compleix el contracte Capture v1."),
    CLOUD_MODEL(R.string.cloud_model, "@1 · Resultat Cloud"),
    CLOUD_UNKNOWN(R.string.cloud_unknown, "Estat desconegut: @1"),
    CLOUD_RETRY(R.string.cloud_retry, "Connexió o processament en curs. Actualitzant automàticament…"),
    CLOUD_UPLOADING(R.string.cloud_uploading, "Pujant captures a MosaicEarth"),
    CLOUD_PAYMENT(R.string.cloud_payment, "Pendent de pagament Stripe"),
    CLOUD_QUEUED(R.string.cloud_queued, "En cua al servidor GPU"),
    CLOUD_PROCESSING(R.string.cloud_processing, "Processant al núvol MosaicEarth"),
    QUALITY_GATE(R.string.quality_gate, "Verificant qualitat"),
    CLOUD_READY(R.string.cloud_ready, "Resultat aprovat i descarregat"),
    CLOUD_FAILED(R.string.cloud_failed, "El processament ha fallat"),
    CANCELLED(R.string.cancelled, "Cancel·lat"),
    REJECTED(R.string.rejected, "Quality Gate rebutjat"),
    TRAINING_ACTIVE(R.string.training_active, "Ja hi ha un entrenament actiu"),
    LOADING_DATASET(R.string.loading_dataset, "Carregant el conjunt"),
    ENGINE_TIMEOUT(R.string.engine_timeout, "El motor ha deixat de respondre."),
    TRAINING(R.string.training, "Entrenant"),
    GAUSSIAN_TITLE(R.string.gaussian_title, "Gaussian Splat"),
    BRUSH_MODEL(R.string.brush_model, "@1 · Brush Vulkan (@2 splats)"),
    SAVE_PLY_FAILED(R.string.save_ply_failed, "No s’ha pogut desar el PLY."),
    TRAINING_DONE(R.string.training_done, "Gaussian Splat desat (@1 iteracions)"),
    TRAINING_INTERRUPTED(R.string.training_interrupted, "Entrenament interromput"),
    BRUSH_MISSING(R.string.brush_missing, "La biblioteca nativa Brush no es pot carregar."),
    PREPARED(R.string.prepared, "Preparat"),
    BRUSH_REQUIREMENTS(R.string.brush_requirements, "Cal un dispositiu Android 12+ ARM64 amb Vulkan per al motor GPU Brush."),
    LOW_RAM(R.string.low_ram, "Memòria RAM disponible insuficient."),
    LOW_STORAGE(R.string.low_storage, "Espai d’emmagatzematge lliure insuficient."),
    LOW_BATTERY(R.string.low_battery, "Bateria massa baixa per entrenar."),
    TOO_HOT(R.string.too_hot, "Dispositiu massa calent per entrenar."),
    ZIP_SIZE(R.string.zip_size, "ZIP fora del pressupost de 256 MiB."),
    ZIP_PATH(R.string.zip_path, "Ruta ZIP invàlida."),
    ZIP_INDEX(R.string.zip_index, "Índex ZIP invàlid."),
    ZIP_EXPANDED(R.string.zip_expanded, "ZIP descomprimit massa gran."),
    ZIP_PHOTOS(R.string.zip_photos, "Cal un ZIP COLMAP o Nerfstudio amb entre 2 i 250 imatges calibrades."),
    SERVICE_FAILED(R.string.service_failed, "No s’ha pogut iniciar el servei"),
    CANCEL_FAILED(R.string.cancel_failed, "No s’ha pogut enviar la cancel·lació."),
    PHOTO_START(R.string.photo_start, "Iniciant fotogrametria local…"),
    GS_CALIBRATION(R.string.gs_calibration, "Calibrant càmeres SfM per a Gaussian Splatting…"),
    PHOTO_ACTIVE(R.string.photo_active, "Ja hi ha una reconstrucció local en curs."),
    PREPARE_IMAGES(R.string.prepare_images, "Preparant imatges…"),
    NATIVE_MISSING(R.string.native_missing, "El motor natiu C++ OpenCV de fotogrametria no s’ha pogut carregar en aquest dispositiu."),
    PROJECT_MISSING(R.string.project_missing, "Projecte no trobat."),
    RECONSTRUCTION_MIN(R.string.reconstruction_min, "Selecciona com a mínim 3 fotografies per iniciar la reconstrucció."),
    RECONSTRUCTION_CANCELLED(R.string.reconstruction_cancelled, "Reconstrucció cancel·lada."),
    RECONSTRUCTION_FAILED(R.string.reconstruction_failed, "Error durant la reconstrucció local."),
    ORIENTATION_FAILED(R.string.orientation_failed, "No s’han pogut orientar les imatges."),
    POINT_MODEL(R.string.point_model, "@1 · Núvol de punts (@2 pts)"),
    PLY_CLOUD(R.string.ply_cloud, "Núvol PLY"),
    MESH_MODEL(R.string.mesh_model, "@1 · Malla 3D (@2 tris)"),
    GLB_3D(R.string.glb_3d, "Malla 3D GLB"),
    ORTHO_MODEL(R.string.ortho_model, "@1 · Ortofoto (@2)"),
    ORTHO_GEO(R.string.ortho_geo, "Ortofoto GeoTIFF"),
    DSM_MODEL(R.string.dsm_model, "@1 · Model d’Elevació MDS"),
    DSM_GEOTIFF(R.string.dsm_geotiff, "MDS GeoTIFF"),
    NO_OUTPUT(R.string.no_output, "La reconstrucció ha finalitzat però no s’ha generat cap producte."),
    PHOTO_COMPLETE(R.string.photo_complete, "Completat (@1/@2 càmeres): @3"),
    CALIBRATION_FAILED(R.string.calibration_failed, "No s’han pogut calibrar les càmeres per a Gaussian Splatting."),
    STARTING_BRUSH(R.string.starting_brush, "Poses calibrades (@1/@2). Entrenant 3DGS amb GPU Vulkan…"),
    GS_FAILED(R.string.gs_failed, "No s’ha pogut generar el model Gaussian Splat PLY."),
    GS_MODEL(R.string.gs_model, "@1 · Gaussian Splat (@2 splats)"),
    GS_MODEL_SPLAT(R.string.gs_model_splat, "@1 · Gaussian Splat .splat (@2 splats)"),
    GS_GENERATED(R.string.gs_generated, "Gaussian Splat generat localment (@1 splats)."),
    CAPTURE_EMPTY(R.string.capture_empty, "El fitxer de captura és buit."),
    FILE_SAVE_FAILED(R.string.file_save_failed, "No s’ha pogut desar el fitxer."),
    READ_FILE_FAILED(R.string.read_file_failed, "No s’ha pogut llegir el fitxer seleccionat."),
    FOLDER_FAILED(R.string.folder_failed, "No s’ha pogut accedir a la carpeta o targeta SD."),
    NO_MEDIA(R.string.no_media, "No s’han trobat fotografies (JPG/PNG/WEBP/HEIC) ni vídeos (MP4/MOV) a la carpeta seleccionada."),
    FOLDER_INVALID(R.string.folder_invalid, "No s’ha pogut importar cap fitxer vàlid de la carpeta."),
    IMAGE_UNSUPPORTED(R.string.image_unsupported, "Format d’imatge no compatible. Usa JPG, PNG, WEBP o HEIC."),
    DURATION_FAILED(R.string.duration_failed, "No s’ha pogut llegir la durada."),
    NO_WIDTH(R.string.no_width, "Vídeo sense amplada."),
    NO_HEIGHT(R.string.no_height, "Vídeo sense alçada."),
    LONGER_INTERVAL(R.string.longer_interval, "Tria un interval més llarg per extreure fins a 600 fotogrames."),
    JPEG_REQUIRED(R.string.jpeg_required, "Cal una fotografia JPEG."),
    BLE_PERMISSION(R.string.ble_permission, "Cal permís Bluetooth per connectar el receptor BLE."),
    BLE_PICK(R.string.ble_pick, "Escaneja i selecciona un receptor GNSS BLE."),
    NO_BT(R.string.no_bt, "Aquest dispositiu no té Bluetooth."),
    BT_OFF(R.string.bt_off, "Activa el Bluetooth del mòbil."),
    BLE_INVALID(R.string.ble_invalid, "Adreça BLE invàlida."),
    BLE_CLOSED(R.string.ble_closed, "Connexió BLE tancada (status=@1)."),
    BLE_SERVICE_FAILED(R.string.ble_service_failed, "No s'han pogut descobrir els serveis BLE (@1)."),
    BLE_UART(R.string.ble_uart, "El dispositiu no exposa cap servei sèrie UART BLE compatible."),
    BLE_FAILED(R.string.ble_failed, "No s'ha pogut iniciar la connexió BLE."),
    PRECISE_PERMISSION(R.string.precise_permission, "Cal permís d'ubicació precisa per llegir Mock Location / GPS extern."),
    NO_LOCATION_SERVICE(R.string.no_location_service, "Servei d'ubicació no disponible."),
    GPS_OFF(R.string.gps_off, "Activa la ubicació (GPS) al sistema Android."),
    MOCK_ON(R.string.mock_on, "Mock Location actiu"),
    INTERNAL_GPS(R.string.internal_gps, "GPS intern (activa Mock Location a l'app del receptor)"),
    PROVIDER_OFF(R.string.provider_off, "Proveïdor d'ubicació desactivat."),
    MOCK_SYSTEM(R.string.mock_system, "Mock Location / Sistema Android"),
    CASTER_REQUIRED(R.string.caster_required, "Introdueix l'adreça del servidor NTRIP."),
    CASTER_CONFIG(R.string.caster_config, "Configura el servidor i mountpoint NTRIP."),
    CASTER_CONNECT(R.string.caster_connect, "Connectant NTRIP a @1:@2/@3…"),
    NTRIP_UNAUTHORIZED(R.string.ntrip_unauthorized, "NTRIP: usuari o contrasenya incorrectes (401)."),
    NTRIP_MISSING(R.string.ntrip_missing, "NTRIP: mountpoint «@1» no trobat (404)."),
    NTRIP_TABLE(R.string.ntrip_table, "NTRIP: el servidor ha retornat Sourcetable (revisa el mountpoint)."),
    NTRIP_ERROR_DETAIL(R.string.ntrip_error_detail, "NTRIP error: @1"),
    NTRIP_INITIAL(R.string.ntrip_initial, "Actiu · /@1 (0.0 KB RTCM3)"),
    NTRIP_STREAM(R.string.ntrip_stream, "Actiu · /@1 (@2 KB RTCM3)"),
    NTRIP_ERROR(R.string.ntrip_error, "Error NTRIP"),
    RETRYING(R.string.retrying, "@1 · Reintentant…"),
    NO_EXPORT_PHOTOS(R.string.no_export_photos, "No hi ha fotografies seleccionades per exportar."),
    NO_MOUNTPOINTS(R.string.no_mountpoints, "Cap mountpoint trobat al Sourcetable."),
    TABLE_FAILED(R.string.table_failed, "No s'ha pogut carregar el Sourcetable."),
    CUSTOM_PROFILE(R.string.custom_profile, "Perfil personalitzat"),
    CONNECTING_BT(R.string.connecting_bt, "Connectant per Bluetooth a @1…"),
    PAIRED_RECEIVER(R.string.paired_receiver, "receptor aparellat"),
    CONNECTING_BLE(R.string.connecting_ble, "Connectant BLE a @1…"),
    BLE_RECEIVER(R.string.ble_receiver, "receptor BLE"),
    CONNECTING_USB(R.string.connecting_usb, "Connectant per USB-C OTG…"),
    ENTER_TCP(R.string.enter_tcp, "Introdueix IP o host TCP"),
    CONNECTING_HOST(R.string.connecting_host, "Connectant a @1:@2…"),
    LISTENING_MOCK(R.string.listening_mock, "Escoltant Mock Location / GPS extern…"),
    DISABLED(R.string.disabled, "Desactivat"),
    CONNECTION_ERROR(R.string.connection_error, "Error de connexió"),
    RECONNECTING(R.string.reconnecting, "Reconnectant al receptor GNSS…"),
    DISCONNECTED(R.string.disconnected, "Desconnectat"),
    RTK_BT_PERMISSION(R.string.rtk_bt_permission, "Cal permís de Bluetooth per connectar el receptor GNSS."),
    BT_NO_SELECTION(R.string.bt_no_selection, "Cap receptor Bluetooth seleccionat o aparellat."),
    TCP_HOST_MISSING(R.string.tcp_host_missing, "Introdueix la IP o host del receptor TCP."),
    COMPLETE_CASTER(R.string.complete_caster, "Completa servidor i mountpoint NTRIP"),
    XMP_FAILED(R.string.xmp_failed, "No s'ha pogut actualitzar el paquet XMP de la fotografia."),
    INVALID_JPEG(R.string.invalid_jpeg, "Not a valid JPEG buffer"),
    XMP_SIZE(R.string.xmp_size, "XMP payload exceeds APP1 segment limit"),
    MOUNT_TOP(R.string.mount_top, "Suport superior (135 / 35 mm)"),
    POLE(R.string.pole, "Bastó topogràfic (350 / 40 mm)"),
    NO_OFFSET(R.string.no_offset, "Sense offset (0, 0, 0)"),
    USB_DRIVER(R.string.usb_driver, "USB Serial"),
    OTG_UNAVAILABLE(R.string.otg_unavailable, "Aquest dispositiu no suporta USB Host OTG."),
    OTG_MISSING(R.string.otg_missing, "Cap receptor GNSS USB-C OTG detectat."),
    USB_DISCONNECTED(R.string.usb_disconnected, "El dispositiu USB s'ha desconnectat."),
    USB_ACCESS(R.string.usb_access, "Cal autoritzar l'accés USB a «@1»."),
    USB_OPEN(R.string.usb_open, "No s'ha pogut obrir el port USB (@1)."),
    USB_ENDPOINTS(R.string.usb_endpoints, "No s'han trobat endpoints sèrie USB (Bulk IN/OUT)."),
    USB_CLAIM(R.string.usb_claim, "No s'ha pogut reclamar la interfície USB sèrie."),
    USB_RECEIVER_LOST(R.string.usb_receiver_lost, "Receptor USB-C desconnectat."),
    VIEWER_LIMIT(R.string.viewer_limit, "El fitxer supera el límit del visor o és buit."),
    SPLAT_SHORT(R.string.splat_short, "SPLAT truncat."),
    GAUSSIAN_FORMAT(R.string.gaussian_format, "Format Gaussian incompatible."),
    SPLAT_LIMIT(R.string.splat_limit, "El visor admet fins a @1 splats."),
    ASSET_LIMIT(R.string.asset_limit, "El fitxer supera el límit de 512 MiB o és buit."),
    UNSUPPORTED_ASSET(R.string.unsupported_asset, "Format d’actiu no compatible: @1"),
    PLY_ENDIAN(R.string.ply_endian, "Cal un PLY Gaussian binari little-endian."),
    PLY_FIRST(R.string.ply_first, "El PLY ha de començar amb l’element vertex."),
    PLY_ATTRIBUTES(R.string.ply_attributes, "El PLY no conté els atributs Gaussian."),
    PLY_LIMITS(R.string.ply_limits, "Dades PLY truncades o fora dels límits del visor."),
    PLY_HEADER(R.string.ply_header, "Capçalera PLY invàlida."),
    PLY_FORMAT(R.string.ply_format, "Format PLY no admès."),
    PLY_VERTEX(R.string.ply_vertex, "El PLY no conté cap element vertex."),
    PLY_XYZ(R.string.ply_xyz, "El PLY no conté coordenades x/y/z."),
    PLY_COUNT(R.string.ply_count, "Nombre de punts PLY fora dels límits."),
    PLY_SHORT(R.string.ply_short, "Dades PLY binàries truncades."),
    PLY_PROPERTY(R.string.ply_property, "Propietat PLY incompatible."),
    GLB_SMALL(R.string.glb_small, "Fitxer GLB massa curt."),
    GLB_SHORT(R.string.glb_short, "GLB truncat."),
    GLB_VERSION(R.string.glb_version, "Cal una malla glTF 2.0 binària (.glb)."),
    GLB_LENGTH(R.string.glb_length, "Longitud GLB invàlida o truncada."),
    TIF_SMALL(R.string.tif_small, "Fitxer GeoTIFF massa curt."),
    TIF_SHORT(R.string.tif_short, "GeoTIFF truncat."),
    TIF_HEADER(R.string.tif_header, "Capçalera GeoTIFF / TIFF invàlida."),
    SPZ_SHORT(R.string.spz_short, "SPZ truncat."),
    SPZ_VERSION(R.string.spz_version, "Cal un SPZ v2 (gzip)."),
    SPZ_LIMITS(R.string.spz_limits, "SPZ fora dels límits del visor."),
    SPZ_LENGTH(R.string.spz_length, "Dades SPZ més llargues del que indica la capçalera."),
    FILE_SIZE(R.string.file_size, "S’ha superat el límit del fitxer."),
    NATIVE_MINIMUM(R.string.native_minimum, "Calen com a mínim 3 imatges."),
    NATIVE_CAMERA(R.string.native_camera, "image refers to an unknown camera"),
    NATIVE_SCENE_MIN(R.string.native_scene_min, "Calen com a mínim 3 imatges per reconstruir l'escena."),
    NATIVE_IMAGES(R.string.native_images, "No s'han pogut llegir suficients imatges vàlides."),
    NATIVE_PARALLAX(R.string.native_parallax, "No s'ha trobat prou paral·laxi o solapament entre les imatges:"),
    NATIVE_FEATURES(R.string.native_features, "Detectant punts clau (RootSIFT)"),
    NATIVE_MATCHES(R.string.native_matches, "Emparellant imatges (RANSAC)"),
    NATIVE_SFM(R.string.native_sfm, "Registrant càmeres (SfM)"),
    NATIVE_PINHOLE(R.string.native_pinhole, "Preparant dataset COLMAP (PINHOLE)"),
    NATIVE_MVS(R.string.native_mvs, "Reconstrucció densa MVS (SGM)"),
    NATIVE_PLY(R.string.native_ply, "Exportant núvol de punts (.ply)"),
    NATIVE_GLB(R.string.native_glb, "Generant malla 3D texturitzada (.glb)"),
    NATIVE_GEO(R.string.native_geo, "Generant Ortofoto i MDS GeoTIFF (.tif)"),
    NATIVE_GS(R.string.native_gs, "Generant 3D Gaussian Splat (.ply)"),
    NATIVE_CANCEL(R.string.native_cancel, "cancelled"),
    NATIVE_CV(R.string.native_cv, "OpenCV error:"),
    NATIVE_ERROR(R.string.native_error, "Native error:"),
    NATIVE_DONE(R.string.native_done, "Completat"),
    NATIVE_DSM(R.string.native_dsm, "Generating DSM elevation model"),
    NATIVE_ORTHO(R.string.native_ortho, "Projecting true orthophoto"),
    NATIVE_TIFF_DONE(R.string.native_tiff_done, "GeoTIFF products complete"),
    NATIVE_COLMAP(R.string.native_colmap, "Preparing calibrated COLMAP dataset"),
    NATIVE_TERRAIN(R.string.native_terrain, "Triangulating 2.5D terrain mesh"),
    NATIVE_ATLAS(R.string.native_atlas, "Baking multi-view UV texture atlas"),
    NATIVE_SURFACE(R.string.native_surface, "Extracting 3D surface mesh"),
    NATIVE_ATLAS360(R.string.native_atlas360, "Baking 360° camera texture atlas"),
    NATIVE_DENSE(R.string.native_dense, "Dense matching");

    private val segments = wire.split(Regex("@[1-9]"))

    // Interpolate once, so project names containing %, $ or @ are always literal.
    fun encode(vararg args: Any?): String = buildString {
        require(args.size == segments.size - 1)
        append(segments.first())
        args.forEachIndexed { i, value -> append(value).append(segments[i + 1]) }
    }

    private val pattern = if (segments.size > 1) {
        Regex(segments.joinToString("(.+?)") { Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL)
    } else null

    fun matches(value: String) = wire == value || pattern?.matches(value) == true

    companion object {
        private val exact = entries.filter { it.pattern == null }.associateBy { it.wire }
        private val prefixes = listOf(NATIVE_CV, NATIVE_ERROR, NATIVE_PARALLAX)
        private val templates = entries.filter { it.pattern != null }
        private val titles = setOf(
            POINT_MODEL, MESH_MODEL, ORTHO_MODEL, DSM_MODEL, GS_MODEL, GS_MODEL_SPLAT, BRUSH_MODEL, CLOUD_MODEL
        )

        fun decode(value: String, model: Boolean = false): Pair<Report, List<String>>? {
            if (!model) {
                exact[value]?.let { return it to emptyList() }
                prefixes.firstOrNull { value.startsWith(it.wire) }?.let { return it to emptyList() }
            }
            for (item in if (model) titles else templates) {
                if (!value.startsWith(item.segments.first()) || !value.endsWith(item.segments.last())) continue
                val match = item.pattern?.matchEntire(value) ?: continue
                return item to match.groupValues.drop(1)
            }
            return null
        }
    }
}

private fun formatReport(
    value: String,
    model: Boolean = false,
    get: (Int, List<String>) -> String,
): String {
    val (report, arguments) = Report.decode(value, model) ?: return value
    val translated = arguments.mapIndexed { index, arg ->
        when {
            report == Report.PHOTO_COMPLETE && index == 2 ->
                arg.split(", ").joinToString(", ") { formatReport(it, get = get) }
            report == Report.RETRYING || report == Report.CONNECTING_BT || report == Report.CONNECTING_BLE ->
                formatReport(arg, get = get)
            report == Report.BRUSH_MODEL && index == 0 && arg == Report.GAUSSIAN_TITLE.wire ->
                get(Report.GAUSSIAN_TITLE.resource, emptyList())
            else -> arg
        }
    }
    return get(report.resource, translated)
}

internal fun Resources.reportText(value: String): String = formatReport(value) { id, args ->
    if (args.isEmpty()) getString(id) else getString(id, *args.toTypedArray())
}

@Composable
internal fun reportText(value: String): String {
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    return resources.reportText(value)
}

@Composable
internal fun modelTitle(value: String): String {
    val (report, args) = Report.decode(value, model = true) ?: return value
    return stringResource(report.resource, *args.toTypedArray())
}
