package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.MapPoint
import com.example.domain.navigation.RouteCoordinate
import com.example.ui.theme.AuroraColors
import com.example.ui.theme.MonoTextStyle
import kotlinx.coroutines.delay
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicBoolean

private const val LIVING_EARTH_TAG = "AuroraLivingEarth"
private const val LIVING_EARTH_ORIGIN = "https://aurora-earth.local/"

data class LivingEarthConfig(
    val weather: Int = 37,
    val water: Int = 58,
    val shine: Int = 42,
    val cityLights: Int = 82,
    val daylight: Int = 100,
    val sunAngle: Int = -78,
    val speed: Double = 1.1,
    val hover: Double = 1.1,
    val stars: Int = 42,
    val lighting: String = "orbit", // orbit | day | night
    val sun: String = "fixed",
    val drag: Boolean = true,
    val space: Boolean = true,
    val background: String = "#02040a"
)

@Composable
internal fun rememberLivingEarthFallbackBitmap(): ImageBitmap? {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            context.assets.open("living_earth/media/earth-fallback.webp").use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.onFailure {
            Log.w(LIVING_EARTH_TAG, "Unable to decode earth-fallback.webp", it)
        }.getOrNull()
    }
}

/**
 * Interactive 3D Living Earth WebGL shader viewport powered by NASA Blue Marble,
 * Black Marble nighttime city lights, dynamic drifting cloud cover, ocean specular
 * highlights, starfield backdrop, and projected AURORA city/route overlays.
 *
 * Designed to integrate alongside AURORA's Cesium 3D Terrain & MapLibre 2D viewports.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun AuroraLivingEarthView(
    markers: List<CesiumMarker> = emptyList(),
    routeCoords: List<Pair<Double, Double>> = emptyList(),
    cameraTarget: MapPoint? = null,
    liveLocation: RouteCoordinate? = null,
    autoRotate: Boolean = true,
    compactControls: Boolean = true,
    initialLighting: String = "orbit",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val fallbackBitmap = rememberLivingEarthFallbackBitmap()
    var loading by remember { mutableStateOf(true) }
    var pageLoaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var lightingMode by remember { mutableStateOf(initialLighting) }
    var cloudsEnabled by remember { mutableStateOf(true) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val viewDestroyed = remember { AtomicBoolean(true) }

    LaunchedEffect(loading, failed) {
        if (loading && !failed) {
            delay(2_500L)
            loading = false
        }
    }

    val latestMarkers by rememberUpdatedState(markers)
    val latestRoute by rememberUpdatedState(routeCoords)
    val latestTarget by rememberUpdatedState(cameraTarget)
    val latestLiveLocation by rememberUpdatedState(liveLocation)
    val latestAutoRotate by rememberUpdatedState(autoRotate)
    val latestLighting by rememberUpdatedState(lightingMode)
    val latestClouds by rememberUpdatedState(cloudsEnabled)

    val baseHtml = remember(compactControls) {
        buildLivingEarthHtml(
            config = LivingEarthConfig(
                lighting = initialLighting,
                speed = if (autoRotate) 1.1 else 0.0
            ),
            compactControls = compactControls
        )
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            if (viewDestroyed.get()) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching {
                    wv.evaluateJavascript("window.livingEarthSetPaused && window.livingEarthSetPaused(true);", null)
                    wv.onPause()
                }
                Lifecycle.Event.ON_RESUME -> runCatching {
                    wv.onResume()
                    wv.evaluateJavascript("window.livingEarthSetPaused && window.livingEarthSetPaused(false);", null)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pageLoaded, markers, routeCoords) {
        if (pageLoaded && !viewDestroyed.get()) {
            val markersJson = encodeLivingEarthMarkers(markers)
            val routeJson = encodeLivingEarthRoute(routeCoords)
            runCatching {
                webViewRef?.evaluateJavascript(
                    "window.livingEarthSetOverlay && window.livingEarthSetOverlay($markersJson, $routeJson);",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageLoaded, cameraTarget) {
        if (pageLoaded && cameraTarget != null && !viewDestroyed.get()) {
            runCatching {
                webViewRef?.evaluateJavascript(
                    "window.livingEarthFlyTo && window.livingEarthFlyTo(${cameraTarget.lat}, ${cameraTarget.lon});",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageLoaded, liveLocation) {
        if (pageLoaded && liveLocation != null && !viewDestroyed.get()) {
            runCatching {
                webViewRef?.evaluateJavascript(
                    "window.livingEarthSetLiveLocation && window.livingEarthSetLiveLocation(${liveLocation.latitude}, ${liveLocation.longitude});",
                    null
                )
            }
        }
    }

    LaunchedEffect(pageLoaded, autoRotate, lightingMode, cloudsEnabled) {
        if (pageLoaded && !viewDestroyed.get()) {
            val speed = if (autoRotate) 1.1 else 0.0
            val weather = if (cloudsEnabled) 37 else 0
            runCatching {
                webViewRef?.evaluateJavascript(
                    """window.livingEarthUpdateSettings && window.livingEarthUpdateSettings({"lighting":"$lightingMode","weather":$weather,"speed":$speed});""",
                    null
                )
            }
        }
    }

    Box(
        modifier = modifier
            .background(Color(0xFF02040A))
            .testTag("aurora_living_earth_view")
    ) {
        // Native bundled globe backdrop so the 3D card is never blank during load or crash recovery.
        if (fallbackBitmap != null && (loading || failed)) {
            Image(
                bitmap = fallbackBitmap,
                contentDescription = "3D Earth preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
                    .alpha(if (failed) 0.55f else 0.92f)
            )
        }

        if (!failed) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    viewDestroyed.set(false)
                    WebView(ctx).apply {
                        webViewRef = this
                        setBackgroundColor(AndroidColor.rgb(2, 4, 10))
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        setLayerType(View.LAYER_TYPE_NONE, null)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                        }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            setSupportZoom(false)
                        }
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN,
                                MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP,
                                MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
                        }
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val url = request?.url?.toString().orEmpty()
                                val assetName = when {
                                    url.startsWith("${LIVING_EARTH_ORIGIN}media/blue-marble.webp") -> "living_earth/media/blue-marble.webp"
                                    url.startsWith("${LIVING_EARTH_ORIGIN}media/black-marble.webp") -> "living_earth/media/black-marble.webp"
                                    url.startsWith("${LIVING_EARTH_ORIGIN}media/earth-fallback.webp") -> "living_earth/media/earth-fallback.webp"
                                    else -> null
                                }
                                if (assetName != null) {
                                    return runCatching {
                                        val bytes = context.assets.open(assetName).use { it.readBytes() }
                                        WebResourceResponse(
                                            "image/webp",
                                            "UTF-8",
                                            200,
                                            "OK",
                                            mapOf(
                                                "Access-Control-Allow-Origin" to "*",
                                                "Cache-Control" to "max-age=86400"
                                            ),
                                            ByteArrayInputStream(bytes)
                                        )
                                    }.onFailure {
                                        Log.e(LIVING_EARTH_TAG, "Failed to serve asset $assetName", it)
                                    }.getOrNull()
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = true

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (viewDestroyed.get() || failed) return
                                loading = false
                                pageLoaded = true
                                val markersJson = encodeLivingEarthMarkers(latestMarkers)
                                val routeJson = encodeLivingEarthRoute(latestRoute)
                                val target = latestTarget
                                val speed = if (latestAutoRotate) 1.1 else 0.0
                                val weather = if (latestClouds) 37 else 0
                                runCatching {
                                    view?.evaluateJavascript(
                                        """window.livingEarthUpdateSettings && window.livingEarthUpdateSettings({"lighting":"$latestLighting","weather":$weather,"speed":$speed});""",
                                        null
                                    )
                                    view?.evaluateJavascript(
                                        "window.livingEarthSetOverlay && window.livingEarthSetOverlay($markersJson, $routeJson);",
                                        null
                                    )
                                    if (target != null) {
                                        view?.evaluateJavascript(
                                            "window.livingEarthFlyTo && window.livingEarthFlyTo(${target.lat}, ${target.lon});",
                                            null
                                        )
                                    }
                                    latestLiveLocation?.let { pt ->
                                        view?.evaluateJavascript(
                                            "window.livingEarthSetLiveLocation && window.livingEarthSetLiveLocation(${pt.latitude}, ${pt.longitude});",
                                            null
                                        )
                                    }
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    loading = false
                                    failed = true
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                webViewRef = null
                                if (viewDestroyed.compareAndSet(false, true)) {
                                    runCatching {
                                        (view?.parent as? ViewGroup)?.removeView(view)
                                        view?.destroy()
                                    }
                                }
                                loading = false
                                pageLoaded = false
                                failed = true
                                return true
                            }
                        }
                        tag = baseHtml
                        loadDataWithBaseURL(
                            LIVING_EARTH_ORIGIN,
                            baseHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                onRelease = { view ->
                    webViewRef = null
                    if (viewDestroyed.compareAndSet(false, true)) {
                        runCatching {
                            view.evaluateJavascript("window.livingEarthDestroy && window.livingEarthDestroy();", null)
                            (view.parent as? ViewGroup)?.removeView(view)
                            view.stopLoading()
                            view.onPause()
                            view.clearHistory()
                            view.removeAllViews()
                            view.destroy()
                        }
                    }
                }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x6602040A))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = Color(0xCC020617),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Living Earth 3D paused",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                failed = false
                                loading = true
                            },
                            modifier = Modifier.testTag("living_earth_reload_button")
                        ) {
                            Text("Reload Globe")
                        }
                    }
                }
            }
        }

        if (loading && !failed) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Compact lighting & cloud controls (Orbit | Day | Night | Clouds)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("orbit" to "Orbit", "day" to "Day", "night" to "Night").forEach { (key, label) ->
                val active = lightingMode == key
                Surface(
                    shape = CircleShape,
                    color = if (active) Color(0xD90E7490) else Color(0xBB020617),
                    border = BorderStroke(1.dp, if (active) AuroraColors.OrbCyan else Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { lightingMode = key }
                ) {
                    Text(
                        text = label,
                        style = MonoTextStyle.copy(fontSize = 9.5.sp),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = if (cloudsEnabled) Color(0xD91D4ED8) else Color(0xBB020617),
                border = BorderStroke(1.dp, if (cloudsEnabled) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.24f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable { cloudsEnabled = !cloudsEnabled }
            ) {
                Text(
                    text = if (cloudsEnabled) "Clouds ON" else "Clouds OFF",
                    style = MonoTextStyle.copy(fontSize = 9.5.sp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Surface(
            color = Color(0xCC020617),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "LIVING EARTH 3D · Blue & Black Marble",
                color = Color.White,
                style = MonoTextStyle.copy(fontSize = 9.sp),
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}

private fun escapeLivingJson(raw: String): String = buildString {
    append('"')
    raw.forEach { ch ->
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '<' -> append("\\u003c")
            '>' -> append("\\u003e")
            else -> append(ch)
        }
    }
    append('"')
}

private fun encodeLivingEarthMarkers(markers: List<CesiumMarker>): String = buildString {
    append('[')
    markers.forEachIndexed { idx, m ->
        if (idx > 0) append(',')
        append("{\"name\":")
        append(escapeLivingJson(m.name))
        append(",\"lat\":")
        append(m.lat)
        append(",\"lon\":")
        append(m.lon)
        append(",\"color\":")
        append(escapeLivingJson(m.colorHex))
        append('}')
    }
    append(']')
}

private fun encodeLivingEarthRoute(routeCoords: List<Pair<Double, Double>>): String = buildString {
    append('[')
    routeCoords.forEachIndexed { idx, (lon, lat) ->
        if (idx > 0) append(',')
        append('[')
        append(lon)
        append(',')
        append(lat)
        append(']')
    }
    append(']')
}

private fun buildLivingEarthHtml(
    config: LivingEarthConfig,
    compactControls: Boolean
): String {
    val labelFont = if (compactControls) "10px" else "11px"
    return """<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<style>
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    height: 100%;
    overflow: hidden;
    background: ${config.background};
    touch-action: none;
    user-select: none;
    font-family: system-ui, -apple-system, BlinkMacSystemFont, sans-serif;
  }
  #stage {
    position: relative;
    width: 100%;
    height: 100%;
    display: grid;
    place-items: center;
    background: ${config.background};
    overflow: hidden;
  }
  #sky {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    z-index: 0;
  }
  #globeWrap {
    position: relative;
    width: 100%;
    height: 100%;
    z-index: 1;
  }
  #earthCanvas {
    position: relative;
    z-index: 1;
    width: 100%;
    height: 100%;
    display: block;
    touch-action: none;
  }
  #fallbackImg {
    position: absolute;
    inset: 0;
    margin: auto;
    width: 82%;
    height: 82%;
    object-fit: contain;
    clip-path: circle(44%);
    display: block;
    z-index: 0;
    pointer-events: none;
  }
  #overlaySvg {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
    z-index: 2;
  }
  #pinLabels {
    position: absolute;
    inset: 0;
    pointer-events: none;
    z-index: 3;
  }
  .pin-chip {
    position: absolute;
    transform: translate(-50%, -135%);
    background: rgba(2, 6, 23, 0.84);
    border: 1px solid rgba(148, 163, 184, 0.45);
    color: #F8FAFC;
    border-radius: 999px;
    padding: 2px 7px;
    font-size: $labelFont;
    font-weight: 600;
    white-space: nowrap;
    box-shadow: 0 2px 8px rgba(0,0,0,0.45);
  }
</style>
</head>
<body>
<div id="stage">
  <canvas id="sky"></canvas>
  <div id="globeWrap">
    <img id="fallbackImg" src="${LIVING_EARTH_ORIGIN}media/earth-fallback.webp" alt="Earth from space" />
    <canvas id="earthCanvas"></canvas>
    <svg id="overlaySvg"></svg>
    <div id="pinLabels"></div>
  </div>
</div>
<script>
(function(){
  const VERT = 'attribute vec2 vertices;void main(){gl_Position=vec4(vertices,0.,1.);}';
  const FRAG = `#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 resolution,viewAngles;
uniform sampler2D daytime,lights;
uniform vec3 sunDir;
uniform float time,weather,water,shine,nightLight,daylight,fastMode;
const float PI=3.14159265359;
mat3 yaw(float a){float s=sin(a),c=cos(a);return mat3(c,0.,-s,0.,1.,0.,s,0.,c);}
mat3 pitch(float a){float s=sin(a),c=cos(a);return mat3(1.,0.,0.,0.,c,s,0.,-s,c);}
float hash(vec3 p){p=fract(p*.3183099+vec3(.11,.47,.73))*17.;return fract(p.x*p.y*p.z*(p.x+p.y+p.z));}
float noise3(vec3 p){vec3 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),mix(hash(i+vec3(0,1,1)),hash(i+vec3(1,1,1)),f.x),f.y),f.z);}
vec3 swirl(vec3 p,vec3 axis,float spin){float along=dot(p,axis);float angle=spin*exp(-40.*(1.-along));return p*cos(angle)+cross(axis,p)*sin(angle)+axis*along*(1.-cos(angle));}
float cloudsLite(vec3 n){
  vec3 wind=yaw(time*.008)*n;
  float n1=noise3(wind*4.8);
  float n2=noise3(wind*10.4+vec3(3.1,1.7,-2.4));
  float field=0.62*n1+0.38*n2;
  float threshold=mix(.68,.46,weather);
  return smoothstep(threshold-.1,threshold+.18,field)*smoothstep(0.,.2,weather);
}
float clouds(vec3 n,float detailScale){
  if(fastMode>0.5) return cloudsLite(n);
  float jet=sin(n.y*8.);
  vec3 wind=yaw(time*.004+.025*sin(time*.05+n.y*9.))*n;
  vec3 q=yaw(.105*jet)*wind;
  q=swirl(q,normalize(vec3(-.48,.52,.70)),3.25);
  q=swirl(q,normalize(vec3(-.08,-.64,.76)),-3.15);
  q=swirl(q,normalize(vec3(.63,.53,-.57)),3.1);
  q=swirl(q,normalize(vec3(-.66,-.52,-.55)),-2.5);
  vec3 p=q*5.6;
  vec3 flow=vec3(noise3(p*.66),noise3(p*.66+3.7),noise3(p*.66-5.2))-.5;
  p+=flow*1.55;p.y*=1.65;
  float front=noise3(p);float fold=noise3(p*2.17+9.);float veil=1.-abs(2.*fold-1.);
  vec3 streak=q*vec3(26.,43.,26.)+flow*2.;
  vec3 detail=wind*vec3(28.,39.,28.)+flow*1.2+vec3(0.,time*.018,0.);
  float billows=.36*noise3(streak)+.31*noise3(detail*1.62+4.)+.21*noise3(detail*3.66-7.)+.12*mix(.5,noise3(detail*7.51),detailScale);
  float field=.40*front+.19*fold+.41*billows+.046*jet*jet;
  float threshold=mix(.70,.46,weather);
  float body=smoothstep(threshold-.085,threshold+.19,field);
  float strands=smoothstep(.59,.96,veil)*smoothstep(.30,.74,billows);
  float wisps=strands*smoothstep(threshold-.17,threshold+.14,field);
  return (body+(1.-body)*wisps*.48)*smoothstep(0.,.2,weather);
}
vec2 mapUV(vec3 n){return vec2(atan(n.x,n.z)/(2.*PI)+.5,.5-asin(clamp(n.y,-1.,1.))/PI);}
vec3 sampleMap(sampler2D map,vec2 st){
  vec2 wrapped=vec2(fract(st.x+.5)-.5,st.y);
  vec3 center=texture2D(map,st).rgb;
  vec3 edge=texture2D(map,wrapped).rgb;
  return abs(st.x-.5)>.25?edge:center;
}
void main(){
  vec2 p=(2.*gl_FragCoord.xy-resolution)/min(resolution.x,resolution.y)/.875;
  float r=length(p),aa=2.1/min(resolution.x,resolution.y);
  float frontZ=sqrt(max(0.,1.-r*r));
  vec3 n=normalize(vec3(p,frontZ));
  float whiteEdge=exp(-max(0.,r-1.)*41.)*(1.-smoothstep(1.,1.12,r));
  float rimLight=.18+.82*smoothstep(-.32,.42,dot(n,sunDir));
  vec3 air=vec3(.113,.342,.76)*whiteEdge*rimLight;
  if(r>1.+aa){gl_FragColor=vec4(air,whiteEdge*rimLight);return;}
  mat3 orientation=yaw(viewAngles.x)*pitch(viewAngles.y);
  vec3 earth=orientation*n;
  vec2 st=mapUV(earth);
  vec3 tex=max(sampleMap(daytime,st),vec3(0.0001));
  float ocean=smoothstep(.022,.13,tex.b-max(tex.r,tex.g)*1.19);
  vec3 oceanGrade=mix(vec3(.52,.94,1.1),vec3(.67,.80,1.08),water);
  vec3 albedo=mix(pow(tex,vec3(1.38))*vec3(1.14,1.15,1.13),pow(tex,vec3(1.22))*oceanGrade+vec3(.002,.018,.048)*water,ocean);
  float s=dot(n,sunDir);
  float day=smoothstep(-.13,.28,s);
  float diffuse=.055+max(0.,s)*.95;
  vec3 bright=albedo*diffuse*daylight+pow(max(albedo,vec3(0.0001)),vec3(.81))*.14;
  float highlight=pow(max(0.,dot(reflect(-sunDir,n),vec3(0,0,1))),mix(17.,95.,shine));
  float crinkle=fastMode>0.5?0.9:(.78+.22*noise3(earth*240.+vec3(time*.22)));
  bright+=vec3(.86,.93,1.)*highlight*ocean*shine*crinkle*.54;
  float city=sampleMap(lights,st).r;
  float emitted=nightLight*3.6*pow(max(0.,(city-.028)/.972),.58);
  float strength=1.-exp(-emitted);
  vec3 cityColor=mix(vec3(1.,.49,.15),vec3(1.,.86,.59),smoothstep(.16,.85,strength));
  vec3 cityGlow=cityColor*strength*(1.-smoothstep(-.22,.015,s));
  vec3 dark=vec3(.005,.014,.035)+albedo*.058;
  vec3 globe=mix(dark,bright,day);
  float lightThroughClouds=1.;
  if(weather>0.){
    float detailScale=fastMode>0.5?0.0:smoothstep(65.,280.,n.z*resolution.x*.44);
    float cloud=clouds(earth,detailScale);
    float shade=fastMode>0.5?cloud*0.4:clouds(normalize(earth+orientation*sunDir*(.008+.008*(1.-day))),detailScale);
    globe*=1.-shade*.36*day;
    float relief=clamp(cloud-shade,-.45,.45);
    float light=(.40+.60*max(0.,s))*(.76+.24*cloud)+.40*relief;
    vec3 sunlight=mix(vec3(1.,.73,.55),vec3(.96,.98,1.),smoothstep(0.,.29,s));
    vec3 litCloud=mix(vec3(.022,.04,.075),sunlight*light*daylight,day);
    globe=mix(globe,litCloud,cloud*.94);
    lightThroughClouds=1.-cloud*.63;
  }
  globe+=cityGlow*lightThroughClouds;
  float limb=pow(max(0.,1.-max(0.,n.z)),3.6);
  globe+=vec3(.06,.24,.53)*limb*rimLight*.54;
  globe+=vec3(.22,.083,.015)*exp(-pow((s-.018)*13.,2.))*limb*.37;
  float coverage=1.-smoothstep(1.-aa,1.+aa,r);
  gl_FragColor=vec4(mix(air,globe,coverage),mix(whiteEdge*rimLight,1.,coverage));
}`;

  const settings = {
    weather: ${config.weather},
    water: ${config.water},
    shine: ${config.shine},
    cityLights: ${config.cityLights},
    daylight: ${config.daylight},
    sunAngle: ${config.sunAngle},
    speed: ${config.speed},
    stars: ${config.stars},
    lighting: '${config.lighting}',
    drag: ${config.drag},
    space: ${config.space}
  };

  const stage = document.getElementById('stage');
  const sky = document.getElementById('sky');
  const canvas = document.getElementById('earthCanvas');
  const fallbackImg = document.getElementById('fallbackImg');
  const overlaySvg = document.getElementById('overlaySvg');
  const pinLabels = document.getElementById('pinLabels');

  const RAD = Math.PI / 180;
  let yaw = 0.08, pitch = 0.14;
  let targetYaw = null, targetPitch = null;
  let clock = 0, last = 0, frame = 0;
  let available = false, destroyed = false, paused = false, isSoftwareRenderer = false, firstFrameShown = false;
  let dragging = null;
  let gl = null, program = null, buffer = null, uniforms = null, textures = [];
  let overlayMarkers = [], overlayRoute = [], livePin = null;

  function showFallback() {
    available = false;
    firstFrameShown = false;
    if (frame) { cancelAnimationFrame(frame); frame = 0; }
    canvas.style.display = 'none';
    fallbackImg.style.display = 'block';
    renderPinsAndRoutes();
  }

  function hideFallbackAfterDraw() {
    if (!firstFrameShown && available) {
      firstFrameShown = true;
      fallbackImg.style.display = 'none';
      canvas.style.display = 'block';
    }
  }

  const clamp = (v, min, max) => Math.max(min, Math.min(max, v));
  const lerpAngle = (a, b, t) => {
    let diff = ((b - a + Math.PI) % (Math.PI * 2)) - Math.PI;
    if (diff < -Math.PI) diff += Math.PI * 2;
    return a + diff * t;
  };

  function drawStars() {
    if (!settings.space || !settings.stars) { sky.style.display = 'none'; return; }
    sky.style.display = 'block';
    const w = Math.max(1, stage.clientWidth);
    const h = Math.max(1, stage.clientHeight);
    if (sky.width === w && sky.height === h) return;
    sky.width = w; sky.height = h;
    const ctx = sky.getContext('2d');
    if (!ctx) return;
    let seed = 41;
    const rand = () => { seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0; return seed / 4294967296; };
    ctx.clearRect(0, 0, w, h);
    ctx.fillStyle = '#b8cfff';
    const count = Math.min(450, Math.floor((w * h) / 900));
    for (let i = 0; i < count; i++) {
      const sz = 0.6 + rand() * 1.3;
      ctx.globalAlpha = (0.2 + 0.8 * rand()) * (settings.stars / 100);
      ctx.fillRect(rand() * w, rand() * h, sz, sz);
    }
  }

  function projectGeo(latDeg, lonDeg) {
    const lat = latDeg * RAD;
    const lon = lonDeg * RAD;
    const cl = Math.cos(lat);
    const ex = cl * Math.sin(lon);
    const ey = Math.sin(lat);
    const ez = cl * Math.cos(lon);
    const ca = Math.cos(yaw), sa = Math.sin(yaw);
    const vx = ca * ex - sa * ez;
    const vy = ey;
    const vz = sa * ex + ca * ez;
    const cb = Math.cos(pitch), sb = Math.sin(pitch);
    const nx = vx;
    const ny = cb * vy - sb * vz;
    const nz = sb * vy + cb * vz;
    const cw = canvas.clientWidth || stage.clientWidth;
    const ch = canvas.clientHeight || stage.clientHeight;
    const radPx = 0.875 * Math.min(cw, ch) * 0.5;
    return { x: cw * 0.5 + nx * radPx, y: ch * 0.5 - ny * radPx, z: nz };
  }

  function renderPinsAndRoutes() {
    const cw = canvas.clientWidth || stage.clientWidth;
    const ch = canvas.clientHeight || stage.clientHeight;
    if (!cw || !ch) return;
    let svgHtml = '';
    if (overlayRoute.length >= 2) {
      let d = '';
      let drawing = false;
      for (let i = 0; i < overlayRoute.length; i++) {
        const pt = projectGeo(overlayRoute[i][1], overlayRoute[i][0]);
        if (pt.z > 0.05) {
          d += (drawing ? ' L ' : 'M ') + pt.x.toFixed(1) + ' ' + pt.y.toFixed(1);
          drawing = true;
        } else {
          drawing = false;
        }
      }
      if (d) {
        svgHtml += '<path d="' + d + '" fill="none" stroke="#38BDF8" stroke-width="2.5" stroke-linecap="round" stroke-opacity="0.9"/>';
      }
    }
    const allPins = [...overlayMarkers];
    if (livePin) allPins.push(livePin);

    let labelsHtml = '';
    allPins.forEach((m) => {
      if (!m || !Number.isFinite(m.lat) || !Number.isFinite(m.lon)) return;
      const pt = projectGeo(m.lat, m.lon);
      if (pt.z <= 0.08) return;
      const col = m.color || '#38BDF8';
      svgHtml += '<circle cx="' + pt.x.toFixed(1) + '" cy="' + pt.y.toFixed(1) + '" r="8" fill="' + col + '" fill-opacity="0.24"/>';
      svgHtml += '<circle cx="' + pt.x.toFixed(1) + '" cy="' + pt.y.toFixed(1) + '" r="4" fill="' + col + '" stroke="#ffffff" stroke-width="1.5"/>';
      if (m.name) {
        labelsHtml += '<div class="pin-chip" style="left:' + pt.x.toFixed(1) + 'px;top:' + pt.y.toFixed(1) + 'px;">' + m.name.replace(/</g,'&lt;') + '</div>';
      }
    });
    overlaySvg.innerHTML = svgHtml;
    pinLabels.innerHTML = labelsHtml;
  }

  function schedule() {
    if (!frame && available && !destroyed && !paused && !document.hidden) {
      frame = window.requestAnimationFrame(render);
    }
  }

  let softwareFrameTimer = 0;
  function render(now) {
    frame = 0;
    if (!available || destroyed || paused || document.hidden) return;
    const minFrameGapMs = isSoftwareRenderer ? 66 : 0;
    if (minFrameGapMs > 0 && now - softwareFrameTimer < minFrameGapMs) {
      schedule();
      return;
    }
    softwareFrameTimer = now;
    const elapsed = last ? clamp((now - last) / 1000, 0, 0.08) : 0;
    last = now;
    clock += elapsed;
    if (targetYaw !== null && targetPitch !== null && !dragging) {
      yaw = lerpAngle(yaw, targetYaw, 0.16);
      pitch = pitch + (targetPitch - pitch) * 0.16;
      if (Math.abs(pitch - targetPitch) < 0.005 && Math.abs(((targetYaw - yaw + Math.PI) % (Math.PI * 2)) - Math.PI) < 0.005) {
        yaw = targetYaw; pitch = targetPitch; targetYaw = null; targetPitch = null;
      }
    } else if (!dragging && settings.speed > 0) {
      yaw = (yaw + elapsed * settings.speed * 0.095) % (Math.PI * 2);
    }

    const rect = canvas.getBoundingClientRect();
    if (rect.width < 2 || rect.height < 2) { schedule(); return; }
    const maxDim = isSoftwareRenderer ? 420 : 880;
    const ratio = Math.min(window.devicePixelRatio || 1, isSoftwareRenderer ? 1.0 : 1.5, maxDim / Math.max(rect.width, rect.height));
    const w = Math.max(1, Math.round(rect.width * ratio));
    const h = Math.max(1, Math.round(rect.height * ratio));
    if (canvas.width !== w || canvas.height !== h) {
      canvas.width = w; canvas.height = h;
      gl.viewport(0, 0, w, h);
    }

    gl.useProgram(program);
    gl.uniform2f(uniforms.resolution, w, h);
    gl.uniform2f(uniforms.viewAngles, yaw, pitch);
    const baseAngle = settings.sunAngle * RAD;
    const angle = settings.lighting === 'day' ? baseAngle * 0.22 : settings.lighting === 'night' ? Math.PI + baseAngle * 0.15 : baseAngle;
    gl.uniform3f(uniforms.sunDir, Math.sin(angle) * 0.966, 0.259, Math.cos(angle) * 0.966);
    gl.uniform1f(uniforms.time, clock);
    gl.uniform1f(uniforms.weather, settings.weather / 100);
    gl.uniform1f(uniforms.water, settings.water / 100);
    gl.uniform1f(uniforms.shine, settings.shine / 100);
    gl.uniform1f(uniforms.nightLight, settings.cityLights / 100);
    gl.uniform1f(uniforms.daylight, settings.daylight / 100);
    gl.uniform1f(uniforms.fastMode, isSoftwareRenderer ? 1.0 : 0.0);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    if (!firstFrameShown) {
      if (gl.getError() !== gl.NO_ERROR) {
        showFallback();
        return;
      }
      hideFallbackAfterDraw();
    }

    renderPinsAndRoutes();
    if (settings.speed > 0 || settings.weather > 0 || targetYaw !== null || dragging) {
      schedule();
    }
  }

  function compileShader(type, src) {
    const s = gl.createShader(type);
    gl.shaderSource(s, src);
    gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s) || 'Shader error');
    return s;
  }

  function loadImage(url) {
    return new Promise((resolve, reject) => {
      const img = new Image();
      img.crossOrigin = 'anonymous';
      const timer = setTimeout(() => reject(new Error('Image timeout: ' + url)), 6000);
      img.onload = () => { clearTimeout(timer); resolve(img); };
      img.onerror = () => { clearTimeout(timer); reject(new Error('Failed image: ' + url)); };
      img.src = url;
    });
  }

  function detectSoftwareRenderer(ctx) {
    try {
      const dbg = ctx.getExtension('WEBGL_debug_renderer_info');
      const raw = dbg ? String(ctx.getParameter(dbg.UNMASKED_RENDERER_WEBGL) || '') : String(ctx.getParameter(ctx.RENDERER) || '');
      return /swiftshader|llvmpipe|software|subzero|mesa|emulator|angle.*swift/i.test(raw);
    } catch (_) {
      return true;
    }
  }

  async function init() {
    drawStars();
    renderPinsAndRoutes();
    try {
      gl = canvas.getContext('webgl', { alpha: true, antialias: false, depth: false, stencil: false, powerPreference: 'low-power', failIfMajorPerformanceCaveat: false });
      if (!gl) throw new Error('WebGL unavailable');
      isSoftwareRenderer = detectSoftwareRenderer(gl);

      canvas.addEventListener('webglcontextlost', (e) => {
        e.preventDefault();
        showFallback();
      }, false);
      canvas.addEventListener('webglcontextrestored', () => {
        if (!destroyed) init();
      }, false);

      program = gl.createProgram();
      gl.attachShader(program, compileShader(gl.VERTEX_SHADER, VERT));
      gl.attachShader(program, compileShader(gl.FRAGMENT_SHADER, FRAG));
      gl.linkProgram(program);
      if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw new Error('Program link failed');
      gl.useProgram(program);
      uniforms = Object.fromEntries(['resolution','viewAngles','sunDir','time','weather','water','shine','nightLight','daylight','fastMode'].map(k => [k, gl.getUniformLocation(program, k)]));
      buffer = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
      gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1,-1,3,-1,-1,3]), gl.STATIC_DRAW);
      const loc = gl.getAttribLocation(program, 'vertices');
      gl.enableVertexAttribArray(loc);
      gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);

      const imgs = await Promise.all([
        loadImage('${LIVING_EARTH_ORIGIN}media/blue-marble.webp'),
        loadImage('${LIVING_EARTH_ORIGIN}media/black-marble.webp')
      ]);
      if (destroyed) return;
      textures = imgs.map((img, i) => {
        const t = gl.createTexture();
        gl.activeTexture(gl.TEXTURE0 + i);
        gl.bindTexture(gl.TEXTURE_2D, t);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, img);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        if (isSoftwareRenderer) {
          gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        } else {
          gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
          gl.generateMipmap(gl.TEXTURE_2D);
        }
        gl.uniform1i(gl.getUniformLocation(program, ['daytime','lights'][i]), i);
        return t;
      });
      if (gl.getError() !== gl.NO_ERROR) throw new Error('WebGL texture error');
      available = true;
      render(performance.now());
    } catch (e) {
      showFallback();
    }
  }

  canvas.addEventListener('pointerdown', (e) => {
    if (!settings.drag) return;
    targetYaw = null; targetPitch = null;
    const rad = Math.max(1, canvas.getBoundingClientRect().width * 0.875 * 0.5);
    dragging = { id: e.pointerId, x: e.clientX, y: e.clientY, rad };
    canvas.setPointerCapture(e.pointerId);
  });
  canvas.addEventListener('pointermove', (e) => {
    if (!dragging || dragging.id !== e.pointerId) return;
    yaw -= (e.clientX - dragging.x) / dragging.rad;
    pitch = clamp(pitch - (e.clientY - dragging.y) / dragging.rad, -1.35, 1.35);
    dragging.x = e.clientX; dragging.y = e.clientY;
    schedule();
  });
  const endDrag = (e) => { if (dragging && dragging.id === e.pointerId) dragging = null; };
  ['pointerup','pointercancel','lostpointercapture'].forEach(ev => canvas.addEventListener(ev, endDrag));
  window.addEventListener('resize', () => { drawStars(); schedule(); });

  window.livingEarthFlyTo = function(latDeg, lonDeg) {
    if (!Number.isFinite(latDeg) || !Number.isFinite(lonDeg)) return;
    targetPitch = clamp(latDeg * RAD, -1.3, 1.3);
    targetYaw = lonDeg * RAD;
    schedule();
  };
  window.livingEarthSetOverlay = function(markers, route) {
    overlayMarkers = Array.isArray(markers) ? markers : [];
    overlayRoute = Array.isArray(route) ? route : [];
    renderPinsAndRoutes();
    schedule();
  };
  window.livingEarthSetLiveLocation = function(lat, lon) {
    if (Number.isFinite(lat) && Number.isFinite(lon)) {
      livePin = { name: 'YOU', lat, lon, color: '#FBBF24' };
      renderPinsAndRoutes();
    }
  };
  window.livingEarthUpdateSettings = function(next) {
    if (!next || typeof next !== 'object') return;
    Object.assign(settings, next);
    drawStars();
    schedule();
  };
  window.livingEarthSetPaused = function(p) {
    paused = !!p;
    if (!paused) { last = 0; schedule(); }
  };
  window.livingEarthDestroy = function() {
    destroyed = true;
    available = false;
    if (frame) cancelAnimationFrame(frame);
    if (gl) {
      textures.forEach(t => gl.deleteTexture(t));
      if (buffer) gl.deleteBuffer(buffer);
      if (program) gl.deleteProgram(program);
    }
  };

  init();
})();
</script>
</body>
</html>""".trimIndent()
}
