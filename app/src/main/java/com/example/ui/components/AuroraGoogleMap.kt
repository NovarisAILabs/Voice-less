package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.model.MapPoint
import com.example.domain.model.SpatialMapData
import com.example.domain.navigation.RouteCoordinate
import com.example.ui.theme.MonoTextStyle
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val OPENFREEMAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val ROUTE_SOURCE_ID = "aurora-route-source"
private const val POINTS_SOURCE_ID = "aurora-points-source"

@Composable
fun AuroraOpenMapViewport(
    mapData: SpatialMapData,
    activeStepId: Int,
    tilted: Boolean = false,
    simProgress: Float = 0f,
    isSimulating: Boolean = false,
    cameraTarget: MapPoint? = null,
    roadRoute: List<RouteCoordinate>? = null,
    liveLocation: RouteCoordinate? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val latestMapData by rememberUpdatedState(mapData)
    val latestCameraTarget by rememberUpdatedState(cameraTarget)
    val latestRoadRoute by rememberUpdatedState(roadRoute)
    val latestLiveLocation by rememberUpdatedState(liveLocation)
    val latestTilted by rememberUpdatedState(tilted)

    var styleLoaded by remember { mutableStateOf(false) }
    var mapError by remember { mutableStateOf<String?>(null) }

    remember { MapLibre.getInstance(context.applicationContext) }
    val mapRef = remember { arrayOfNulls<MapLibreMap>(1) }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    onCreate(null)
                    onStart()
                    onResume()
                    addOnDidFailLoadingMapListener { errorMsg ->
                        mapError = errorMsg.ifBlank { "Map tiles unavailable" }
                    }
                    getMapAsync { map ->
                        mapRef[0] = map
                        map.uiSettings.isLogoEnabled = true
                        map.uiSettings.isAttributionEnabled = true
                        map.uiSettings.isCompassEnabled = true
                        map.setStyle(Style.Builder().fromUri(OPENFREEMAP_STYLE)) { style ->
                            styleLoaded = true
                            mapError = null
                            style.addSource(GeoJsonSource(ROUTE_SOURCE_ID, routeFeatures(latestMapData, latestRoadRoute)))
                            style.addSource(GeoJsonSource(POINTS_SOURCE_ID, pointFeatures(latestMapData, latestLiveLocation)))
                            style.addLayer(
                                LineLayer("aurora-route-line", ROUTE_SOURCE_ID).withProperties(
                                    lineColor("#477BFF"),
                                    lineWidth(4f)
                                )
                            )
                            style.addLayer(
                                CircleLayer("aurora-route-points", POINTS_SOURCE_ID).withProperties(
                                    circleColor("#16D6C5"),
                                    circleRadius(7f)
                                )
                            )
                            latestCameraTarget?.let {
                                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lon), 13.5))
                            } ?: frameRoute(map, latestMapData)
                            applyMapPitch(map, latestTilted)
                        }
                    }
                }
            },
            update = {
                mapRef[0]?.let { map ->
                    map.style?.let { style ->
                        (style.getSource(ROUTE_SOURCE_ID) as? GeoJsonSource)?.setGeoJson(
                            routeFeatures(latestMapData, latestRoadRoute)
                        )
                        (style.getSource(POINTS_SOURCE_ID) as? GeoJsonSource)?.setGeoJson(
                            pointFeatures(latestMapData, latestLiveLocation)
                        )
                        latestCameraTarget?.let {
                            map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lon), 13.5))
                        }
                        applyMapPitch(map, latestTilted)
                    }
                }
            },
            onRelease = { view ->
                mapRef[0] = null
                runCatching {
                    view.onPause()
                    view.onStop()
                    view.onDestroy()
                }
            }
        )

        if (!styleLoaded && mapError == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary
            )
        }

        // 2D Map Zoom & Frame Controls (accessible >=48dp touch targets)
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xCC020617),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .testTag("map_zoom_in")
                    .clickable {
                        mapRef[0]?.let { map ->
                            val nextZoom = (map.cameraPosition.zoom + 1.2).coerceAtMost(20.0)
                            map.animateCamera(CameraUpdateFactory.zoomTo(nextZoom))
                        }
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Zoom in map",
                    tint = Color.White,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xCC020617),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .testTag("map_zoom_out")
                    .clickable {
                        mapRef[0]?.let { map ->
                            val nextZoom = (map.cameraPosition.zoom - 1.2).coerceAtLeast(1.0)
                            map.animateCamera(CameraUpdateFactory.zoomTo(nextZoom))
                        }
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Zoom out map",
                    tint = Color.White,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xCC020617),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .testTag("map_recenter")
                    .clickable {
                        mapRef[0]?.let { map ->
                            frameRoute(map, latestMapData)
                        }
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Frame route on map",
                    tint = Color.White,
                    modifier = Modifier.padding(10.dp)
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
                text = mapError?.let { "Map error · $it" }
                    ?: "OpenFreeMap · © OpenStreetMap contributors",
                color = Color.White,
                style = MonoTextStyle.copy(fontSize = 9.sp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}

private fun routeFeatures(data: SpatialMapData, roadRoute: List<RouteCoordinate>?): FeatureCollection {
    val coords: List<Point> = if (!roadRoute.isNullOrEmpty() && roadRoute.size >= 2) {
        roadRoute.map { Point.fromLngLat(it.longitude, it.latitude) }
    } else if (data.routePolyline.size >= 2) {
        data.routePolyline.map { point -> Point.fromLngLat(point.lon, point.lat) }
    } else {
        listOf(
            Point.fromLngLat(data.origin.lon, data.origin.lat),
            Point.fromLngLat(data.destination.lon, data.destination.lat)
        )
    }
    return FeatureCollection.fromFeatures(arrayOf(Feature.fromGeometry(LineString.fromLngLats(coords))))
}

private fun pointFeatures(data: SpatialMapData, liveLocation: RouteCoordinate?): FeatureCollection =
    FeatureCollection.fromFeatures(buildList {
        add(Feature.fromGeometry(Point.fromLngLat(data.origin.lon, data.origin.lat)))
        add(Feature.fromGeometry(Point.fromLngLat(data.destination.lon, data.destination.lat)))
        liveLocation?.let { add(Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude))) }
    }.toTypedArray())

private fun applyMapPitch(map: MapLibreMap, tilted: Boolean) {
    val current = map.cameraPosition
    val target = CameraPosition.Builder(current)
        .tilt(if (tilted) 48.0 else 0.0)
        .build()
    map.animateCamera(CameraUpdateFactory.newCameraPosition(target))
}

private fun frameRoute(map: MapLibreMap, data: SpatialMapData) {
    runCatching {
        val bounds = LatLngBounds.Builder()
            .include(LatLng(data.origin.lat, data.origin.lon))
            .include(LatLng(data.destination.lat, data.destination.lon))
            .build()
        map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 64))
    }.onFailure {
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(data.origin.lat, data.origin.lon), 5.5))
    }
}

/**
 * Compatibility entry point for existing map cards. All legacy call sites now
 * use the same MapLibre Native renderer as the main 2D Maps workspace.
 */
@Composable
fun AuroraGoogleMapViewport(
    mapData: SpatialMapData,
    activeStepId: Int,
    tilted: Boolean = false,
    simProgress: Float = 0f,
    isSimulating: Boolean = false,
    modifier: Modifier = Modifier
) {
    AuroraOpenMapViewport(
        mapData = mapData,
        activeStepId = activeStepId,
        tilted = tilted,
        simProgress = simProgress,
        isSimulating = isSimulating,
        modifier = modifier
    )
}
