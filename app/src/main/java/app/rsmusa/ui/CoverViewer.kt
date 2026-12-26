package app.rsmusa.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import app.rsmusa.data.Art
import app.rsmusa.data.ArtInfo
import app.rsmusa.data.ErrorLog
import app.rsmusa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.PI
import kotlin.math.cos

private const val MID_ZOOM = 1.75f
private const val MAX_ZOOM = 3f
private const val ZOOM_MS = 200
private const val COME_IN_MS = 200
private val PillEdge = Color(0x99FFFFFF)

/** Slow at both ends, as measured on the reference. */
private val TapEasing = Easing { (cos((it + 1) * PI) / 2 + 0.5).toFloat() }

/** How the cover is shown: its size against fitting the screen, and its shift from the centre. */
private data class Zoom(val scale: Float = 1f, val shift: Offset = Offset.Zero)

/**
 * The cover alone on black. Pinch or double tap zooms, a drag moves a zoomed cover,
 * a tap or Back closes it.
 */
@Composable
fun WholeCover(song: Song, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val original by produceState<Art.Original?>(null, song.id) { value = Art.original(song) }
    // Shown until the stored picture is read, and kept when there is none to read.
    val small by produceState(Art.cachedFull(song, 1080), song.id) { value = Art.full(context, song, 1080) }
    val cover = original?.bitmap ?: small
    var zoom by remember(song.id) { mutableStateOf(Zoom()) }
    var saving by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    // Fades in, with the phone's animations off too.
    val coming = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withContext(FullMotion) { coming.animateTo(1f, tween(COME_IN_MS)) }
    }

    // No shift past the cover's edges: a side smaller than the screen stays centred.
    fun held(scale: Float, shift: Offset, screen: IntSize): Zoom {
        val picture = cover ?: return Zoom()
        val fit = minOf(screen.width.toFloat() / picture.width, screen.height.toFloat() / picture.height)
        val x = maxOf(0f, (picture.width * fit * scale - screen.width) / 2)
        val y = maxOf(0f, (picture.height * fit * scale - screen.height) / 2)
        return Zoom(scale, Offset(shift.x.coerceIn(-x, x), shift.y.coerceIn(-y, y)))
    }

    val moving = remember { arrayOfNulls<Job>(1) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = coming.value }.background(Color.Black)
            .pointerInput(cover) {
                detectTapGestures(
                    onDoubleTap = { at ->
                        val from = zoom
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        // Each double tap goes one step further, then back to the whole cover.
                        // A hair below a step counts as on it, for rounding.
                        val next = when {
                            from.scale < MID_ZOOM - 0.01f -> MID_ZOOM
                            from.scale < MAX_ZOOM - 0.01f -> MAX_ZOOM
                            else -> 1f
                        }
                        // The tapped point stays under the finger, as far as the edges allow.
                        val tap = at - centre
                        val to = if (next == 1f) {
                            Zoom()
                        } else {
                            held(next, tap - (tap - from.shift) * (next / from.scale), size)
                        }
                        moving[0]?.cancel()
                        moving[0] = scope.launch {
                            animate(0f, 1f, animationSpec = tween(ZOOM_MS, easing = TapEasing)) { t, _ ->
                                zoom = held(
                                    from.scale + (to.scale - from.scale) * t,
                                    from.shift + (to.shift - from.shift) * t,
                                    size,
                                )
                            }
                        }
                    },
                    onTap = { onClose() },
                )
            }
            .pointerInput(cover) {
                detectTransformGestures { centroid, pan, change, _ ->
                    moving[0]?.cancel()
                    val scale = (zoom.scale * change).coerceIn(1f, MAX_ZOOM)
                    // The point between the fingers stays between them.
                    val before = centroid - pan - Offset(size.width / 2f, size.height / 2f)
                    val shift = before - (before - zoom.shift) * (scale / zoom.scale) + pan
                    zoom = held(scale, shift, size)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        cover?.let {
            Image(
                it.asImageBitmap(),
                "Album art",
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom.scale
                    scaleY = zoom.scale
                    translationX = zoom.shift.x
                    translationY = zoom.shift.y
                },
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.Medium,
            )
        }
        original?.let { found ->
            val art = remember(found) { ArtInfo.of(found.bytes, found.file) }
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = shot(50f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (details && art != null) {
                    Column(
                        Modifier.padding(bottom = shot(30f))
                            .background(Color(0xCC000000), RoundedCornerShape(shot(20f)))
                            .padding(horizontal = shot(40f), vertical = shot(24f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Label(artFacts(context, art), size = shotText(34f))
                        Label(artSource(art), size = shotText(30f), color = Grey)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(shot(30f))) {
                    // One mode, on or off: the name stays, the border shows it.
                    Pill("Details", if (details) Green else PillEdge) { details = !details }
                    Pill("Save to gallery", PillEdge, enabled = !saving) {
                        saving = true
                        scope.launch {
                            val done = withContext(Dispatchers.IO) { save(context, song, found.bytes) }
                            val note = if (done) "Saved to gallery" else "Not saved"
                            Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
                            saving = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, edge: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color(0x66000000))
            .border(shot(3f), edge, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = shot(56f), vertical = shot(26f)),
    ) {
        Label(text, size = shotText(34f))
    }
}

/** Writes the picture's bytes, unchanged, to Pictures/rsmusa under the song's file name. */
private fun save(context: Context, song: Song, bytes: ByteArray): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val type = bounds.outMimeType ?: "image/jpeg"
    val ending = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "jpg"
    val name = song.path.substringAfterLast('/').substringBeforeLast('.')
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.$ending")
        put(MediaStore.MediaColumns.MIME_TYPE, type)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/rsmusa")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    var made: Uri? = null
    var done = false
    try {
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        made = uri
        resolver.openOutputStream(uri)?.use {
            it.write(bytes)
            done = true
        }
        if (done) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        }
    } catch (e: IOException) {
        done = false
        ErrorLog.add("cover not saved", e)
    } catch (e: RuntimeException) {
        done = false
        ErrorLog.add("cover not saved", e)
    } finally {
        // A half written picture is not left behind.
        if (!done) made?.let { resolver.delete(it, null, null) }
    }
    return done
}
