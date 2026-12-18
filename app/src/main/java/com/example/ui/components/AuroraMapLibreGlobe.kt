package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.webkit.JavascriptInterface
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.model.MapPoint
import com.example.ui.theme.MonoTextStyle
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI

private const val TAG = "AuroraMapLibreGlobe"

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun AuroraMapLibreGlobeView(
    modifier: Modifier = Modifier,
    initialLonRad: Float = 0.08f,
    initialLatRad: Float = 0.15f,
    flyZoom: Float = 1.65f,
    cities: List<GlobeCityPin> = emptyList(),
    routeArc: Pair<MapPoint, MapPoint>? = null,
    autoRotate: Boolean = true
) {
    val initLonDeg = remember(initialLonRad) { (initialLonRad * 180.0 / PI).coerceIn(-180.0, 180.0) }
    val initLatDeg = remember(initialLatRad) { (initialLatRad * 180.0 / PI).coerceIn(-85.0, 85.0) }

    // The globe uses the public OpenFreeMap fallback; no Google/MapTiler key or billing is required.
    val resolvedMapApiKey = remember { "" }

    val isEmulator = remember { isAndroidEmulator() }
    var webViewFailed by remember { mutableStateOf(isEmulator) }
    var activeStyleBadge by remember(resolvedMapApiKey) {
        mutableStateOf(
            if (resolvedMapApiKey.isNotEmpty()) "MapLibre 3D · Primary Style"
            else "MapLibre 3D · OpenFreeMap"
        )
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val citiesJson = remember(cities) {
        JSONArray().apply {
            cities.forEach { c ->
                val hex = String.format("#%06X", 0xFFFFFF and c.color.toArgb())
                put(
                    JSONObject().apply {
                        put("name", c.name)
                        put("lat", c.lat)
                        put("lon", c.lon)
                        put("color", hex)
                    }
                )
            }
        }.toString()
    }

    val routeJson = remember(routeArc) {
        if (routeArc == null) {
            "null"
        } else {
            JSONObject().apply {
                put("originLat", routeArc.first.lat)
                put("originLon", routeArc.first.lon)
                put("originName", routeArc.first.name)
                put("destLat", routeArc.second.lat)
                put("destLon", routeArc.second.lon)
                put("destName", routeArc.second.name)
            }.toString()
        }
    }

    val htmlContent = remember(resolvedMapApiKey, citiesJson, routeJson, autoRotate) {
        buildMapLibreGlobeHtml(
            mapApiKey = resolvedMapApiKey,
            initLonDeg = initLonDeg,
            initLatDeg = initLatDeg,
            initZoom = flyZoom.toDouble(),
            citiesJson = citiesJson,
            routeJson = routeJson,
            autoRotate = autoRotate
        )
    }

    LaunchedEffect(initLonDeg, initLatDeg, flyZoom, webViewRef, webViewFailed) {
        if (!webViewFailed) {
            runCatching {
                webViewRef?.evaluateJavascript(
                    "if (window.auroraFlyTo) window.auroraFlyTo($initLonDeg, $initLatDeg, $flyZoom);",
                    null
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.onPause()
                    wv.loadUrl("about:blank")
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    Box(modifier = modifier) {
        if (webViewFailed) {
            Aurora3DFallbackCanvas(
                modifier = Modifier.fillMaxSize(),
                initialLonRad = initialLonRad,
                initialLatRad = initialLatRad,
                flyZoom = flyZoom,
                cities = cities,
                routeArc = routeArc,
                autoRotate = autoRotate
            )
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.parseColor("#040814"))
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            // Keep active WebView renderer at IMPORTANT priority so Android LMK doesn't SIGKILL (code -1) it
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                        }
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.setSupportZoom(false)
                        settings.builtInZoomControls = false
                        settings.displayZoomControls = false

                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN,
                                MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP,
                                MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
                        }

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onStyleSourceChanged(source: String) {
                                    post {
                                        activeStyleBadge = when (source) {
                                            "openfreemap" -> "MapLibre 3D · OpenFreeMap"
                                            "primary" -> "MapLibre 3D · Satellite"
                                            else -> "MapLibre 3D"
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onFatalInitError() {
                                    post { webViewFailed = true }
                                }
                            },
                            "AuroraBridge"
                        )

                        addJavascriptInterface(
                            com.example.assistant.AuroraAndroidBridge(context),
                            "AuroraAndroid"
                        )

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    webViewFailed = true
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView?,
                                detail: RenderProcessGoneDetail?
                            ): Boolean {
                                Log.w(
                                    TAG,
                                    "WebView renderer process gone (didCrash=${
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() else "unknown"
                                    }); switching cleanly to fallback 3D globe."
                                )
                                webViewRef = null
                                view?.post { webViewFailed = true } ?: run { webViewFailed = true }
                                return true
                            }
                        }

                        loadDataWithBaseURL(
                            "https://aurora.local/",
                            htmlContent,
                            "text/html",
                            "UTF-8",
                            null
                        )
                        webViewRef = this
                    }
                },
                update = { view ->
                    if (!webViewFailed) {
                        webViewRef = view
                    }
                }
            )
        }

        Surface(
            shape = CircleShape,
            color = Color(0xB8020617),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = when {
                    isEmulator -> "3D Earth"
                    webViewFailed -> "3D Earth"
                    else -> activeStyleBadge
                },
                style = MonoTextStyle.copy(fontSize = 10.sp),
                color = Color(0xFFE2E8F0),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

private fun isAndroidEmulator(): Boolean {
    return (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")) ||
        Build.FINGERPRINT.startsWith("generic") ||
        Build.FINGERPRINT.startsWith("unknown") ||
        Build.HARDWARE.contains("goldfish") ||
        Build.HARDWARE.contains("ranchu") ||
        Build.MODEL.contains("google_sdk") ||
        Build.MODEL.contains("Emulator") ||
        Build.MODEL.contains("Android SDK built for") ||
        Build.MANUFACTURER.contains("Genymotion") ||
        Build.PRODUCT.contains("sdk_gphone") ||
        Build.PRODUCT.contains("sdk_google") ||
        Build.PRODUCT.contains("google_sdk") ||
        Build.PRODUCT.contains("sdk_x86") ||
        Build.PRODUCT.contains("vbox86p") ||
        Build.PRODUCT.contains("emulator") ||
        Build.PRODUCT.contains("simulator")
}

private fun buildMapLibreGlobeHtml(
    mapApiKey: String,
    initLonDeg: Double,
    initLatDeg: Double,
    initZoom: Double,
    citiesJson: String,
    routeJson: String,
    autoRotate: Boolean
): String {
    val escapedKey = JSONObject.quote(mapApiKey)
    return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="https://unpkg.com/maplibre-gl@5.3.0/dist/maplibre-gl.css" />
  <style>
    html, body, #map {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background: radial-gradient(circle at 50% 45%, #0c1938 0%, #040814 75%, #02040a 100%);
      overflow: hidden;
    }
    .maplibregl-ctrl-attrib { display: none !important; }
  </style>
</head>
<body>
  <div id="map"></div>
  <script src="https://unpkg.com/maplibre-gl@5.3.0/dist/maplibre-gl.js"></script>
  <script>
    (function () {
      function notifyFatal() {
        if (window.AuroraBridge && window.AuroraBridge.onFatalInitError) {
          window.AuroraBridge.onFatalInitError();
        }
      }

      if (typeof maplibregl === 'undefined') {
        notifyFatal();
        return;
      }

      // Pre-flight hardware WebGL2 probe so software/emulator drivers fail gracefully without crashing Chromium
      try {
        const probeCanvas = document.createElement('canvas');
        const gl = probeCanvas.getContext('webgl2', {
          antialias: false,
          powerPreference: 'default',
          failIfMajorPerformanceCaveat: true
        });
        if (!gl) {
          notifyFatal();
          return;
        }
        const dbg = gl.getExtension('WEBGL_debug_renderer_info');
        const renderer = dbg ? String(gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) || '') : '';
        if (/swiftshader|emulator|goldfish|ranchu|llvmpipe|softpipe|subzero/i.test(renderer)) {
          notifyFatal();
          return;
        }
      } catch (probeErr) {
        notifyFatal();
        return;
      }

      // Limit Web Workers to 1 to prevent Android WebView renderer OOM/SIGKILL (code -1)
      try {
        if (typeof maplibregl.setWorkerCount === 'function') {
          maplibregl.setWorkerCount(1);
        }
      } catch (e) {}

      const MAP_API_KEY = $escapedKey;
      const OPENFREEMAP_STYLE = 'https://tiles.openfreemap.org/styles/liberty';
      const trimmedKey = typeof MAP_API_KEY === 'string' ? MAP_API_KEY.trim() : '';
      const isCesiumJwt = trimmedKey.startsWith('eyJ');
      const hasPrimaryKey = trimmedKey.length > 0 && !trimmedKey.startsWith('MY_') && !isCesiumJwt;
      const primaryStyle = hasPrimaryKey
        ? 'https://api.maptiler.com/maps/hybrid/style.json?key=' + encodeURIComponent(trimmedKey)
        : OPENFREEMAP_STYLE;

      let usingFallback = !hasPrimaryKey;
      let fallbackScheduled = false;
      let userInteracting = false;
      let styleReady = false;
      let pendingFlyTo = null;
      const autoRotateEnabled = $autoRotate;
      const cities = $citiesJson;
      const routeArc = $routeJson;
      const markers = [];

      if (window.AuroraBridge && window.AuroraBridge.onStyleSourceChanged) {
        window.AuroraBridge.onStyleSourceChanged(usingFallback ? 'openfreemap' : 'primary');
      }

      let map;
      try {
        map = new maplibregl.Map({
          container: 'map',
          style: primaryStyle,
          center: [$initLonDeg, $initLatDeg],
          zoom: $initZoom > 0.5 ? $initZoom : 1.55,
          pitch: 0,
          bearing: 0,
          maxPitch: 45,
          pixelRatio: 1,
          maxTileCacheSize: 8,
          fadeDuration: 0,
          refreshExpiredTiles: false,
          collectResourceTiming: false,
          renderWorldCopies: false,
          attributionControl: false,
          canvasContextAttributes: {
            antialias: false,
            powerPreference: 'low-power',
            preserveDrawingBuffer: false,
            failIfMajorPerformanceCaveat: false
          }
        });
      } catch (initErr) {
        console.error('MapLibre WebGL init failed:', initErr);
        notifyFatal();
        return;
      }

      try {
        const canvas = map.getCanvas();
        if (canvas) {
          canvas.addEventListener('webglcontextlost', function (ev) {
            ev.preventDefault();
            notifyFatal();
          }, false);
        }
      } catch (e) {}

      function switchToOpenFreeMap(reason) {
        if (usingFallback || fallbackScheduled) return;
        fallbackScheduled = true;
        usingFallback = true;
        styleReady = false;
        console.warn('MapLibre fallback to openfreemap.org:', reason);
        if (window.AuroraBridge && window.AuroraBridge.onStyleSourceChanged) {
          window.AuroraBridge.onStyleSourceChanged('openfreemap');
        }
        setTimeout(function () {
          try {
            map.setStyle(OPENFREEMAP_STYLE);
          } catch (err) {
            console.error('Failed to apply fallback style:', err);
            notifyFatal();
          }
        }, 0);
      }

      function renderOverlays() {
        styleReady = true;
        try {
          map.setProjection({ type: 'globe' });
        } catch (e) {}

        markers.forEach(m => m.remove());
        markers.length = 0;

        if (Array.isArray(cities)) {
          cities.forEach(city => {
            const el = document.createElement('div');
            el.style.width = '10px';
            el.style.height = '10px';
            el.style.borderRadius = '50%';
            el.style.backgroundColor = city.color || '#38BDF8';
            el.style.border = '2px solid #FFFFFF';
            const marker = new maplibregl.Marker({ element: el })
              .setLngLat([city.lon, city.lat])
              .addTo(map);
            markers.push(marker);
          });
        }

        if (routeArc && typeof routeArc.originLat === 'number') {
          const coords = [];
          const steps = 18;
          for (let i = 0; i <= steps; i++) {
            const t = i / steps;
            const lon = routeArc.originLon + (routeArc.destLon - routeArc.originLon) * t;
            const lat = routeArc.originLat + (routeArc.destLat - routeArc.originLat) * t;
            coords.push([lon, lat]);
          }
          const geojson = {
            type: 'Feature',
            geometry: { type: 'LineString', coordinates: coords }
          };
          if (map.getSource('aurora-route')) {
            map.getSource('aurora-route').setData(geojson);
          } else {
            map.addSource('aurora-route', { type: 'geojson', data: geojson });
            map.addLayer({
              id: 'aurora-route-line',
              type: 'line',
              source: 'aurora-route',
              paint: {
                'line-color': '#34D399',
                'line-width': 3.5,
                'line-opacity': 0.92
              }
            });
          }
        }
        if (pendingFlyTo) {
          const target = pendingFlyTo;
          pendingFlyTo = null;
          window.auroraFlyTo(target.lonDeg, target.latDeg, target.zoomDeg);
        }
      }

      map.on('style.load', renderOverlays);

      // If network/style stalls before loading on device, seamlessly switch to 3D fallback canvas
      setTimeout(function () {
        if (!styleReady) {
          notifyFatal();
        }
      }, 7500);

      // Automatic fallback to openfreemap.org if primary MAP_API_KEY fails or hits a rate limit
      map.on('error', function (e) {
        const err = e && e.error ? e.error : {};
        const status = err.status || err.statusCode || 0;
        const msg = (err.message ? String(err.message) : '').toLowerCase();
        const isStyleOrAuthError =
          status === 401 || status === 403 || status === 429 || status >= 400 ||
          msg.includes('key') || msg.includes('token') || msg.includes('unauthorized') ||
          msg.includes('forbidden') || msg.includes('rate') || msg.includes('limit') ||
          msg.includes('style') || msg.includes('failed to fetch') || !map.isStyleLoaded();

        if (usingFallback) {
          if (!styleReady && isStyleOrAuthError) {
            notifyFatal();
          }
          return;
        }

        if (isStyleOrAuthError) {
          switchToOpenFreeMap(status ? ('HTTP ' + status) : (msg || 'style/tile error'));
        }
      });

      map.on('mousedown', () => { userInteracting = true; });
      map.on('touchstart', () => { userInteracting = true; });
      map.on('mouseup', () => { userInteracting = false; });
      map.on('touchend', () => { setTimeout(() => { userInteracting = false; }, 1200); });
      map.on('dragstart', () => { userInteracting = true; });
      map.on('dragend', () => { setTimeout(() => { userInteracting = false; }, 1200); });

      window.auroraFlyTo = function (lonDeg, latDeg, zoomDeg) {
        if (!map || !styleReady) {
          pendingFlyTo = { lonDeg: lonDeg, latDeg: latDeg, zoomDeg: zoomDeg };
          return;
        }
        try {
          const targetZoom = (typeof zoomDeg === 'number' && !isNaN(zoomDeg) && zoomDeg > 0.5) ? zoomDeg : 4.2;
          map.flyTo({
            center: [lonDeg, latDeg],
            zoom: targetZoom,
            speed: 0.9,
            curve: 1.4,
            essential: true
          });
        } catch (e) {}
      };

      if (autoRotateEnabled) {
        setInterval(function () {
          if (!styleReady || userInteracting || map.isMoving()) return;
          try {
            const z = map.getZoom();
            if (z < 3.0) {
              const center = map.getCenter();
              center.lng = ((center.lng + 0.4 + 180) % 360) - 180;
              map.setCenter(center);
            }
          } catch (e) {}
        }, 220);
      }
    })();
  </script>
</body>
</html>
    """.trimIndent()
}


/** Lightweight city marker model retained for existing globe cards. */
data class GlobeCityPin(
    val name: String,
    val lat: Double,
    val lon: Double,
    val color: Color = Color(0xFF38BDF8)
)

/**
 * Backwards-compatible name used by older chat cards. It shares the existing
 * MapLibre globe implementation rather than introducing another renderer.
 */
@Composable
fun Aurora3DGlobeCanvas(
    modifier: Modifier = Modifier,
    initialLonRad: Float = 0.08f,
    initialLatRad: Float = 0.15f,
    flyZoom: Float = 1.65f,
    cities: List<GlobeCityPin> = emptyList(),
    routeArc: Pair<MapPoint, MapPoint>? = null,
    autoRotate: Boolean = true
) {
    AuroraMapLibreGlobeView(
        modifier = modifier,
        initialLonRad = initialLonRad,
        initialLatRad = initialLatRad,
        flyZoom = flyZoom,
        cities = cities,
        routeArc = routeArc,
        autoRotate = autoRotate
    )
}
