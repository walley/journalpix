package com.journalpix.ui.map

import android.content.Context
import android.util.Log
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.journalpix.geo.GeoJson
import com.journalpix.models.PlaceWithPhotos
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

private const val TAG_MINIMAP = "JPXMM"

/** Same free vector-tile style as the big map (mapgl.kt). */
private const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/**
 * Holds a single MapLibre [MapView] for the lifetime of the screen (outside LazyColumn),
 * so scrolling the minimap off-screen and back on-screen does NOT destroy and recreate the
 * MapLibre GL context or re-download the vector style and tiles.
 */
@Stable
class MinimapHolder(private val lifecycleOwner:LifecycleOwner) {
  private var mapView:MapView? = null
  private var maplibreMap:MapLibreMap? = null
  private var styleRef:Style? = null
  private var polyline:org.maplibre.android.annotations.Polyline? = null
  private var lastAppliedSig:String = ""
  private var pendingPlaces:List<PlaceWithPhotos> = emptyList()

  fun getOrCreateMapView(context:Context, initialPlaces:List<PlaceWithPhotos>):MapView {
    pendingPlaces = initialPlaces
    val existing = mapView
    if (existing != null) {
      (existing.parent as? ViewGroup)?.removeView(existing)
      return existing
    }
    val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true)
    return MapView(context, options).apply {
      layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
      )
      mapView = this
      onCreate(null)
      if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
        onStart()
      }
      if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        onResume()
      }
      getMapAsync {map ->
        maplibreMap = map
        Log.i(TAG_MINIMAP, "Minimap MapLibre map ready")
        map.uiSettings.apply {
          isScrollGesturesEnabled = false
          isZoomGesturesEnabled = false
          isRotateGesturesEnabled = false
          isTiltGesturesEnabled = false
          isDoubleTapGesturesEnabled = false
          isQuickZoomGesturesEnabled = false
          isCompassEnabled = false
          isLogoEnabled = false
          isAttributionEnabled = false
        }
        map.setStyle(MAP_STYLE_URL) {style ->
          styleRef = style
          applyPlacesIfChanged(pendingPlaces)
        }
      }
    }
  }

  fun applyPlacesIfChanged(allPlaces:List<PlaceWithPhotos>) {
    pendingPlaces = allPlaces
    val map = maplibreMap ?: return
    val style = styleRef ?: return
        val sig = allPlaces.joinToString("|") { "${it.id}:${it.latitude}:${it.longitude}" }
    if (sig == lastAppliedSig) return
    lastAppliedSig = sig
        Log.i(TAG_MINIMAP, "applyPlaces: applying ${allPlaces.size} places (sig changed)")
        val positioned = allPlaces.filter { it.latitude != null && it.longitude != null }
        val fc = GeoJson.parse(GeoJson.forTripRoute(allPlaces))
        if (fc != null) {
            val source = style.getSource("minimap-geojson") as? GeoJsonSource
            if (source == null) {
                style.addSource(
                    GeoJsonSource(
                      "minimap-geojson", fc.toJson(),
                        org.maplibre.android.style.sources.GeoJsonOptions().withMaxZoom(22).withTolerance(0.1f)
                    )
                )
                style.addLayer(
                    SymbolLayer("minimap-places", "minimap-geojson")
                        .withProperties(
                            PropertyFactory.textField("{position}"),
                            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                            PropertyFactory.textSize(12f),
                            PropertyFactory.textColor(android.graphics.Color.BLUE),
                            PropertyFactory.textHaloColor(android.graphics.Color.WHITE),
                            PropertyFactory.textHaloWidth(1.5f),
                            PropertyFactory.textAllowOverlap(true)
                        )
                        .withFilter(Expression.eq(Expression.get("kind"), Expression.literal("place")))
                )
            } else {
                source.setGeoJson(fc.toJson())
            }
        }
    polyline?.let {map.removeAnnotation(it)}
    polyline = null
        if (positioned.size >= 2) {
          polyline = map.addPolyline(
                org.maplibre.android.annotations.PolylineOptions()
                    .addAll(positioned.map { LatLng(it.latitude!!, it.longitude!!) })
                    .color(android.graphics.Color.BLUE)
                    .width(4f)
            )
        }
        if (positioned.isNotEmpty()) {
            val builder = LatLngBounds.Builder()
            positioned.forEach { builder.include(LatLng(it.latitude!!, it.longitude!!)) }
            runCatching {
                map.moveCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 48))
            }.onFailure {
                val avgLat = positioned.map { it.latitude!! }.average()
                val avgLon = positioned.map { it.longitude!! }.average()
                map.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                      CameraPosition.Builder()
                            .target(LatLng(avgLat, avgLon))
                            .zoom(11.0)
                            .build()
                    )
                )
            }
        }
    }

  fun onStart() {
    mapView?.onStart()
  }

  fun onResume() {
    mapView?.onResume()
  }

  fun onPause() {
    mapView?.onPause()
  }

  fun onStop() {
    mapView?.onStop()
  }

  fun onDestroy() {
    mapView?.onDestroy()
    mapView = null
    maplibreMap = null
    styleRef = null
    polyline = null
  }
}

@Composable
fun rememberMinimapHolder():MinimapHolder {
  val lifecycleOwner = LocalLifecycleOwner.current
  val holder = remember(lifecycleOwner) {MinimapHolder(lifecycleOwner)}

  DisposableEffect(lifecycleOwner, holder) {
    val observer = LifecycleEventObserver {_, event ->
            when (event) {
              Lifecycle.Event.ON_START -> holder.onStart()
              Lifecycle.Event.ON_RESUME -> holder.onResume()
              Lifecycle.Event.ON_PAUSE -> holder.onPause()
              Lifecycle.Event.ON_STOP -> holder.onStop()
              Lifecycle.Event.ON_DESTROY -> holder.onDestroy()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
          if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            holder.onPause()
            holder.onStop()
          }
          holder.onDestroy()
        }
  }

  return holder
}

/**
 * Small embedded trip map rendered with the SAME MapLibre GL stack as the big map
 * (mapgl.kt). All gestures are disabled here — tapping the minimap is handled by the parent.
 */
@Composable
fun TripMinimap(
  places:List<PlaceWithPhotos>,
  modifier:Modifier = Modifier,
  holder:MinimapHolder = rememberMinimapHolder(),
) {
  AndroidView(modifier = modifier, factory = {ctx -> holder.getOrCreateMapView(ctx, places)}, update = {view ->
    if (view.isLaidOut) {
      holder.applyPlacesIfChanged(places)
    }
  })
}
