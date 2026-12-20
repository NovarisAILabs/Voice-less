package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.widgets.HydratedGalleryItem
import com.example.data.widgets.buildSandboxedWidgetDocument
import com.example.domain.model.GenerativeBlock
import com.example.domain.model.MapPin
import com.example.domain.model.MapPoint
import com.example.domain.model.RouteStep
import com.example.domain.model.SpatialMapData
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.LocalAuroraColors
import com.example.ui.theme.MonoTextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

private data class ExpandedPlaceRequest(
    val name: String,
    val lat: Double,
    val lng: Double
)

private data class GalleryModalState(
    val items: List<HydratedGalleryItem>,
    val startIndex: Int
)

private val galleryHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
}

private class AuroraWidgetJsBridge(
    private val mainHandler: Handler,
    private val onOpenGallery: (List<HydratedGalleryItem>, Int) -> Unit,
    private val onExpandMap: (String, Double, Double) -> Unit
) {
    @JavascriptInterface
    fun openGallery(galleryJson: String, startIndex: Int) {
        val parsed = runCatching {
            val arr = JSONArray(galleryJson)
            buildList {
                for (i in 0 until arr.length().coerceAtMost(12)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.startsWith("https://", ignoreCase = true)) {
                        add(
                            HydratedGalleryItem(
                                url = url,
                                caption = obj.optString("caption").ifBlank { "Photo ${i + 1}" },
                                source = obj.optString("source").ifBlank { "Wikimedia Commons" }
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            val safeIndex = startIndex.coerceIn(0, parsed.lastIndex)
            mainHandler.post { onOpenGallery(parsed, safeIndex) }
        }
    }

    @JavascriptInterface
    fun expandMap(placeName: String, lat: Double, lng: Double) {
        val cleanName = placeName.trim().ifBlank { "Selected Place" }.take(96)
        val safeLat = if (lat.isFinite()) lat.coerceIn(-85.0, 85.0) else 6.3350
        val safeLng = if (lng.isFinite()) lng.coerceIn(-180.0, 180.0) else 5.6037
        mainHandler.post { onExpandMap(cleanName, safeLat, safeLng) }
    }
}

/**
 * Clean, borderless inline visual renderer matching ChatGPT's editorial place & photo layout:
 * - Zero outer card wrapper box or "Visual Guide · Interactive Visual Card" header.
 * - Full-screen swipeable photo gallery when tapping any collage photo or `+N photos` badge.
 * - Expanded full-screen place view with Google Maps streaming, 2D route map, & Living Earth 3D.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun AuroraWidgetSandboxCard(
    widget: GenerativeBlock.AutonomousWidget,
    modifier: Modifier = Modifier,
    onOpenMapStudio: ((placeName: String, lat: Double, lng: Double) -> Unit)? = null
) {
    val ext = LocalAuroraColors.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val htmlDocument = remember(widget.id, widget.html, ext.isDark) {
        buildSandboxedWidgetDocument(widget.html, ext.isDark)
    }

    var contentHeightDp by remember(widget.id) { mutableIntStateOf(260) }
    var rendererFailed by remember(widget.id) { mutableStateOf(false) }
    var webViewRef by remember(widget.id) { mutableStateOf<WebView?>(null) }
    var measureTrigger by remember(widget.id) { mutableIntStateOf(0) }
    var galleryModal by remember(widget.id) { mutableStateOf<GalleryModalState?>(null) }
    var expandedPlace by remember(widget.id) { mutableStateOf<ExpandedPlaceRequest?>(null) }

    fun requestHeightMeasure(view: WebView?) {
        val wv = view ?: return
        wv.evaluateJavascript(
            "(function(){var r=document.getElementById('aurora-root');var h=r?r.scrollHeight:document.body.scrollHeight;return Math.max(h,document.documentElement.scrollHeight)||240;})()"
        ) { raw ->
            val parsed = raw?.trim()?.replace("\"", "")?.toFloatOrNull()
            if (parsed != null && parsed > 40f) {
                contentHeightDp = parsed.toInt().coerceIn(140, 1400)
            }
        }
    }

    LaunchedEffect(widget.id, measureTrigger) {
        delay(180)
        requestHeightMeasure(webViewRef)
        delay(500)
        requestHeightMeasure(webViewRef)
        delay(1100)
        requestHeightMeasure(webViewRef)
    }

    DisposableEffect(widget.id) {
        onDispose {
            runCatching {
                webViewRef?.apply {
                    stopLoading()
                    removeJavascriptInterface("AuroraWidgetBridge")
                    loadUrl("about:blank")
                    clearHistory()
                    removeAllViews()
                    destroy()
                }
            }
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("aurora_widget_card")
    ) {
        if (rendererFailed) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ext.surfaceHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Visual layout paused to keep chat responsive.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Tap regenerate to reload photos and interactive map.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(contentHeightDp.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        overScrollMode = WebView.OVER_SCROLL_NEVER

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = false
                            databaseEnabled = false
                            allowFileAccess = false
                            allowContentAccess = false
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = false
                            setSupportMultipleWindows(false)
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            builtInZoomControls = false
                            displayZoomControls = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                        }

                        addJavascriptInterface(
                            AuroraWidgetJsBridge(
                                mainHandler = mainHandler,
                                onOpenGallery = { items, startIdx ->
                                    galleryModal = GalleryModalState(items, startIdx)
                                },
                                onExpandMap = { name, lat, lng ->
                                    expandedPlace = ExpandedPlaceRequest(name, lat, lng)
                                }
                            ),
                            "AuroraWidgetBridge"
                        )

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = true

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                requestHeightMeasure(view)
                                measureTrigger++
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                webViewRef = null
                                view?.let { deadView ->
                                    runCatching {
                                        (deadView.parent as? ViewGroup)?.removeView(deadView)
                                        deadView.destroy()
                                    }
                                }
                                rendererFailed = true
                                return true
                            }
                        }

                        setOnTouchListener { v, event ->
                            if (event.action == MotionEvent.ACTION_UP || event.action == MotionEvent.ACTION_CANCEL) {
                                v.postDelayed({ requestHeightMeasure(this) }, 160L)
                            }
                            false
                        }

                        webViewRef = this
                        tag = htmlDocument.hashCode()
                        loadDataWithBaseURL(
                            "https://aurora-widget.local/",
                            htmlDocument,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                update = { view ->
                    val newTag = htmlDocument.hashCode()
                    if (view.tag != newTag) {
                        view.tag = newTag
                        view.loadDataWithBaseURL(
                            "https://aurora-widget.local/",
                            htmlDocument,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                }
            )
        }
    }

    galleryModal?.let { state ->
        FullscreenSwipeableGalleryDialog(
            items = state.items,
            initialIndex = state.startIndex,
            onDismiss = { galleryModal = null }
        )
    }

    expandedPlace?.let { place ->
        ExpandedPlaceMapDialog(
            place = place,
            onDismiss = { expandedPlace = null },
            onOpenMapStudio = onOpenMapStudio?.let { callback ->
                {
                    expandedPlace = null
                    callback(place.name, place.lat, place.lng)
                }
            }
        )
    }
}

@Composable
private fun FullscreenSwipeableGalleryDialog(
    items: List<HydratedGalleryItem>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size }
    )
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("fullscreen_photo_gallery"),
            color = Color(0xFF040711)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val item = items[page]
                    var bitmap by remember(item.url) { mutableStateOf<Bitmap?>(null) }
                    var loadFailed by remember(item.url) { mutableStateOf(false) }

                    LaunchedEffect(item.url) {
                        val loaded = withContext(Dispatchers.IO) {
                            runCatching {
                                val req = Request.Builder()
                                    .url(item.url)
                                    .header("User-Agent", "AuroraAndroidAssistant/2.0")
                                    .build()
                                galleryHttpClient.newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful) null
                                    else resp.body?.bytes()?.let { bytes ->
                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                    }
                                }
                            }.getOrNull()
                        }
                        if (loaded != null) {
                            bitmap = loaded
                        } else {
                            loadFailed = true
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            bitmap != null -> {
                                Image(
                                    bitmap = bitmap!!.asImageBitmap(),
                                    contentDescription = item.caption,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                            loadFailed -> {
                                Text(
                                    text = "Unable to load photo",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            else -> {
                                CircularProgressIndicator(color = AuroraColors.OrbCyan)
                            }
                        }
                    }
                }

                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xB30F172A),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${items.size}",
                            style = MonoTextStyle.copy(fontSize = 12.sp),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xB30F172A))
                            .testTag("close_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close photo gallery",
                            tint = Color.White
                        )
                    }
                }

                // Bottom Caption & Pager Arrows
                val current = items.getOrNull(pagerState.currentPage)
                Surface(
                    color = Color(0xCC0B1120),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = current?.caption ?: "",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current?.source ?: "Wikimedia Commons",
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraColors.OrbCyan
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = {
                                    val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                                    scope.launch { pagerState.animateScrollToPage(prev) }
                                },
                                enabled = pagerState.currentPage > 0,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Previous photo",
                                    tint = if (pagerState.currentPage > 0) Color.White else Color.Gray
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = (pagerState.currentPage + 1).coerceAtMost(items.lastIndex)
                                    scope.launch { pagerState.animateScrollToPage(next) }
                                },
                                enabled = pagerState.currentPage < items.lastIndex,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Next photo",
                                    tint = if (pagerState.currentPage < items.lastIndex) Color.White else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExpandedPlaceMapDialog(
    place: ExpandedPlaceRequest,
    onDismiss: () -> Unit,
    onOpenMapStudio: (() -> Unit)?
) {
    val context = LocalContext.current
    var mapMode by remember { mutableStateOf("google_stream") } // google_stream | map_2d | living_earth

    val placeMapData = remember(place) {
        SpatialMapData(
            title = place.name,
            initialMode = "2d",
            origin = MapPoint(place.name, place.lat, place.lng),
            destination = MapPoint(place.name, place.lat, place.lng),
            distance = "Pinned Location",
            eta = "Ready to navigate",
            traffic = "Live",
            steps = listOf(
                RouteStep(
                    id = 1,
                    title = "Destination: ${place.name}",
                    distance = "%.4f, %.4f".format(place.lat, place.lng),
                    voiceGuidance = "Navigate to ${place.name}."
                )
            ),
            pins = listOf(MapPin(place.name, "Place", 0.5f, 0.5f))
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("expanded_place_map_dialog"),
            color = Color(0xFF050914)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when (mapMode) {
                    "google_stream" -> {
                        val embedUrl = remember(place) {
                            "https://maps.google.com/maps?q=${place.lat},${place.lng}&t=m&z=15&output=embed"
                        }
                        var isStreamLoading by remember { mutableStateOf(true) }
                        var streamRendererFailed by remember { mutableStateOf(false) }
                        if (streamRendererFailed) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Map renderer restarted",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Switch to 2D Map or reload the Google Maps preview.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        streamRendererFailed = false
                                        isStreamLoading = true
                                    },
                                    modifier = Modifier.testTag("retry_expanded_map_button")
                                ) {
                                    Text("Reload Map")
                                }
                            }
                        } else {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        setBackgroundColor(AndroidColor.rgb(5, 9, 20))
                                        setLayerType(android.view.View.LAYER_TYPE_NONE, null)
                                        settings.apply {
                                            javaScriptEnabled = true
                                            domStorageEnabled = true
                                            allowFileAccess = false
                                            allowContentAccess = false
                                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            loadWithOverviewMode = true
                                            useWideViewPort = true
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                isStreamLoading = false
                                            }

                                            override fun onRenderProcessGone(
                                                view: WebView?,
                                                detail: RenderProcessGoneDetail?
                                            ): Boolean {
                                                view?.let { deadView ->
                                                    runCatching {
                                                        (deadView.parent as? ViewGroup)?.removeView(deadView)
                                                        deadView.destroy()
                                                    }
                                                }
                                                isStreamLoading = false
                                                streamRendererFailed = true
                                                return true
                                            }
                                        }
                                        loadUrl(embedUrl)
                                    }
                                },
                                onRelease = { view ->
                                    runCatching {
                                        (view.parent as? ViewGroup)?.removeView(view)
                                        view.stopLoading()
                                        view.loadUrl("about:blank")
                                        view.removeAllViews()
                                        view.destroy()
                                    }
                                }
                            )
                            if (isStreamLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center),
                                    color = AuroraColors.OrbCyan
                                )
                            }
                        }
                    }
                    "map_2d" -> {
                        AuroraOpenMapViewport(
                            mapData = placeMapData,
                            activeStepId = 1,
                            cameraTarget = placeMapData.destination,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        AuroraLivingEarthView(
                            markers = listOf(CesiumMarker(place.name, place.lat, place.lng, "#38bdf8")),
                            cameraTarget = placeMapData.destination,
                            autoRotate = false,
                            compactControls = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Top Mode Bar & Close Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xD90F172A),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                "google_stream" to "Google Maps",
                                "map_2d" to "2D Route",
                                "living_earth" to "3D Earth"
                            ).forEach { (key, label) ->
                                val selected = mapMode == key
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(if (selected) AuroraColors.OrbCyan else Color.Transparent)
                                        .clickable { mapMode = key }
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color(0xFF020617) else Color.White
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xD90F172A))
                            .testTag("close_expanded_map_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close expanded map",
                            tint = Color.White
                        )
                    }
                }

                // Bottom Place Summary Overlay Card
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    color = Color(0xEB0B1120),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = AuroraColors.OrbCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = place.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Coordinates · ${"%.4f".format(place.lat)}, ${"%.4f".format(place.lng)}",
                                    style = MonoTextStyle.copy(fontSize = 11.sp),
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val encoded = Uri.encode(place.name)
                                    val navUri = Uri.parse(
                                        "https://www.google.com/maps/dir/?api=1&destination=${place.lat},${place.lng}&destination_place_id=$encoded"
                                    )
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, navUri)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Google Maps Nav", style = MaterialTheme.typography.labelMedium)
                            }

                            if (onOpenMapStudio != null) {
                                FilledTonalButton(
                                    onClick = onOpenMapStudio,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Map Studio", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Progressive loading card shown below streamed text while Aurora is generating
 * an `<aurora-widget>` visual layout.
 */
@Composable
fun WidgetGeneratingShimmerCard(
    label: String = "Preparing photos & visual guide...",
    modifier: Modifier = Modifier
) {
    val ext = LocalAuroraColors.current
    val pulse = rememberInfiniteTransition(label = "widget_shimmer")
    val alpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "widget_shimmer_alpha"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ext.surfaceHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .alpha(alpha)
            .testTag("widget_generating_indicator")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(112.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(53.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        )
                    }
                }
            }
        }
    }
}
