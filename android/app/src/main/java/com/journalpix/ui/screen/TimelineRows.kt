package com.journalpix.ui.screen

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.journalpix.api.ApiService
import com.journalpix.models.PhotoResponse
import com.journalpix.models.PlaceWithPhotos
import com.journalpix.models.ZonedTime
import com.journalpix.ui.theme.JournalPixTheme
import com.journalpix.viewmodel.PhotoViewModel

@Composable
fun PlaceTimelineRow(
  number:Int,
  place:PlaceWithPhotos,
  isLast:Boolean,
  context:Context,
  onPlaceClick:() -> Unit,
  onAddPhoto:() -> Unit,
  isDragging:Boolean = false,
  onDragStart:(() -> Unit)? = null,
  onDrag:((Float) -> Unit)? = null,
  onDragEnd:(() -> Unit)? = null,
  onDragCancel:(() -> Unit)? = null,
  modifier:Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val lineColor = colorScheme.outlineVariant
  val thumbBg = colorScheme.surfaceVariant
  val currentOnDragStart by rememberUpdatedState(onDragStart)
  val currentOnDrag by rememberUpdatedState(onDrag)
  val currentOnDragEnd by rememberUpdatedState(onDragEnd)
  val currentOnDragCancel by rememberUpdatedState(onDragCancel)

  Layout(
        modifier = modifier
          .fillMaxWidth()
          .padding(start = 12.dp, end = 12.dp), content = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier
                .width(36.dp)
                .then(
                  if (!isLast) {
                  Modifier.drawBehind {
                    val strokePx = 2.dp.toPx()
                    val topPx = 28.dp.toPx()
                    if (size.height > topPx) {
                      drawLine(
                        color = lineColor, start = Offset(size.width / 2f, topPx), end = Offset(size.width / 2f, size.height), strokeWidth = strokePx
                      )
                    }
                  }
                } else {
                  Modifier
                })
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .size(28.dp)
                      .clip(CircleShape)
                      .background(colorScheme.primaryContainer)
                ) {
                    Text(
                        "$number",
                        style = MaterialTheme.typography.labelMedium, color = colorScheme.onPrimaryContainer
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                      .weight(1f)
                      .fillMaxWidth()
                      .padding(vertical = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                          .size(32.dp)
                          .clip(CircleShape)
                          .background(colorScheme.surfaceVariant)
                    ) {
                      if (onDragStart != null) {
                        Icon(
                          Icons.Default.DragHandle,
                          contentDescription = "Drag to reorder",
                          tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant,
                          modifier = Modifier
                            .size(28.dp)
                            .pointerInput(place.id) {
                              detectDragGesturesAfterLongPress(
                                onDragStart = {currentOnDragStart?.invoke()},
                                                               onDragEnd = {currentOnDragEnd?.invoke()},
                                                               onDragCancel = {currentOnDragCancel?.invoke()},
                                                               onDrag = {change, dragAmount ->
                                                                 change.consume()
                                                                 currentOnDrag?.invoke(dragAmount.y)
                                                               })
                            })
                        }
                    }
                }
            }
      Card(
        onClick = onPlaceClick, modifier = Modifier.padding(start = 8.dp, bottom = 12.dp)
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          place.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold
                        )
                        place.address?.takeIf {it.isNotBlank()}?.let {
                          Text(it, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        Text(
                          "${place.photos.size} photos", style = MaterialTheme.typography.labelSmall, color = colorScheme.primary
                            )
                      }
                      IconButton(onClick = onAddPhoto) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Add photo")
                        }
                    }
          val photoCount = place.photos.size
          if (photoCount > 0) {
            Spacer(Modifier.height(8.dp))
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()
            ) {
              val visibleCount = minOf(4, photoCount)
              for (i in 0 until visibleCount) {
                val photo = place.photos[i]
                val thumbRequest = remember(photo.id, photo.thumbnailPath, photo.filePath) {
                  photoThumbRequest(context, photo, 180)
                }
                AsyncImage(
                  model = thumbRequest, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(thumbBg)
                )
              }
              if (photoCount > 4) {
                Box(
                  contentAlignment = Alignment.Center, modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(thumbBg)
                ) {
                  Text("+${photoCount - 4}", style = MaterialTheme.typography.labelMedium)
                }
                            }
                        }
                    }
                }
            }
    }) {measurables, constraints ->
    val railWidthPx = 36.dp.roundToPx()
    val cardWidthPx = (constraints.maxWidth - railWidthPx).coerceAtLeast(0)
    val cardPlaceable = measurables[1].measure(
      constraints.copy(minWidth = cardWidthPx, maxWidth = cardWidthPx, minHeight = 0)
    )
    val railPlaceable = measurables[0].measure(
      Constraints.fixed(width = railWidthPx, height = cardPlaceable.height)
    )
    layout(constraints.maxWidth, cardPlaceable.height) {
      railPlaceable.placeRelative(0, 0)
      cardPlaceable.placeRelative(railWidthPx, 0)
        }
    }
}

@Composable
fun PlaceDetailSheet(
    place: PlaceWithPhotos,
    photoViewModel: PhotoViewModel,
    onDismiss: () -> Unit,
    onAddPhoto: () -> Unit,
    onReverseGeocode: (PhotoResponse) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(place.name) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                place.address?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${place.photos.size} photos",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onAddPhoto) {
                        Icon(Icons.Default.AddPhotoAlternate, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
                val photos = place.photos
                if (photos.isEmpty()) {
                    Text("No photos yet", style = MaterialTheme.typography.bodySmall)
                } else {
                    photos.forEach { photo ->
                        PhotoItem(
                            photo = photo,
                            resolvedAddress = photoViewModel.resolvedAddresses[photo.id] ?: place.address,
                            isGeocoding = photoViewModel.geocodeLoadingIds[photo.id] == true,
                            geocodeError = photoViewModel.geocodeErrors[photo.id],
                            onReverseGeocode = { onReverseGeocode(photo) }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun PhotoItem(
    photo: PhotoResponse,
    resolvedAddress: String? = null,
    isGeocoding: Boolean = false,
    geocodeError: String? = null,
    onReverseGeocode: () -> Unit = {}
) {
    Card(modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)) {
        Column(modifier = Modifier.padding(8.dp)) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(photoImageUrl(photo))
                    .crossfade(true)
                    .build(),
                contentDescription = photo.caption ?: "Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(160.dp)
                  .clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.height(8.dp))
            if (photo.latitude != null && photo.longitude != null) {
                val lat = "%.5f".format(photo.latitude)
                val lon = "%.5f".format(photo.longitude)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "GPS: $lat, $lon",
                            style = MaterialTheme.typography.bodySmall
                        )
                        resolvedAddress?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        geocodeError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (isGeocoding) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = onReverseGeocode) {
                            Icon(Icons.Default.Place, "Look up address", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else {
                Text("No GPS in EXIF", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            photo.takenAt?.let {
                Text("Taken: ${it.dateTimeLabel()}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PlaceTimelineRowPreview() {
    JournalPixTheme {
        PlaceTimelineRow(
            number = 1,
            place = PlaceWithPhotos(
                id = "p1",
                tripId = "t1",
                name = "Eiffel Tower",
                description = "Beautiful view",
                latitude = 48.8584,
                longitude = 2.2945,
                address = "Paris, France",
                visitDate = ZonedTime.parseLegacy("2025-05-15"),
                orderIndex = 0,
                transportFromPrevious = null,
                createdAt = "",
                photos = emptyList()
            ),
            isLast = false, context = LocalContext.current,
            onPlaceClick = {}, onAddPhoto = {})
    }
}

/**
 * Coil request for a small timeline thumbnail. Forces decoding at [targetPx] with
 * [Precision.INEXACT] and no crossfade animation so scrolling thumbnails snap into place
 * from memory/disk cache without flickering or decoding multi-megapixel JPEGs.
 */
fun photoThumbRequest(context:Context, photo:PhotoResponse, targetPx:Int):ImageRequest =
    ImageRequest.Builder(context)
        .data(photoImageUrl(photo))
        .size(targetPx).precision(Precision.INEXACT).crossfade(false)
        .build()

fun photoImageUrl(photo: PhotoResponse): String {
    val path = photo.thumbnailPath.ifBlank { photo.filePath }
    val url = when {
        path.startsWith("content://") ||
        path.startsWith("file://") ||
        path.startsWith("http://") ||
        path.startsWith("https://") -> path
        // Local device absolute path (e.g. /storage/emulated/0/...) — file:// URI
        path.startsWith("/storage/") || path.startsWith("/data/") -> "file://$path"
        // Server-side path (e.g. /var/journalpix/uploads/...) — map to public URL
        photo.thumbnailPath.isNotBlank() -> ApiService.thumbnailUrl(path)
        else -> ApiService.uploadUrl(path)
    }
    // No logging here — this runs per photo per recomposition while scrolling the
    // timeline, and Log calls on the main thread during scroll cause jank
    return url
}

@Preview(showBackground = true)
@Composable
fun PhotoItemPreview() {
    JournalPixTheme {
        PhotoItem(
            photo = PhotoResponse(
                id = "ph1",
                placeId = "p1",
                userId = "u1",
                filePath = "https://example.com/photo.jpg",
                thumbnailPath = "",
                caption = "Sunset at Eiffel Tower",
                latitude = 48.8584,
                longitude = 2.2945,
                takenAt = ZonedTime.parseLegacy("2025-05-15T18:30:00Z"),
                orderIndex = 0,
                createdAt = ""
            ),
            resolvedAddress = "Paris, France",
            isGeocoding = false,
            geocodeError = null,
            onReverseGeocode = {})
    }
}
