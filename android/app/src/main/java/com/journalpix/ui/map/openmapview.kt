package com.journalpix.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.util.Log
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.journalpix.models.MapPlace
import com.journalpix.models.PlaceWithPhotos
import com.journalpix.viewmodel.AppSession
import com.journalpix.viewmodel.MapViewModel
import de.afarber.openmapview.CameraPosition
import de.afarber.openmapview.LatLng
import de.afarber.openmapview.MapType
import de.afarber.openmapview.compose.MapProperties
import de.afarber.openmapview.compose.MapUiSettings
import de.afarber.openmapview.compose.MarkerComposable
import de.afarber.openmapview.compose.OpenMap
import de.afarber.openmapview.compose.Polyline
import de.afarber.openmapview.compose.rememberCameraPositionState
import de.afarber.openmapview.compose.rememberMarkerState

private const val TAG_MAP = "JPXOV"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenMapViewScreen(
    navController: NavController,
    tripId: String = "",
    places: List<PlaceWithPhotos> = emptyList(),
    addPlaceMode: Boolean = false,
    placeIdForUpdate: String = "",
    onPlaceAdded: ((Double, Double, String) -> Unit)? = null
) {
    val mapViewModel: MapViewModel = remember { MapViewModel() }
    val context = LocalContext.current
    var newPlaceName by remember { mutableStateOf("") }
    var showAddPlaceDialog by remember { mutableStateOf(false) }

    // The route may carry a blank tripId — fall back to the currently open trip
    val effectiveTripId = tripId.ifBlank { AppSession.currentTripId.value }
    Log.i(TAG_MAP, "MapScreen opened: route tripId='$tripId', effectiveTripId='$effectiveTripId', addPlaceMode=$addPlaceMode, placeIdForUpdate='$placeIdForUpdate'")

    LaunchedEffect(effectiveTripId) {
        if (effectiveTripId.isNotEmpty()) {
            mapViewModel.loadTripRoute(effectiveTripId, places)
        } else {
            Log.e(TAG_MAP, "MapScreen: effectiveTripId is BLANK — invalid trip, nothing to load")
        }
    }

    val viewport = mapViewModel.viewportState.value
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition(
            LatLng(viewport.centerLatitude, viewport.centerLongitude),
            viewport.zoom
        )
    }

    // Opened for editing a specific place (from place detail minimap/location icon)?
    val editPlaceId = placeIdForUpdate.ifBlank { AppSession.mapEditPlaceId.value ?: "" }
    val editPlace = editPlaceId.takeIf { it.isNotBlank() }
        ?.let { com.journalpix.data.OfflineStore.findPlaceWithPhotos(it) }
    val hasEditTarget = editPlace?.latitude != null && editPlace.longitude != null

    // Draggable pin state for the edited place — hoisted so map taps can also move it
    val editMarkerState = rememberMarkerState(
        LatLng(editPlace?.latitude ?: 0.0, editPlace?.longitude ?: 0.0)
    )

    // Keep camera in sync when ViewModel viewport changes (e.g. fit-to-route),
    // unless we opened the map centered on a specific place being edited
    LaunchedEffect(viewport.centerLatitude, viewport.centerLongitude, viewport.zoom, hasEditTarget) {
        if (hasEditTarget) return@LaunchedEffect
        cameraPositionState.position = CameraPosition(
            LatLng(viewport.centerLatitude, viewport.centerLongitude),
            viewport.zoom
        )
    }

    // Center and zoom on the edited place's known coordinates (zoom 17 = >2x closer than overview)
    LaunchedEffect(editPlaceId) {
        if (editPlaceId.isNotBlank() && hasEditTarget) {
            Log.i(TAG_MAP, "Centering big map on edited place $editPlaceId lat=${editPlace!!.latitude} lon=${editPlace.longitude} zoom=17")
            cameraPositionState.position = CameraPosition(
                LatLng(editPlace.latitude!!, editPlace.longitude!!),
                17f
            )
        } else if (editPlaceId.isNotBlank()) {
            Log.w(TAG_MAP, "Edited place $editPlaceId has no coordinates — keeping route center")
        }
    }

    // Map tap-to-select: works regardless of addPlaceMode
    LaunchedEffect(mapViewModel.mapSelectionPoint.value) {
        val point = mapViewModel.mapSelectionPoint.value
        if (point != null) {
            Log.d(TAG_MAP, "Map selection updated: lat=${point.latitude}, lon=${point.longitude}")
        }
    }

    // Handle map tap in add-place mode
    if (addPlaceMode && mapViewModel.mapTapPoint.value != null) {
        val tapPoint = mapViewModel.mapTapPoint.value!!
        Log.d(TAG_MAP, "Map tap point received: lat=${tapPoint.latitude}, lon=${tapPoint.longitude}")
        LaunchedEffect(tapPoint) {
            Log.i(TAG_MAP, "Opening add-place dialog for tap at lat=${tapPoint.latitude}, lon=${tapPoint.longitude}")
            showAddPlaceDialog = true
            newPlaceName = ""
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    // When opened from a place view, inherit the place name as the title
                    val placeTitle = editPlace?.name?.takeIf { it.isNotBlank() }
                    Text(
                        placeTitle
                            ?: mapViewModel.mapRoute.value?.tripTitle
                            ?: "Map View"
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    IconButton(onClick = { mapViewModel.fitToRoute() }) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Fit to route")
                    }
                }
            )
        },
        floatingActionButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.End, modifier = Modifier
                .navigationBarsPadding()
                .padding(bottom = 90.dp)
            ) {
                if (addPlaceMode && onPlaceAdded != null) {
                    FloatingActionButton(
                        onClick = {
                            val tapPoint = mapViewModel.mapTapPoint.value
                            Log.w(TAG_MAP, "Cancel add place (tapPoint=${if (tapPoint == null) "none" else "lat=${tapPoint.latitude}, lon=${tapPoint.longitude}"})")
                            mapViewModel.clearMapTapPoint()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel add place")
                    }
                }
                FloatingActionButton(
                    onClick = {
                        val current = cameraPositionState.position
                        val newZoom = current.zoom + 1f
                        cameraPositionState.position = CameraPosition(current.target, newZoom)
                        mapViewModel.updateViewport(
                            current.target.latitude,
                            current.target.longitude,
                            newZoom
                        )
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
                }
                FloatingActionButton(
                    onClick = {
                        val current = cameraPositionState.position
                        val newZoom = current.zoom - 1f
                        cameraPositionState.position = CameraPosition(current.target, newZoom)
                        mapViewModel.updateViewport(
                            current.target.latitude,
                            current.target.longitude,
                            newZoom
                        )
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
                }
                if (addPlaceMode && onPlaceAdded != null) {
                    FloatingActionButton(
                        onClick = {
                            val current = cameraPositionState.position
                            val lat = current.target.latitude
                            val lon = current.target.longitude
                            Log.i(TAG_MAP, "Add place at current location: lat=$lat, lon=$lon")
                            mapViewModel.setMapTapPoint(lat, lon)
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add place at location")
                    }
                }
                // Apply selected map coordinates
                mapViewModel.mapSelectionPoint.value?.let { point ->
                    FloatingActionButton(
                        onClick = {
                            val editPlaceId = placeIdForUpdate.ifBlank { AppSession.mapEditPlaceId.value ?: "" }
                            Log.i(TAG_MAP, "Apply selected location: lat=${point.latitude} lon=${point.longitude}, placeIdForUpdate='$placeIdForUpdate', mapEditPlaceId='${AppSession.mapEditPlaceId.value}', resolved='$editPlaceId'")
                            if (editPlaceId.isNotBlank()) {
                                // Name must stay as entered by the user — only lat/lon change here
                                AppSession.pendingMapPlaceUpdate.value = Triple(
                                    point.latitude,
                                    point.longitude,
                                    ""
                                )
                                AppSession.mapEditPlaceId.value = null
                            } else {
                                AppSession.pendingMapPlace.value = Triple(
                                    point.latitude,
                                    point.longitude,
                                    ""
                                )
                            }
                            navController.popBackStack()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Apply selected location")
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(paddingValues)
        ) {
            // NOTE: OpenMapView has built-in two-level tile caching enabled by
            // default — no app-side configuration needed:
            //   Level 1: Memory LRU cache (~1/8 of heap)
            //   Level 2: Disk cache (50 MB max, context.cacheDir/tiles2/,
            //            persists across restarts, 7-day expiry)
            // Tiles are cached automatically on download; stale tiles are shown
            // as offline fallback if re-download fails.
            OpenMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(
                    mapType = MapType.STANDARD,
                    minZoomPreference = 3f,
                    maxZoomPreference = 20f
                ),
                uiSettings = MapUiSettings(
                    zoomControlsEnabled = false
                ), onMapClick = { latLng ->
                    Log.d(TAG_MAP, "Map clicked: lat=${latLng.latitude}, lon=${latLng.longitude}")
                    mapViewModel.setMapSelectionPoint(latLng.latitude, latLng.longitude)
                    if (editPlaceId.isNotBlank()) {
                        // Editing a place's position: move the placed pin to the tapped point
                        // (applied when the user hits the checkmark)
                        Log.i(TAG_MAP, "Moving edit pin for place $editPlaceId to lat=${latLng.latitude} lon=${latLng.longitude}")
                        editMarkerState.position = latLng
                    } else if (addPlaceMode && onPlaceAdded != null) {
                        mapViewModel.setMapTapPoint(latLng.latitude, latLng.longitude)
                    }
                }
            ) {
                // Route polyline
                mapViewModel.mapRoute.value?.let { route ->
                    if (route.routePoints.size >= 2) {
                        val latLngs = route.routePoints.map {
                            LatLng(it.latitude, it.longitude)
                        }
                        Polyline(
                            points = latLngs,
                            strokeColor = Color.Blue,
                            strokeWidth = 8f
                        )
                    }

                    // Place markers
                    route.places.forEach { place ->
                        val isExpanded = mapViewModel.bubbleStates.value[place.id] ?: false
                        val markerState = rememberMarkerState(
                            LatLng(place.latitude, place.longitude)
                        )
                        MarkerComposable(
                            state = markerState,
                            onClick = {
                                mapViewModel.toggleBubble(place.id)
                                Log.i(TAG_MAP, "Marker clicked: placeId=${place.id}, navigating to place detail")
                                navController.navigate("place/${place.id}?tripId=$effectiveTripId")
                                true
                            }
                        ) {
                            PlaceMarkerBubble(
                                place = place,
                                isExpanded = isExpanded,
                                onToggle = { mapViewModel.toggleBubble(place.id) }
                            )
                        }
                    }
                }

                // GeoJSON passed from the calling view (points, lines, polygons)
                val geoJsonFeatures = remember {
                    val parsed = AppSession.mapGeoJson.value?.let { com.journalpix.geo.GeoJson.parse(it) }
                    parsed?.features ?: emptyList()
                }
                DisposableEffect(Unit) {
                    onDispose { AppSession.mapGeoJson.value = null }
                }
                geoJsonFeatures.forEach { feature ->
                    when (val g = feature.geometry) {
                        is com.journalpix.geo.GeoJson.Geometry.Point -> {
                            // Skip the edited place's own point — the draggable pin already marks it
                            if (feature.properties["id"] == editPlaceId) return@forEach
                            val markerState = rememberMarkerState(LatLng(g.latitude, g.longitude))
                            val label = buildString {
                                feature.properties["position"]?.let { append("$it. ") }
                                append(feature.properties["name"] ?: "")
                            }
                            MarkerComposable(
                                state = markerState,
                                onClick = {
                                    Log.i(TAG_MAP, "GeoJSON point clicked: ${feature.properties}")
                                    val pid = feature.properties["id"]
                                    if (!pid.isNullOrBlank() && effectiveTripId.isNotBlank()) {
                                        navController.navigate("place/$pid?tripId=$effectiveTripId")
                                    }
                                    true
                                }
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = label,
                                        tint = Color.Blue,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    if (label.isNotBlank()) {
                                        Text(
                                            text = label,
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier
                                              .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                              .padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                        is com.journalpix.geo.GeoJson.Geometry.LineString -> {
                            Polyline(
                                points = g.coordinates.map { LatLng(it.second, it.first) },
                                strokeColor = Color.Blue,
                                strokeWidth = 6f
                            )
                        }
                        is com.journalpix.geo.GeoJson.Geometry.Polygon -> {
                            g.rings.firstOrNull()?.let { ring ->
                                de.afarber.openmapview.compose.Polygon(
                                    points = ring.map { LatLng(it.second, it.first) },
                                    strokeColor = Color.Blue,
                                    fillColor = Color.Blue.copy(alpha = 0.25f)
                                )
                            }
                        }
                    }
                }

                // Draggable pin for the place being edited — drag it to fine-tune the location
                if (editPlaceId.isNotBlank() && hasEditTarget) {
                    LaunchedEffect(editPlaceId) {
                        editMarkerState.position = LatLng(editPlace!!.latitude!!, editPlace.longitude!!)
                    }
                    // Marker drags become the pending selection, applied via the existing confirm flow
                    LaunchedEffect(editMarkerState.position) {
                        val p = editMarkerState.position
                        Log.d(TAG_MAP, "Edit marker moved: lat=${p.latitude} lon=${p.longitude}")
                        mapViewModel.mapSelectionPoint.value = com.journalpix.models.RoutePoint(
                            latitude = p.latitude,
                            longitude = p.longitude,
                            placeId = editPlaceId,
                            orderIndex = 0
                        )
                    }
                    MarkerComposable(
                        state = editMarkerState,
                        draggable = true,
                        onClick = {
                            Log.d(TAG_MAP, "Edit marker clicked: placeId=$editPlaceId")
                            true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = "Edit place location",
                            tint = Color.Red,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                // Selection marker at tapped point (hidden while the draggable edit pin is shown)
                if (editPlaceId.isBlank()) mapViewModel.mapSelectionPoint.value?.let { point ->
                    val markerState = rememberMarkerState(
                        LatLng(point.latitude, point.longitude)
                    )
                    MarkerComposable(
                        state = markerState,
                        onClick = {
                            Log.d(TAG_MAP, "Selection marker clicked: lat=${point.latitude}, lon=${point.longitude}")
                            true
                        }
                    ) {
                        Box(
                            modifier = Modifier
                              .size(32.dp)
                              .background(Color.Red, RoundedCornerShape(16.dp))
                              .clip(RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "?",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            if (mapViewModel.isLoading.value) {
                Box(
                    modifier = Modifier
                      .fillMaxSize()
                      .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            mapViewModel.errorMessage.value?.let { error ->
                Snackbar(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(16.dp)
                      .align(Alignment.BottomCenter),
                    action = {
                        Button(onClick = { mapViewModel.errorMessage.value = null }) {
                            Text("Dismiss")
                        }
                    }
                ) {
                    Text(error)
                }
            }

            // Add place dialog
            if (showAddPlaceDialog && mapViewModel.mapTapPoint.value != null) {
                val tapPoint = mapViewModel.mapTapPoint.value!!
                AlertDialog(
                    onDismissRequest = {
                        Log.w(TAG_MAP, "Add place dialog dismissed via back/system (lat=${
                            tapPoint.latitude
                        }, lon=${
                            tapPoint.longitude
                        })")
                        showAddPlaceDialog = false
                        mapViewModel.clearMapTapPoint()
                    },
                    title = { Text("Add place at location") },
                    text = {
                        Column {
                            Text(
                                text = "Lat: ${tapPoint.latitude}, Lon: ${tapPoint.longitude}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedTextField(
                                value = newPlaceName,
                                onValueChange = { newPlaceName = it },
                                label = { Text("Place name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            if (newPlaceName.isNotBlank()) {
                                Log.i(TAG_MAP, "Add place confirmed: lat=${
                                    tapPoint.latitude
                                }, lon=${
                                    tapPoint.longitude
                                }, name=${newPlaceName.trim()}")
                                onPlaceAdded!!(
                                    tapPoint.latitude,
                                    tapPoint.longitude,
                                    newPlaceName.trim()
                                )
                                Log.d(TAG_MAP, "onPlaceAdded callback invoked, closing dialog")
                                showAddPlaceDialog = false
                                mapViewModel.clearMapTapPoint()
                                newPlaceName = ""
                            } else {
                                Log.w(TAG_MAP, "Add place attempted with blank name")
                            }
                        }) {
                            Text("Add")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            Log.w(TAG_MAP, "Add place cancelled by user")
                            showAddPlaceDialog = false
                            mapViewModel.clearMapTapPoint()
                            newPlaceName = ""
                        }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun PlaceMarkerBubble(
    place: MapPlace,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onToggle)
    ) {
        Box(
            modifier = Modifier
              .size(48.dp)
              .background(Color.Blue, RoundedCornerShape(24.dp))
              .clip(RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = place.name.take(1).uppercase(),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (isExpanded) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                modifier = Modifier.width(200.dp),
                elevation = CardDefaults.cardElevation(4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    place.description?.let { description ->
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    place.thumbnailUrl?.let { url ->
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(url)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Place thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                              .fillMaxWidth()
                              .height(100.dp)
                              .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    place.thumbnailBitmap?.let { bitmap ->
                        androidx.compose.foundation.Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Place thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                              .fillMaxWidth()
                              .height(100.dp)
                              .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

