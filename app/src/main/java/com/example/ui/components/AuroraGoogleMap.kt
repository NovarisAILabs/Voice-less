package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.domain.model.MapPoint
import com.example.domain.model.SpatialMapData
import com.example.ui.theme.AuroraColors
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState

@Composable
fun AuroraGoogleMapViewport(
    mapData: SpatialMapData,
    activeStepId: Int,
    tilted: Boolean = false,
    simProgress: Float = 0f,
    isSimulating: Boolean = false,
    cameraTarget: MapPoint? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasValidMapsKey = remember {
        val key = BuildConfig.MAPS_API_KEY
        key.isNotBlank() && !key.startsWith("MY_") && !key.startsWith("eyJ")
    }
    val hasPlayServices = remember(context) {
        runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }.getOrDefault(false)
    }

    val openExternalGoogleMaps = {
        val uri = Uri.parse(
            "https://www.google.com/maps/dir/?api=1&origin=${mapData.origin.lat},${mapData.origin.lon}&destination=${mapData.destination.lat},${mapData.destination.lon}&travelmode=driving"
        )
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Box(modifier = modifier) {
        if (hasValidMapsKey && hasPlayServices) {
            val originLatLng = remember(mapData.origin) {
                LatLng(mapData.origin.lat, mapData.origin.lon)
            }
            val destLatLng = remember(mapData.destination) {
                LatLng(mapData.destination.lat, mapData.destination.lon)
            }
            val routeLatLngs = remember(mapData.routePolyline, originLatLng, destLatLng) {
                if (mapData.routePolyline.size >= 2) {
                    mapData.routePolyline.map { LatLng(it.lat, it.lon) }
                } else {
                    listOf(originLatLng, destLatLng)
                }
            }
            val midLatLng = remember(originLatLng, destLatLng) {
                LatLng(
                    (originLatLng.latitude + destLatLng.latitude) / 2.0,
                    (originLatLng.longitude + destLatLng.longitude) / 2.0
                )
            }
            val cameraPositionState = rememberCameraPositionState {
                position = CameraPosition.Builder()
                    .target(midLatLng)
                    .zoom(7.5f)
                    .tilt(if (tilted) 48f else 0f)
                    .build()
            }

            LaunchedEffect(cameraTarget) {
                cameraTarget?.let { target ->
                    runCatching {
                        cameraPositionState.animate(
                            CameraUpdateFactory.newLatLngZoom(LatLng(target.lat, target.lon), 14f),
                            durationMs = 700
                        )
                    }
                }
            }

            LaunchedEffect(mapData.origin, mapData.destination, tilted) {
                runCatching {
                    val bounds = LatLngBounds.builder()
                    routeLatLngs.forEach { bounds.include(it) }
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngBounds(bounds.build(), 72),
                        durationMs = 600
                    )
                    if (tilted) {
                        val current = cameraPositionState.position
                        cameraPositionState.animate(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder(current).tilt(48f).build()
                            ),
                            durationMs = 350
                        )
                    }
                }
            }

            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(
                    mapType = if (tilted) MapType.HYBRID else MapType.NORMAL,
                    isTrafficEnabled = true
                ),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false,
                    compassEnabled = true,
                    myLocationButtonEnabled = false,
                    mapToolbarEnabled = false
                )
            ) {
                Polyline(
                    points = routeLatLngs,
                    color = AuroraColors.OrbCobalt,
                    width = 12f
                )
                Marker(
                    state = MarkerState(position = originLatLng),
                    title = mapData.origin.name,
                    snippet = "Origin",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                )
                Marker(
                    state = MarkerState(position = destLatLng),
                    title = mapData.destination.name,
                    snippet = "${mapData.distance} · ${mapData.eta}",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                )
                if (isSimulating && routeLatLngs.size >= 2) {
                    val idxFloat = simProgress.coerceIn(0f, 1f) * (routeLatLngs.size - 1)
                    val i0 = idxFloat.toInt().coerceIn(0, routeLatLngs.lastIndex)
                    val i1 = (i0 + 1).coerceIn(0, routeLatLngs.lastIndex)
                    val frac = idxFloat - i0
                    val p0 = routeLatLngs[i0]
                    val p1 = routeLatLngs[i1]
                    val simPos = LatLng(
                        p0.latitude + (p1.latitude - p0.latitude) * frac,
                        p0.longitude + (p1.longitude - p0.longitude) * frac
                    )
                    Marker(
                        state = MarkerState(position = simPos),
                        title = "Live Route Simulation",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)
                    )
                }
            }
        } else {
            Surface(
                color = Color(0xFF071426),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.align(Alignment.Center).padding(20.dp)
            ) {
                Text(
                    text = if (!hasValidMapsKey) {
                        "Google Maps needs a valid MAPS_API_KEY. Add it to the local .env / Secrets configuration, then rebuild. Your route is preserved."
                    } else {
                        "Google Play services are unavailable on this device. You can still open this route in Google Maps."
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = Color(0xCC020617),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable { openExternalGoogleMaps() }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (hasValidMapsKey && hasPlayServices) "Google Maps" else "Open in Google Maps",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open route in Google Maps",
                    tint = AuroraColors.OrbCyan,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
