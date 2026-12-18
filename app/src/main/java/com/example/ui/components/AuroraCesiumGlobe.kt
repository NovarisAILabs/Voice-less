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
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.example.domain.model.MapPoint
import com.example.domain.model.SpatialMapData
import com.example.domain.navigation.RouteCoordinate
import com.example.ui.theme.MonoTextStyle
import kotlin.math.PI
import kotlin.math.pow

private const val CESIUM_TAG = "AuroraCesiumGlobe"

data class CesiumMarker(
    val name: String,
    val lat: Double,
    val lon: Double,
    val colorHex: String = "#38bdf8"
)

internal fun zoomToCesiumAltitudeMeters(flyZoom: Float): Double {
    val clamped = flyZoom.coerceIn(0.8f, 18.0f).toDouble()
    // Zoom ~1.5 -> ~9,500 km whole globe; Zoom ~4 -> ~2,100 km; Zoom ~10 -> ~50 km; Zoom ~14 -> ~8 km
    return (16_000_000.0 / 2.0.pow(clamped - 0.8)).coerceIn(2_500.0, 18_500_000.0)
}

internal fun resolveCesiumIonToken(): String =
    BuildConfig.CESIUM_ION_TOKEN
        .takeUnless { it == "__AURORA_OPTIONAL_EMPTY__" || it.startsWith("MY_") }
        ?.trim()
        .orEmpty()

/**
 * CesiumJS 3D Earth viewport for spatial route views and full Map Studio.
 * Uses Cesium ion satellite imagery, World Terrain and OSM 3D Buildings when configured;
 * retains OpenStreetMap cartography on a WGS84 ellipsoid when no ion token is present.
 */
@Composable
fun AuroraCesiumGlobeView(
    mapData: SpatialMapData,
    cameraTarget: MapPoint? = null,
    roadRoute: List<RouteCoordinate>? = null,
    liveLocation: RouteCoordinate? = null,
    modifier: Modifier = Modifier,
    compactControls: Boolean = false,
    autoRotate: Boolean = false
) {
    val markers = remember(mapData.origin, mapData.destination) {
        listOf(
            CesiumMarker(mapData.origin.name, mapData.origin.lat, mapData.origin.lon, "#38bdf8"),
            CesiumMarker(mapData.destination.name, mapData.destination.lat, mapData.destination.lon, "#34d399")
        )
    }
    val routeCoords = remember(mapData.origin, mapData.destination, mapData.routePolyline, roadRoute) {
        when {
            !roadRoute.isNullOrEmpty() && roadRoute.size >= 2 ->
                roadRoute.map { it.longitude to it.latitude }
            mapData.routePolyline.size >= 2 ->
                mapData.routePolyline.map { it.lon to it.lat }
            else ->
                listOf(
                    mapData.origin.lon to mapData.origin.lat,
                    mapData.destination.lon to mapData.destination.lat
                )
        }
    }

    AuroraCesiumCoreView(
        markers = markers,
        routeCoords = routeCoords,
        cameraTarget = cameraTarget,
        flyAltitudeMeters = 18_000.0,
        frameRouteBounds = cameraTarget == null,
        liveLocation = liveLocation,
        compactControls = compactControls,
        autoRotate = autoRotate,
        modifier = modifier
    )
}

/**
 * CesiumJS 3D Earth viewport for chat location previews, Live Cards, and city/globe fly-to views.
 */
@Composable
fun AuroraCesiumEarthView(
    initialLonRad: Float = 0.08f,
    initialLatRad: Float = 0.15f,
    flyZoom: Float = 1.65f,
    cities: List<GlobeCityPin> = emptyList(),
    routeArc: Pair<MapPoint, MapPoint>? = null,
    autoRotate: Boolean = true,
    compactControls: Boolean = true,
    modifier: Modifier = Modifier
) {
    val lonDeg = remember(initialLonRad) { (initialLonRad * 180.0 / PI).coerceIn(-180.0, 180.0) }
    val latDeg = remember(initialLatRad) { (initialLatRad * 180.0 / PI).coerceIn(-85.0, 85.0) }
    val altitudeMeters = remember(flyZoom) { zoomToCesiumAltitudeMeters(flyZoom) }

    val markers = remember(cities, routeArc) {
        buildList {
            cities.forEach { city ->
                val hex = String.format("#%06X", 0xFFFFFF and city.color.toArgb())
                add(CesiumMarker(city.name, city.lat, city.lon, hex))
            }
            if (routeArc != null && cities.isEmpty()) {
                add(CesiumMarker(routeArc.first.name, routeArc.first.lat, routeArc.first.lon, "#38bdf8"))
                add(CesiumMarker(routeArc.second.name, routeArc.second.lat, routeArc.second.lon, "#34d399"))
            }
        }
    }

    val routeCoords = remember(routeArc) {
        if (routeArc != null) {
            listOf(
                routeArc.first.lon to routeArc.first.lat,
                routeArc.second.lon to routeArc.second.lat
            )
        } else emptyList()
    }

    val target = remember(latDeg, lonDeg, cities) {
        val primaryName = cities.firstOrNull()?.name ?: "Earth View"
        MapPoint(primaryName, latDeg, lonDeg)
    }

    AuroraCesiumCoreView(
        markers = markers,
        routeCoords = routeCoords,
        cameraTarget = target,
        flyAltitudeMeters = altitudeMeters,
        frameRouteBounds = routeArc != null && flyZoom <= 2.2f,
        liveLocation = null,
        compactControls = compactControls,
        autoRotate = autoRotate,
        modifier = modifier
    )
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun AuroraCesiumCoreView(
    markers: List<CesiumMarker>,
    routeCoords: List<Pair<Double, Double>>,
    cameraTarget: MapPoint?,
    flyAltitudeMeters: Double,
    frameRouteBounds: Boolean,
    liveLocation: RouteCoordinate?,
    compactControls: Boolean,
    autoRotate: Boolean,
    modifier: Modifier = Modifier
) {
    val ionToken = remember { resolveCesiumIonToken() }
    var loading by remember { mutableStateOf(true) }
    var pageLoaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val latestMarkers by rememberUpdatedState(markers)
    val latestRoute by rememberUpdatedState(routeCoords)
    val latestTarget by rememberUpdatedState(cameraTarget)
    val latestAltitude by rememberUpdatedState(flyAltitudeMeters)
    val latestFrameBounds by rememberUpdatedState(frameRouteBounds)
    val latestLiveLocation by rememberUpdatedState(liveLocation)
    val latestAutoRotate by rememberUpdatedState(autoRotate)

    val initialHtml = remember(ionToken, compactControls) {
        buildCesiumGlobeHtml(
            markers = markers,
            routeCoords = routeCoords,
            cameraTarget = cameraTarget,
            flyAltitudeMeters = flyAltitudeMeters,
            frameRouteBounds = frameRouteBounds,
            cesiumIonToken = ionToken,
            compactControls = compactControls,
            autoRotate = autoRotate
        )
    }

    LaunchedEffect(pageLoaded, markers, routeCoords, frameRouteBounds) {
        if (pageLoaded) {
            val markersJs = encodeMarkersJson(markers)
            val routeJs = encodeRouteArrayJson(routeCoords)
            webViewRef?.evaluateJavascript(
                "window.auroraUpdateScene && window.auroraUpdateScene($markersJs, $routeJs, $frameRouteBounds);",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, cameraTarget, flyAltitudeMeters) {
        if (pageLoaded && cameraTarget != null) {
            val targetJson = encodeTargetJson(cameraTarget)
            webViewRef?.evaluateJavascript(
                "window.auroraFlyTo && window.auroraFlyTo($targetJson, $flyAltitudeMeters);",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, liveLocation) {
        if (pageLoaded && liveLocation != null) {
            val payload = """{"lat":${liveLocation.latitude},"lon":${liveLocation.longitude}}"""
            webViewRef?.evaluateJavascript(
                "window.auroraSetLivePosition && window.auroraSetLivePosition($payload);",
                null
            )
        }
    }

    LaunchedEffect(pageLoaded, autoRotate) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript(
                "window.auroraSetAutoRotate && window.auroraSetAutoRotate($autoRotate);",
                null
            )
        }
    }

    Box(modifier = modifier.testTag("aurora_cesium_globe_view")) {
        if (!failed) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        webViewRef = this
                        setBackgroundColor(AndroidColor.rgb(3, 8, 20))
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        setLayerType(View.LAYER_TYPE_NONE, null)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            cacheMode = WebSettings.LOAD_DEFAULT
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
                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                pageLoaded = true
                                val target = latestTarget
                                val markersJs = encodeMarkersJson(latestMarkers)
                                val routeJs = encodeRouteArrayJson(latestRoute)
                                view?.evaluateJavascript(
                                    "window.auroraUpdateScene && window.auroraUpdateScene($markersJs, $routeJs, ${latestFrameBounds});",
                                    null
                                )
                                if (target != null) {
                                    view?.evaluateJavascript(
                                        "window.auroraFlyTo && window.auroraFlyTo(${encodeTargetJson(target)}, $latestAltitude);",
                                        null
                                    )
                                }
                                latestLiveLocation?.let { point ->
                                    view?.evaluateJavascript(
                                        """window.auroraSetLivePosition && window.auroraSetLivePosition({"lat":${point.latitude},"lon":${point.longitude}});""",
                                        null
                                    )
                                }
                                view?.evaluateJavascript(
                                    "window.auroraSetAutoRotate && window.auroraSetAutoRotate($latestAutoRotate);",
                                    null
                                )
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
                                val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    detail?.didCrash() == true
                                } else true
                                Log.w(CESIUM_TAG, "Cesium WebView renderer process terminated cleanly (crashed=$crashed)")
                                webViewRef = null
                                view?.let { deadView ->
                                    (deadView.parent as? ViewGroup)?.removeView(deadView)
                                    runCatching { deadView.destroy() }
                                }
                                loading = false
                                pageLoaded = false
                                failed = true
                                return true
                            }
                        }
                        tag = initialHtml
                        loadDataWithBaseURL(
                            "https://aurora.local/",
                            initialHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                update = { view ->
                    if (!failed && view.tag != initialHtml) {
                        loading = true
                        pageLoaded = false
                        view.tag = initialHtml
                        view.loadDataWithBaseURL(
                            "https://aurora.local/",
                            initialHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                onRelease = { view ->
                    webViewRef = null
                    runCatching {
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.stopLoading()
                        view.onPause()
                        view.clearHistory()
                        view.loadUrl("about:blank")
                        view.removeAllViews()
                        view.destroy()
                    }
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF030814))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "3D Earth Globe Paused",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Renderer recovered cleanly from hardware context pressure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        failed = false
                        loading = true
                    },
                    modifier = Modifier.testTag("cesium_retry_button")
                ) {
                    Text("Reload 3D Globe")
                }
            }
        }

        if (loading && !failed) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Surface(
            color = Color(0xCC020617),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = when {
                    failed -> "Cesium unavailable · check connection"
                    ionToken.isNotBlank() -> "CESIUM 3D · Ion Terrain & Imagery"
                    else -> "CESIUM 3D · © OpenStreetMap fallback"
                },
                color = Color.White,
                style = MonoTextStyle.copy(fontSize = 9.sp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}

private fun escapeJsonString(raw: String): String {
    val sb = StringBuilder(raw.length + 4)
    sb.append('"')
    raw.forEach { ch ->
        when (ch) {
            '\\' -> sb.append("\\\\")
            '"' -> sb.append("\\\"")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            '<' -> sb.append("\\u003c")
            '>' -> sb.append("\\u003e")
            else -> if (ch.code < 0x20) sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
        }
    }
    sb.append('"')
    return sb.toString()
}

private fun encodeMarkersJson(markers: List<CesiumMarker>): String = buildString {
    append('[')
    markers.forEachIndexed { idx, marker ->
        if (idx > 0) append(',')
        append("{\"name\":")
        append(escapeJsonString(marker.name))
        append(",\"lat\":")
        append(marker.lat)
        append(",\"lon\":")
        append(marker.lon)
        append(",\"color\":")
        append(escapeJsonString(marker.colorHex))
        append('}')
    }
    append(']')
}

private fun encodeTargetJson(target: MapPoint?): String {
    if (target == null) return "null"
    return "{\"name\":${escapeJsonString(target.name)},\"lat\":${target.lat},\"lon\":${target.lon}}"
}

private fun encodeRouteArrayJson(routeCoords: List<Pair<Double, Double>>): String = buildString {
    append('[')
    routeCoords.forEachIndexed { idx, (lon, lat) ->
        if (idx > 0) append(',')
        append(lon)
        append(',')
        append(lat)
    }
    append(']')
}

internal fun buildCesiumGlobeHtml(
    markers: List<CesiumMarker>,
    routeCoords: List<Pair<Double, Double>>,
    cameraTarget: MapPoint?,
    flyAltitudeMeters: Double,
    frameRouteBounds: Boolean,
    cesiumIonToken: String,
    compactControls: Boolean = false,
    autoRotate: Boolean = false
): String {
    val markersJson = encodeMarkersJson(markers)
    val targetJson = encodeTargetJson(cameraTarget)
    val ionTokenJson = escapeJsonString(cesiumIonToken.trim())
    val routeJson = encodeRouteArrayJson(routeCoords)
    val controlsCss = if (compactControls) {
        "#controls{position:absolute;z-index:5;right:6px;top:6px;max-width:190px;display:flex;flex-wrap:wrap;justify-content:flex-end;gap:4px}#controls button{border:1px solid #ffffff44;background:#08152ddd;color:#fff;border-radius:14px;min-width:28px;min-height:26px;padding:0 7px;font-size:9px;font-weight:600}"
    } else {
        "#controls{position:absolute;z-index:5;right:10px;top:10px;display:flex;flex-direction:column;gap:6px;align-items:flex-end}#controls button{border:1px solid #ffffff44;background:#08152ddd;color:#fff;border-radius:18px;min-width:38px;min-height:36px;padding:0 10px;font-size:11px;font-weight:600}"
    }

    return """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/><link rel="stylesheet" href="https://cesium.com/downloads/cesiumjs/releases/1.127/Build/Cesium/Widgets/widgets.css"/><style>html,body,#cesiumContainer{width:100%;height:100%;margin:0;padding:0;overflow:hidden;background:#030814}.cesium-widget-credits{font-size:9px !important;opacity:.88;max-width:58% !important}${controlsCss}#controls button.active{background:#0e7490ee;border-color:#67e8f9}#dataStatus{position:absolute;z-index:5;left:8px;top:8px;max-width:52%;border:1px solid #ffffff33;background:#08152ddd;color:#e2e8f0;border-radius:12px;padding:5px 8px;font:9px sans-serif}#error{display:none;position:absolute;inset:0;z-index:8;background:#030814;color:#fff;font:14px sans-serif;align-items:center;justify-content:center;text-align:center;padding:24px}</style></head><body><div id="cesiumContainer"></div><div id="dataStatus">OPEN MAP · ELLIPSOID</div><div id="controls"><button id="satellite" aria-label="Toggle satellite imagery">SATELLITE</button><button id="cartography" aria-label="Toggle map cartography" class="active">MAP</button><button id="buildings" aria-label="Toggle 3D buildings">BUILDINGS</button><button id="zoomIn" aria-label="Zoom in">+</button><button id="zoomOut" aria-label="Zoom out">−</button><button id="home" aria-label="Frame route">⌖</button></div><div id="error">The 3D globe could not load. Check your internet connection and try again.</div><script src="https://cesium.com/downloads/cesiumjs/releases/1.127/Build/Cesium/Cesium.js"></script><script>(async function(){
 let currentMarkers=$markersJson;
 let currentRoute=$routeJson;
 const initialTarget=$targetJson;
 const initialAlt=$flyAltitudeMeters;
 const initialFrameBounds=$frameRouteBounds;
 const ionToken=$ionTokenJson;
 let autoRotateEnabled=$autoRotate;
 let userInteracting=false;
 const error=document.getElementById('error');
 const status=document.getElementById('dataStatus');
 const satelliteButton=document.getElementById('satellite');
 const mapButton=document.getElementById('cartography');
 const buildingsButton=document.getElementById('buildings');
 if(!window.Cesium){error.style.display='flex';return;}
 try{
   if(ionToken){Cesium.Ion.defaultAccessToken=ionToken;}
   const viewer=new Cesium.Viewer('cesiumContainer',{
     animation:false,timeline:false,geocoder:false,homeButton:false,
     sceneModePicker:false,baseLayerPicker:false,navigationHelpButton:false,
     fullscreenButton:false,infoBox:false,selectionIndicator:false,
     shouldAnimate:true,baseLayer:false,terrainProvider:new Cesium.EllipsoidTerrainProvider(),
     scene3DOnly:true,orderIndependentTranslucency:false,shadows:false,
     requestRenderMode:true,maximumRenderTimeChange:0.25,
     contextOptions:{webgl:{alpha:false,depth:true,stencil:false,antialias:false,preserveDrawingBuffer:false,powerPreference:'low-power',failIfMajorPerformanceCaveat:false}}
   });
   try{viewer.scene.renderError.addEventListener(function(scene,err){console.warn('Cesium WebGL render error caught:',err);try{viewer.useDefaultRenderLoop=false;}catch(e){}});}catch(e){}
   viewer.scene.globe.enableLighting=false;
   viewer.scene.globe.showGroundAtmosphere=false;
   viewer.scene.globe.baseColor=Cesium.Color.fromCssColorString('#101d35');
   const mapLayer=viewer.imageryLayers.addImageryProvider(new Cesium.UrlTemplateImageryProvider({
     url:'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
     maximumLevel:19,
     credit:'© OpenStreetMap contributors'
   }));
   let satelliteLayer=null;
   let satelliteLabel='SATELLITE';
   let buildings=null;
   let buildingsAvailable=false;
   const setImagery=(useSatellite)=>{
     const showSatellite=!!(useSatellite && satelliteLayer);
     mapLayer.show=!showSatellite;
     if(satelliteLayer)satelliteLayer.show=showSatellite;
     satelliteButton.classList.toggle('active',showSatellite);
     mapButton.classList.toggle('active',!showSatellite);
     status.textContent=(showSatellite?satelliteLabel:'OPENSTREETMAP')+
       (buildingsAvailable && buildings && buildings.show?' · 3D BUILDINGS':'')+
       (ionToken?' · CESIUM ION':' · ELLIPSOID');
   };
   const setBuildings=(show)=>{
     if(buildings)buildings.show=!!show;
     buildingsButton.classList.toggle('active',!!(buildings && buildings.show));
     setImagery(!!(satelliteLayer && satelliteLayer.show));
   };
   satelliteButton.onclick=()=>setImagery(true);
   mapButton.onclick=()=>setImagery(false);
   buildingsButton.onclick=()=>setBuildings(!(buildings && buildings.show));
   if(ionToken){
     try{
       viewer.terrainProvider=await Cesium.createWorldTerrainAsync({
         requestWaterMask:true,
         requestVertexNormals:true
       });
       status.textContent='WORLD TERRAIN · LOADING IMAGERY';
     }catch(terrainError){
       console.warn('Cesium World Terrain unavailable; retaining ellipsoid',terrainError);
     }
     try{
       let provider=null;
       try{
         provider=await Cesium.IonImageryProvider.fromAssetId(3954);
         satelliteLabel='SENTINEL-2 SATELLITE';
       }catch(sentinelError){
         provider=await Cesium.createWorldImageryAsync();
         satelliteLabel='WORLD SATELLITE';
       }
       satelliteLayer=viewer.imageryLayers.addImageryProvider(provider);
       setImagery(true);
     }catch(imageryError){
       console.warn('Satellite imagery unavailable; retaining OSM map',imageryError);
       satelliteButton.disabled=true;
       satelliteButton.title='Satellite imagery requires an active Cesium ion imagery asset';
       setImagery(false);
     }
     try{
       buildings=await Cesium.createOsmBuildingsAsync({
         maximumScreenSpaceError:16
       });
       viewer.scene.primitives.add(buildings);
       buildingsAvailable=true;
       buildingsButton.disabled=false;
       setBuildings(true);
     }catch(buildingError){
       console.warn('OSM 3D buildings unavailable',buildingError);
       buildingsButton.disabled=true;
       buildingsButton.title='3D buildings are unavailable for this ion token or connection';
     }
   }else{
     satelliteButton.disabled=true;
     buildingsButton.disabled=true;
     satelliteButton.title='Configure CESIUM_ION_TOKEN to enable satellite imagery';
     buildingsButton.title='Configure CESIUM_ION_TOKEN to enable 3D buildings';
     setImagery(false);
   }

   const sceneEntities=[];
   let livePositionEntity=null;

   const renderScene=(markersList,routeList)=>{
     while(sceneEntities.length>0){
       const entity=sceneEntities.pop();
       viewer.entities.remove(entity);
     }
     if(Array.isArray(markersList)){
       markersList.forEach((m)=>{
         if(!m || !Number.isFinite(m.lat) || !Number.isFinite(m.lon))return;
         const entity=viewer.entities.add({
           name:m.name||'Location',
           position:Cesium.Cartesian3.fromDegrees(m.lon,m.lat),
           point:{pixelSize:10,color:Cesium.Color.fromCssColorString(m.color||'#38bdf8'),outlineColor:Cesium.Color.WHITE,outlineWidth:2},
           label:{text:m.name||'',font:'11px sans-serif',fillColor:Cesium.Color.WHITE,showBackground:true,backgroundColor:Cesium.Color.fromCssColorString('#071426').withAlpha(.8),pixelOffset:new Cesium.Cartesian2(0,-16)}
         });
         sceneEntities.push(entity);
       });
     }
     const coordinates=[];
     if(Array.isArray(routeList)){
       for(let i=0;i+1<routeList.length;i+=2){
         if(Number.isFinite(routeList[i]) && Number.isFinite(routeList[i+1])){
           coordinates.push(routeList[i],routeList[i+1]);
         }
       }
     }
     if(coordinates.length>=4){
       const routeEntity=viewer.entities.add({
         name:'Selected route',
         polyline:{positions:Cesium.Cartesian3.fromDegreesArray(coordinates),width:3,material:Cesium.Color.fromCssColorString('#38bdf8'),arcType:Cesium.ArcType.GEODESIC}
       });
       sceneEntities.push(routeEntity);
     }
   };

   const frameScene=()=>{
     const lons=[];
     const lats=[];
     if(Array.isArray(currentMarkers)){
       currentMarkers.forEach((m)=>{if(Number.isFinite(m.lon) && Number.isFinite(m.lat)){lons.push(m.lon);lats.push(m.lat);}});
     }
     if(Array.isArray(currentRoute)){
       for(let i=0;i+1<currentRoute.length;i+=2){lons.push(currentRoute[i]);lats.push(currentRoute[i+1]);}
     }
     if(lons.length>=2){
       const minLon=Math.min(...lons), maxLon=Math.max(...lons), minLat=Math.min(...lats), maxLat=Math.max(...lats);
       if(Math.abs(maxLon-minLon)>0.01 || Math.abs(maxLat-minLat)>0.01){
         viewer.camera.flyTo({
           destination:Cesium.Rectangle.fromDegrees(minLon-2,minLat-2,maxLon+2,maxLat+2),
           duration:1.3
         });
         return;
       }
     }
     if(initialTarget && Number.isFinite(initialTarget.lon) && Number.isFinite(initialTarget.lat)){
       viewer.camera.flyTo({destination:Cesium.Cartesian3.fromDegrees(initialTarget.lon,initialTarget.lat,initialAlt),duration:1.2});
     }else if(lons.length===1){
       viewer.camera.flyTo({destination:Cesium.Cartesian3.fromDegrees(lons[0],lats[0],initialAlt),duration:1.2});
     }
   };

   window.auroraUpdateScene=function(markersList,routeList,shouldFrame){
     currentMarkers=Array.isArray(markersList)?markersList:[];
     currentRoute=Array.isArray(routeList)?routeList:[];
     renderScene(currentMarkers,currentRoute);
     if(shouldFrame){frameScene();}
     try{viewer.scene.requestRender();}catch(e){}
   };

   window.auroraFlyTo=function(point,altMeters){
     if(!point || !Number.isFinite(point.lat) || !Number.isFinite(point.lon))return;
     const alt=(typeof altMeters==='number' && Number.isFinite(altMeters) && altMeters>200)?altMeters:18000;
     viewer.camera.flyTo({destination:Cesium.Cartesian3.fromDegrees(point.lon,point.lat,alt),duration:1.1});
     try{viewer.scene.requestRender();}catch(e){}
   };

   window.auroraSetLivePosition=function(point){
     if(!point || !Number.isFinite(point.lat) || !Number.isFinite(point.lon))return;
     const position=Cesium.Cartesian3.fromDegrees(point.lon,point.lat);
     if(!livePositionEntity){
       livePositionEntity=viewer.entities.add({
         name:'Your live location',
         position:position,
         point:{pixelSize:12,color:Cesium.Color.fromCssColorString('#fbbf24'),outlineColor:Cesium.Color.WHITE,outlineWidth:3},
         label:{text:'YOU',font:'bold 11px sans-serif',fillColor:Cesium.Color.WHITE,showBackground:true,backgroundColor:Cesium.Color.fromCssColorString('#78350f').withAlpha(.9),pixelOffset:new Cesium.Cartesian2(0,-20)}
       });
     }else{
       livePositionEntity.position=position;
     }
     try{viewer.scene.requestRender();}catch(e){}
   };

   window.auroraSetAutoRotate=function(enabled){
     autoRotateEnabled=!!enabled;
   };

   renderScene(currentMarkers,currentRoute);
   if(initialFrameBounds){frameScene();}
   else if(initialTarget && initialTarget!==null){
     viewer.camera.flyTo({destination:Cesium.Cartesian3.fromDegrees(initialTarget.lon,initialTarget.lat,initialAlt),duration:1.1});
   }else{frameScene();}

   const canvasEl=viewer.scene.canvas;
   ['pointerdown','touchstart','mousedown'].forEach((ev)=>canvasEl.addEventListener(ev,()=>{userInteracting=true;}));
   ['pointerup','touchend','mouseup'].forEach((ev)=>canvasEl.addEventListener(ev,()=>setTimeout(()=>{userInteracting=false;},2500)));
   viewer.clock.onTick.addEventListener(()=>{
     if(autoRotateEnabled && !userInteracting && viewer.camera.positionCartographic.height>2500000){
       viewer.scene.camera.rotate(Cesium.Cartesian3.UNIT_Z,0.0012);
       try{viewer.scene.requestRender();}catch(e){}
     }
   });

   document.getElementById('zoomIn').onclick=()=>{viewer.camera.zoomIn(viewer.camera.positionCartographic.height*.35);try{viewer.scene.requestRender();}catch(e){}};
   document.getElementById('zoomOut').onclick=()=>{viewer.camera.zoomOut(viewer.camera.positionCartographic.height*.45);try{viewer.scene.requestRender();}catch(e){}};
   document.getElementById('home').onclick=()=>{frameScene();try{viewer.scene.requestRender();}catch(e){}};
   window.addEventListener('resize',()=>viewer.resize());
 }catch(e){console.error('Cesium initialization failed',e);error.style.display='flex';}
})();</script></body></html>""".trimIndent()
}
