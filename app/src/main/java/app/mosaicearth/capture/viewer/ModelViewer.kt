package app.mosaicearth.capture.viewer

import androidx.compose.ui.res.stringResource
import app.mosaicearth.capture.R
import app.mosaicearth.capture.i18n.modelTitle
import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import app.mosaicearth.capture.projects.Model
import app.mosaicearth.capture.ui.MosaicBadge
import app.mosaicearth.capture.ui.MosaicCard
import app.mosaicearth.capture.ui.MosaicColors
import java.io.File
import java.util.Locale

private const val HOST = "appassets.androidplatform.net"

@Composable
fun ModelViewer(
    model: Model,
    file: File,
    previewFile: File? = null,
    uploadFree: (() -> Unit)? = null,
    export: () -> Unit,
    share: () -> Unit,
    close: () -> Unit,
) {
    val language = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].toLanguageTag()
    val latestLanguage by rememberUpdatedState(language)
    var error by remember(model.id) { mutableStateOf(false) }
    val ext = remember(model.extension) {
        model.extension.trim().trimStart('.').lowercase(Locale.ROOT)
    }
    val roleNorm = remember(model.role) {
        model.role.trim().lowercase(Locale.ROOT)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MosaicCard(padding = 12.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = close,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.models), style = MaterialTheme.typography.labelMedium)
                        }
                        MosaicBadge(text = stringResource(model.roleBadge))
                    }
                    if (model.cloudAssetId != null) {
                        MosaicBadge(
                            text = stringResource(R.string.on_myearth),
                            color = MosaicColors.Emerald,
                            containerColor = MosaicColors.EmeraldContainer,
                            icon = Icons.Default.CloudDone,
                        )
                    }
                }
                Text(
                    text = modelTitle(model.name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MosaicColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sizeMib = String.format(Locale.US, "%.2f MiB", model.bytes / (1024.0 * 1024.0))
                val geoText = if (model.latitude != null && model.longitude != null) {
                    String.format(Locale.US, " · WGS84 %.5f, %.5f", model.latitude, model.longitude)
                } else ""
                Text(
                    text = "${ext.uppercase(Locale.ROOT)} · $sizeMib$geoText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MosaicColors.TextSecondary,
                )
            }
        }

        if (!file.isFile || file.length() <= 0L) {
            MosaicCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Text(
                    text = stringResource(R.string.missing_asset),
                    color = MosaicColors.Amber,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else if (error) {
            MosaicCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Text(
                    text = stringResource(R.string.renderer_error),
                    color = MosaicColors.Amber,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            // Avoid rounded-outline RenderNode clipping around hardware-accelerated WebGL WebView
            // (prevents blank WebGL surface compositing on Android HyperOS/MIUI and Mali/Adreno GPUs).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MosaicColors.CanvasBg)
                    .border(1.dp, MosaicColors.BorderSubtle)
                    .padding(1.dp)
            ) {
                key(model.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            val modelMime = when (ext) {
                                "glb" -> "model/gltf-binary"
                                "tif", "tiff" -> "image/tiff"
                                else -> "application/octet-stream"
                            }
                            val loader = WebViewAssetLoader.Builder()
                                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
                                .addPathHandler("/model/") { path ->
                                    when {
                                        path == "scene.$ext" && file.isFile ->
                                            WebResourceResponse(
                                                modelMime,
                                                null,
                                                200,
                                                "OK",
                                                mapOf(
                                                    "Content-Length" to file.length().toString(),
                                                    "Cache-Control" to "no-store",
                                                    "Access-Control-Allow-Origin" to "https://$HOST",
                                                ),
                                                file.inputStream().buffered(64 * 1024),
                                            )
                                        path == "preview.png" && previewFile != null && previewFile.isFile ->
                                            WebResourceResponse(
                                                "image/png",
                                                null,
                                                200,
                                                "OK",
                                                mapOf(
                                                    "Content-Length" to previewFile.length().toString(),
                                                    "Cache-Control" to "no-store",
                                                    "Access-Control-Allow-Origin" to "https://$HOST",
                                                ),
                                                previewFile.inputStream().buffered(32 * 1024),
                                            )
                                        else -> null
                                    }
                                }.build()

                            val targetUrl =
                                "https://$HOST/assets/viewer/index.html" +
                                    "?format=${Uri.encode(ext)}&role=${Uri.encode(roleNorm)}&lang=${Uri.encode(language)}"

                            WebView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(AndroidColor.parseColor("#090F0B"))
                                configureViewer()
                                setOnTouchListener { v, ev ->
                                    when (ev.actionMasked) {
                                        MotionEvent.ACTION_DOWN,
                                        MotionEvent.ACTION_POINTER_DOWN,
                                        MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                    }
                                    false
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(cm: ConsoleMessage): Boolean {
                                        if (cm.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                            Log.e("MosaicViewer", "${cm.message()} @ ${cm.sourceId()}:${cm.lineNumber()}")
                                        }
                                        return true
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView, url: String) {
                                        if (url == targetUrl) view.applyLanguage(latestLanguage)
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                                    override fun shouldInterceptRequest(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): WebResourceResponse? {
                                        val uri = request.url
                                        val scheme = uri.scheme?.lowercase(Locale.ROOT)
                                        // Allow internal in-memory blob: and data: URLs (used by GLB textures & Gaussian Splat Web Workers)
                                        if (scheme == "blob" || scheme == "data") {
                                            return null
                                        }
                                        val allowedPaths = setOf(
                                            "/assets/viewer/index.html",
                                            "/assets/viewer/bundle.js",
                                            "/model/scene.$ext",
                                            "/model/preview.png",
                                        )
                                        if (scheme == "https" && uri.host == HOST && uri.port == -1 && uri.path in allowedPaths) {
                                            loader.shouldInterceptRequest(uri)?.let { return it }
                                        }
                                        return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView,
                                        detail: RenderProcessGoneDetail
                                    ): Boolean {
                                        error = true
                                        return true
                                    }
                                }

                                // Defer loadUrl until WebView has real layout dimensions (> 0x0) so Three.js & GaussianSplats3D
                                // never initialize with 0x0 render targets or NaN camera aspect ratios.
                                if (width > 0 && height > 0) {
                                    loadUrl(targetUrl)
                                } else {
                                    var urlLoaded = false
                                    addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
                                        if (!urlLoaded && (right - left) > 0 && (bottom - top) > 0) {
                                            urlLoaded = true
                                            v.post { loadUrl(targetUrl) }
                                        }
                                    }
                                }
                            }
                        },
                        update = { it.applyLanguage(language) },
                        onRelease = { webView ->
                            webView.stopLoading()
                            webView.loadUrl("about:blank")
                            webView.destroy()
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uploadFree != null) {
                Button(
                    onClick = uploadFree,
                    modifier = Modifier.weight(1.4f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MosaicColors.Lime,
                        contentColor = MosaicColors.OnLime,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (model.cloudAssetId != null) stringResource(R.string.update_myearth) else stringResource(R.string.upload_free),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            OutlinedButton(
                onClick = export,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.export), maxLines = 1)
            }
            OutlinedButton(
                onClick = share,
                modifier = Modifier.height(46.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.share), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun WebView.configureViewer() {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
}


// Pass the full locale tag; the viewer's viewerLanguage() normalizes all 18 locales
// (zh-Hant/zh-TW/zh-HK/zh-MO -> zh-TW, pt-PT -> pt-BR, unknown -> en). Keep WebGL intact.
private fun WebView.applyLanguage(language: String) {
    val tag = language.replace("'", "").replace("\\", "")
    evaluateJavascript("window.setViewerLanguage && window.setViewerLanguage('$tag')", null)
}
