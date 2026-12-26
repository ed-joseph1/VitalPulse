package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.location.DeviceGeoLocation
import com.example.model.RoutePoint
import com.example.ui.theme.HeartRateAccent
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File

@Composable
fun WorkoutGpsMapCard(
  title: String,
  routePoints: List<RoutePoint>,
  currentLocation: DeviceGeoLocation?,
  distanceMeters: Long,
  steps: Long,
  avgHeartRateBpm: Long,
  isLocating: Boolean,
  routeConsentPending: Boolean,
  onLocateMe: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val mapView = remember(context) {
    val cfg = Configuration.getInstance()
    cfg.userAgentValue = context.packageName
    cfg.osmdroidTileCache = File(context.cacheDir, "osmdroid_tiles").apply { mkdirs() }
    MapView(context).apply {
      setTileSource(TileSourceFactory.MAPNIK)
      setMultiTouchControls(true)
      controller.setZoom(14.5)
    }
  }

  DisposableEffect(lifecycleOwner, mapView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> mapView.onResume()
        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      mapView.onDetach()
    }
  }

  val hasMapAnchor = routePoints.isNotEmpty() || currentLocation != null

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_gps_map_card"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(title, style = MaterialTheme.typography.titleLarge)
          Text(
            text = when {
              routePoints.size >= 2 -> "${routePoints.size} GPS points synced from Health Connect"
              currentLocation != null -> "Centered on your current GPS location"
              else -> "Sync a GPS workout or tap Locate Me to preview map"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = onLocateMe,
          enabled = !isLocating,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.testTag("map_locate_me_button"),
        ) {
          if (isLocating) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.Rounded.MyLocation, contentDescription = "Center map on my GPS location", modifier = Modifier.size(16.dp))
          }
        }
      }

      if (routeConsentPending) {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "Health Connect needs route consent for one or more workouts. Open Health Connect settings to allow Exercise Routes.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      if (hasMapAnchor) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(16.dp)),
        ) {
          AndroidView(
            factory = { mapView },
            update = { view ->
              view.overlays.clear()
              if (routePoints.isNotEmpty()) {
                val geoPoints = routePoints.map { GeoPoint(it.lat, it.lng) }
                if (geoPoints.size >= 2) {
                  val polyline = Polyline(view).apply {
                    setPoints(geoPoints)
                    outlinePaint.color = AndroidColor.parseColor("#0D9488")
                    outlinePaint.strokeWidth = 10f
                  }
                  view.overlays.add(polyline)
                }

                val startMarker = Marker(view).apply {
                  position = geoPoints.first()
                  this.title = "Start"
                  snippet = "${"%.2f".format(distanceMeters / 1000.0)} km · $steps steps"
                  setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                view.overlays.add(startMarker)

                if (geoPoints.size >= 2) {
                  val endMarker = Marker(view).apply {
                    position = geoPoints.last()
                    this.title = "Finish"
                    snippet = if (avgHeartRateBpm > 0L) "Avg HR: $avgHeartRateBpm bpm" else "Workout complete"
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                  }
                  view.overlays.add(endMarker)
                  val box = BoundingBox.fromGeoPointsSafe(geoPoints)
                  view.post {
                    runCatching { view.zoomToBoundingBox(box, true, 64) }
                  }
                } else {
                  view.controller.setZoom(15.5)
                  view.controller.setCenter(geoPoints.first())
                }
              } else if (currentLocation != null) {
                val here = GeoPoint(currentLocation.latitude, currentLocation.longitude)
                val marker = Marker(view).apply {
                  position = here
                  this.title = "You are here"
                  snippet = buildString {
                    append("${"%.2f".format(distanceMeters / 1000.0)} km today")
                    if (steps > 0L) append(" · $steps steps")
                    if (avgHeartRateBpm > 0L) append(" · $avgHeartRateBpm bpm")
                  }
                  setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                view.overlays.add(marker)
                view.controller.setZoom(15.0)
                view.controller.setCenter(here)
              }
              view.invalidate()
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
      } else {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
        ) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Route,
              contentDescription = "No GPS route yet",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(32.dp),
            )
            Text(
              text = "No GPS route loaded yet",
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.padding(top = 6.dp),
            )
            Text(
              text = "Record an outdoor walk/run with GPS or tap the location button above.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Overlay stats bar: Distance, Steps, Avg Heart Rate
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MapStatPill(
          icon = Icons.Rounded.Route,
          label = "Distance",
          value = "${"%.2f".format(distanceMeters / 1000.0)} km",
          accent = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        MapStatPill(
          icon = Icons.Rounded.DirectionsWalk,
          label = "Steps",
          value = if (steps > 0L) "$steps" else "—",
          accent = MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.weight(1f),
        )
        MapStatPill(
          icon = Icons.Rounded.Favorite,
          label = "Avg HR",
          value = if (avgHeartRateBpm > 0L) "$avgHeartRateBpm bpm" else "—",
          accent = HeartRateAccent,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun MapStatPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    shape = RoundedCornerShape(12.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Text(value, style = MaterialTheme.typography.titleSmall)
    }
  }
}
