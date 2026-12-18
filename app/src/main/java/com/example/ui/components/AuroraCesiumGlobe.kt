package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.example.domain.model.MapPoint
import com.example.domain.model.SpatialMapData
import com.example.domain.navigation.RouteCoordinate
import com.example.ui.theme.MonoTextStyle
import org.json.JSONArray
import org.json.JSONObject

private const val CESIUM_TAG = "AuroraCesiumGlobe"

/**
 * CesiumJS globe hosted in the native Maps workspace.
 * Uses Cesium ion's satellite imagery, world terrain and OSM 3D buildings when
 * a public, read-only ion token is configured. Retains OSM cartography on an
 * ellipsoid as a no-token fallback; provider attribution remains visible in Cesium's credits.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun AuroraCesiumGlobeView(
    mapData: SpatialMapData,
    cameraTarget: MapPoint? = null,
    roadRoute: List<RouteCoordinate>? = null,
    liveLocation: RouteCoordinate? = null,
    modifier: Modifier = Modifier
) {
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val latestLiveLocation by rememberUpdatedState(liveLocation)

    val html = remember(mapData.origin, mapData.destination, mapData.routePolyline, cameraTarget, roadRoute) {
        buildCesiumGlobeHtml(
            mapData,
            cameraTarget,
            roadRoute,
            BuildConfig.CESIUM_ION_TOKEN.takeUnless { it == "__AURORA_OPTIONAL_EMPTY__" }.orEmpty()
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { view ->
                runCatching {
                    view.stopLoading()
                    view.onPause()
                    view.loadUrl("about:blank")
                    view.removeAllViews()
                    view.destroy()
                }
            }
            webViewRef = null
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
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.setSupportZoom(false)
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
                            latestLiveLocation?.let { point ->
                                val payload = JSONObject().apply { put("lat", point.latitude); put("lon", point.longitude) }
                                view?.evaluateJavascript("window.auroraSetLivePosition(${payload})", null)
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
                            Log.w(CESIUM_TAG, "Cesium WebView renderer process terminated")
                            webViewRef = null
                            view?.post {
                                loading = false
                                failed = true
                            } ?: run {
                                loading = false
                                failed = true
                            }
                            return true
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
                latestLiveLocation?.let { point ->
                    val payload = JSONObject().apply { put("lat", point.latitude); put("lon", point.longitude) }
                    view.evaluateJavascript("window.auroraSetLivePosition(${payload})", null)
                }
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
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = if (failed) "Cesium unavailable · check connection" else "CESIUM 3D · imagery and data credits in globe",
                color = Color.White,
                style = MonoTextStyle.copy(fontSize = 9.sp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    }
}

private fun buildCesiumGlobeHtml(
    mapData: SpatialMapData,
    cameraTarget: MapPoint?,
    roadRoute: List<RouteCoordinate>?,
    cesiumIonToken: String
): String {
    val origin = JSONObject().apply {
        put("name", mapData.origin.name)
        put("lat", mapData.origin.lat)
        put("lon", mapData.origin.lon)
    }.toString()
    val destination = JSONObject().apply {
        put("name", mapData.destination.name)
        put("lat", mapData.destination.lat)
        put("lon", mapData.destination.lon)
    }.toString()
    val target = cameraTarget?.let { point ->
        JSONObject().apply {
            put("name", point.name)
            put("lat", point.lat)
            put("lon", point.lon)
        }.toString()
    } ?: "null"
    val ionTokenJson = JSONObject.quote(cesiumIonToken.trim())
    val route = JSONArray().apply {
        val points = if (!roadRoute.isNullOrEmpty() && roadRoute.size >= 2) {
            roadRoute.map { it.longitude to it.latitude }
        } else if (mapData.routePolyline.size >= 2) {
            mapData.routePolyline.map { it.lon to it.lat }
        } else {
            listOf(
                mapData.origin.lon to mapData.origin.lat,
                mapData.destination.lon to mapData.destination.lat
            )
        }
        points.forEach { (lon, lat) -> put(lon); put(lat) }
    }.toString()

    return """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/><link rel="stylesheet" href="https://cesium.com/downloads/cesiumjs/releases/1.127/Build/Cesium/Widgets/widgets.css"/><style>html,body,#cesiumContainer{width:100%;height:100%;margin:0;padding:0;overflow:hidden;background:#030814}.cesium-widget-credits{font-size:9px !important;opacity:.88;max-width:60% !important}#controls{position:absolute;z-index:5;right:10px;top:10px;display:flex;flex-direction:column;gap:6px;align-items:flex-end}#controls button{border:1px solid #ffffff44;background:#08152ddd;color:#fff;border-radius:18px;min-width:38px;min-height:36px;padding:0 10px;font-size:11px;font-weight:600}#controls button.active{background:#0e7490ee;border-color:#67e8f9}#dataStatus{position:absolute;z-index:5;left:10px;top:10px;max-width:65%;border:1px solid #ffffff33;background:#08152ddd;color:#e2e8f0;border-radius:12px;padding:7px 9px;font:10px sans-serif}#error{display:none;position:absolute;inset:0;z-index:8;background:#030814;color:#fff;font:14px sans-serif;align-items:center;justify-content:center;text-align:center;padding:24px}</style></head><body><div id="cesiumContainer"></div><div id="dataStatus">OPEN MAP · ELLIPSOID</div><div id="controls"><button id="satellite" aria-label="Toggle satellite imagery">SATELLITE</button><button id="cartography" aria-label="Toggle map cartography" class="active">MAP</button><button id="buildings" aria-label="Toggle 3D buildings">BUILDINGS</button><button id="zoomIn" aria-label="Zoom in">+</button><button id="zoomOut" aria-label="Zoom out">−</button><button id="home" aria-label="Frame route">⌖</button></div><div id="error">The 3D globe could not load. Check your internet connection and try again.</div><script src="https://cesium.com/downloads/cesiumjs/releases/1.127/Build/Cesium/Cesium.js"></script><script>(async function(){
 const origin=$origin;
 const destination=$destination;
 const target=$target;
 const route=$route;
 const ionToken=${ionTokenJson};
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
     shouldAnimate:true,baseLayer:false,terrainProvider:new Cesium.EllipsoidTerrainProvider()
   });
   viewer.scene.globe.enableLighting=true;
   viewer.scene.globe.showGroundAtmosphere=true;
   viewer.scene.globe.baseColor=Cesium.Color.fromCssColorString('#101d35');
   const mapLayer=viewer.imageryLayers.addImageryProvider(new Cesium.UrlTemplateImageryProvider({
     url:'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
     maximumLevel:19,
     credit:'© OpenStreetMap contributors'
   }));
   let satelliteLayer=null;
   let buildings=null;
   let buildingsAvailable=false;
   const setImagery=(useSatellite)=>{
     const showSatellite=!!(useSatellite && satelliteLayer);
     mapLayer.show=!showSatellite;
     if(satelliteLayer)satelliteLayer.show=showSatellite;
     satelliteButton.classList.toggle('active',showSatellite);
     mapButton.classList.toggle('active',!showSatellite);
     status.textContent=(showSatellite?'SENTINEL-2 SATELLITE':'OPENSTREETMAP CARTOGRAPHY')+
       (buildingsAvailable && buildings.show?' · 3D BUILDINGS':'')+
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
       status.textContent='WORLD TERRAIN LOADED · LOADING IMAGERY';
     }catch(terrainError){
       console.warn('Cesium World Terrain unavailable; retaining ellipsoid',terrainError);
     }
     try{
       const provider=await Cesium.IonImageryProvider.fromAssetId(3954);
       satelliteLayer=viewer.imageryLayers.addImageryProvider(provider);
       setImagery(true);
     }catch(imageryError){
       console.warn('Sentinel-2 imagery unavailable; retaining OSM map',imageryError);
       satelliteButton.disabled=true;
       satelliteButton.title='Satellite imagery requires Sentinel-2 access in the configured Cesium ion account';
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
   viewer.entities.add({name:origin.name,position:Cesium.Cartesian3.fromDegrees(origin.lon,origin.lat),point:{pixelSize:11,color:Cesium.Color.fromCssColorString('#38bdf8'),outlineColor:Cesium.Color.WHITE,outlineWidth:2},label:{text:origin.name,font:'12px sans-serif',fillColor:Cesium.Color.WHITE,showBackground:true,backgroundColor:Cesium.Color.fromCssColorString('#071426').withAlpha(.8),pixelOffset:new Cesium.Cartesian2(0,-18)}});
   let livePositionEntity=null;
   window.auroraSetLivePosition=function(point){
     if(!point || !Number.isFinite(point.lat) || !Number.isFinite(point.lon))return;
     const position=Cesium.Cartesian3.fromDegrees(point.lon,point.lat);
     if(!livePositionEntity){
       livePositionEntity=viewer.entities.add({
         name:'Your live location',
         position:position,
         point:{pixelSize:13,color:Cesium.Color.fromCssColorString('#fbbf24'),outlineColor:Cesium.Color.WHITE,outlineWidth:3},
         label:{text:'YOU',font:'bold 11px sans-serif',fillColor:Cesium.Color.WHITE,showBackground:true,backgroundColor:Cesium.Color.fromCssColorString('#78350f').withAlpha(.9),pixelOffset:new Cesium.Cartesian2(0,-20)}
       });
     }else{
       livePositionEntity.position=position;
     }
   };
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
})();</script></body></html>""".trimIndent()
}
