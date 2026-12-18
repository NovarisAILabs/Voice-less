package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.model.MapPoint
import com.example.domain.model.SpatialMapData
import com.example.ui.theme.MonoTextStyle
import org.json.JSONArray
import org.json.JSONObject

/**
 * CesiumJS globe hosted in the existing native Maps workspace.
 * The imagery layer is OpenStreetMap raster cartography (not satellite imagery);
 * attribution is permanently visible in the globe UI.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AuroraCesiumGlobeView(
    mapData: SpatialMapData,
    cameraTarget: MapPoint? = null,
    modifier: Modifier = Modifier
) {
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val html = remember(mapData.origin, mapData.destination, mapData.routePolyline, cameraTarget) {
        buildCesiumGlobeHtml(mapData, cameraTarget)
    }

    DisposableEffect(webViewRef) {
        val activeView = webViewRef
        onDispose {
            activeView?.let { view ->
                runCatching {
                    view.stopLoading()
                    view.loadUrl("about:blank")
                    view.destroy()
                }
            }
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    webViewRef = this
                    setBackgroundColor(AndroidColor.rgb(3, 8, 20))
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.setSupportZoom(false)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: android.webkit.WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                loading = false
                                failed = true
                            }
                        }
                    }
                    tag = html
                    loadDataWithBaseURL(
                        "https://aurora.local/",
                        html,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            },
            update = { view ->
                if (view.tag != html) {
                    loading = true
                    failed = false
                    view.tag = html
                    view.loadDataWithBaseURL(
                        "https://aurora.local/",
                        html,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            }
        )
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary
            )
        }
        Surface(
            color = Color(0xCC020617),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
        ) {
            Text(
                text = if (failed) "Cesium unavailable · check connection" else "CESIUM 3D · © OpenStreetMap contributors",
                color = Color.White,
                style = MonoTextStyle.copy(fontSize = 9.sp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}

private fun buildCesiumGlobeHtml(mapData: SpatialMapData, cameraTarget: MapPoint?): String {
    val origin = JSONObject().apply {
        put("name", mapData.origin.name)
        put("lat", mapData.origin.lat)
        put("lon", mapData.origin.lon)
    }
    val destination = JSONObject().apply {
        put("name", mapData.destination.name)
        put("lat", mapData.destination.lat)
        put("lon", mapData.destination.lon)
    }
    val target = cameraTarget?.let { point -> JSONObject().apply {
        put("name", point.name)
        put("lat", point.lat)
        put("lon", point.lon)
    } } ?: JSONObject.NULL
    val route = JSONArray().apply {
        val points = mapData.routePolyline
        if (points.size >= 2) {
            points.forEach { point ->
                put(point.lon)
                put(point.lat)
            }
        } else {
            put(mapData.origin.lon)
            put(mapData.origin.lat)
            put(mapData.destination.lon)
            put(mapData.destination.lat)
        }
    }
    return """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<link href="https://cesium.com/downloads/cesiumjs/releases/1.127/Build/Cesium/Widgets/widgets.css" rel="stylesheet">
<style>
html,body,#cesiumContainer{width:100%;height:100%;margin:0;padding:0;overflow:hidden;background:#030814}
.cesium-viewer-bottom{bottom:5px!important;left:8px!important}
.cesium-widget-credits{background:rgba(2,6,23,.72)!important;color:#e2e8f0!important;font:10px sans-serif!important}
.cesium-viewer-toolbar,.cesium-viewer-animationContainer,.cesium-viewer-timelineContainer,.cesium-viewer-fullscreenContainer{display:none!important}
#controls{position:absolute;z-index:5;right:12px;top:12px;display:flex;flex-direction:column;gap:7px}
#controls button{border:1px solid #ffffff44;background:#08152ddd;color:#fff;border-radius:22px;width:38px;height:38px;font-size:19px}
#error{display:none;position:absolute;inset:0;z-index:8;background:#030814;color:#fff;font:14px sans-serif;align-items:center;justify-content:center;text-align:center;padding:24px}
</style>
</head>
<body>
<div id="cesiumContainer"></div>
<div id="controls">
<button id="zoomIn" aria-label="Zoom in">+</button>
<button id="zoomOut" aria-label="Zoom out">−</button>
<button id="home" aria-label="Frame route">⌖</button>
</div>
<div id="error">The 3D globe could not load. Check your internet connection and try again.</div>
<script src="https://cesium.com/downloads/cesiumjs/releases/1.127/Build/Cesium/Cesium.js"></script>
<script>
(function(){
 const origin=$origin;
 const destination=$destination;
 const target=$target;
 const route=$route;
 const error=document.getElementById('error');
 if(!window.Cesium){error.style.display='flex';return;}
 try{
   const viewer=new Cesium.Viewer('cesiumContainer',{
     animation:false,timeline:false,geocoder:false,homeButton:false,
     sceneModePicker:false,baseLayerPicker:false,navigationHelpButton:false,
     fullscreenButton:false,infoBox:false,selectionIndicator:false,
     shouldAnimate:true,baseLayer:false,terrainProvider:new Cesium.EllipsoidTerrainProvider()
   });
   viewer.scene.globe.enableLighting=true;
   viewer.scene.globe.showGroundAtmosphere=true;
   viewer.scene.globe.baseColor=Cesium.Color.fromCssColorString('#101d35');
   viewer.imageryLayers.addImageryProvider(new Cesium.UrlTemplateImageryProvider({
     url:'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
     maximumLevel:19,
     credit:'© OpenStreetMap contributors'
   }));
   viewer.entities.add({name:origin.name,position:Cesium.Cartesian3.fromDegrees(origin.lon,origin.lat),point:{pixelSize:11,color:Cesium.Color.fromCssColorString('#38bdf8'),outlineColor:Cesium.Color.WHITE,outlineWidth:2},label:{text:origin.name,font:'12px sans-serif',fillColor:Cesium.Color.WHITE,showBackground:true,backgroundColor:Cesium.Color.fromCssColorString('#071426').withAlpha(.8),pixelOffset:new Cesium.Cartesian2(0,-18)}});
   viewer.entities.add({name:destination.name,position:Cesium.Cartesian3.fromDegrees(destination.lon,destination.lat),point:{pixelSize:11,color:Cesium.Color.fromCssColorString('#34d399'),outlineColor:Cesium.Color.WHITE,outlineWidth:2},label:{text:destination.name,font:'12px sans-serif',fillColor:Cesium.Color.WHITE,showBackground:true,backgroundColor:Cesium.Color.fromCssColorString('#071426').withAlpha(.8),pixelOffset:new Cesium.Cartesian2(0,-18)}});
   const coordinates=[];
   for(let i=0;i<route.length;i+=2)coordinates.push(route[i],route[i+1]);
   if(coordinates.length>=4){
     viewer.entities.add({name:'Selected route',polyline:{positions:Cesium.Cartesian3.fromDegreesArray(coordinates),width:3,material:Cesium.Color.fromCssColorString('#38bdf8'),arcType:Cesium.ArcType.GEODESIC}});
   }
   const frameRoute=()=>viewer.camera.flyTo({
     destination:Cesium.Rectangle.fromDegrees(
       Math.min(origin.lon,destination.lon)-2,
       Math.min(origin.lat,destination.lat)-2,
       Math.max(origin.lon,destination.lon)+2,
       Math.max(origin.lat,destination.lat)+2
     ),
     duration:1.4
   });
   document.getElementById('zoomIn').onclick=()=>viewer.camera.zoomIn(viewer.camera.positionCartographic.height*.35);
   document.getElementById('zoomOut').onclick=()=>viewer.camera.zoomOut(viewer.camera.positionCartographic.height*.45);
   document.getElementById('home').onclick=frameRoute;
   if(target && target !== null){
     viewer.camera.flyTo({destination:Cesium.Cartesian3.fromDegrees(target.lon,target.lat,18000),duration:1.1});
   }else{frameRoute();}
   window.addEventListener('resize',()=>viewer.resize());
 }catch(e){console.error('Cesium initialization failed',e);error.style.display='flex';}
})();
</script>
</body>
</html>
""".trimIndent()
}
